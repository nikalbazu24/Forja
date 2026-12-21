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
 * Un proveedor conversacional local podrá proponer rutinas mediante esta interfaz.
 */
interface RoutineEngine {
    suspend fun generate(profile: Profile): RoutinePlan
    suspend fun evolve(plan: RoutinePlan, profile: Profile, recent: List<SessionEntry>): Pair<RoutinePlan, List<String>>
}

class LocalRoutineEngine : RoutineEngine {

    private data class DayTemplate(val title: String, val focus: String, val slots: List<Pattern>, val cardioMinutes: Int = 0)

    override suspend fun generate(profile: Profile): RoutinePlan {
        val safety = SafetyEngine.assessProfile(profile)
        if (safety.level != SafetyLevel.NONE) return reviewPlan(profile, safety.message)
        val pool = ExerciseLibrary.available(profile)
        val chosenDays = profile.trainingDays.filter { it in 1..7 }.distinct().sorted()
        if (chosenDays.isEmpty() || chosenDays.size > 6) return reviewPlan(profile, "Revisa tus días disponibles para entrenar.")
        val days = chosenDays.size
        val secondary = profile.allGoals.drop(1)
        val wantsCardio = secondary.any { it == Goal.LOSE_WEIGHT || it == Goal.ENDURANCE }
        val templates = templatesFor(profile.goal, days).map { t ->
            if (wantsCardio && t.cardioMinutes == 0) t.copy(cardioMinutes = 10) else t
        }
        val weekdays = chosenDays
        val dose = doseFor(profile)
        val notes = mutableListOf<String>()

        val plannedDays = templates.mapIndexed { i, t ->
            val main = mutableListOf<PlannedExercise>()
            t.slots.forEachIndexed { slotIndex, pattern ->
                pick(pool, pattern, profile.level, seed = i * 7 + slotIndex, exclude = main.map { it.exerciseId })?.let { ex ->
                    main += planFor(ex, dose, profile)
                }
            }
            if (t.cardioMinutes > 0) {
                pick(pool, Pattern.CARDIO, profile.level, seed = i, exclude = main.map { it.exerciseId })?.let { ex ->
                    main += PlannedExercise(ex.id, sets = 1, seconds = t.cardioMinutes * 60, restSeconds = 0,
                        note = "Ritmo en que puedas hablar, pero no cantar.")
                }
            }
            val warm = listOfNotNull(
                pool.firstOrNull { it.id == "hip_circles" }?.let { PlannedExercise(it.id, 1, seconds = if (profile.age >= 50) 300 else 180, restSeconds = 0) },
                pool.firstOrNull { it.id == "high_knees_march" }?.let { PlannedExercise(it.id, 1, seconds = 120, restSeconds = 0, note = "Suave, solo para calentar.") },
            )
            val cool = listOfNotNull(
                pool.firstOrNull { it.id == "hamstring_stretch" }?.let { PlannedExercise(it.id, 1, seconds = 150, restSeconds = 0) },
                pool.firstOrNull { it.id == (if (i % 2 == 0) "chest_stretch" else "cat_cow") }?.let { PlannedExercise(it.id, 1, seconds = 90, restSeconds = 0) },
            )
            val fitted = fitToTime(main, warm, cool, profile.minutesPerSession)
            RoutineDay(
                title = t.title,
                focus = t.focus,
                weekday = weekdays.getOrElse(i) { i + 1 },
                warmup = warm,
                main = fitted,
                cooldown = cool,
                estimatedMinutes = estimate(warm + fitted + cool),
            )
        }

        if (profile.sleepHours < 6f) notes += "Tu descanso habitual es limitado: prioriza la recuperación y no aumentes la exigencia si estás fatigado."
        if (secondary.isNotEmpty()) notes += "Objetivo principal: ${profile.goal.label}; objetivos adicionales: ${secondary.joinToString { it.label }}."
        notes += "Prioriza la técnica y una intensidad cómoda. El descanso no necesita compensarse."
        notes += "Siempre: si aparece dolor nuevo, mareo u otro síntoma, detén el ejercicio. Ante síntomas graves, busca atención urgente."
        val proposal = RoutinePlan(
            name = "${profile.allGoals.joinToString(" + ") { it.label }} · ${days} días",
            goal = profile.goal,
            days = plannedDays,
            notes = notes,
        )
        return if (RoutineValidator.errors(proposal, profile).isEmpty()) proposal
        else reviewPlan(profile, "No se encontró una combinación válida con tus días, tiempo y equipamiento. Revisa el perfil antes de intentarlo nuevamente.")
    }

    override suspend fun evolve(plan: RoutinePlan, profile: Profile, recent: List<SessionEntry>): Pair<RoutinePlan, List<String>> {
        val safety = SafetyEngine.assessProfile(profile)
        if (safety.level != SafetyLevel.NONE) return plan to listOf(safety.message)
        val daysLogged = recent.filter { it.type == "ROUTINE" }.map { it.epochDay }.distinct().size
        if (daysLogged < 2) return plan to listOf("Aún no hay dos días distintos de rutina registrados. Mantén el plan.")
        val effort = recent.filter { it.type == "ROUTINE" }.map { it.effort }
        if (effort.any { it >= 9 }) return plan to listOf(
            "Hay entrenamientos registrados con esfuerzo muy elevado. Revisa tu descanso y considera reducir dificultad; no aumentaremos la exigencia."
        )
        return plan to listOf(
            "Hay ${daysLogged} días registrados, pero la app todavía no cuenta con datos comparables por ejercicio y serie.",
            "No se aumentarán repeticiones, series, duración ni carga a partir de un promedio general."
        )
    }

    private fun reviewPlan(profile: Profile, message: String) =
        RoutinePlan("Rutina pendiente de revisión", profile.goal, emptyList(), listOf(message))

    // ───────── reglas internas ─────────

    private data class Dose(val sets: Int, val reps: Int, val holdSeconds: Int, val rest: Int)

    private fun doseFor(p: Profile): Dose {
        fun base(g: Goal) = when (g) {
            Goal.MUSCLE -> Dose(4, 10, 40, 90)
            Goal.TONE -> Dose(3, 12, 35, 60)
            Goal.LOSE_WEIGHT -> Dose(2, 10, 30, 90)
            Goal.ENDURANCE -> Dose(3, 18, 40, 30)
            Goal.HEALTH -> Dose(2, 12, 30, 60)
        }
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
        val circuit = DayTemplate("Circuito general", "Fuerza en circuito + cardio", listOf(Pattern.SQUAT, Pattern.PUSH, Pattern.CARDIO, Pattern.PULL, Pattern.CORE), cardioMinutes = 10)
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

    private fun estimate(list: List<PlannedExercise>): Int = kotlin.math.ceil(list.sumOf { seconds(it) } / 60.0).toInt().coerceAtLeast(1)

    private fun fitToTime(main: List<PlannedExercise>, warm: List<PlannedExercise>, cool: List<PlannedExercise>, minutes: Int): List<PlannedExercise> {
        val m = main.toMutableList()
        val budget = minutes.coerceIn(15, 180)
        while (m.isNotEmpty() && estimate(warm + m + cool) > budget + 5) {
            val idx = m.indices.filter { m[it].sets > 1 }.maxByOrNull { seconds(m[it]) }
            if (idx != null) {
                m[idx] = m[idx].copy(sets = m[idx].sets - 1)
            } else {
                val timed = m.indices.filter { m[it].seconds > 120 }.maxByOrNull { m[it].seconds }
                if (timed != null) m[timed] = m[timed].copy(seconds = (m[timed].seconds - 60).coerceAtLeast(120))
                else if (m.size > 1) m.removeAt(m.lastIndex)
                else break
            }
        }
        return m
    }
}
