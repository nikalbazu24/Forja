package com.forja.app.data

import android.content.Context
import androidx.room.withTransaction
import com.forja.app.data.ai.LocalModelManager
import com.forja.app.domain.*
import com.forja.app.domain.CoachEngine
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
    private var previousCoachTopic: CoachTopic? = null
    fun resetCoachContext() { previousCoachTopic = null }

    /** Se llama cada vez que cambian rachas o marcas del día (la app lo usa para sincronizar con amigos). */
    var onChanged: (() -> Unit)? = null

    suspend fun activeDaysCount() = dao.activeDaysCount()
    suspend fun perfectDaysCount() = dao.perfectDaysCount()
    suspend fun lastSessionToday() = dao.lastSessionOn(today().toEpochDay())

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
            StreakRules.compute(days.associateBy { it.epochDay }, t, p.activeDays, shields, bt, bf)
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
        val p = settings.profile.first()
        val recent = dao.sessionsSince(today().minusDays(13).toEpochDay()).filter { it.epochDay <= today().toEpochDay() }
        val info = todayInfo()
        val snapshot = CoachContext(
            profile = p, streak = currentStreaks().train, activePlan = activeRoutine.first(),
            checkin = dao.day(today().toEpochDay()), recentRoutineCount = recent.count { it.type == "ROUTINE" },
            todayTitle = info.title, todayDetail = info.detail, recentSessionCount = recent.size,
            recentSportCount = recent.count { it.type == "SPORT_TEAM" || it.type == "SPORT_SOLO" },
            recentMinutes = recent.sumOf { it.minutes.coerceIn(0, 1440) },
            recentTrainingDays = recent.map { it.epochDay }.distinct().size, previousTopic = previousCoachTopic,
        )
        if (SafetyEngine.assessMessage(message).level != SafetyLevel.NONE ||
            SafetyEngine.assessCheckin(snapshot.checkin).level != SafetyLevel.NONE) {
            previousCoachTopic = null
            return coach.replyWithContext(message, personality, snapshot)
        }
        val explicit = LocalCoach.contextualTopic(message, previousCoachTopic)
        val topic = explicit ?: localModels.topic(message) ?: LocalCoach.fallbackTopic(message.lowercase())
        previousCoachTopic = topic.takeUnless { it in setOf(CoachTopic.SAFETY_REVIEW, CoachTopic.SAFETY_URGENT, CoachTopic.RESTRICTIVE, CoachTopic.OUT_OF_SCOPE, CoachTopic.GREETING) }
        return coach.replyWithContext(message, personality, snapshot.copy(topic = topic))
    }

    suspend fun trainingBlockReason(plan: RoutinePlan, dayIndex: Int? = null, adaptation: Adaptation = Adaptation.NORMAL): String? {
        val p = settings.profile.first()
        val safety = SafetyEngine.assessProfile(p)
        if (safety.level != SafetyLevel.NONE) return safety.message
        val dayEntry = dao.day(today().toEpochDay())
        val checkin = SafetyEngine.assessCheckin(dayEntry)
        if (checkin.level != SafetyLevel.NONE) return checkin.message
        if (RoutineValidator.errors(plan, p).isNotEmpty()) return "Tu rutina ya no coincide con el perfil o el catálogo. Crea una nueva antes de entrenar."
        if (dayIndex != null) {
            val day = plan.days.getOrNull(dayIndex) ?: return "No encontramos ese día en tu plan."
            if (day.sport != null) return "Registra tu deporte desde Inicio; no es una sesión guiada."
            if (WellbeingRules.readiness(dayEntry) == Readiness.REST) return "Tu chequeo sugiere descansar hoy. Puedes revisar el plan, sin iniciar una sesión guiada."
            val adapted = MoodRules.apply(day, MoodRules.resolve(adaptation, dayEntry))
            if (RoutineValidator.dayErrors(adapted, p).isNotEmpty()) return "Esta adaptación no encaja con tu tiempo o equipamiento. Revisa el plan."
        }
        return null
    }

    private fun pending(p: Profile, message: String) =
        RoutinePlan("Rutina pendiente de revisión", p.goal, emptyList(), listOf(message), summary = message)

    suspend fun previewRoutine(p: Profile): RoutinePlan {
        val safety = SafetyEngine.assessProfile(p)
        val checkin = SafetyEngine.assessCheckin(dao.day(today().toEpochDay()))
        if (safety.level != SafetyLevel.NONE) return pending(p, safety.message)
        if (checkin.level != SafetyLevel.NONE) return pending(p, checkin.message)
        val candidate = routineEngine.generate(p)
        if (candidate.days.isEmpty()) return candidate
        return if (RoutineValidator.errors(candidate, p).isEmpty()) candidate
        else pending(p, "La propuesta no cumple los límites del perfil o del catálogo.")
    }

    suspend fun generateRoutine(forProfile: Profile? = null): RoutinePlan {
        val p = forProfile ?: settings.profile.first()
        val plan = previewRoutine(p)
        saveRoutine(plan)
        return plan
    }

    suspend fun evolveRoutine(): List<String> {
        val plan = activeRoutine.first() ?: return listOf("Primero genera una rutina.")
        val p = settings.profile.first()
        trainingBlockReason(plan)?.let { return listOf(it) }
        val checkin = dao.day(today().toEpochDay())
        if (WellbeingRules.readiness(checkin) in setOf(Readiness.EASY, Readiness.REST, Readiness.STOP))
            return listOf("Tu chequeo sugiere recuperar. No aumentaremos la exigencia.")
        val recent = dao.sessionsSince(today().minusDays(14).toEpochDay())
        val (newPlan, reasons) = routineEngine.evolve(plan, p, recent)
        if (newPlan != plan) return reasons + "Los cambios necesitan confirmación."
        return reasons
    }

    suspend fun approvePlan(plan: RoutinePlan, p: Profile) {
        val risk = SafetyEngine.assessProfile(p)
        val checkin = SafetyEngine.assessCheckin(dao.day(today().toEpochDay()))
        val validated = when {
            risk.level != SafetyLevel.NONE -> pending(p, risk.message)
            checkin.level != SafetyLevel.NONE -> pending(p, checkin.message)
            plan.days.isEmpty() -> plan
            RoutineValidator.errors(plan, p).isNotEmpty() -> pending(p, "El plan cambió o no coincide con el perfil. Vuelve a generarlo.")
            else -> plan
        }
        saveRoutine(validated)
        settings.saveProfile(p)
    }

    suspend fun applyExtraDay(day: Int): List<String> {
        val p = settings.profile.first()
        val checkin = dao.day(today().toEpochDay())
        if (Coaching.advise(p, checkin).none { it.addDay == day }) return listOf("No hay una propuesta válida para añadir ese día.")
        val updated = Coaching.withExtraDay(p, day)
        val plan = previewRoutine(updated)
        if (plan.days.isEmpty()) return plan.notes
        approvePlan(plan, updated)
        return listOf("Día añadido al plan tras validar tu disponibilidad.")
    }

    private suspend fun saveRoutine(plan: RoutinePlan) = db.withTransaction {
        dao.deactivateRoutines()
        dao.insertRoutine(RoutineEntry(planJson = ForjaJson.encodeToString(plan)))
    }

    /** Días de esta semana (desde mañana) a los que se puede mover la rutina de hoy: días de descanso sin rutina movida. */
    suspend fun swapTargets(p: Profile): List<LocalDate> {
        val t = today()
        val sunday = t.plusDays((7 - t.dayOfWeek.value).toLong())
        val out = mutableListOf<LocalDate>()
        var d = t.plusDays(1)
        while (!d.isAfter(sunday)) {
            val e = dao.day(d.toEpochDay())
            if (StreakRules.isRestDay(d, p.activeDays, e) && e?.swappedTraining != true) out += d
            d = d.plusDays(1)
        }
        return out
    }

    /** Mueve lo de hoy a otro día: hoy pasa a ser descanso y ese día recibe la rutina. La racha no se rompe. */
    suspend fun moveToday(target: LocalDate, routineIndex: Int) {
        val t = today()
        val p = settings.profile.first()
        val plan = activeRoutine.first() ?: return
        val day = plan.days.getOrNull(routineIndex) ?: return
        val current = dao.day(t.toEpochDay())
        if (day.sport != null || target !in swapTargets(p) || current?.trained == true || current?.swappedRest == true || (day.weekday != t.dayOfWeek.value && current?.routineOverride != routineIndex)) return
        dao.upsertDay(dayOrNew(t).copy(swappedRest = true))
        dao.upsertDay(dayOrNew(target).copy(swappedTraining = true, routineOverride = routineIndex))
        afterChange()
    }

    /** Deshace el cambio de hoy. */
    suspend fun undoSwapToday() {
        val t = today()
        dao.upsertDay(dayOrNew(t).copy(swappedRest = false))
        val sunday = t.plusDays((7 - t.dayOfWeek.value).toLong())
        var d = t.plusDays(1)
        while (!d.isAfter(sunday)) {
            dao.day(d.toEpochDay())?.takeIf { it.swappedTraining }?.let { dao.upsertDay(it.copy(swappedTraining = false, routineOverride = -1)); return afterChange() }
            d = d.plusDays(1)
        }
        afterChange()
    }

    /** Lo que toca hoy, resumido para los widgets. */
    data class TodayInfo(val title: String, val detail: String, val kind: String)

    suspend fun todayInfo(): TodayInfo {
        val p = settings.profile.first()
        val t = today()
        val d = dao.day(t.toEpochDay())
        val plan = activeRoutine.first()
        val health = SafetyEngine.assessProfile(p)
        val check = SafetyEngine.assessCheckin(d)
        if (check.level != SafetyLevel.NONE) return TodayInfo("Pausa de seguridad", "Revisa tu chequeo en Forja.", "rest")
        if (health.level != SafetyLevel.NONE) return TodayInfo("Revisión de perfil", "Revisa tu perfil en Forja.", "rest")
        val sports = p.sportPlans.filter { t.dayOfWeek.value in it.days }
        if (sports.isNotEmpty() && d?.swappedRest != true) return TodayInfo(sports.joinToString(" + ") { it.sport.label }, "Deportes programados · ${sports.sumOf { it.minutes }} min", "sport")
        if (d?.swappedRest == true) return TodayInfo("Descanso", "Cambiaste hoy por descanso", "rest")
        val idx = if ((d?.routineOverride ?: -1) >= 0) d!!.routineOverride else plan?.days?.indexOfFirst { it.weekday == t.dayOfWeek.value && it.sport == null } ?: -1
        val day = plan?.days?.getOrNull(idx) ?: return if (StreakRules.isRestDay(t, p.activeDays, d)) TodayInfo("Descanso", "Camina o estira: tu racha está a salvo", "rest")
            else TodayInfo("Día libre", "Cualquier actividad cuenta", "free")
        val adapt = d?.adaptation?.let { runCatching { Adaptation.valueOf(it) }.getOrNull() } ?: MoodRules.recommend(d?.mood ?: 0, d)
        if (plan == null || RoutineValidator.errors(plan, p).isNotEmpty()) return TodayInfo("Revisa tu rutina", "Genera un plan actualizado.", "free")
        if (WellbeingRules.readiness(d) == Readiness.REST) return TodayInfo("Recuperación", "Tu chequeo sugiere descanso.", "rest")
        val a = MoodRules.apply(day, MoodRules.resolve(adapt, d))
        if (RoutineValidator.dayErrors(a, p).isNotEmpty()) return TodayInfo("Revisa tu rutina", "La adaptación excede los límites de tu perfil.", "free")
        val names = a.main.mapNotNull { ExerciseLibrary.get(it.exerciseId)?.name }.take(3).joinToString(", ")
        return TodayInfo("${a.title} · ${a.estimatedMinutes} min", names, "gym")
    }

    suspend fun toggleTrainedToday() {
        val d = dayOrNew(today())
        dao.upsertDay(d.copy(trained = !d.trained))
        afterChange()
    }

    suspend fun setMood(mood: Int) {
        dao.upsertDay(dayOrNew(today()).copy(mood = mood.coerceIn(1, 5), adaptation = ""))
        WidgetUpdater.updateAll(context)
    }

    suspend fun setAdaptation(a: com.forja.app.domain.Adaptation) {
        val d = dayOrNew(today())
        dao.upsertDay(d.copy(adaptation = MoodRules.resolve(a, d).name))
        WidgetUpdater.updateAll(context)
    }

    /** Mantiene la edad al día (cumpleaños) a partir de la fecha de nacimiento. */
    suspend fun refreshAge() {
        val p = settings.profile.first()
        val now = p.currentAge()
        if (p.birthDate != null && now != p.age) settings.saveProfile(p.copy(age = now))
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
            if (!StreakRules.trainOk(e, date, p.activeDays) && shields > 0 && hadStreakBefore(date, p)) {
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
            (StreakRules.isRestDay(date.minusDays(1), p.activeDays) && dao.day(date.minusDays(2).toEpochDay())?.trained == true)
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
        onChanged?.invoke()
    }
}
