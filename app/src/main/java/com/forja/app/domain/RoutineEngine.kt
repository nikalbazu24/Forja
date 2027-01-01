package com.forja.app.domain

import com.forja.app.data.Condition
import com.forja.app.data.ExKind
import com.forja.app.data.Exercise
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.Goal
import com.forja.app.data.Level
import com.forja.app.data.Pattern
import com.forja.app.data.PlannedExercise
import com.forja.app.data.Profile
import com.forja.app.data.RoutineDay
import com.forja.app.data.RoutinePlan
import com.forja.app.data.SessionEntry

/**
 * Motor de rutinas. Hoy funciona con reglas locales (sin internet).
 * La IA (ChatGPT) se conectará implementando esta misma interfaz.
 */
interface RoutineEngine {
    suspend fun generate(profile: Profile): RoutinePlan
    suspend fun evolve(plan: RoutinePlan, profile: Profile, recent: List<SessionEntry>, sets: List<com.forja.app.data.SetLog> = emptyList()): Pair<RoutinePlan, List<String>>
    fun estimateMinutes(d: RoutineDay): Int = d.estimatedMinutes
}

class LocalRoutineEngine : RoutineEngine {

    private data class DayTemplate(val title: String, val focus: String, val slots: List<Pattern>, val cardioMinutes: Int = 0)

    override suspend fun generate(profile: Profile): RoutinePlan {
        val calisthenics = profile.style == com.forja.app.data.Style.CALISTHENICS; val mixed = profile.style == com.forja.app.data.Style.MIXED
        val pool = ExerciseLibrary.available(profile).let { l -> if (calisthenics) l.filter { it.equipment == com.forja.app.data.Equipment.NONE || it.kind == ExKind.CARDIO } else l }
        val gymDays = profile.gymDays.ifEmpty { if (profile.sportPlans.isEmpty() && profile.classPlans.none { it.weekly }) scheduleDays(profile, profile.daysPerWeek.coerceIn(2, 6)) else emptyList() }
        val count = gymDays.size.coerceAtMost(6)
        val secondary = profile.allGoals.drop(1)
        val wantsCardio = secondary.any { it == Goal.LOSE_WEIGHT || it == Goal.ENDURANCE }
        val templates = if (count == 0) emptyList() else templatesFor(profile.goal, count.coerceAtLeast(2), if (profile.level == com.forja.app.data.Level.BEGINNER) com.forja.app.data.Split.AUTO else profile.split).let { if (calisthenics) caliTemplates(profile.goal, count.coerceAtLeast(2)) else it }.take(count).map { t ->
            if (wantsCardio && t.cardioMinutes == 0) t.copy(cardioMinutes = 10) else t
        }
        val dose = doseFor(profile)
        val notes = mutableListOf<String>()
        val sportDays = profile.sportDays

        // Las sesiones con más piernas van a los días más lejanos del deporte, para llegar fresco.
        fun legScore(t: DayTemplate) = t.slots.count { it == Pattern.SQUAT || it == Pattern.HINGE || it == Pattern.LUNGE || it == Pattern.CALF }
        fun distance(day: Int): Int = if (sportDays.isEmpty()) 7 else sportDays.minOf { sd ->
            val d = kotlin.math.abs(day - sd); minOf(d, 7 - d)
        }
        val legSports = profile.sportPlans.any { it.sport.legHeavy }
        val orderedTemplates = if (legSports) templates.sortedByDescending { legScore(it) } else templates
        val orderedDays = if (legSports) gymDays.take(count).sortedByDescending { distance(it) } else gymDays.take(count)
        val assigned = orderedTemplates.zip(orderedDays)

        val gymPlanned = assigned.mapIndexed { i, (t, weekday) ->
            val main = mutableListOf<PlannedExercise>()
            t.slots.forEachIndexed { slotIndex, pattern ->
                // Calistenia: cada movimiento sale de su escalera, en tu escalón. En la mixta, el primero de empuje, tirón y fondos de cada día.
                val arms = if (pattern != Pattern.ARMS) null else if (t.title.startsWith("Tirón") || t.title.startsWith("Espalda")) com.forja.app.data.Muscle.BICEPS else if (t.title.startsWith("Empuje") || t.title.startsWith("Pecho")) com.forja.app.data.Muscle.TRICEPS else null
                val own = calisthenics || (mixed && pattern in setOf(Pattern.PUSH, Pattern.PULL, Pattern.ARMS) && arms != com.forja.app.data.Muscle.BICEPS && t.slots.indexOf(pattern) == slotIndex)
                val step = if (own) Calisthenics.pick(profile, pattern, main.map { it.exerciseId }) else null
                if (step != null) { main += ladderPlan(step, dose, profile); return@forEachIndexed }
                val machines = t.title.startsWith("Cuerpo completo") && com.forja.app.data.Equipment.GYM in profile.equipment
                pick(if (arms == null) pool else pool.filter { it.pattern != Pattern.ARMS || arms in it.primary }, pattern, profile.level, seed = i * 7 + slotIndex, exclude = main.map { it.exerciseId }, gymFirst = machines)?.let { ex ->
                    main += planFor(ex, dose, profile)
                }
            }
            // Nunca un día vacío: si tus condiciones dejan fuera casi todo, se completa con lo que sí puedes hacer.
            if (t.cardioMinutes < 20) for (extra in listOf(Pattern.CORE, Pattern.HINGE, Pattern.SQUAT, Pattern.LUNGE, Pattern.CALF, Pattern.CARDIO, Pattern.MOBILITY)) {
                if (main.size >= 4) break
                pick(pool, extra, profile.level, seed = i, exclude = main.map { it.exerciseId })?.let { ex -> main += planFor(ex, dose, profile) }
            }
            if (calisthenics && legScore(t) <= 2) Calisthenics.static(profile, main.map { it.exerciseId })?.let { main += ladderPlan(it, dose.copy(sets = 2), profile) }
            prepFor(profile, pool, main.map { it.exerciseId }, i)?.let { ex -> main += planFor(ex, dose, profile) }
            if (t.cardioMinutes > 0) {
                pick(pool, Pattern.CARDIO, profile.level, seed = i, exclude = main.map { it.exerciseId })?.let { ex ->
                    main += PlannedExercise(ex.id, sets = 1, seconds = t.cardioMinutes * 60, restSeconds = 0,
                        note = "Ritmo en que puedas hablar, pero no cantar.",
                        reason = "Cardio continuo al final, para sumar resistencia sin cansarte antes de la fuerza.")
                }
            }
            val upperDay = legScore(t) <= 1
            val warm = listOfNotNull(
                ExerciseLibrary.get("hip_circles")?.let { PlannedExercise(it.id, 1, seconds = if (profile.age >= 50) 300 else 180, restSeconds = 0, reason = "Prepara las articulaciones: menos riesgo de lesión.") },
                pool.firstOrNull { it.id == "high_knees_march" }?.let { PlannedExercise(it.id, 1, seconds = 120, restSeconds = 0, note = "Suave, solo para calentar.", reason = "Sube el pulso y la temperatura del músculo.") },
                if (upperDay) pool.firstOrNull { it.id == "band_shoulder_warmup" }?.let { PlannedExercise(it.id, 1, seconds = 60, restSeconds = 0, reason = "Activa los músculos que protegen el hombro.") }
                else pool.firstOrNull { it.id == "glute_bridge" }?.let { PlannedExercise(it.id, 1, reps = 12, restSeconds = 0, reason = "Despierta los glúteos para que trabajen en las sentadillas.") },
            )
            val cool = listOfNotNull(
                ExerciseLibrary.get("hamstring_stretch")?.let { PlannedExercise(it.id, 1, seconds = 150, restSeconds = 0, reason = "Baja las pulsaciones y ayuda a recuperar.") },
                ExerciseLibrary.get(if (upperDay) "chest_stretch" else "hip_flexor_stretch")?.let { PlannedExercise(it.id, 1, seconds = 90, restSeconds = 0, reason = "Suelta lo que más trabajaste hoy.") },
                ExerciseLibrary.get(if (i % 2 == 0) "cat_cow" else "thoracic_rotation")?.let { PlannedExercise(it.id, 1, seconds = 60, restSeconds = 0, reason = "Columna móvil y sin rigidez.") },
            )
            val fit = fitToTime(main, warm, cool, profile); val fitted = fit.main
            RoutineDay(
                title = t.title, focus = t.focus, weekday = weekday,
                warmup = fit.warm, main = fitted, cooldown = fit.cool,
                estimatedMinutes = estimate(fit.warm + fitted + fit.cool),
                why = whyFor(t, weekday, profile, legScore(t), fitted, dose),
            )
        }
        val sportPlanned = profile.sportPlans.flatMap { sp ->
            sp.days.map { d ->
                RoutineDay(
                    title = sp.sport.label, focus = "Tu deporte", weekday = d,
                    warmup = emptyList(), main = emptyList(), cooldown = emptyList(),
                    estimatedMinutes = sp.minutes, sport = sp.sport,
                    why = "Tu deporte es tu entrenamiento de ese día y suma a tu racha.",
                )
            }
        }
        val allDays = (gymPlanned + sportPlanned).sortedBy { it.weekday }

        // Notas: todo lo que puede ayudar o perjudicar
        if (profile.gentleOnly) notes += "Por tu condición, la rutina es de intensidad suave. Confírmala con tu médico antes de empezar."
        if (profile.sleepHours < 6f) notes += "Duermes menos de 6 horas: bajamos el volumen. Dormir más es lo que más acelera tus resultados."
        if (profile.age >= 60) notes += "Calentamiento más largo y sin saltos para cuidar tus articulaciones."
        if (profile.age < 18) notes += "Eres menor de 18: entrena con supervisión de un adulto o profesor y prioriza técnica sobre peso."
        if (profile.noImpact && !profile.gentleOnly) notes += "Rutina sin impacto (sin saltos) para cuidar rodillas y tobillos."
        profile.conditions.forEach { notes += "${it.label}: ${it.advice}" }
        if (profile.bmi() >= 30f) notes += "Empezamos con cardio de bajo impacto y fuerza: es la combinación más efectiva y segura."
        if (calisthenics && com.forja.app.data.Equipment.BAR !in profile.equipment && com.forja.app.data.Equipment.GYM !in profile.equipment)
            notes += "Sin una barra no hay cómo trabajar bien la espalda. Una barra de plaza o de puerta bien fija cambia mucho esta rutina: si la consigues, márcala en Mis datos."
        if (profile.style != com.forja.app.data.Style.CLASSIC) notes += "En calistenia subes de escalón cuando completas la meta de todas las series. Toca «Evolucionar» y te propongo el siguiente."
        if (profile.sportPlans.isNotEmpty()) notes += "Tus días de deporte reemplazan al gimnasio. Antes del partido, calienta 10 minutos; después, estira."
        val consecutive = allDays.zipWithNext().count { (a, b) -> b.weekday - a.weekday == 1 }
        if (allDays.size >= 5 && consecutive >= 4) notes += "Tienes muchos días seguidos: si sientes las piernas cargadas, cambia un día por descanso activo."
        if (profile.allGoals.size > 1) notes += "Combinamos tus objetivos: la base es «${profile.goal.label}» y sumamos lo necesario para ${secondary.joinToString(" y ") { "«" + it.label.lowercase() + "»" }}."
        profile.allGoals.forEach { g -> when (g) {
            Goal.LOSE_WEIGHT -> notes += "Para bajar de peso, el ejercicio y la comida van juntos: anota cómo comiste y mira tu resumen del mes."
            Goal.MUSCLE -> notes += "Para ganar músculo: proteína en cada comida y 7–9 horas de sueño."
            Goal.TONE -> notes += "Tonificar = ganar algo de músculo y bajar algo de grasa: fuerza constante y comida sana."
            Goal.ENDURANCE -> notes += "Sube el tiempo de cardio poco a poco: no más de un 10% por semana."
            Goal.HEALTH -> notes += "La constancia vale más que la intensidad: 3 días por semana ya cambian tu salud."
        } }
        notes += "Siempre: si sientes dolor agudo, mareo, dolor en el pecho o falta de aire anormal, detente y consulta."

        val gymCount = gymPlanned.size
        val strengthCount = gymPlanned.count { !(it.title.startsWith("Cardio") || it.title.startsWith("Fondo")) }
        val weeklyMinutes = gymPlanned.sumOf { it.estimatedMinutes } + profile.sportPlans.sumOf { it.minutes * it.days.size }
        val summary = buildString {
            append("${allDays.size} días activos: $strengthCount de fuerza")
            if (gymCount - strengthCount > 0) append(", ${gymCount - strengthCount} de cardio")
            if (sportPlanned.isNotEmpty()) append(" y ${sportPlanned.size} de ${profile.sportPlans.joinToString(" y ") { it.sport.label.lowercase() }}")
            append(" (unos $weeklyMinutes min a la semana). ")
            append(when (profile.goal) {
                Goal.LOSE_WEIGHT -> "Fuerza para cuidar tu músculo y cardio para sumar gasto y resistencia. "
                Goal.MUSCLE -> "Cada músculo se trabaja al menos 2 veces por semana: es lo que más lo hace crecer. "
                Goal.TONE -> "Fuerza constante con algo de cardio: firmeza y definición. "
                Goal.ENDURANCE -> "Cardio progresivo y fuerza para que tu cuerpo aguante más. "
                Goal.HEALTH -> "Fuerza, cardio y movilidad equilibrados: lo que más mejora tu salud. "
            })
            append("Cuando un entrenamiento se sienta fácil, toca \"Evolucionar\" y reviso tus registros para proponerte cambios.")
        }

        return RoutinePlan(
            name = "${profile.allGoals.joinToString(" + ") { it.label }} · ${allDays.size} días",
            goal = profile.goal,
            days = allDays,
            notes = notes,
            summary = summary,
        )
    }

    private fun whyFor(t: DayTemplate, weekday: Int, p: Profile, legs: Int, main: List<PlannedExercise>, d: Dose): String {
        val yesterday = p.sportOn(if (weekday == 1) 7 else weekday - 1)
        val tomorrow = p.sportOn(if (weekday == 7) 1 else weekday + 1)
        val muscles = main.mapNotNull { ExerciseLibrary.get(it.exerciseId) }.flatMap { it.primary }
            .filter { it != com.forja.app.data.Muscle.HEART }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.take(3).joinToString(", ") { it.key.label.lowercase() }
        val context = when {
            yesterday != null && yesterday.sport.legHeavy && legs <= 1 -> "Después de ${yesterday.sport.label.lowercase()}, las piernas descansan."
            tomorrow != null && tomorrow.sport.legHeavy && legs <= 1 -> "Mañana tienes ${tomorrow.sport.label.lowercase()}: hoy no cansamos las piernas."
            legs >= 3 && p.sportPlans.any { it.sport.legHeavy } -> "Piernas lejos de tu deporte, para que llegues fresco."
            t.cardioMinutes >= 20 -> "Cardio sin cargar las articulaciones."
            t.title.startsWith("Circuito") -> "Circuito: fuerza y cardio juntos, en menos tiempo."
            t.title.startsWith("Core") -> "Abdomen y espalda fuertes protegen tu columna."
            t.title.startsWith("Cuerpo completo") -> "Todo el cuerpo: lo más eficiente con pocos días."
            else -> ""
        }
        val goal = when (p.goal) {
            Goal.LOSE_WEIGHT -> "Descansos de ${d.rest} s para mantener el ritmo."
            Goal.MUSCLE -> "${d.sets} series de ${d.reps}: el estímulo justo para que el músculo crezca."
            Goal.TONE -> "${d.reps} repeticiones con control: firmeza sin agotarte."
            Goal.ENDURANCE -> "Muchas repeticiones y poco descanso: más resistencia."
            Goal.HEALTH -> "Intensidad moderada: te deja con energía, no destruido."
        }
        val main1 = if (muscles.isNotBlank()) "Trabajas $muscles." else ""
        return listOf(main1, context, goal).filter { it.isNotBlank() }.joinToString(" ")
    }

    /**
     * Propone cambios ejercicio por ejercicio, según las series que marcaste. No guarda nada: tú confirmas.
     * Sin datos comparables de un ejercicio, ese ejercicio queda igual.
     */
    override suspend fun evolve(plan: RoutinePlan, profile: Profile, recent: List<SessionEntry>, sets: List<com.forja.app.data.SetLog>): Pair<RoutinePlan, List<String>> {
        val routine = recent.filter { it.type == "ROUTINE" }
        if (routine.map { it.epochDay }.distinct().size < 2) return plan to listOf("Necesito al menos dos entrenamientos de rutina en las últimas dos semanas para comparar. Tu plan sigue igual.")
        val effort = routine.map { it.effort }.average()
        val reasons = mutableListOf<String>()
        fun next(pe: PlannedExercise): PlannedExercise {
            val ex = ExerciseLibrary.get(pe.exerciseId) ?: return pe
            val last = Stats.lastDay(sets, pe.exerciseId)
            if (last.isEmpty()) return pe
            val target = if (pe.seconds > 0) pe.seconds else pe.reps
            val full = last.size >= pe.sets && last.all { it.reps >= target }
            val short = last.count { it.reps < target * 0.8 } * 2 > last.size
            val step = Calisthenics.find(pe.exerciseId)?.takeIf { profile.style != com.forja.app.data.Style.CLASSIC }?.let { (l, i) -> l.steps[i] }
            if (step != null && full && effort < 8.5 && target >= step.goal) Calisthenics.next(pe.exerciseId, profile)?.let { up ->
                reasons += "Subes de escalón: de ${ex.name.lowercase()} a ${up.exercise?.name?.lowercase()}. Completaste ${step.goalText(pe.sets)}."
                return Calisthenics.planned(up, pe.sets, profile.copy(level = Level.BEGINNER), if (up.id in perSide) "Por cada lado." else "", pe.reason)
            }
            val n = when {
                step != null && full && effort < 8.5 -> if (step.timed) pe.copy(seconds = (pe.seconds + 5).coerceAtMost(step.goal)) else pe.copy(reps = (pe.reps + if (effort <= 6) 2 else 1).coerceAtMost(maxOf(step.goal, pe.reps)))
                full && effort < 8.5 -> when {
                    ex.kind == ExKind.CARDIO -> pe.copy(seconds = (pe.seconds * 1.08).toInt().coerceAtMost(3600))
                    pe.seconds > 0 -> pe.copy(seconds = (pe.seconds + 5).coerceAtMost(120))
                    pe.reps >= 15 && pe.sets < 4 -> pe.copy(sets = pe.sets + 1, reps = 10)
                    pe.reps < 20 -> pe.copy(reps = pe.reps + if (effort <= 6) 2 else 1)
                    else -> pe
                }
                short && pe.seconds == 0 -> pe.copy(reps = last.map { it.reps }.average().toInt().coerceIn(6, pe.reps))
                // Dijiste que costó en tus entrenamientos: una serie menos.
                effort >= 8.5 && ex.kind != ExKind.CARDIO && pe.sets > 2 -> pe.copy(sets = pe.sets - 1)
                else -> pe
            }
            if (n != pe) {
                fun d(x: PlannedExercise) = if (x.seconds >= 120) "${x.seconds / 60} min" else if (x.seconds > 0) "${x.sets} × ${x.seconds} s" else "${x.sets} × ${x.reps}"
                if (d(pe) != d(n)) reasons += "${ex.name}: de ${d(pe)} a ${d(n)}. ${if (effort >= 8.5 && !short) "Te viene costando; aflojamos un poco." else if (full) "La última vez completaste todo." else "La última vez quedaste corto; así lo haces completo y con buena técnica."}"
            }
            return n
        }
        val days = plan.days.map { d -> if (d.sport != null) d else d.copy(main = d.main.map { next(it) }).let { it.copy(estimatedMinutes = estimate(it.warmup + it.main + it.cooldown)) } }
        val unique = reasons.distinct()
        if (unique.isEmpty()) return plan to listOf(
            if (effort >= 8.5) "Tus entrenamientos vienen muy exigentes (esfuerzo ${"%.0f".format(effort)} de 10). Mantén el plan y prioriza el descanso."
            else "Aún no hay series completas que comparar. Marca tus series con su peso mientras entrenas y vuelve a revisar.",
        )
        return plan.copy(days = days, week = plan.week + 1) to unique
    }

    override fun estimateMinutes(d: RoutineDay): Int = estimate(d.warmup + d.main + d.cooldown)

    // ───────── reglas internas ─────────

    private data class Dose(val sets: Int, val reps: Int, val holdSeconds: Int, val rest: Int)

    private fun doseFor(p: Profile): Dose {
        fun base(g: Goal) = when (g) {
            Goal.MUSCLE -> Dose(4, 10, 40, 90)
            Goal.TONE -> Dose(3, 12, 35, 60)
            Goal.LOSE_WEIGHT -> Dose(3, 14, 30, 45)
            Goal.ENDURANCE -> Dose(3, 18, 40, 30)
            Goal.HEALTH -> Dose(2, 12, 30, 60)
        }
        // Objetivo principal pesa el doble que los secundarios
        val weighted = p.allGoals.mapIndexed { i, g -> base(g) to if (i == 0) 2 else 1 }
        val total = weighted.sumOf { it.second }
        fun avg(f: (Dose) -> Int) = (weighted.sumOf { f(it.first) * it.second }.toDouble() / total).let { Math.round(it).toInt() }
        var d = Dose(avg { it.sets }, avg { it.reps }, avg { it.holdSeconds }, avg { it.rest })
        d = when (p.level) {
            Level.BEGINNER -> d.copy(sets = (d.sets - 1).coerceAtLeast(2), holdSeconds = (d.holdSeconds - 10).coerceAtLeast(20), rest = d.rest + 15)
            Level.INTERMEDIATE -> d
            Level.ADVANCED -> d.copy(sets = d.sets + 1, holdSeconds = d.holdSeconds + 15)
        }
        if (p.sleepHours < 6f) d = d.copy(sets = (d.sets - 1).coerceAtLeast(2))
        if (p.gentleOnly) d = d.copy(sets = 2, reps = d.reps.coerceAtMost(12), rest = d.rest.coerceAtLeast(75))
        if (p.age >= 60) d = d.copy(rest = d.rest + 15)
        if (Condition.HYPERTENSION in p.conditions) d = d.copy(reps = d.reps.coerceAtLeast(12), rest = d.rest.coerceAtLeast(60))
        return d
    }

    private val perSide = setOf("r-single-leg-glute-bridge", "r-cossack-squat", "r-shrimp-squat", "r-pistol-squat", "r-archer-push-ups", "r-archer-pull-ups", "r-single-leg-calf-raise",
        "split_squat", "db_row", "side_plank", "lateral_lunge", "step_up", "bulgarian_split",
        "single_leg_rdl", "pallof_press", "band_shoulder_warmup", "hip_flexor_stretch", "thoracic_rotation", "ankle_mobility")

    private fun ladderPlan(s: com.forja.app.domain.Step, d: Dose, p: Profile): PlannedExercise {
        val ex = s.exercise!!; val l = Calisthenics.find(s.id)!!.first
        val up = Calisthenics.next(s.id, p)?.exercise?.name?.lowercase()
        return Calisthenics.planned(s, d.sets.coerceAtMost(4), p, if (s.id in perSide) "Por cada lado." else "",
            "Escalera de ${l.name.lowercase()}." + if (up != null) " Cuando completes ${s.goalText(d.sets.coerceAtMost(4))}, sigue ${up}." else " Es el escalón más alto disponible para ti.")
    }

    /** Semanas de calistenia: tirón y empuje primero, cuando estás fresco; piernas y tronco siempre presentes. */
    private fun caliTemplates(goal: Goal, days: Int): List<DayTemplate> {
        fun t(title: String, focus: String, vararg slots: Pattern, cardio: Int = 0) = DayTemplate(title, focus, slots.toList(), cardio)
        val a = t("Calistenia A", "Dominadas, flexiones, piernas y core", Pattern.PULL, Pattern.PUSH, Pattern.SQUAT, Pattern.HINGE, Pattern.ARMS, Pattern.CORE)
        val b = t("Calistenia B", "Parada de manos, dominadas, piernas y core", Pattern.OVERHEAD, Pattern.PULL, Pattern.LUNGE, Pattern.PUSH, Pattern.HINGE, Pattern.CORE)
        val upper = t("Calistenia: tren superior", "Dominadas, flexiones y fondos", Pattern.PULL, Pattern.PUSH, Pattern.OVERHEAD, Pattern.PULL, Pattern.ARMS, Pattern.PUSH, Pattern.CORE)
        val lower = t("Calistenia: piernas y core", "Una pierna a la vez y tronco firme", Pattern.SQUAT, Pattern.HINGE, Pattern.LUNGE, Pattern.HINGE, Pattern.CALF, Pattern.CORE, Pattern.CORE)
        val finisher = if (goal == Goal.LOSE_WEIGHT || goal == Goal.ENDURANCE) 12 else 0
        val base = if (days <= 3) listOf(a, b) else listOf(upper, lower)
        return (0 until days).map { base[it % base.size] }.map { it.copy(cardioMinutes = finisher) }
    }

    private fun planFor(ex: Exercise, d: Dose, p: Profile): PlannedExercise {
        val side = if (ex.id in perSide) "Por cada lado." else ""
        val reason = reasonFor(ex, p, d)
        return when {
            ex.kind == ExKind.CARDIO -> PlannedExercise(ex.id, sets = d.sets, seconds = if (p.level == Level.BEGINNER) 30 else 40, restSeconds = d.rest, reason = reason)
            ex.timed -> PlannedExercise(ex.id, sets = d.sets, seconds = d.holdSeconds, restSeconds = d.rest, note = side, reason = reason)
            else -> PlannedExercise(ex.id, sets = d.sets, reps = d.reps, restSeconds = d.rest, note = side, reason = reason)
        }
    }

    private fun reasonFor(ex: Exercise, p: Profile, d: Dose): String {
        val base = when (ex.pattern) {
            Pattern.SQUAT -> "Mueve los músculos más grandes del cuerpo: más fuerza y más energía gastada."
            Pattern.HINGE -> "Glúteos y parte de atrás de las piernas fuertes protegen tu espalda baja."
            Pattern.LUNGE -> "Cada pierna por separado: mejor equilibrio y menos lesiones."
            Pattern.PUSH -> "Pecho, hombros y tríceps: fuerza para empujar en el día a día."
            Pattern.PULL -> "Espalda fuerte = mejor postura y hombros sanos."
            Pattern.OVERHEAD -> "Hombros fuertes y estables."
            Pattern.CORE -> "Abdomen firme que protege la columna y transmite la fuerza."
            Pattern.CALF -> "Tobillos y pantorrillas fuertes para caminar, correr y saltar."
            Pattern.ARMS -> "Brazos más fuertes y definidos."
            Pattern.CARDIO -> "Sube el pulso: corazón sano y más grasa quemada."
            Pattern.MOBILITY -> "Más rango de movimiento y mejor recuperación."
        }
        val sport = p.sportPlans.firstOrNull { sp ->
            (sp.sport.legHeavy && ex.pattern in setOf(Pattern.LUNGE, Pattern.CALF, Pattern.HINGE)) ||
                (sp.sport.upperHeavy && ex.pattern in setOf(Pattern.PULL, Pattern.OVERHEAD)) ||
                ex.id in sportPrepIds
        }?.sport
        val extra = when {
            sport != null -> " Te ayuda en ${sport.label.lowercase()}."
            p.goal == Goal.MUSCLE && ex.kind == ExKind.STRENGTH -> " En ${d.reps} repeticiones: el rango que más hace crecer el músculo."
            p.goal == Goal.LOSE_WEIGHT && ex.kind == ExKind.STRENGTH -> " Con descansos cortos para mantener el pulso alto."
            else -> ""
        }
        return base + extra
    }

    private val sportPrepIds = setOf("lateral_shuffle", "jump_squat", "skater_hops", "band_shoulder_warmup", "single_leg_rdl", "ankle_mobility", "band_face_pull")

    /** Un ejercicio que prepara para el deporte del usuario, si practica alguno. */
    private fun prepFor(p: Profile, pool: List<Exercise>, exclude: List<String>, seed: Int): Exercise? {
        if (p.sportPlans.isEmpty()) return null
        val wanted = buildList {
            if (p.sportPlans.any { it.sport.legHeavy }) addAll(listOf("lateral_shuffle", "single_leg_rdl", "jump_squat", "skater_hops", "ankle_mobility"))
            if (p.sportPlans.any { it.sport.upperHeavy }) addAll(listOf("band_face_pull", "band_shoulder_warmup"))
        }
        val options = pool.filter { it.id in wanted && it.id !in exclude && it.difficulty <= p.level.rank + 1 }
        return options.getOrNull(seed % options.size.coerceAtLeast(1))
    }

    private fun pick(pool: List<Exercise>, pattern: Pattern, level: Level, seed: Int, exclude: List<String>, gymFirst: Boolean = false): Exercise? {
        val all = pool.filter { it.pattern == pattern && it.id !in exclude && it.difficulty <= level.rank + 1 }
        // En el gimnasio: máquina o barra; si no hay para ese movimiento, mancuernas.
        val candidates = (if (gymFirst) all.filter { it.equipment == com.forja.app.data.Equipment.GYM }.ifEmpty { all.filter { it.equipment == com.forja.app.data.Equipment.DUMBBELLS } }.ifEmpty { all } else all)
            .sortedWith(compareBy<Exercise> { kotlin.math.abs(it.difficulty - level.rank) }.thenBy { it.id })
        if (candidates.isEmpty()) {
            // Patrón alternativo para que nunca quede un hueco
            val fallback = when (pattern) {
                Pattern.HINGE -> Pattern.CORE
                Pattern.LUNGE -> Pattern.SQUAT
                Pattern.OVERHEAD -> Pattern.PULL
                Pattern.ARMS -> Pattern.PUSH
                Pattern.PUSH -> Pattern.PULL
                else -> null
            } ?: return null
            return pick(pool, fallback, level, seed, exclude, gymFirst)
        }
        return candidates[seed % candidates.size]
    }

    private fun templatesFor(goal: Goal, days: Int, split: com.forja.app.data.Split = com.forja.app.data.Split.AUTO): List<DayTemplate> {
        fun t(title: String, focus: String, vararg slots: Pattern, cardio: Int = 0) = DayTemplate(title, focus, slots.toList(), cardio)
        val fullA = t("Cuerpo completo A", "Piernas, empuje, tirón y core", Pattern.SQUAT, Pattern.PUSH, Pattern.PULL, Pattern.HINGE, Pattern.LUNGE, Pattern.CORE, Pattern.CORE)
        val fullB = t("Cuerpo completo B", "Zancada, tirón, empuje, hombros y core", Pattern.LUNGE, Pattern.PULL, Pattern.PUSH, Pattern.HINGE, Pattern.OVERHEAD, Pattern.CALF, Pattern.CORE)
        val fullC = t("Cuerpo completo C", "Bisagra, empuje, brazos y core", Pattern.HINGE, Pattern.PUSH, Pattern.PULL, Pattern.SQUAT, Pattern.ARMS, Pattern.CORE, Pattern.CORE)
        val lower = t("Tren inferior", "Piernas, glúteos y core", Pattern.SQUAT, Pattern.HINGE, Pattern.LUNGE, Pattern.HINGE, Pattern.CALF, Pattern.CORE, Pattern.CORE)
        val upper = t("Tren superior", "Pecho, espalda, hombros y brazos", Pattern.PUSH, Pattern.PULL, Pattern.OVERHEAD, Pattern.PULL, Pattern.PUSH, Pattern.ARMS, Pattern.ARMS)
        val push = t("Empuje", "Pecho, hombros y tríceps", Pattern.PUSH, Pattern.OVERHEAD, Pattern.PUSH, Pattern.OVERHEAD, Pattern.ARMS, Pattern.CORE)
        val pull = t("Tirón", "Espalda, bíceps y core", Pattern.PULL, Pattern.PULL, Pattern.PULL, Pattern.ARMS, Pattern.ARMS, Pattern.CORE)
        val cardio = t("Cardio", "Corazón, resistencia y core", Pattern.CORE, Pattern.CORE, Pattern.CALF, cardio = 25)
        val circuit = t("Circuito de fuerza y cardio", "Fuerza en circuito + cardio", Pattern.SQUAT, Pattern.PUSH, Pattern.CARDIO, Pattern.PULL, Pattern.LUNGE, Pattern.CARDIO, Pattern.CORE, cardio = 10)
        val core = t("Core y movilidad", "Abdomen, espalda y flexibilidad", Pattern.CORE, Pattern.CORE, Pattern.CORE, Pattern.CORE, Pattern.MOBILITY, Pattern.MOBILITY)
        val legs = t("Piernas", "Cuádriceps, glúteos y pantorrillas", Pattern.SQUAT, Pattern.HINGE, Pattern.LUNGE, Pattern.SQUAT, Pattern.CALF, Pattern.CORE)
        val chestTri = t("Pecho + tríceps", "Pecho, tríceps y core", Pattern.PUSH, Pattern.PUSH, Pattern.PUSH, Pattern.ARMS, Pattern.ARMS, Pattern.CORE)
        val backBi = t("Espalda + bíceps", "Espalda, bíceps y core", Pattern.PULL, Pattern.PULL, Pattern.PULL, Pattern.ARMS, Pattern.ARMS, Pattern.CORE)
        val shoulders = t("Hombros + core", "Hombros, espalda alta y abdomen", Pattern.OVERHEAD, Pattern.OVERHEAD, Pattern.PULL, Pattern.CORE, Pattern.CORE, Pattern.CORE)
        val glutes = t("Glúteos + piernas", "Glúteos, femorales y core", Pattern.HINGE, Pattern.LUNGE, Pattern.HINGE, Pattern.SQUAT, Pattern.CALF, Pattern.CORE)
        // Con objetivo de bajar de peso o resistencia, cada día cierra con cardio
        val finisher = if (goal == Goal.LOSE_WEIGHT || goal == Goal.ENDURANCE) 12 else 0
        fun cycle(vararg ts: DayTemplate) = (0 until days).map { ts[it % ts.size] }.map { if (finisher > 0 && it.cardioMinutes == 0) it.copy(cardioMinutes = finisher) else it }
        when (split) {
            com.forja.app.data.Split.FULL_BODY -> return cycle(fullA, fullB, fullC)
            com.forja.app.data.Split.UPPER_LOWER -> return cycle(upper, lower)
            com.forja.app.data.Split.PPL -> return if (days <= 2) cycle(upper, lower) else cycle(push, pull, legs)
            com.forja.app.data.Split.GROUPS -> return when (days) {
                2 -> cycle(upper, lower)
                3 -> cycle(chestTri, backBi, legs)
                4 -> cycle(chestTri, backBi, legs, shoulders)
                else -> cycle(chestTri, backBi, legs, shoulders, glutes)
            }
            com.forja.app.data.Split.AUTO -> Unit
        }
        val list = when (goal) {
            Goal.LOSE_WEIGHT -> listOf(fullA, cardio, circuit, fullB, cardio, core)
            Goal.TONE -> listOf(lower, upper, circuit, lower, upper, cardio)
            Goal.MUSCLE -> if (days <= 3) listOf(fullA, fullB, fullC) else if (days == 4) listOf(upper, lower, upper, lower) else listOf(upper, lower, push, pull, lower, upper)   // cada grupo 2 veces por semana (ACSM 2026)
            Goal.ENDURANCE -> listOf(cardio.copy(cardioMinutes = 30), circuit, cardio.copy(title = "Fondo largo", cardioMinutes = 40), fullA, cardio, core)
            Goal.HEALTH -> listOf(fullA, cardio.copy(cardioMinutes = 30), fullB, core, cardio, fullC)
        }
        return list.take(days)
    }

    private fun scheduleDays(p: Profile, n: Int): List<Int> {
        val chosen = p.trainingDays.distinct().sorted()
        if (chosen.size >= n) return chosen.take(n)
        return when (n) {
            2 -> listOf(2, 5)
            3 -> listOf(1, 3, 5)
            4 -> listOf(1, 2, 4, 5)
            5 -> listOf(1, 2, 3, 5, 6)
            else -> listOf(1, 2, 3, 4, 5, 6)
        }
    }

    private fun seconds(pe: PlannedExercise): Int {
        val work = if (pe.seconds > 0) pe.seconds else pe.reps * 3 + 5
        val sides = if (pe.note.contains("lado")) 2 else 1
        return pe.sets * (work * sides + pe.restSeconds) + 30
    }

    private fun estimate(list: List<PlannedExercise>): Int = (list.sumOf { seconds(it) } / 60.0).toInt().coerceAtLeast(5)

    /** Calentamiento y vuelta a la calma más cortos cuando hay poco tiempo: menos movimientos y más breves, nunca sin calentar. */
    private fun shorten(list: List<PlannedExercise>, budget: Int, keep: Int = 1): List<PlannedExercise> {
        val m = list.toMutableList()
        while (m.size > keep && m.sumOf { seconds(it) } > budget) m.removeAt(m.lastIndex)
        val total = m.sumOf { it.seconds }; val room = budget - m.sumOf { seconds(it) - it.seconds }
        return if (total <= room) m else m.map { if (it.seconds > 0) it.copy(seconds = (it.seconds.toLong() * room / total).toInt().coerceIn(60, it.seconds) / 15 * 15) else it }
    }

    private class Fitted(val warm: List<PlannedExercise>, val main: List<PlannedExercise>, val cool: List<PlannedExercise>)

    /** Acomoda el día a los minutos elegidos, sin pasarse. Recorta primero lo que menos se pierde. */
    private fun fitToTime(main: List<PlannedExercise>, warmup: List<PlannedExercise>, cooldown: List<PlannedExercise>, p: Profile): Fitted {
        val minutes = p.minutesPerSession
        val m = main.toMutableList(); var warm = warmup; var cool = cooldown
        fun over() = estimate(warm + m + cool) > minutes
        fun isCardio(pe: PlannedExercise) = ExerciseLibrary.get(pe.exerciseId)?.kind == ExKind.CARDIO
        fun steady(pe: PlannedExercise) = pe.sets == 1 && pe.seconds >= 300 && isCardio(pe)
        fun drop(out: Int) {
            m.removeAt(out)
            // Si se fue el segundo de una superserie, el primero recupera su descanso.
            m.getOrNull(out - 1)?.takeIf { PAIR in it.note }?.let { m[out - 1] = it.copy(restSeconds = main.first { o -> o.exerciseId == it.exerciseId }.restSeconds, note = it.note.replace(PAIR, "").trim()) }
        }
        /** Qué sale primero: los intervalos de cardio que sobran y luego el último de fuerza, dejando siempre un par. */
        fun next(): Int? {
            val strength = m.indices.filter { !isCardio(m[it]) }; val intervals = m.indices.filter { isCardio(m[it]) && !steady(m[it]) }
            return when { intervals.size > 1 || (strength.size <= 2 && intervals.isNotEmpty()) -> intervals.last(); else -> strength.lastOrNull() }
        }
        // 1) Calentar y estirar ocupan una parte justa del tiempo (desde los 50 años, el calentamiento no baja de 5 minutos)
        if (over()) {
            warm = shorten(warm, maxOf(if (p.age >= 50) 330 else 210, minutes * 60 * 15 / 100), keep = if (p.age >= 50) 1 else 2)
            cool = shorten(cool, maxOf(90, minutes * 60 / 10))
        }
        // 2) El cardio seguido se ajusta al tiempo: es lo central en un día de cardio y un cierre en los demás
        val c = m.indexOfLast { steady(it) }
        val cardioDay = c >= 0 && m[c].seconds >= 20 * 60
        if (c >= 0 && over()) m[c] = m[c].copy(seconds = m[c].seconds.coerceAtMost(maxOf(5, minutes * (if (cardioDay) 55 else 15) / 100) * 60))
        // 3) Superseries: dos ejercicios seguidos sin descanso entre ellos (no compiten por el mismo músculo).
        //    Con intensidad suave o presión alta se respeta el descanso y se acorta por otro lado.
        var i = 0
        while (!p.gentleOnly && Condition.HYPERTENSION !in p.conditions && over() && i < m.size - 1) {
            val a = m[i]; val b = m[i + 1]
            val exA = ExerciseLibrary.get(a.exerciseId); val exB = ExerciseLibrary.get(b.exerciseId)
            if (exA != null && exB != null && exA.kind != ExKind.CARDIO && exB.kind != ExKind.CARDIO && a.sets > 1 && b.sets > 1 &&
                exA.primary.intersect(exB.primary.toSet()).isEmpty()
            ) {
                m[i] = a.copy(restSeconds = 15, note = listOf(a.note, PAIR).filter { it.isNotBlank() }.joinToString(" "))
                i += 2
            } else i++
        }
        // 4) Una serie menos al más largo  5) recién ahí, menos ejercicios: 5, o 4 y 3 si hay poco tiempo
        val floor = if (cardioDay) 2 else if (minutes <= 25) 3 else if (minutes <= 35) 4 else 5
        while (over()) {
            val idx = m.indices.filter { m[it].sets > 2 }.maxByOrNull { seconds(m[it]) }
            if (idx != null) { m[idx] = m[idx].copy(sets = m[idx].sets - 1); continue }
            if (m.size <= floor) break
            drop(next() ?: break)
        }
        // 6) Último recurso, con muy poco tiempo: menos cardio, sin el cierre de cardio, y por último un ejercicio menos
        while (over()) {
            val k = m.indexOfLast { steady(it) }
            if (k >= 0 && m[k].seconds > 300) { m[k] = m[k].copy(seconds = m[k].seconds - 60); continue }
            if (k >= 0 && !cardioDay && m.size > 1) { drop(k); continue }
            if (m.size <= 1) break
            drop(next() ?: break)
        }
        return Fitted(warm, m, cool)
    }

    private companion object { const val PAIR = "Superserie: pasa directo al siguiente." }
}
