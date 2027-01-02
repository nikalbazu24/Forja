package com.forja.app.data

import android.content.Context
import com.forja.app.domain.ai.*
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
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.time.LocalDate

/** Punto único de acceso a los datos de la app. */
/** Lo que se acaba de marcar y sobre lo que se pregunta cómo te fue. */
data class Survey(val ids: List<Long>, val title: String, val minutes: Int, val type: SessionType)

/** El primer entrenamiento del día se celebra con Pudo. */
data class Party(val streak: Int, val best: Boolean, val title: String, val minutes: Int)

/** Zonas de la encuesta y su grupo en el registro de dolor. */
val painZones = linkedMapOf("Rodilla" to "rodilla", "Espalda baja" to "lumbar", "Hombro" to "hombro", "Muñeca" to "muneca", "Tobillo" to "tobillo", "Otra parte" to null)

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
        dao.upsertDay(dayOrNew(date).copy(ateWell = value, foodLevel = if (value) 1 else 0))
        afterChange()
    }

    suspend fun toggleAteWellToday() {
        val d = dayOrNew(today())
        dao.upsertDay(d.copy(ateWell = !d.ateWell, foodLevel = if (d.ateWell) 0 else 1))
        afterChange()
    }

    suspend fun saveCheckin(sleep: Float, energy: Int, soreness: Int, stress: Int, pain: Boolean, painNote: String) {
        dao.upsertDay(dayOrNew(today()).copy(
            checkinDone = true, sleepHours = sleep, energy = energy, soreness = soreness,
            stress = stress, pain = pain, painNote = painNote,
        ))
    }

    // ───────── Reloj ─────────
    val health by lazy { HealthHub(context.applicationContext, this) }
    val healthDays: Flow<List<HealthDay>> = dao.healthFlow()
    private suspend fun healthToday() = dao.healthDay(today().toEpochDay())
    /** La versión de hoy: la que elegiste o, si tu reloj vio que dormiste poco, una serie menos. */
    private suspend fun versionOf(d: DayEntry?): com.forja.app.domain.Adaptation = d?.adaptation?.let { runCatching { com.forja.app.domain.Adaptation.valueOf(it) }.getOrNull() }
        ?: com.forja.app.domain.HealthRules.version(d, healthToday(), settings.health.first()) ?: com.forja.app.domain.Adaptation.NORMAL
    suspend fun waterExtra(): Int = com.forja.app.domain.HealthRules.water(healthToday(), settings.health.first(), settings.water.first(), settings.profile.first())
    /** Tus datos, con lo que duermes de verdad según el reloj. */
    private suspend fun measured(p: Profile) = com.forja.app.domain.HealthRules.profile(p, dao.allHealth(), settings.health.first(), today().toEpochDay())

    /** Suma a Forja un entreno que vio el reloj. */
    suspend fun addWorkout(day: Long, w: com.forja.app.domain.HealthWorkout) {
        if (com.forja.app.domain.HealthRules.workouts(dao.healthDay(day)).firstOrNull { it.id == w.id }?.choice != 0) return
        val id = dao.insertSession(SessionEntry(epochDay = day, type = w.kind.type.name, title = w.kind.title, minutes = w.minutes, effort = 6, createdAt = w.end))
        health.answer(day, w.id, 1, id)
        var d = dayOrNew(LocalDate.ofEpochDay(day)).copy(trained = true)
        if (d.shieldUsedTrain) { d = d.copy(shieldUsedTrain = false); settings.setShields(settings.shieldsNow() + 1) }
        dao.upsertDay(d); afterChange()
        if (day == today().toEpochDay()) ask(listOf(id), w.kind.title, w.minutes, w.kind.type)
    }
    suspend fun undoWorkout(day: Long, w: com.forja.app.domain.HealthWorkout) {
        health.answer(day, w.id, 0)
        dao.sessionsBetween(day, day).firstOrNull { it.id == w.sessionId }?.let { deleteSession(it) }
    }

    // ───────── Comidas ─────────
    fun meals(from: LocalDate, to: LocalDate): Flow<List<MealEntry>> = dao.mealsFlow(from.toEpochDay(), to.toEpochDay())
    suspend fun saveMeal(m: MealEntry) { dao.insertMeal(m); markFromMeals(m.epochDay) }
    suspend fun deleteMeal(m: MealEntry) { dao.deleteMeal(m.id); markFromMeals(m.epochDay) }
    /** Las últimas comidas distintas, para repetirlas. */
    suspend fun recentMeals(): List<MealEntry> = dao.recentMeals().distinctBy { it.name.lowercase() }.take(20)
    private suspend fun markFromMeals(day: Long) {
        val date = LocalDate.ofEpochDay(day); val level = com.forja.app.domain.MealRules.dayLevel(dao.mealsOn(day)); val d = dayOrNew(date)
        if (d.foodLevel != level || d.ateWell != (level == 1)) dao.upsertDay(d.copy(foodLevel = level, ateWell = level == 1))
        afterChange()
    }

    /** Suma agua en mililitros y recuerda cada toque, para poder deshacerlo. */
    suspend fun addWater(ml: Int) {
        val d = dayOrNew(today()); val total = (d.waterMl + ml).coerceIn(0, com.forja.app.domain.WaterPrefs.MAX_DAY)
        if (total == d.waterMl) return
        dao.upsertDay(d.copy(waterMl = total))
        settings.setWaterLog(d.epochDay, settings.waterLog(d.epochDay).first() + (total - d.waterMl))
        WidgetUpdater.updateAll(context)
    }
    val waterLog: Flow<List<Int>> get() = settings.waterLog(today().toEpochDay())
    suspend fun undoWater() {
        val d = dayOrNew(today()); val log = settings.waterLog(d.epochDay).first(); val last = log.lastOrNull() ?: return
        dao.upsertDay(d.copy(waterMl = (d.waterMl - last).coerceAtLeast(0)))
        settings.setWaterLog(d.epochDay, log.dropLast(1))
        WidgetUpdater.updateAll(context)
    }
    suspend fun setWaterPrefs(w: com.forja.app.domain.WaterPrefs) { settings.setWater(w); WidgetUpdater.updateAll(context) }

    suspend fun logSession(type: SessionType, title: String, minutes: Int, effort: Int, notes: String, date: LocalDate = today(), feel: List<String> = emptyList()) {
        val id = dao.insertSession(SessionEntry(epochDay = date.toEpochDay(), type = type.name, title = title, minutes = minutes, effort = effort, notes = notes, feel = feel.joinToString(",")))
        val first = !dayOrNew(date).trained
        dao.upsertDay(dayOrNew(date).copy(trained = true))
        afterChange()
        if (date == today()) { ask(listOf(id), title, minutes, type); if (first) celebrate(title, minutes) }
    }

    /** Guarda todo lo que hiciste en un día. Si una actividad ya estaba anotada, no la repite. */
    suspend fun logActivities(list: List<Activity>, effort: Int, notes: String, date: LocalDate = today()) {
        if (list.isEmpty()) return
        val ids = insertActivities(list, effort, notes, date)
        val first = !dayOrNew(date).trained
        dao.upsertDay(dayOrNew(date).copy(trained = true))
        afterChange()
        if (date == today()) { val name = list.joinToString(" y ") { it.title }; val min = list.sumOf { it.minutes }; ask(ids, name, min, list.first().type); if (first) celebrate(name, min) }
    }

    private suspend fun insertActivities(list: List<Activity>, effort: Int, notes: String, date: LocalDate): List<Long> {
        val there = dao.sessionsBetween(date.toEpochDay(), date.toEpochDay()).map { it.type to it.title }.toSet()
        return list.distinctBy { it.type to it.title }.filter { (it.type.name to it.title) !in there }.map {
            dao.insertSession(SessionEntry(epochDay = date.toEpochDay(), type = it.type.name, title = it.title, minutes = it.minutes, effort = effort, notes = notes))
        }
    }

    /** Anota en un día pasado una rutina que hiciste y que otra persona te compartió. Van las repeticiones; los kilos quedan sin anotar. */
    suspend fun addDone(day: RoutineDay, date: LocalDate) {
        val e = date.toEpochDay()
        insertActivities(listOf(Activity(SessionType.ROUTINE, day.title, day.estimatedMinutes)), 6, "", date)
        val there = dao.setsOn(e).map { it.exerciseId }.toSet()
        day.main.filter { it.exerciseId !in there }.forEach { pe -> (0 until pe.sets).forEach { dao.upsertSet(SetLog(e, pe.exerciseId, it, 0f, if (pe.seconds > 0) pe.seconds else pe.reps)) } }
        var d = dayOrNew(date).copy(trained = true); val back = d.shieldUsedTrain
        if (back) d = d.copy(shieldUsedTrain = false)
        dao.upsertDay(d)
        if (back) settings.setShields(settings.shieldsNow() + 1)   // ese día sí entrenaste: el escudo vuelve
        afterChange()
    }

    suspend fun deleteSession(s: SessionEntry) {
        dao.deleteSession(s.id)
        // Sin ninguna rutina ese día, sus series tampoco se hicieron: no deben contar en tus marcas.
        if (s.type == SessionType.ROUTINE.name && !routineOnDay(s.epochDay)) dao.deleteSetsOn(s.epochDay)
        if (dao.sessionCount(s.epochDay) == 0) {
            dao.day(s.epochDay)?.let { dao.upsertDay(it.copy(trained = false)) }
        }
        afterChange()
    }

    suspend fun generateRoutine(forProfile: Profile? = null): RoutinePlan {
        val p = forProfile ?: settings.profile.first()
        val plan = routineEngine.generate(measured(p))
        saveRoutine(plan)
        return plan
    }

    /** Propuesta de evolución: muestra los cambios y espera tu confirmación. */
    suspend fun proposeEvolution(): Pair<RoutinePlan?, List<String>> {
        val plan = activeRoutine.first() ?: return null to listOf("Primero crea tu rutina.")
        val hurt = activeInjuries.first()
        if (hurt.any { it.level == 2 }) return null to listOf("Estás cuidando ${com.forja.app.domain.InjuryRules.label(hurt.first { it.level == 2 })}. No subo la exigencia hasta que te evalúen.")
        val (new, reasons) = routineEngine.evolve(plan, settings.profile.first(), dao.sessionsSince(today().minusDays(14).toEpochDay()), dao.allSets())
        return (if (new === plan) null else new) to reasons
    }

    /** Guarda un plan ya revisado por ti (evolución o edición a mano). */
    suspend fun applyPlan(plan: RoutinePlan) {
        saveRoutine(plan)
        // En calistenia, tu escalón queda guardado: si rehaces la rutina, parte desde donde vas.
        settings.profile.first().let { p -> com.forja.app.domain.Calisthenics.remember(plan, p).let { if (it != p) settings.saveProfile(it) } }
        afterChange()
    }

    // ───────── Calistenia ─────────

    val freeDay: Flow<RoutineDay?> = settings.freeDay

    /** Deja lista una rutina suelta; se abre con «workout/-2». */
    suspend fun startFree(day: RoutineDay) {
        settings.setFreeDay(day)
        settings.workout.first()?.let { if (it.index == FREE && it.title != day.title) settings.setWorkout(null) }
    }

    /** Pone una rutina lista en un día de tu semana, en lugar de la que había. */
    suspend fun putInWeek(index: Int, day: RoutineDay) = editDay(index) { old -> day.copy(weekday = old.weekday, why = "La elegiste en Calistenia.") }

    /** Cambia tu escalón y, si ese movimiento está en tu rutina, también ahí. */
    suspend fun setStep(ladder: com.forja.app.domain.Ladder, at: Int) {
        val cali = com.forja.app.domain.Calisthenics; val i = at.coerceIn(0, ladder.steps.lastIndex)
        val p = settings.profile.first().let { it.copy(skills = it.skills + (ladder.id to i)) }
        settings.saveProfile(p)
        val plan = activeRoutine.first() ?: return
        if (p.style != Style.CLASSIC && cali.canDo(ladder.steps[i], p)) cali.move(plan, ladder, ladder.steps[i], p).let { if (it != plan) { saveRoutine(it); afterChange() } }
    }

    suspend fun setSteps(steps: Map<String, Int>) { steps.forEach { (id, i) -> com.forja.app.domain.Calisthenics.ladder(id)?.let { setStep(it, i) } } }
    suspend fun setSkillGoal(id: String) { settings.saveProfile(settings.profile.first().copy(skillGoal = id)) }
    suspend fun setSkillDone(id: String, done: Boolean) {
        val p = settings.profile.first()
        settings.saveProfile(p.copy(skillsDone = if (done) p.skillsDone + id else p.skillsDone - id, skillGoal = if (done && p.skillGoal == id) "" else p.skillGoal))
    }

    /** Edita un día del plan y recalcula su duración. */
    suspend fun editDay(index: Int, change: (RoutineDay) -> RoutineDay) {
        val plan = activeRoutine.first() ?: return
        if (index !in plan.days.indices) return
        applyPlan(plan.copy(days = plan.days.mapIndexed { i, d -> if (i == index) change(d).let { it.copy(estimatedMinutes = routineEngine.estimateMinutes(it)) } else d }))
    }

    /** Ejercicios de la misma familia que puedes hacer con tu equipamiento y sin exigir una zona lesionada. */
    suspend fun alternatives(id: String, exclude: Set<String>): List<Exercise> = RoutineChanges.alternatives(id, settings.profile.first(), activeInjuries.first(), exclude)

    private fun parseSwaps(raw: String): Pair<Int, Map<String, String>> {
        val l = raw.split(";")
        if (l.size < 2 || l[0].toLongOrNull() != today().toEpochDay()) return -1 to emptyMap()
        return (l[1].toIntOrNull() ?: -1) to l.drop(2).mapNotNull { x -> x.split(">").takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
    }

    /** (día de la rutina, cambios) que valen solo por hoy. */
    val daySwaps: Flow<Pair<Int, Map<String, String>>> by lazy { settings.daySwaps.map(::parseSwaps) }

    private suspend fun saveSwaps(index: Int, m: Map<String, String>) =
        settings.setDaySwaps((listOf(today().toEpochDay().toString(), index.toString()) + m.map { "${it.key}>${it.value}" }).joinToString(";"))

    suspend fun swapForToday(index: Int, shown: String, to: String) {
        val (i, m) = parseSwaps(settings.daySwaps.first())
        val mine = if (i == index) m else emptyMap()
        val original = mine.entries.firstOrNull { it.value == shown }?.key ?: shown
        saveSwaps(index, mine + (original to to))
    }

    /** Cambia el ejercicio en tu rutina para siempre. Falso si ese ejercicio no está en el plan (por ejemplo, un reemplazo por lesión). */
    suspend fun swapAlways(index: Int, shown: String, to: String): Boolean {
        val plan = activeRoutine.first() ?: return false
        val day = plan.days.getOrNull(index) ?: return false
        val alt = ExerciseLibrary.get(to) ?: return false
        val (i, m) = parseSwaps(settings.daySwaps.first())
        val original = if (i == index) m.entries.firstOrNull { it.value == shown }?.key ?: shown else shown
        if ((day.warmup + day.main + day.cooldown).none { it.exerciseId == original }) return false
        fun rep(l: List<PlannedExercise>) = l.map { pe ->
            if (pe.exerciseId != original) pe else pe.copy(exerciseId = alt.id, reps = if (alt.timed) 0 else pe.reps.takeIf { it > 0 } ?: 12,
                seconds = if (alt.timed) pe.seconds.takeIf { it > 0 } ?: 30 else 0, note = "", reason = "")
        }
        val nd = day.copy(warmup = rep(day.warmup), main = rep(day.main), cooldown = rep(day.cooldown))
        saveRoutine(plan.copy(days = plan.days.mapIndexed { n, d -> if (n == index) nd else d }))
        if (i == index) saveSwaps(index, m - original)
        return true
    }

    // ───────── Sesión en curso ─────────

    val workout: Flow<WorkoutState?> = settings.workout.map { w -> w?.takeIf { it.day == today().toEpochDay() } }
    suspend fun openWorkout(index: Int, adapt: String, title: String): WorkoutState {
        settings.workout.first()?.takeIf { it.day == today().toEpochDay() && it.index == index }?.let { w -> return if (w.adapt == adapt) w else w.copy(adapt = adapt).also { settings.setWorkout(it) } }
        return WorkoutState(today().toEpochDay(), index, adapt, title).also { settings.setWorkout(it) }
    }
    suspend fun updateWorkout(change: (WorkoutState) -> WorkoutState) { settings.workout.first()?.let { settings.setWorkout(change(it)) } }

    // ───────── Coach ─────────

    val localModels by lazy { com.forja.app.data.ai.LocalModelManager(context.applicationContext) }

    /** Lo que el coach, las metas y los logros miran. Se arma en el teléfono con tus registros. */
    val snapshot: Flow<com.forja.app.domain.Snapshot> by lazy { combine(
        combine(settings.profile, activeRoutine, activeInjuries) { p, r, i -> Triple(p, r, i) },
        dao.daysFlow(0, today().toEpochDay()), sessions, dao.allSetsFlow(), combine(dao.measuresFlow(), dao.healthFlow(), settings.health) { m, h, hp -> Triple(m, h, hp) },
    ) { (p, plan, hurt), days, ses, sets, (me, watch, watchPrefs) ->
        val t = today(); val e = days.firstOrNull { it.epochDay == t.toEpochDay() }
        val day = com.forja.app.domain.DayResolver.resolve(plan, p, e, t, hurt).day?.takeIf { it.sport == null }
        com.forja.app.domain.Snapshot(t, p, e, days, ses, sets, hurt, day, me.size, watch, watchPrefs)
    } }

    /** Todos los consejos, y cuántos no has visto. */
    val tips: Flow<List<com.forja.app.domain.Tip>> by lazy { combine(snapshot, activeRoutine) { s, plan -> com.forja.app.domain.CoachTips.all(s, plan) }.flowOn(kotlinx.coroutines.Dispatchers.Default) }
    val newTips: Flow<Int> by lazy { combine(tips, settings.tipsSeen) { t, seen -> if (seen == null) 1 else t.count { it.key !in seen } } }

    /** El peso o las repeticiones que aceptaste en Coach para hoy. Se vuelve a revisar: si marcaste dolor después, no se aplica. */
    suspend fun acceptedLoad(pe: com.forja.app.data.PlannedExercise): com.forja.app.domain.Suggestion? {
        if ("usar:${pe.exerciseId}" !in settings.tipsToday(today().toEpochDay()).first()) return null
        val s = snapshot.first()
        return com.forja.app.domain.Progression.suggest(pe, s.sets, s.injuries, s.entry, s.today.toEpochDay())
    }

    private val pudo by lazy { PudoChat(context.assets.open("ai/pudo.bin").use(PudoModel::load), coach, routineEngine) }
    private var pudoMemory = PudoMemory()
    fun resetCoach() { pudoMemory = PudoMemory() }

    /** Le preguntas a Pudo. Todo pasa en el teléfono y no cambia nada: los cambios de rutina vuelven como propuestas. */
    suspend fun ask(message: String, personality: Personality): PudoReply = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        val facts = pudoFacts()
        val (reply, memory) = pudo.answer(message, personality, facts, pudoMemory)
        pudoMemory = memory
        val d = reply.draft
        if (reply.save && d != null) saveDraft(d, false) else reply
    }

    private suspend fun pudoFacts(): PudoFacts {
        val s = snapshot.first(); val info = todayInfo(); val now = s.today.toEpochDay(); val water = settings.water.first()
        val recent = s.sessions.filter { it.epochDay in now - 13..now }
        val about = com.forja.app.domain.CoachContext(
            profile = s.profile, streak = currentStreaks().train, plan = activeRoutine.first(), checkin = s.entry,
            todayTitle = info.title, todayDetail = info.detail, sessions14 = recent.size,
            sports14 = recent.count { it.type.startsWith("SPORT") }, minutes14 = recent.sumOf { it.minutes }, days14 = recent.map { it.epochDay }.distinct().size,
            daysSinceLast = s.daysSinceLast, sets = s.sets, injuries = s.injuries, insights = com.forja.app.domain.Insights.all(s),
        )
        return PudoFacts(about, s, water, water.goal(s.profile), workout.first() != null, settings.gear.first())
    }

    // ───────── Segundas opciones: otra rutina para un mismo día ─────────

    val seconds: Flow<List<SecondRoutine>> = settings.seconds
    /** Con qué cambiar un ejercicio de la rutina que están armando. */
    suspend fun draftOptions(d: Draft, id: String): List<com.forja.app.data.Exercise> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { pudo.drafts.options(d, id, pudoFacts()) }
    /** Un toque tuyo en el borrador: cambiar un ejercicio, o sacarlo si [to] es nulo. */
    suspend fun touchDraft(d: Draft, id: String, to: String?): Draft = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        (if (to == null) pudo.drafts.remove(d, id) else pudo.drafts.swap(d, id, to, pudoFacts())).also { pudoMemory = pudoMemory.copy(draft = it) }
    }

    /** ¿Hoy toca ese día de tu plan y aún puedes elegir? */
    suspend fun canUseToday(weekday: Int): Boolean {
        val r = resolvedToday(); val e = dao.day(today().toEpochDay())
        return r.day != null && r.day.sport == null && r.day.weekday == weekday && e?.trained != true && e?.swappedRest != true && workout.first() == null && !com.forja.app.domain.InjuryRules.stopsAll(activeInjuries.first())
    }

    /** Guarda la rutina del chat como segunda opción de ese día. Tu plan no cambia. */
    suspend fun saveDraft(d: Draft, now: Boolean): PudoReply {
        val facts = pudoFacts(); val second = d.second
        val list = (settings.seconds.first().filterNot { it.weekday == d.weekday && it.way == d.way } + second).sortedWith(compareBy({ it.weekday }, { it.way }))
        settings.setSeconds(list)
        pudoMemory = pudoMemory.copy(draft = null)
        val day = dayName(d.weekday); val used = now && canUseToday(d.weekday)
        if (used) useSecond(second) else onChanged?.invoke()
        val more = pudo.drafts.next(d, facts, list)
        val said = if (used) "Guardada y lista para hoy: la encuentras en Inicio." else "Guardada como otra opción para tus $day${if (day.endsWith("s")) "" else "s"}. Cuando toque, en Inicio eliges entre tu plan y esta con un toque."
        return PudoReply(said + " Tu plan sigue igual." + if (more.isNotEmpty()) " ¿Armamos la de otro día?" else "", more, saved = true)
    }

    /** Vuelve a poner en la mesa una opción guardada, para seguir ajustándola en el chat. */
    suspend fun reopenSecond(s: SecondRoutine): PudoReply {
        val r = pudo.drafts.reopen(s, pudoFacts())
        pudoMemory = PudoMemory("DRAFT", r.draft)
        return r
    }

    suspend fun deleteSecond(s: SecondRoutine) {
        settings.setSeconds(settings.seconds.first().filterNot { it.weekday == s.weekday && it.way == s.way })
        val b = planBToday.first()
        if (b?.second == s.way && canUseToday(s.weekday)) undoPlanB() else onChanged?.invoke()
    }

    /** Hoy haces tu segunda opción. Se vuelve a revisar con tus molestias de hoy. */
    suspend fun useSecond(s: SecondRoutine): Boolean {
        val r = resolvedToday(); if (!canUseToday(s.weekday)) return false
        val p = pudo.drafts.profile(settings.profile.first(), s.way, s.bar, settings.gear.first(), s.extra)
        val day = com.forja.app.domain.DayResolver.adjust(s.day, r.classes, activeInjuries.first(), p)
        settings.setPlanB(com.forja.app.domain.PlanB(today().toEpochDay(), com.forja.app.domain.PlanB.HOME, r.index, home = day, second = s.way))
        afterChange()
        return true
    }
    suspend fun coachReply(message: String, personality: Personality): String = ask(message, personality).text

    /** Aplica (o deshace) un cambio que elegiste en el chat. Falso si la rutina ya no es la que viste. */
    suspend fun applyChange(c: PlanChange, undo: Boolean = false): Boolean {
        if (workout.first() != null || !RoutineChanges.canApply(c, activeRoutine.first(), snapshot.first(), undo)) return false
        val target = if (undo) c.before else c.after
        applyPlan(target)
        return activeRoutine.first() == target
    }

    /** Genera un plan sin guardarlo, para mostrarlo y que el usuario lo apruebe. */
    suspend fun previewRoutine(p: Profile): RoutinePlan = routineEngine.generate(measured(p))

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

    // ───────── Encuesta al terminar ─────────

    private val _survey = kotlinx.coroutines.flow.MutableStateFlow<Survey?>(null)
    /** La encuesta pendiente de lo último que marcaste hoy. */
    val survey: kotlinx.coroutines.flow.StateFlow<Survey?> = _survey
    private fun ask(ids: List<Long>, title: String, minutes: Int, type: SessionType) {
        if (ids.isNotEmpty()) _survey.value = Survey(ids, title, minutes, type)
    }
    fun closeSurvey() { _survey.value = null }

    private val _party = kotlinx.coroutines.flow.MutableStateFlow<Party?>(null)
    val party: kotlinx.coroutines.flow.StateFlow<Party?> = _party
    private suspend fun celebrate(title: String, minutes: Int) { val s = currentStreaks(); _party.value = Party(s.train, s.train > 1 && s.train >= s.bestTrain, title, minutes) }
    fun closeParty() { _party.value = null }

    /** Cómo está Pudo ahora, para los widgets y los avisos. Inicio usa la misma regla. */
    suspend fun pudoNow(hour: Int = java.time.LocalTime.now().hour): com.forja.app.domain.PudoMood {
        val t = today(); val d = dao.day(t.toEpochDay()); val hurt = activeInjuries.first()
        val last = dao.sessionsBetween(t.toEpochDay() - 90, t.toEpochDay() - 1).maxOfOrNull { it.epochDay }
        return com.forja.app.domain.PudoRules.mood(
            trained = d?.trained == true, hurt = com.forja.app.domain.InjuryRules.stopsAll(hurt), training = workout.first() != null,
            rest = StreakRules.isRestDay(t, settings.profile.first().activeDays, d), streak = currentStreaks().train, daysSince = last?.let { (t.toEpochDay() - it).toInt() }, hour = hour,
        )
    }

    /** Guarda lo que respondiste. [level]: 0 fácil, 1 justo, 2 me costó; -1 sin responder. */
    suspend fun answerSurvey(s: Survey, mood: String?, level: Int, note: String, pain: String?) {
        closeSurvey()
        s.ids.forEach { id ->
            val e = dao.session(id) ?: return@forEach
            val feel = (e.feel.split(",") + listOfNotNull(mood, pain?.let { "Con molestias" })).filter { it.isNotBlank() }.distinct()
            dao.updateSession(e.copy(
                effort = if (level in 0..2) listOf(4, 7, 9)[level] else e.effort,
                feel = feel.joinToString(","),
                notes = listOf(e.notes, note.trim()).filter { it.isNotBlank() }.distinct().joinToString(". "),
            ))
        }
        if (pain != null) notePain(pain)
        afterChange()
    }

    /** Deja la molestia en tu registro. Si ya tenías una abierta en esa zona, no la repite. */
    private suspend fun notePain(zone: String) {
        val group = painZones[zone]
        if (activeInjuries.first().any { if (group == null) zone in it.names else group in it.groups }) return
        val day = today().toEpochDay()
        saveInjury(com.forja.app.domain.Injury(day = day, names = listOf(zone), groups = listOfNotNull(group), how = "Entrenando", since = "Hoy", pain = 4, level = 1, nextCheck = day + 1, firstPain = 4))
    }

    // ───────── Plan B: cambiar lo de hoy ─────────

    /** El cambio de hoy, si hiciste uno. */
    val planBToday: Flow<com.forja.app.domain.PlanB?> = settings.planB.map { b -> b?.takeIf { it.day == today().toEpochDay() } }
    val gear: Flow<List<com.forja.app.domain.GearItem>> = settings.gear
    suspend fun setGear(g: List<com.forja.app.domain.GearItem>) = settings.setGear(g)

    /** Cómo está un día para recibir una rutina movida. */
    private suspend fun slot(d: LocalDate, p: Profile, plan: RoutinePlan?): com.forja.app.domain.PlanBRules.Slot {
        val e = dao.day(d.toEpochDay())
        val r = com.forja.app.domain.DayResolver.resolve(plan, p, e, d, emptyList())
        val fixed = r.replaced || r.day?.sport != null || (e?.swappedTraining != true && p.sportOn(d.dayOfWeek.value) != null)
        val free = !fixed && (StreakRules.isRestDay(d, p.activeDays, e) || r.index < 0)
        return com.forja.app.domain.PlanBRules.Slot(if (fixed || free) -1 else r.index, free, fixed)
    }

    /** Un día que puedes elegir para mover la rutina de hoy. [what] es lo que ya tiene ese día. */
    data class MoveDay(val date: LocalDate, val free: Boolean, val fixed: Boolean, val what: String)

    /** Los próximos 5 días, con lo que toca en cada uno. */
    suspend fun moveDays(): List<MoveDay> {
        val p = settings.profile.first(); val plan = activeRoutine.first(); val t = today()
        return (1L..5L).map { n ->
            val d = t.plusDays(n); val s = slot(d, p, plan)
            val e = dao.day(d.toEpochDay())
            val what = when {
                s.fixed -> com.forja.app.domain.DayResolver.resolve(plan, p, e, d, emptyList()).let { r -> r.classes.firstOrNull { it.mode == ClassMode.REPLACE }?.name ?: r.day?.sport?.label ?: p.sportOn(d.dayOfWeek.value)?.sport?.label ?: "Otra actividad" }
                s.free -> "Libre"
                else -> plan?.days?.getOrNull(s.index)?.title ?: "Entrenamiento"
            }
            MoveDay(d, s.free, s.fixed, what)
        }
    }

    suspend fun activeRoutineTitles(): List<String> = activeRoutine.first()?.days?.map { it.title }.orEmpty()

    /** Qué rutina quedaría cada día si mueves la de hoy a [target]. Sirve para explicar el cambio antes de hacerlo. */
    suspend fun previewMove(index: Int, target: LocalDate, shiftAll: Boolean): Map<LocalDate, Int> {
        val p = settings.profile.first(); val plan = activeRoutine.first()
        val slots = (0L..24L).associate { n -> target.plusDays(n).let { it to slot(it, p, plan) } }
        return com.forja.app.domain.PlanBRules.reschedule(index, target, shiftAll) { slots[it] ?: com.forja.app.domain.PlanBRules.Slot(-1, true, false) }
    }

    /** Mueve la rutina de hoy a otro día. Hoy pasa a descanso, así que la racha no se rompe. Se puede deshacer. */
    suspend fun moveTodayTo(target: LocalDate, index: Int, shiftAll: Boolean, reason: String) {
        val t = today()
        val changes = previewMove(index, target, shiftAll)
        val undo = (listOf(t) + changes.keys).distinct().map { d ->
            val e = dao.day(d.toEpochDay())
            com.forja.app.domain.DayUndo(d.toEpochDay(), e?.swappedRest == true, e?.swappedTraining == true, e?.routineOverride ?: -1)
        }
        dao.upsertDay(dayOrNew(t).copy(swappedRest = true))
        changes.forEach { (d, i) -> dao.upsertDay(dayOrNew(d).copy(swappedRest = false, swappedTraining = true, routineOverride = i)) }
        settings.setPlanB(com.forja.app.domain.PlanB(t.toEpochDay(), com.forja.app.domain.PlanB.MOVE, index, reason, target.toEpochDay(), undo = undo))
        if (reason.isNotBlank()) settings.addReason(t.toEpochDay(), reason) else settings.dropReason(t.toEpochDay())
        afterChange()
    }

    /** Hoy haces la rutina en casa. Tu plan del gimnasio queda igual. */
    suspend fun useHomeDay(index: Int, home: RoutineDay, withGear: Boolean) {
        settings.setPlanB(com.forja.app.domain.PlanB(today().toEpochDay(), com.forja.app.domain.PlanB.HOME, index, home = home, withGear = withGear))
        afterChange()
    }

    /** Hoy sales a trotar, caminar o pedalear en vez de la rutina. */
    suspend fun useOuting(index: Int, o: com.forja.app.domain.OutingPlan) {
        settings.setPlanB(com.forja.app.domain.PlanB(today().toEpochDay(), com.forja.app.domain.PlanB.OUT, index, outing = o))
        afterChange()
    }

    /** Deshace el cambio de hoy, sea cual sea. */
    suspend fun undoPlanB() {
        val b = planBToday.first()
        if (b == null) return undoSwapToday()
        b.undo.forEach { u -> dao.upsertDay(dayOrNew(LocalDate.ofEpochDay(u.epochDay)).copy(swappedRest = u.swappedRest, swappedTraining = u.swappedTraining, routineOverride = u.routineOverride)) }
        settings.setPlanB(null); settings.dropReason(b.day)
        afterChange()
    }

    /** Lo que toca hoy, resumido para los widgets. */
    data class TodayInfo(val title: String, val detail: String, val kind: String)

    suspend fun todayInfo(): TodayInfo {
        val p = settings.profile.first()
        val t = today()
        val d = dao.day(t.toEpochDay())
        val r = resolvedToday()
        val cls = r.classes.firstOrNull()
        if (com.forja.app.domain.InjuryRules.stopsAll(activeInjuries.first())) return TodayInfo("En pausa", "Hasta que te vea un médico", "rest")
        if (cls != null && (r.replaced || r.day == null)) return TodayInfo(cls.name, "Clase a las ${cls.time}", "class")
        if (d?.swappedRest == true) return TodayInfo("Descanso", "Cambiaste hoy por descanso", "rest")
        val b = planBToday.first()
        if (b != null && b.kind == com.forja.app.domain.PlanB.OUT && b.outing != null && d?.trained != true) return TodayInfo("${b.outing.kind.label} · ${b.outing.minutes} min", "Cuenta como tu entrenamiento de hoy", "free")
        if (b != null && b.kind == com.forja.app.domain.PlanB.HOME && b.home != null && b.index == r.index && d?.trained != true) {
            val a = com.forja.app.domain.MoodRules.apply(b.home, versionOf(d))
            return TodayInfo("${a.title} · ${a.estimatedMinutes} min", a.main.mapNotNull { ExerciseLibrary.get(it.exerciseId)?.name }.take(3).joinToString(", "), "gym")
        }
        val day = r.day ?: return if (StreakRules.isRestDay(t, p.activeDays, d)) TodayInfo("Descanso", "Camina o estira: tu racha está a salvo", "rest")
            else TodayInfo("Día libre", "Cualquier actividad cuenta", "free")
        day.sport?.let { return TodayInfo(it.label, "Tu deporte · ${day.estimatedMinutes} min", "sport") }
        val adapt = versionOf(d)
        val a = com.forja.app.domain.MoodRules.apply(day, adapt)
        val names = a.main.mapNotNull { ExerciseLibrary.get(it.exerciseId)?.name }.take(3).joinToString(", ")
        return TodayInfo("${a.title} · ${a.estimatedMinutes} min", (if (cls != null) "${cls.name} ${cls.time} · " else "") + names, "gym")
    }

    suspend fun resolvedToday(): com.forja.app.domain.ResolvedDay =
        com.forja.app.domain.DayResolver.resolve(activeRoutine.first(), settings.profile.first(), dao.day(today().toEpochDay()), today(), activeInjuries.first())

    /** Pantalla que corresponde a lo que toca hoy (para abrirla directo desde una notificación). */
    suspend fun todayRoute(express: Boolean = false): String? {
        val r = resolvedToday()
        val a = if (express) "EXPRESS" else versionOf(dao.day(today().toEpochDay())).name
        return when {
            r.day != null && r.day.sport == null -> "workout/${r.index}?adapt=$a"
            r.classes.isNotEmpty() -> "classes"
            else -> null
        }
    }

    // ───────── Comida, días pasados y resumen ─────────

    fun daysBetween(from: LocalDate, to: LocalDate): Flow<List<DayEntry>> = dao.daysFlow(from.toEpochDay(), to.toEpochDay())
    suspend fun sessionsBetween(from: LocalDate, to: LocalDate) = dao.sessionsBetween(from.toEpochDay(), to.toEpochDay())

    suspend fun goodFoodDays(from: LocalDate, to: LocalDate): Int = dao.days(from.toEpochDay(), to.toEpochDay()).count { it.ateWell }

    suspend fun setFood(level: Int, what: List<String> = emptyList(), why: List<String> = emptyList(), date: LocalDate = today()) {
        dao.upsertDay(dayOrNew(date).withFood(level, what, why))
        afterChange()
    }

    private fun DayEntry.withFood(level: Int, what: List<String>, why: List<String>) =
        copy(foodLevel = level, ateWell = level == 1, foodWhat = what.joinToString(","), foodWhy = why.joinToString(","))

    /** Guarda o corrige un día. Si un escudo ya lo había protegido y no hacía falta, vuelve a tus escudos. */
    suspend fun saveDay(date: LocalDate, activities: List<Activity>, trained: Boolean, food: Int, what: List<String>, why: List<String>) {
        insertActivities(activities, 6, "", date)
        var d = dayOrNew(date).copy(trained = trained).withFood(food, what, why)
        var back = 0
        if (d.shieldUsedTrain && d.trained) { d = d.copy(shieldUsedTrain = false); back++ }
        if (d.shieldUsedFood && (d.ateWell || d.foodLevel == 2)) { d = d.copy(shieldUsedFood = false); back++ }
        dao.upsertDay(d)
        if (back > 0) settings.setShields(settings.shieldsNow() + back)
        afterChange()
    }

    /** Días sin ninguna marca en las últimas dos semanas (desde que usas la app). */
    suspend fun missingDays(): List<LocalDate> {
        val t = today()
        val first = dao.firstDay() ?: return emptyList()
        val from = maxOf(first, t.minusDays(14).toEpochDay())
        val known = dao.days(from, t.minusDays(1).toEpochDay()).associateBy { it.epochDay }
        return (from until t.toEpochDay()).filter { known[it]?.blank != false }.map { LocalDate.ofEpochDay(it) }
    }

    // ───────── Clases ─────────

    /** Guarda las clases. Si cambian tus días de rutina, la rearma para repartir lo que quedó sin entrenar. */
    suspend fun saveClassPlans(change: (List<ClassPlan>) -> List<ClassPlan>): Boolean {
        val old = settings.profile.first()
        val limit = today().minusDays(30).toEpochDay()
        val new = old.copy(classPlans = change(old.classPlans).filter { it.weekly || (it.date ?: 0) >= limit })
        settings.saveProfile(new)
        val rebuild = old.gymDays != new.gymDays && activeRoutine.first() != null
        if (rebuild) generateRoutine(new)
        afterChange()
        return rebuild
    }

    // ───────── Checklist ─────────

    suspend fun setsToday() = dao.setsOn(today().toEpochDay())
    /** Tu última vez. Si esa vez quedó sin kilos, se usa la última que sí los tiene. */
    suspend fun lastSets(ex: String): List<SetLog> = dao.lastSets(ex, today().toEpochDay()).let { l -> if (l.isNotEmpty() && l.all { it.weight == 0f }) dao.lastWeighted(ex, today().toEpochDay()).ifEmpty { l } else l }
    suspend fun bestSet(ex: String) = dao.bestSet(ex, today().toEpochDay())
    suspend fun markSet(ex: String, index: Int, weight: Float, reps: Int) = dao.upsertSet(SetLog(today().toEpochDay(), ex, index, weight, reps))
    suspend fun unmarkSet(ex: String, index: Int) = dao.deleteSet(today().toEpochDay(), ex, index)
    val allSets: Flow<List<SetLog>> = dao.allSetsFlow()

    private suspend fun routineOnDay(day: Long) = dao.sessionsBetween(day, day).any { it.type == SessionType.ROUTINE.name }

    /** Cancela la sesión abierta: borra las series que marcaste. Si hoy ya habías terminado una rutina, esa no se toca. */
    suspend fun cancelWorkout(keys: List<String> = emptyList()) {
        val day = today().toEpochDay()
        if (!routineOnDay(day)) { if (keys.isEmpty()) dao.deleteSetsOn(day) else dao.deleteSetsOf(day, keys) }
        settings.setWorkout(null)
        WidgetUpdater.updateAll(context)
    }

    /** La rutina que hiciste un día, tal como la hiciste: tus ejercicios, series y repeticiones, sin los kilos. */
    suspend fun routineDone(s: SessionEntry): RoutineDay? {
        val title = s.title.substringBefore(" · con ")
        val plan = activeRoutine.first()?.days?.firstOrNull { it.title.equals(title, ignoreCase = true) }
        val sets = dao.setsOn(s.epochDay)
        fun block(prefix: String, from: List<PlannedExercise>) = sets.filter { if (prefix.isEmpty()) ':' !in it.exerciseId else it.exerciseId.startsWith(prefix) }.groupBy { it.exerciseId.removePrefix(prefix) }.mapNotNull { (id, l) ->
            val ex = ExerciseLibrary.get(id) ?: return@mapNotNull null
            val p = from.firstOrNull { it.exerciseId == id }; val amount = l.maxOf { it.reps }; val timed = p?.let { it.seconds > 0 } ?: (ex.timed || ex.kind == ExKind.CARDIO)
            PlannedExercise(id, l.size, if (timed) 0 else amount, if (timed) amount else 0, p?.restSeconds ?: if (prefix.isEmpty()) 60 else 0)
        }.sortedBy { pe -> from.indexOfFirst { it.exerciseId == pe.exerciseId }.let { if (it < 0) Int.MAX_VALUE else it } }
        val main = block("", plan?.main.orEmpty())
        val day = java.time.LocalDate.ofEpochDay(s.epochDay).dayOfWeek.value
        // Marcada sin detalle: se comparte la de tu plan que lleva ese nombre, si existe.
        if (main.isEmpty()) return plan?.takeIf { it.main.isNotEmpty() }?.copy(weekday = day)
        return RoutineDay(title, plan?.focus.orEmpty(), day, block("cal:", plan?.warmup.orEmpty()), main, block("cool:", plan?.cooldown.orEmpty()), s.minutes)
    }

    /** Guarda la rutina de hoy; si ya la habías terminado, la actualiza en vez de duplicarla. */
    suspend fun finishRoutine(title: String, minutes: Int, effort: Int, notes: String, feel: List<String>) {
        dao.deleteSessionNamed(today().toEpochDay(), SessionType.ROUTINE.name, title)
        logSession(SessionType.ROUTINE, title, minutes, effort, notes, feel = feel)
        settings.setWorkout(null)
    }

    // ───────── Medidas ─────────

    val measures: Flow<List<MeasureEntry>> = dao.measuresFlow()
    suspend fun saveMeasure(m: MeasureEntry) {
        dao.insertMeasure(m)
        com.forja.app.domain.MeasureRules.values(m)["peso"]?.let { w ->
            if (measures.first().none { it.epochDay > m.epochDay }) settings.saveProfile(settings.profile.first().copy(weightKg = w))
        }
        onChanged?.invoke()
    }
    suspend fun deleteMeasure(id: Long) { dao.deleteMeasure(id); onChanged?.invoke() }

    // ───────── Lesiones ─────────

    val injuries: Flow<List<com.forja.app.domain.Injury>> = dao.injuriesFlow().map { l ->
        l.mapNotNull { e -> runCatching { ForjaJson.decodeFromString<com.forja.app.domain.Injury>(e.json).copy(id = e.id, active = e.active) }.getOrNull() }
    }
    val activeInjuries: Flow<List<com.forja.app.domain.Injury>> = injuries.map { l -> l.filter { it.active } }
    suspend fun saveInjury(i: com.forja.app.domain.Injury): Long {
        val id = dao.insertInjury(InjuryEntry(id = i.id, epochDay = i.day, json = ForjaJson.encodeToString(i), active = i.active))
        WidgetUpdater.updateAll(context); onChanged?.invoke()
        return id
    }
    suspend fun deleteInjury(id: Long) { dao.deleteInjury(id); WidgetUpdater.updateAll(context); onChanged?.invoke() }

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
        // Con una señal de alarma médica la racha queda en pausa: nadie debe entrenar para no perderla.
        val pausedFrom = activeInjuries.first().filter { com.forja.app.domain.InjuryRules.stopsAll(listOf(it)) }.minOfOrNull { it.day } ?: Long.MAX_VALUE
        while (day <= end) {
            val date = LocalDate.ofEpochDay(day)
            val e = dao.day(day)
            var updated = e ?: DayEntry(day)
            if (day >= pausedFrom && !updated.trained) updated = updated.copy(swappedRest = true)
            else if (!StreakRules.trainOk(e, date, p.activeDays) && shields > 0 && hadStreakBefore(date, p)) {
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

    companion object {
        /** Índice de la rutina suelta de hoy. */
        const val FREE = -2
    }
}
