package com.forja.app.data

import android.content.Context
import androidx.room.withTransaction
import com.forja.app.domain.CoachEngine
import com.forja.app.domain.CoachContext
import com.forja.app.data.ai.LocalModelManager
import com.forja.app.domain.SafetyEngine
import com.forja.app.domain.SafetyLevel
import com.forja.app.domain.RoutineValidator
import com.forja.app.domain.LocalCoach
import com.forja.app.domain.LocalRoutineEngine
import com.forja.app.domain.RoutineEngine
import com.forja.app.domain.StreakRules
import com.forja.app.domain.StreakState
import com.forja.app.widget.WidgetUpdater
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.time.LocalDate

/** Punto único de acceso a los datos de la app. */
class ForjaRepository(
    private val context: Context,
    private val db: ForjaDatabase,
    val settings: Settings,
    val routineEngine: RoutineEngine = LocalRoutineEngine(),
    val coach: CoachEngine = LocalCoach(),
) {
    private val dao get() = db.dao()
    val localModels by lazy { LocalModelManager(context.applicationContext) }

    fun today(): LocalDate = LocalDate.now()

    val profile: Flow<Profile> = settings.profile

    fun dayFlow(date: LocalDate = today()): Flow<DayEntry?> = dao.dayFlow(date.toEpochDay())

    val sessions: Flow<List<SessionEntry>> = dao.sessionsFlow()

    val activeRoutine: Flow<RoutinePlan?> = dao.activeRoutineFlow().map { r ->
        r?.let { runCatching { ForjaJson.decodeFromString<RoutinePlan>(it.planJson) }.getOrNull() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val streaks: Flow<StreakState> = settings.profile.flatMapLatest { p ->
        val t = today()
        combine(
            dao.daysFlow(t.minusDays(400).toEpochDay(), t.toEpochDay()),
            settings.shields, settings.bestTrain, settings.bestFood,
        ) { days, shields, bt, bf ->
            StreakRules.compute(days.associateBy { it.epochDay }, t, p.trainingDays, shields, bt, bf)
        }
    }

    suspend fun currentStreaks(): StreakState = streaks.first()

    private suspend fun dayOrNew(date: LocalDate): DayEntry = dao.day(date.toEpochDay()) ?: DayEntry(date.toEpochDay())

    suspend fun setTrained(value: Boolean, date: LocalDate = today()) {
        dao.upsertDay(dayOrNew(date).copy(trained = value))
        afterChange()
    }

    suspend fun setAteWell(value: Boolean, date: LocalDate = today()) {
        dao.upsertDay(dayOrNew(date).copy(ateWell = value))
        afterChange()
    }

    suspend fun toggleAteWellToday() {
        val d = dayOrNew(today())
        dao.upsertDay(d.copy(ateWell = !d.ateWell))
        afterChange()
    }

    suspend fun saveCheckin(sleep: Float, energy: Int, soreness: Int, stress: Int, pain: Boolean, painNote: String) {
        dao.upsertDay(dayOrNew(today()).copy(
            checkinDone = true, sleepHours = sleep, energy = energy, soreness = soreness,
            stress = stress, pain = pain, painNote = painNote,
        ))
    }

    suspend fun addWater(delta: Int) {
        val d = dayOrNew(today())
        dao.upsertDay(d.copy(waterGlasses = (d.waterGlasses + delta).coerceIn(0, 30)))
        WidgetUpdater.updateAll(context)
    }

    suspend fun logSession(type: SessionType, title: String, minutes: Int, effort: Int, notes: String, date: LocalDate = today()) {
        dao.insertSession(SessionEntry(epochDay = date.toEpochDay(), type = type.name, title = title, minutes = minutes, effort = effort, notes = notes))
        dao.upsertDay(dayOrNew(date).copy(trained = true))
        afterChange()
    }

    suspend fun deleteSession(s: SessionEntry) {
        dao.deleteSession(s.id)
        if (dao.sessionCount(s.epochDay) == 0) {
            dao.day(s.epochDay)?.let { dao.upsertDay(it.copy(trained = false)) }
        }
        afterChange()
    }

    suspend fun coachReply(message: String, personality: Personality): String {
        val context = CoachContext(
            profile = settings.profile.first(),
            streak = currentStreaks().train,
            activePlan = activeRoutine.first(),
            checkin = dao.day(today().toEpochDay()),
            recentRoutineCount = dao.sessionsSince(today().minusDays(14).toEpochDay()).count { it.type == "ROUTINE" },
        )
        // Deterministic safety checks take precedence over native inference.
        if (SafetyEngine.assessMessage(message).level != SafetyLevel.NONE ||
            SafetyEngine.assessCheckin(context.checkin).level != SafetyLevel.NONE) {
            return coach.replyWithContext(message, personality, context)
        }
        val topic = localModels.topic(message)
        return coach.replyWithContext(message, personality, context.copy(topic = topic))
    }

    suspend fun trainingBlockReason(plan: RoutinePlan): String? {
        val p = settings.profile.first()
        val safety = SafetyEngine.assessProfile(p)
        if (safety.level != SafetyLevel.NONE) return safety.message
        val checkin = SafetyEngine.assessCheckin(dao.day(today().toEpochDay()))
        if (checkin.level != SafetyLevel.NONE) return checkin.message
        if (RoutineValidator.errors(plan, p).isNotEmpty()) return "Tu rutina ya no coincide con el perfil o el catálogo. Crea una nueva antes de entrenar."
        return null
    }

    suspend fun generateRoutine(forProfile: Profile? = null): RoutinePlan {
        val p = forProfile ?: settings.profile.first()
        val profileRisk = SafetyEngine.assessProfile(p)
        val checkin = SafetyEngine.assessCheckin(dao.day(today().toEpochDay()))
        fun pending(message: String) = RoutinePlan("Rutina pendiente de revisión", p.goal, emptyList(), listOf(message))
        val candidate = when {
            profileRisk.level != SafetyLevel.NONE -> pending(profileRisk.message)
            checkin.level != SafetyLevel.NONE -> pending(checkin.message)
            else -> routineEngine.generate(p)
        }
        val plan = if (candidate.days.isNotEmpty() && RoutineValidator.errors(candidate, p).isNotEmpty())
            pending("La propuesta no cumple los límites del perfil o del catálogo. No se aplicó una rutina.")
        else candidate
        saveRoutine(plan)
        return plan
    }

    suspend fun evolveRoutine(): List<String> {
        val plan = activeRoutine.first() ?: return listOf("Primero genera una rutina.")
        val p = settings.profile.first()
        trainingBlockReason(plan)?.let { return listOf(it) }
        val recent = dao.sessionsSince(today().minusDays(14).toEpochDay())
        val (newPlan, reasons) = routineEngine.evolve(plan, p, recent)
        // No changing an active plan until a user-facing review/acceptance flow exists.
        if (newPlan != plan) return reasons + "La propuesta no se aplicó: falta la confirmación de cambios."
        return reasons
    }

    private suspend fun saveRoutine(plan: RoutinePlan) = db.withTransaction {
        dao.deactivateRoutines()
        dao.insertRoutine(RoutineEntry(planJson = ForjaJson.encodeToString(plan)))
    }

    /** Revisa los días pasados: usa escudos si faltó un día y entrega escudos nuevos. */
    suspend fun settleStreaks() {
        val t = today()
        val p = settings.profile.first()
        val last = settings.lastSettled()
        if (last == null) {
            settings.setLastSettled(t.minusDays(1).toEpochDay()); return
        }
        var day = last + 1
        val end = t.minusDays(1).toEpochDay()
        var shields = settings.shieldsNow()
        while (day <= end) {
            val date = LocalDate.ofEpochDay(day)
            val e = dao.day(day)
            var updated = e ?: DayEntry(day)
            if (!StreakRules.trainOk(e, date, p.trainingDays) && shields > 0 && hadStreakBefore(date, p)) {
                shields--; updated = updated.copy(shieldUsedTrain = true)
            }
            if (!StreakRules.foodOk(e) && shields > 0 && hadFoodBefore(date)) {
                shields--; updated = updated.copy(shieldUsedFood = true)
            }
            if (updated != (e ?: DayEntry(day))) dao.upsertDay(updated)
            day++
        }
        settings.setShields(shields)
        settings.setLastSettled(end)
        afterChange(updateWidgets = true)
    }

    private suspend fun hadStreakBefore(date: LocalDate, p: Profile): Boolean {
        val prev = dao.day(date.minusDays(1).toEpochDay())
        return prev?.trained == true || prev?.shieldUsedTrain == true ||
            (StreakRules.isRestDay(date.minusDays(1), p.trainingDays) && dao.day(date.minusDays(2).toEpochDay())?.trained == true)
    }

    private suspend fun hadFoodBefore(date: LocalDate): Boolean = StreakRules.foodOk(dao.day(date.minusDays(1).toEpochDay()))

    private suspend fun afterChange(updateWidgets: Boolean = true) {
        val s = currentStreaks()
        settings.updateBest(s.train, s.food)
        if (s.train > 0 && s.train % 7 == 0 && settings.lastAward() != s.train) {
            settings.setShields(settings.shieldsNow() + 1)
            settings.setLastAward(s.train)
        }
        if (updateWidgets) WidgetUpdater.updateAll(context)
    }
}
