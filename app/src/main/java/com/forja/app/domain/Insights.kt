package com.forja.app.domain

import com.forja.app.data.DayEntry
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.Profile
import com.forja.app.data.RoutineDay
import com.forja.app.data.SessionEntry
import com.forja.app.data.SetLog
import java.time.LocalDate

/** Algo que el coach notó en tus datos. [route] abre la pantalla donde se resuelve. */
data class Insight(val title: String, val text: String, val action: String? = null, val route: String? = null)

/** Todo lo que el coach mira. Son datos registrados por ti. */
data class Snapshot(
    val today: LocalDate, val profile: Profile, val entry: DayEntry?, val days: List<DayEntry>, val sessions: List<SessionEntry>, val sets: List<SetLog>,
    val injuries: List<Injury>, val todayRoutine: RoutineDay?, val measures: Int = 0,
    val health: List<com.forja.app.data.HealthDay> = emptyList(), val healthPrefs: HealthPrefs = HealthPrefs(),
) {
    val watch: com.forja.app.data.HealthDay? get() = health.lastOrNull { it.epochDay == today.toEpochDay() }
    /** Hoy solo hay caminatas que sumó el reloj: la rutina sigue pendiente. */
    val onlyWatch: Boolean get() {
        val walks = HealthRules.workouts(watch).filter { it.choice == 1 && it.kind == HealthKind.WALK }.map { it.sessionId }.toSet()
        val now = sessions.filter { it.epochDay == today.toEpochDay() }
        return walks.isNotEmpty() && now.isNotEmpty() && now.all { it.id in walks }
    }
    val lastSession: Long? get() = sessions.filter { it.epochDay < today.toEpochDay() }.maxOfOrNull { it.epochDay }
    val daysSinceLast: Int? get() = lastSession?.let { (today.toEpochDay() - it).toInt() }
    /** Una semana o más sin registrar: es una vuelta, no una falta. */
    val comingBack: Boolean get() = (daysSinceLast ?: 0) >= 7 && entry?.trained != true
}

object Insights {
    /** De lo más importante a lo menos. Inicio muestra solo el primero. */
    fun all(s: Snapshot): List<Insight> = buildList {
        val r = WellbeingRules.readiness(s.entry)
        if (r == Readiness.STOP && s.injuries.isEmpty()) add(Insight("Cuidemos ese dolor", "Marcaste dolor en tu chequeo. Muéstrame dónde es y saco de tu rutina lo que exige esa zona.", "Marcar la zona", "injury"))
        if (s.comingBack) add(Insight("Qué bueno verte", "Pasaron ${s.daysSinceLast} días desde tu último registro. Hoy basta con la versión suave: una serie menos y sin buscar récords."))
        if (r == Readiness.EASY || r == Readiness.REST) add(Insight(r.label, if (r == Readiness.REST) "Por cómo dormiste y te sientes, hoy rinde más recuperar. Caminar suave ya suma." else (if (s.entry?.checkinDone == true) "Por tu chequeo" else "Por cómo dormiste") + ", hoy conviene una serie menos por ejercicio."))
        s.todayRoutine?.takeIf { s.entry?.trained != true }?.main?.firstNotNullOfOrNull { Progression.suggest(it, s.sets, s.injuries, s.entry, s.today.toEpochDay()) }?.let { add(Insight("Listo para un poco más", it.text)) }
        lowConsistency(s)?.let { add(it) }
        balance(s)?.let { add(it) }
        record(s)?.let { add(it) }
        weekDone(s)?.let { add(it) }
        if (s.sessions.isEmpty()) add(Insight("Tu primera sesión", "Empieza con poco peso y anota con qué peso lo hiciste. Desde la segunda vez podré decirte cuánto avanzaste."))
        else if (s.sets.isEmpty()) add(Insight("Un dato que ayuda mucho", "Marca las series con su peso mientras entrenas. Con eso te digo cuándo conviene subir."))
        s.todayRoutine?.why?.takeIf { it.isNotBlank() && s.entry?.trained != true }?.let { add(Insight("Por qué toca esto hoy", it)) }
        if (isEmpty()) add(Insight("Vas bien", "Hoy tu cuerpo aprovecha lo que ya entrenaste. Agua, comida y buen sueño hacen el resto."))
    }

    /** Días activos por semana en las últimas 4 semanas completas (0 si la app es más nueva que eso). */
    fun weeklyAverage(s: Snapshot): Double? {
        val mon = s.today.minusDays((s.today.dayOfWeek.value - 1).toLong()).toEpochDay()
        val first = s.sessions.minOfOrNull { it.epochDay } ?: return null
        if (first > mon - 28) return null
        return s.sessions.filter { it.epochDay in mon - 28 until mon }.map { it.epochDay }.distinct().size / 4.0
    }

    internal fun lowConsistency(s: Snapshot): Insight? {
        val avg = weeklyAverage(s) ?: return null
        val plan = s.profile.activeDays.size
        if (plan < 3 || avg > plan * 0.6 || avg < 0.5) return null
        val n = "%.0f".format(avg).toInt().coerceAtLeast(1)
        return Insight("¿Ajustamos tus días?", "Planificaste $plan días por semana y vienes haciendo cerca de $n. Un plan de ${(n + 1).coerceAtMost(plan - 1)} días que cumples te sirve más que uno de $plan que pesa.", "Cambiar mis días", "profile")
    }

    internal fun balance(s: Snapshot): Insight? {
        val m = Stats.muscleSets(s.sets, s.today.toEpochDay() - 28)
        val push = m[1]; val pull = m[2]
        return if (push >= 12 && pull * 2 < push) Insight("Un poco más de espalda", "En 4 semanas marcaste $push series de pecho y $pull de espalda. Equilibrarlas cuida tus hombros.", "Editar mi rutina", "routine_edit") else null
    }

    internal fun record(s: Snapshot): Insight? = Stats.strength(s.sets).firstOrNull { it.improved && it.best.epochDay >= s.today.toEpochDay() - 7 }?.let {
        Insight("Subiste en ${it.ex.name.lowercase()}", "Partiste con ${Stats.mark(it.ex, it.first)} y ya vas en ${Stats.mark(it.ex, it.best)}.", "Ver mi fuerza", "progress/strength")
    }

    private fun weekDone(s: Snapshot): Insight? {
        val mon = s.today.minusDays((s.today.dayOfWeek.value - 1).toLong()).toEpochDay()
        val done = s.sessions.filter { it.epochDay >= mon }.map { it.epochDay }.distinct().size
        val plan = s.profile.activeDays.size
        return if (plan in 1..done) Insight("Semana cumplida", "Hiciste los $plan días que te propusiste. Lo que queda de semana es para disfrutarlo.") else null
    }

    /** Lectura de las últimas semanas, comparadas con las anteriores y con tu plan. */
    fun readWeeks(w: List<WeekStat>, plan: Int): String {
        val done = w.dropLast(1).dropWhile { it.sessions == 0 }
        val now = w.last()
        if (done.isEmpty()) return "Es tu primera semana con registros. En la próxima podré comparar y contarte cómo vas."
        val recent = done.takeLast(3).map { it.total }.average(); val before = done.dropLast(3).map { it.total }
        val days = done.takeLast(4).map { x -> x.minutes.count { it > 0 } }.average()
        return buildString {
            append("En las últimas semanas te mueves cerca de ${"%.0f".format(days)} ${if ("%.0f".format(days) == "1") "día" else "días"} por semana")
            if (plan > 0) append(when { days >= plan - 0.3 -> ", justo lo que planificaste. "; days >= plan * 0.6 -> ", bastante cerca de tu plan de $plan. "; else -> ". Tu plan dice $plan: si te queda grande, ajustarlo también es avanzar. " }) else append(". ")
            if (before.size >= 2) { val b = before.average(); if (b > 0) append(when { recent > b * 1.15 -> "Estás sumando más minutos que antes. "; recent < b * 0.7 -> "Vienes con menos minutos que antes; una sesión corta esta semana ayuda a retomar. "; else -> "Tus minutos se mantienen parejos: eso es constancia. " }) }
            if (now.total >= 150) append("Esta semana ya pasaste los 150 minutos que recomienda la OMS para adultos.")
        }.trim()
    }

    /** Lectura al terminar: qué pasó en esta sesión, comparado con la anterior del mismo ejercicio. */
    fun afterWorkout(done: Int, total: Int, records: Int, volume: Int, effort: Int?): String = buildString {
        append(when { total == 0 || done == 0 -> "Moverte hoy ya cuenta."; done >= total -> "Hiciste la sesión completa."; done * 2 >= total -> "Hiciste lo principal: $done de $total ejercicios."; else -> "Hiciste $done de $total. Una sesión corta también suma." })
        if (records > 0) append(if (records == 1) " Superaste tu mejor marca en un ejercicio." else " Superaste tu mejor marca en $records ejercicios.")
        if (effort != null) append(when { effort >= 9 -> " Fue muy exigente: la próxima vez repite estos pesos antes de subir."; effort <= 4 -> " Se sintió fácil: la próxima vez puedes subir un poco."; else -> "" })
    }
}

/** Un objetivo cercano y alcanzable. */
data class NextGoal(val title: String, val detail: String, val done: Int, val total: Int, val route: String? = null)

object Goals {
    fun next(s: Snapshot, achievements: List<Achievement>): NextGoal? {
        val mon = s.today.minusDays((s.today.dayOfWeek.value - 1).toLong()).toEpochDay()
        val done = s.sessions.filter { it.epochDay >= mon }.map { it.epochDay }.distinct().size
        val plan = s.profile.activeDays.size
        val near = achievements.filter { !it.earned && it.goal > 1 && it.now > 0 }.maxByOrNull { it.now / it.goal.toFloat() }
        return when {
            plan > 0 && done < plan -> NextGoal("Completar tu semana", if (plan - done == 1) "Te queda 1 día activo" else "Te quedan ${plan - done} días activos", done, plan, "train")
            near != null -> NextGoal(near.title, near.how, near.now, near.goal, "achievements")
            else -> null
        }
    }
}
