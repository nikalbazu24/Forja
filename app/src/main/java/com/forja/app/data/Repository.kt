package com.forja.app.data

import android.content.Context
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

    /** Se llama cada vez que cambian rachas o marcas del día (la app lo usa para sincronizar con amigos). */
    var onChanged: (() -> Unit)? = null

    suspend fun activeDaysCount() = dao.activeDaysCount()
    suspend fun perfectDaysCount() = dao.perfectDaysCount()
    suspend fun lastSessionToday() = dao.lastSessionOn(today().toEpochDay())

    fun today(): LocalDate = LocalDate.now()

    /** Acceso a la base para el respaldo. */
    internal val backupDao: ForjaDao get() = dao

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

    suspend fun logSession(type: SessionType, title: String, minutes: Int, effort: Int, notes: String, date: LocalDate = today(), feel: List<String> = emptyList()) {
        dao.insertSession(SessionEntry(epochDay = date.toEpochDay(), type = type.name, title = title, minutes = minutes, effort = effort, notes = notes, feel = feel.joinToString(",")))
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

    suspend fun generateRoutine(forProfile: Profile? = null): RoutinePlan {
        val p = forProfile ?: settings.profile.first()
        val plan = routineEngine.generate(p)
        saveRoutine(plan)
        return plan
    }

    suspend fun evolveRoutine(): List<String> {
        val plan = activeRoutine.first() ?: return listOf("Primero genera una rutina.")
        val p = settings.profile.first()
        val recent = dao.sessionsSince(today().minusDays(14).toEpochDay())
        val (newPlan, reasons) = routineEngine.evolve(plan, p, recent)
        if (newPlan !== plan) saveRoutine(newPlan)
        return reasons
    }

    /** Genera un plan sin guardarlo, para mostrarlo y que el usuario lo apruebe. */
    suspend fun previewRoutine(p: Profile): RoutinePlan = routineEngine.generate(p)

    /** Guarda el plan aprobado y el perfil (en ese orden). */
    suspend fun approvePlan(plan: RoutinePlan, p: Profile) {
        saveRoutine(plan)
        settings.saveProfile(p)
    }

    /** Días de la semana actual (lunes a domingo). */
    fun weekFlow(): Flow<List<DayEntry>> {
        val t = today(); val mon = t.minusDays((t.dayOfWeek.value - 1).toLong())
        return dao.daysFlow(mon.toEpochDay(), mon.plusDays(6).toEpochDay())
    }

    /** Cambia un ejercicio por otro parecido que puedas hacer. Devuelve el nombre del nuevo, o null si no hay alternativa. */
    suspend fun swapExercise(dayIndex: Int, block: Int, pos: Int): String? {
        val plan = activeRoutine.first() ?: return null
        val p = settings.profile.first()
        val day = plan.days.getOrNull(dayIndex) ?: return null
        val blocks = listOf(day.warmup, day.main, day.cooldown)
        val pe = blocks.getOrNull(block)?.getOrNull(pos) ?: return null
        val cur = ExerciseLibrary.get(pe.exerciseId) ?: return null
        val used = blocks.flatten().map { it.exerciseId }.toSet()
        val pool = ExerciseLibrary.available(p).filter { it.id !in used && it.kind == cur.kind }
        val alt = (pool.filter { it.pattern == cur.pattern }.ifEmpty { pool.filter { e -> e.primary.any { it in cur.primary } } }).randomOrNull() ?: return null
        val npe = pe.copy(
            exerciseId = alt.id,
            reps = if (alt.timed) 0 else pe.reps.takeIf { it > 0 } ?: 12,
            seconds = if (alt.timed) pe.seconds.takeIf { it > 0 } ?: 30 else 0,
        )
        fun rep(l: List<PlannedExercise>, b: Int) = if (b == block) l.mapIndexed { i, x -> if (i == pos) npe else x } else l
        val nd = day.copy(warmup = rep(day.warmup, 0), main = rep(day.main, 1), cooldown = rep(day.cooldown, 2))
        saveRoutine(plan.copy(days = plan.days.mapIndexed { i, d -> if (i == dayIndex) nd else d }))
        return alt.name
    }

    private suspend fun saveRoutine(plan: RoutinePlan) {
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
        p.sportOn(t.dayOfWeek.value)?.let { if (d?.swappedRest != true) return TodayInfo(it.sport.label, "Tu deporte · ${it.minutes} min", "sport") }
        if (d?.swappedRest == true) return TodayInfo("Descanso", "Cambiaste hoy por descanso", "rest")
        val idx = if ((d?.routineOverride ?: -1) >= 0) d!!.routineOverride else plan?.days?.indexOfFirst { it.weekday == t.dayOfWeek.value && it.sport == null } ?: -1
        val day = plan?.days?.getOrNull(idx) ?: return if (StreakRules.isRestDay(t, p.activeDays, d)) TodayInfo("Descanso", "Camina o estira: tu racha está a salvo", "rest")
            else TodayInfo("Día libre", "Cualquier actividad cuenta", "free")
        val adapt = d?.adaptation?.let { runCatching { com.forja.app.domain.Adaptation.valueOf(it) }.getOrNull() } ?: com.forja.app.domain.Adaptation.NORMAL
        val a = com.forja.app.domain.MoodRules.apply(day, adapt)
        val names = a.main.mapNotNull { ExerciseLibrary.get(it.exerciseId)?.name }.take(3).joinToString(", ")
        return TodayInfo("${a.title} · ${a.estimatedMinutes} min", names, "gym")
    }

    suspend fun toggleTrainedToday() {
        val d = dayOrNew(today())
        dao.upsertDay(d.copy(trained = !d.trained))
        afterChange()
    }

    suspend fun setMood(mood: Int) {
        dao.upsertDay(dayOrNew(today()).copy(mood = mood, adaptation = ""))
        WidgetUpdater.updateAll(context)
    }

    suspend fun setAdaptation(a: com.forja.app.domain.Adaptation) {
        dao.upsertDay(dayOrNew(today()).copy(adaptation = a.name))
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
