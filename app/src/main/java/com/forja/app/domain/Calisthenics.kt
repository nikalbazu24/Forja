package com.forja.app.domain

import com.forja.app.data.Equipment
import com.forja.app.data.Exercise
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.Level
import com.forja.app.data.Pattern
import com.forja.app.data.PlannedExercise
import com.forja.app.data.Profile
import com.forja.app.data.RoutinePlan

/** Un escalón: cuando completas [goal] repeticiones (o segundos) en todas las series, pasas al siguiente. */
data class Step(val id: String, val from: Int, val goal: Int, val timed: Boolean = false) {
    val exercise: Exercise? get() = ExerciseLibrary.get(id)
    fun goalText(sets: Int = 3) = if (timed) "$sets × $goal segundos" else "$sets × $goal"
}

/** Una escalera de calistenia, del movimiento más accesible al más difícil. [start] dice dónde parte cada nivel. */
data class Ladder(val id: String, val name: String, val about: String, val patterns: Set<Pattern>, val start: List<Int>, val steps: List<Step>)

/**
 * Calistenia: en lugar de agregar kilos, cambias a una versión más difícil. Ese método es el que usaron los estudios con flexiones progresivas
 * (Kotarsky 2018). El orden de los escalones es una guía práctica, no un resultado de laboratorio: por eso puedes quedarte o volver atrás.
 */
object Calisthenics {
    private fun r(id: String, from: Int, goal: Int) = Step(id, from, goal)
    private fun t(id: String, from: Int, goal: Int) = Step(id, from, goal, true)

    val ladders = listOf(
        Ladder("push", "Flexiones", "Pecho, hombros y tríceps", setOf(Pattern.PUSH), listOf(1, 3, 5), listOf(
            r("r-wall-push-ups", 10, 15), r("incline_pushup", 8, 15), r("r-knee-push-ups", 8, 15), r("pushup", 6, 15), r("r-diamond-push-ups", 6, 12),
            r("r-decline-push-up", 6, 12), r("r-archer-push-ups", 4, 8), r("r-pseudo-planche-push-ups", 4, 8))),
        Ladder("pull", "Dominadas", "Espalda y bíceps", setOf(Pattern.PULL), listOf(1, 3, 5), listOf(
            t("r-dead-hang", 15, 30), r("r-scapular-pull-ups", 6, 10), r("r-inverted-row", 6, 12), r("r-negative-pull-ups", 3, 6), r("r-chin-ups", 3, 8),
            r("r-pull-up", 3, 10), r("r-archer-pull-ups", 3, 6), r("r-muscle-ups", 1, 5))),
        Ladder("dip", "Fondos", "Pecho y tríceps", setOf(Pattern.ARMS), listOf(0, 1, 2), listOf(
            r("chair_dips", 6, 12), t("r-triceps-dip-hold-bars", 10, 25), r("r-dips", 4, 10), r("r-straight-bar-dips", 4, 8), r("r-ring-dips", 3, 8))),
        Ladder("leg", "Sentadilla a una pierna", "Cuádriceps y glúteos", setOf(Pattern.SQUAT, Pattern.LUNGE), listOf(1, 2, 4), listOf(
            r("chair_squat", 10, 15), r("squat", 10, 20), r("split_squat", 8, 15), r("bulgarian_split", 6, 12), r("r-cossack-squat", 5, 10), r("r-shrimp-squat", 3, 8), r("r-pistol-squat", 3, 8))),
        Ladder("hinge", "Cadena posterior", "Glúteos y femorales", setOf(Pattern.HINGE), listOf(0, 1, 2), listOf(
            r("glute_bridge", 12, 20), r("r-single-leg-glute-bridge", 8, 15), r("single_leg_rdl", 8, 15), r("r-nordic-hamstring-curl", 3, 8))),
        Ladder("handstand", "Parada de manos", "Hombros y equilibrio", setOf(Pattern.OVERHEAD), listOf(0, 1, 2), listOf(
            r("r-bodyweight-overhead-press", 10, 15), r("pike_pushup", 5, 12), t("r-handstand-hold", 10, 40), r("r-handstand-push-ups", 2, 6))),
        Ladder("core", "Abdomen", "Tronco firme", setOf(Pattern.CORE), listOf(0, 2, 4), listOf(
            r("dead_bug", 8, 12), t("plank", 20, 45), t("hollow_hold", 15, 40), r("r-lying-leg-raise", 8, 15), r("r-hanging-knee-raise", 6, 12), r("r-hanging-leg-raise", 5, 10), r("r-toes-to-bar", 3, 8))),
        Ladder("static", "Fuerza estática", "L-sit y front lever", emptySet(), listOf(0, 0, 1), listOf(
            t("r-hanging-tuck-hold", 10, 20), t("r-hanging-l-sit", 8, 15), t("r-l-sit", 5, 15), r("r-dragon-flag", 3, 6), r("r-front-lever", 1, 5))),
    )
    private val where = ladders.flatMap { l -> l.steps.mapIndexed { i, s -> s.id to (l to i) } }.toMap()

    /** Lo que se hace con una barra para colgarse o unas paralelas, sin gimnasio. */
    val barMoves = setOf("r-dead-hang", "r-scapular-pull-ups", "r-inverted-row", "r-negative-pull-ups", "r-chin-ups", "r-pull-up", "r-archer-pull-ups", "r-muscle-ups", "r-neutral-grip-pull-ups",
        "r-close-grip-pull-ups", "r-wide-grip-pull-ups", "r-commando-pull-up", "r-pause-pull-up", "r-flexed-arm-hang", "r-triceps-dip-hold-bars", "r-dips", "r-straight-bar-dips",
        "r-hanging-knee-raise", "r-hanging-leg-raise", "r-toes-to-bar", "r-hanging-tuck-hold", "r-hanging-l-sit", "r-l-sit", "r-front-lever", "r-back-lever")
    /** Piden un punto de apoyo que una casa no siempre tiene. */
    private val anchored = setOf("r-nordic-hamstring-curl", "r-ring-dips")

    fun find(exerciseId: String): Pair<Ladder, Int>? = where[exerciseId]

    fun canDo(s: Step, p: Profile): Boolean {
        val ex = s.exercise ?: return false
        val gear = ex.equipment == Equipment.NONE || Equipment.GYM in p.equipment || (s.id in barMoves && Equipment.BAR in p.equipment) || (s.id !in anchored && s.id !in barMoves && ex.equipment in p.equipment)
        return gear && ex.avoidIf.none { it in p.conditions } && !(ex.impact && p.noImpact) && !((p.gentleOnly || p.age >= 65) && ex.difficulty >= 3)
    }

    /** En qué escalón vas: el que guardaste o, si no hay, el que calza con tu nivel. */
    fun current(l: Ladder, p: Profile): Int = (p.skills[l.id] ?: l.start[p.level.rank - 1]).coerceIn(0, l.steps.lastIndex)

    /** El mejor escalón disponible para ti, mirando primero el tuyo, después los anteriores y por último el siguiente accesible. */
    private fun reachable(l: Ladder, p: Profile, at: Int, exclude: Collection<String>): Step? =
        (at downTo 0).firstNotNullOfOrNull { i -> l.steps[i].takeIf { it.id !in exclude && canDo(it, p) } }
            ?: (at + 1..l.steps.lastIndex).firstNotNullOfOrNull { i -> l.steps[i].takeIf { it.id !in exclude && canDo(it, p) && (it.exercise?.difficulty ?: 3) <= p.level.rank } }

    fun pick(p: Profile, pattern: Pattern, exclude: Collection<String>): Step? = ladders.firstOrNull { pattern in it.patterns }?.let { reachable(it, p, current(it, p), exclude) }

    /** Un intento de fuerza estática para quien ya domina la base. */
    fun static(p: Profile, exclude: Collection<String>): Step? = ladders.first { it.id == "static" }.let { l -> if (p.level == Level.BEGINNER && l.id !in p.skills) null else reachable(l, p, current(l, p), exclude) }

    fun planned(s: Step, sets: Int, p: Profile, note: String, reason: String): PlannedExercise {
        val mid = (s.from + s.goal) / 2; val hard = (s.exercise?.difficulty ?: 1) >= 3
        val rest = if (hard || s.goal <= 8) 120 else 90
        return PlannedExercise(s.id, sets, reps = if (s.timed) 0 else if (p.level == Level.BEGINNER) s.from else mid, seconds = if (s.timed) (if (p.level == Level.BEGINNER) s.from else mid) else 0, restSeconds = rest, note = note, reason = reason)
    }

    /** El escalón que sigue, si puedes hacerlo con lo que tienes. */
    fun next(exerciseId: String, p: Profile): Step? = find(exerciseId)?.let { (l, i) -> (i + 1..l.steps.lastIndex).firstNotNullOfOrNull { k -> l.steps[k].takeIf { canDo(it, p) } } }

    /** Guarda en tu perfil los escalones de una rutina aprobada, para que la próxima parta desde ahí. */
    fun remember(plan: RoutinePlan, p: Profile): Profile {
        if (p.style == com.forja.app.data.Style.CLASSIC) return p
        val best = plan.days.flatMap { it.main }.mapNotNull { find(it.exerciseId) }.groupBy({ it.first.id }, { it.second }).mapValues { it.value.max() }
        return if (best.isEmpty()) p else p.copy(skills = p.skills + best)
    }
}
