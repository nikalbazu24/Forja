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
    suspend fun evolve(plan: RoutinePlan, profile: Profile, recent: List<SessionEntry>): Pair<RoutinePlan, List<String>>
}

class LocalRoutineEngine : RoutineEngine {

    private data class DayTemplate(val title: String, val focus: String, val slots: List<Pattern>, val cardioMinutes: Int = 0)

    override suspend fun generate(profile: Profile): RoutinePlan {
        val pool = ExerciseLibrary.available(profile)
        val gymDays = profile.gymDays.ifEmpty { if (profile.sportPlans.isEmpty()) scheduleDays(profile, profile.daysPerWeek.coerceIn(2, 6)) else emptyList() }
        val count = gymDays.size.coerceAtMost(6)
        val secondary = profile.allGoals.drop(1)
        val wantsCardio = secondary.any { it == Goal.LOSE_WEIGHT || it == Goal.ENDURANCE }
        val templates = if (count == 0) emptyList() else templatesFor(profile.goal, count.coerceAtLeast(2)).take(count).map { t ->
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
                pick(pool, pattern, profile.level, seed = i * 7 + slotIndex, exclude = main.map { it.exerciseId })?.let { ex ->
                    main += planFor(ex, dose, profile)
                }
            }
            if (t.cardioMinutes > 0) {
                pick(pool, Pattern.CARDIO, profile.level, seed = i, exclude = emptyList())?.let { ex ->
                    main += PlannedExercise(ex.id, sets = 1, seconds = t.cardioMinutes * 60, restSeconds = 0,
                        note = "Ritmo en que puedas hablar, pero no cantar.")
                }
            }
            val warm = listOfNotNull(
                ExerciseLibrary.get("hip_circles")?.let { PlannedExercise(it.id, 1, seconds = if (profile.age >= 50) 300 else 180, restSeconds = 0) },
                pool.firstOrNull { it.id == "high_knees_march" }?.let { PlannedExercise(it.id, 1, seconds = 120, restSeconds = 0, note = "Suave, solo para calentar.") },
            )
            val cool = listOfNotNull(
                ExerciseLibrary.get("hamstring_stretch")?.let { PlannedExercise(it.id, 1, seconds = 150, restSeconds = 0) },
                ExerciseLibrary.get(if (i % 2 == 0) "chest_stretch" else "cat_cow")?.let { PlannedExercise(it.id, 1, seconds = 90, restSeconds = 0) },
            )
            val fitted = fitToTime(main, warm, cool, profile.minutesPerSession)
            RoutineDay(
                title = t.title, focus = t.focus, weekday = weekday,
                warmup = warm, main = fitted, cooldown = cool,
                estimatedMinutes = estimate(warm + fitted + cool),
                why = whyFor(t, weekday, profile, legScore(t)),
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
        if (profile.bmi() >= 30f) notes += "Partimos con cardio de bajo impacto y fuerza: es la combinación más efectiva y segura."
        if (profile.sportPlans.isNotEmpty()) notes += "Tus días de deporte reemplazan al gimnasio. Antes del partido, calienta 10 minutos; después, estira."
        val consecutive = allDays.zipWithNext().count { (a, b) -> b.weekday - a.weekday == 1 }
        if (allDays.size >= 5 && consecutive >= 4) notes += "Tienes muchos días seguidos: si sientes las piernas cargadas, cambia un día por descanso activo."
        if (profile.allGoals.size > 1) notes += "Combinamos tus objetivos: la base es «${profile.goal.label}» y sumamos lo necesario para ${secondary.joinToString(" y ") { "«" + it.label.lowercase() + "»" }}."
        profile.allGoals.forEach { g -> when (g) {
            Goal.LOSE_WEIGHT -> notes += "Bajar de peso depende más de la alimentación que del ejercicio: marca tus días sin chatarra."
            Goal.MUSCLE -> notes += "Para ganar músculo: proteína en cada comida y 7–9 horas de sueño."
            Goal.TONE -> notes += "Tonificar = ganar algo de músculo y bajar algo de grasa: fuerza constante y comida sana."
            Goal.ENDURANCE -> notes += "Sube el tiempo de cardio de a poco: no más de un 10% por semana."
            Goal.HEALTH -> notes += "La constancia vale más que la intensidad: 3 días por semana ya cambian tu salud."
        } }
        notes += "Siempre: si sientes dolor agudo, mareo, dolor en el pecho o falta de aire anormal, detente y consulta."

        val summary = buildString {
            val strength = gymPlanned.count { it.main.any { pe -> ExerciseLibrary.get(pe.exerciseId)?.kind != ExKind.CARDIO } }
            append("Fuerza $strength ${if (strength == 1) "vez" else "veces"} por semana")
            if (profile.goal == Goal.MUSCLE || Goal.MUSCLE in secondary) append(" para ganar músculo")
            if (gymPlanned.any { it.title.startsWith("Cardio") || it.title.contains("Fondo") } || wantsCardio) append(", cardio para quemar grasa y mejorar tu resistencia")
            if (profile.sportPlans.isNotEmpty()) {
                append(", y ${profile.sportPlans.joinToString(" y ") { it.sport.label.lowercase() }} como parte del plan")
                if (legSports) append(": las piernas van lejos de esos días para que llegues fresco")
            }
            append(".")
        }

        return RoutinePlan(
            name = "${profile.allGoals.joinToString(" + ") { it.label }} · ${allDays.size} días",
            goal = profile.goal,
            days = allDays,
            notes = notes,
            summary = summary,
        )
    }

    private fun whyFor(t: DayTemplate, weekday: Int, p: Profile, legs: Int): String {
        val yesterday = p.sportOn(if (weekday == 1) 7 else weekday - 1)
        val tomorrow = p.sportOn(if (weekday == 7) 1 else weekday + 1)
        return when {
            t.cardioMinutes >= 20 && t.slots.size <= 1 -> "Cardio para el corazón y quemar grasa, sin cargar las articulaciones."
            yesterday != null && yesterday.sport.legHeavy && legs <= 1 -> "Después de ${yesterday.sport.label.lowercase()}: descansan las piernas y trabajas el tren superior."
            tomorrow != null && tomorrow.sport.legHeavy && legs <= 1 -> "Antes de ${tomorrow.sport.label.lowercase()}: sesión que no cansa las piernas."
            legs >= 3 && p.sportPlans.any { it.sport.legHeavy } -> "Piernas lejos de tu deporte, para que llegues fresco y rindas más."
            t.title.startsWith("Circuito") -> "Circuito: fuerza y cardio juntos, quemas más en menos tiempo."
            t.title.startsWith("Core") -> "Abdomen y espalda fuertes protegen tu columna y mejoran tu postura."
            t.title.startsWith("Cuerpo completo") -> "Todo el cuerpo en una sesión: lo más eficiente con pocos días."
            legs >= 3 -> "Piernas y glúteos: los músculos más grandes, los que más energía gastan."
            else -> "Pecho, espalda y brazos: fuerza para el día a día y buena postura."
        }
    }

    override suspend fun evolve(plan: RoutinePlan, profile: Profile, recent: List<SessionEntry>): Pair<RoutinePlan, List<String>> {
        val reasons = mutableListOf<String>()
        val routineSessions = recent.filter { it.type == "ROUTINE" }
        if (routineSessions.size < 2) {
            reasons += "Aún no hay suficientes entrenamientos registrados (mínimo 2) para evolucionar la rutina con seguridad."
            return plan to reasons
        }
        val avgEffort = routineSessions.map { it.effort }.average()
        val factor = when {
            avgEffort >= 9 -> { reasons += "Tus entrenamientos se sintieron muy duros (esfuerzo ${"%.1f".format(avgEffort)}/10). Mantenemos la carga y bajamos un poco las repeticiones."; -1 }
            avgEffort <= 6 -> { reasons += "Te estás sintiendo cómodo (esfuerzo ${"%.1f".format(avgEffort)}/10). Subimos la exigencia."; 1 }
            else -> { reasons += "Esfuerzo adecuado (${"%.1f".format(avgEffort)}/10). Progresión pequeña."; 0 }
        }
        if (profile.sleepHours < 6f && factor > 0) reasons += "Como duermes poco, la subida es más suave."

        val days = plan.days.map { d ->
            d.copy(main = d.main.map { pe ->
                val ex = ExerciseLibrary.get(pe.exerciseId)
                when {
                    ex == null -> pe
                    ex.kind == ExKind.CARDIO -> pe.copy(seconds = (pe.seconds * (1.0 + 0.08 * (factor + 1))).toInt().coerceAtMost(60 * 60))
                    ex.timed -> pe.copy(seconds = (pe.seconds + 5 * (factor + 1)).coerceIn(15, 120))
                    factor < 0 -> pe.copy(reps = (pe.reps - 2).coerceAtLeast(6))
                    factor > 0 && pe.reps >= 15 && pe.sets < 4 -> pe.copy(sets = pe.sets + 1, reps = 10)
                    factor > 0 -> pe.copy(reps = pe.reps + 2)
                    else -> pe.copy(reps = pe.reps + 1)
                }
            })
        }
        reasons += "Cuando una repetición se haga fácil con buena técnica, pasa a la versión \"más difícil\" del ejercicio."
        return plan.copy(days = days.map { if (it.sport != null) it else it.copy(estimatedMinutes = estimate(it.warmup + it.main + it.cooldown)) }, week = plan.week + 1) to reasons
    }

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

    private fun planFor(ex: Exercise, d: Dose, p: Profile): PlannedExercise = when {
        ex.kind == ExKind.CARDIO -> PlannedExercise(ex.id, sets = d.sets, seconds = if (p.level == Level.BEGINNER) 30 else 40, restSeconds = d.rest)
        ex.timed -> PlannedExercise(ex.id, sets = d.sets, seconds = d.holdSeconds, restSeconds = d.rest)
        else -> PlannedExercise(ex.id, sets = d.sets, reps = d.reps, restSeconds = d.rest,
            note = if (ex.id in setOf("split_squat", "db_row", "side_plank")) "Por cada lado." else "")
    }

    private fun pick(pool: List<Exercise>, pattern: Pattern, level: Level, seed: Int, exclude: List<String>): Exercise? {
        val candidates = pool.filter { it.pattern == pattern && it.id !in exclude && it.difficulty <= level.rank + 1 }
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
            return pick(pool, fallback, level, seed, exclude)
        }
        return candidates[seed % candidates.size]
    }

    private fun templatesFor(goal: Goal, days: Int): List<DayTemplate> {
        val fullA = DayTemplate("Cuerpo completo A", "Piernas, empuje, tirón y core", listOf(Pattern.SQUAT, Pattern.PUSH, Pattern.PULL, Pattern.HINGE, Pattern.CORE))
        val fullB = DayTemplate("Cuerpo completo B", "Zancada, tirón, empuje y core", listOf(Pattern.LUNGE, Pattern.PULL, Pattern.PUSH, Pattern.CALF, Pattern.CORE))
        val fullC = DayTemplate("Cuerpo completo C", "Bisagra, empuje, brazos y core", listOf(Pattern.HINGE, Pattern.PUSH, Pattern.PULL, Pattern.ARMS, Pattern.CORE))
        val lower = DayTemplate("Tren inferior", "Piernas y glúteos", listOf(Pattern.SQUAT, Pattern.HINGE, Pattern.LUNGE, Pattern.CALF, Pattern.CORE))
        val upper = DayTemplate("Tren superior", "Pecho, espalda, hombros y brazos", listOf(Pattern.PUSH, Pattern.PULL, Pattern.OVERHEAD, Pattern.PULL, Pattern.ARMS))
        val push = DayTemplate("Empuje", "Pecho, hombros y tríceps", listOf(Pattern.PUSH, Pattern.OVERHEAD, Pattern.PUSH, Pattern.ARMS, Pattern.CORE))
        val pull = DayTemplate("Tirón", "Espalda y bíceps", listOf(Pattern.PULL, Pattern.PULL, Pattern.ARMS, Pattern.CORE, Pattern.CORE))
        val cardio = DayTemplate("Cardio", "Corazón y resistencia", listOf(Pattern.CORE), cardioMinutes = 25)
        val circuit = DayTemplate("Circuito quema-grasa", "Fuerza en circuito + cardio", listOf(Pattern.SQUAT, Pattern.PUSH, Pattern.CARDIO, Pattern.PULL, Pattern.CORE), cardioMinutes = 10)
        val core = DayTemplate("Core y movilidad", "Abdomen, espalda y flexibilidad", listOf(Pattern.CORE, Pattern.CORE, Pattern.CORE, Pattern.MOBILITY))

        val list = when (goal) {
            Goal.LOSE_WEIGHT -> listOf(fullA, cardio, circuit, fullB, cardio, core)
            Goal.TONE -> listOf(lower, upper, core.copy(slots = listOf(Pattern.CORE, Pattern.CORE, Pattern.SQUAT, Pattern.PUSH)), lower, upper, cardio)
            Goal.MUSCLE -> if (days <= 3) listOf(fullA, fullB, fullC) else listOf(upper, lower, push, pull, lower, upper)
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

    private fun fitToTime(main: List<PlannedExercise>, warm: List<PlannedExercise>, cool: List<PlannedExercise>, minutes: Int): List<PlannedExercise> {
        val m = main.toMutableList()
        while (m.size > 2 && estimate(warm + m + cool) > minutes + 5) {
            // Primero se reduce una serie al ejercicio más largo; si no se puede, se quita el último de fuerza
            val idx = m.indices.filter { m[it].sets > 2 }.maxByOrNull { seconds(m[it]) }
            if (idx != null) m[idx] = m[idx].copy(sets = m[idx].sets - 1) else m.removeAt(m.lastIndex - if (m.last().sets == 1) 1 else 0)
        }
        return m
    }
}
