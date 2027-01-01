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

/** Familias de escaleras, en el orden en que conviene mirarlas. */
enum class LadderGroup(val label: String, val about: String) {
    BASE("Base", "Lo que sostiene todo lo demás"),
    SKILL("Habilidades", "Equilibrio y fuerza estática"),
    DETAIL("Complemento", "Zonas que la base deja cortas"),
    POWER("Potencia", "Fuerza rápida, cuando la base ya está"),
}

/** Una escalera de calistenia, del movimiento más accesible al más difícil. [start] dice dónde parte cada nivel. */
data class Ladder(val id: String, val name: String, val about: String, val patterns: Set<Pattern>, val start: List<Int>, val group: LadderGroup, val steps: List<Step>)

/**
 * Calistenia: en lugar de agregar kilos, cambias a una versión más difícil. Ese método es el que usaron los estudios con flexiones progresivas
 * (Kotarsky 2018). El orden de los escalones es una guía práctica, no un resultado de laboratorio: por eso puedes quedarte o volver atrás.
 */
object Calisthenics {
    private fun r(id: String, from: Int, goal: Int) = Step(id, from, goal)
    private fun t(id: String, from: Int, goal: Int) = Step(id, from, goal, true)

    val ladders = listOf(
        Ladder("push", "Flexiones", "Pecho, hombros y tríceps", setOf(Pattern.PUSH), listOf(1, 3, 5), LadderGroup.BASE, listOf(
            r("r-wall-push-ups", 10, 15), r("incline_pushup", 8, 15), r("r-knee-push-ups", 8, 15), r("pushup", 6, 15), r("r-close-grip-push-ups", 6, 12), r("r-diamond-push-ups", 6, 12),
            r("r-decline-push-up", 6, 12), r("r-archer-push-ups", 4, 8), r("r-pseudo-planche-push-ups", 4, 8))),
        Ladder("pull", "Dominadas", "Espalda y bíceps", setOf(Pattern.PULL), listOf(1, 3, 5), LadderGroup.BASE, listOf(
            t("r-dead-hang", 15, 30), r("r-scapular-pull-ups", 6, 10), r("r-inverted-row", 6, 12), r("r-negative-pull-ups", 3, 6), r("r-chin-ups", 3, 8),
            r("r-pull-up", 3, 10), r("r-pause-pull-up", 3, 8), r("r-archer-pull-ups", 3, 6), r("r-muscle-ups", 1, 5))),
        Ladder("dip", "Fondos", "Pecho y tríceps", setOf(Pattern.ARMS), listOf(0, 1, 2), LadderGroup.BASE, listOf(
            r("chair_dips", 6, 12), t("r-triceps-dip-hold-bars", 10, 25), r("r-dips", 4, 10), r("r-straight-bar-dips", 4, 8), r("r-ring-dips", 3, 8))),
        Ladder("leg", "Sentadilla a una pierna", "Cuádriceps y glúteos", setOf(Pattern.SQUAT, Pattern.LUNGE), listOf(1, 2, 4), LadderGroup.BASE, listOf(
            r("chair_squat", 10, 15), r("squat", 10, 20), r("split_squat", 8, 15), r("bulgarian_split", 6, 12), r("r-cossack-squat", 5, 10), r("r-shrimp-squat", 3, 8), r("r-pistol-squat", 3, 8))),
        Ladder("hinge", "Cadena posterior", "Glúteos y femorales", setOf(Pattern.HINGE), listOf(0, 1, 2), LadderGroup.BASE, listOf(
            r("glute_bridge", 12, 20), r("r-single-leg-glute-bridge", 8, 15), r("single_leg_rdl", 8, 15), r("r-nordic-hamstring-curl", 3, 8))),
        Ladder("core", "Abdomen", "Tronco firme", setOf(Pattern.CORE), listOf(0, 2, 4), LadderGroup.BASE, listOf(
            r("dead_bug", 8, 12), t("plank", 20, 45), t("hollow_hold", 15, 40), r("r-lying-leg-raise", 8, 15), r("r-hanging-knee-raise", 6, 12), r("r-hanging-leg-raise", 5, 10), r("r-toes-to-bar", 3, 8))),
        Ladder("handstand", "Parada de manos", "Hombros y equilibrio", setOf(Pattern.OVERHEAD), listOf(0, 1, 2), LadderGroup.SKILL, listOf(
            r("r-bodyweight-overhead-press", 10, 15), r("pike_pushup", 5, 12), t("r-handstand-hold", 10, 40), r("r-handstand-push-ups", 2, 6))),
        Ladder("lsit", "L-sit", "Abdomen y flexores de cadera", emptySet(), listOf(0, 0, 1), LadderGroup.SKILL, listOf(
            t("r-hanging-tuck-hold", 10, 20), t("r-hanging-l-sit", 8, 15), t("r-l-sit", 5, 15), t("r-ring-l-sit", 5, 12))),
        Ladder("lever", "Back y front lever", "Cuerpo horizontal en la barra", emptySet(), listOf(0, 0, 1), LadderGroup.SKILL, listOf(
            t("hollow_hold", 25, 50), t("r-hanging-pike", 5, 15), r("r-dragon-flag", 3, 6), r("r-back-lever", 1, 4), r("r-front-lever", 1, 5))),
        Ladder("planche", "Planche", "Empuje con el cuerpo suspendido", emptySet(), listOf(0, 0, 1), LadderGroup.SKILL, listOf(
            t("r-high-plank", 25, 50), r("r-planche-lean-floor", 5, 10), t("r-crow-pose", 10, 30), r("r-pseudo-planche-push-ups", 5, 10), r("r-planche", 1, 4))),
        Ladder("rings", "Anillas", "Lo mismo, con apoyo inestable", emptySet(), listOf(0, 1, 2), LadderGroup.SKILL, listOf(
            t("r-ring-dead-hang", 15, 40), r("r-ring-row", 8, 15), t("r-ring-support-hold", 10, 30), r("r-ring-push-up", 6, 12), r("r-rings-inverted-row", 6, 12), r("r-ring-dips", 3, 8), r("r-ring-muscle-up", 1, 4))),
        Ladder("row", "Remo", "Espalda media, para equilibrar las flexiones", emptySet(), listOf(0, 0, 1), LadderGroup.DETAIL, listOf(
            r("r-inverted-row", 8, 15), r("r-rings-inverted-row", 6, 12))),
        Ladder("quad", "Cuádriceps", "La parte de adelante del muslo", emptySet(), listOf(0, 0, 1), LadderGroup.DETAIL, listOf(
            t("wall_sit", 20, 60), r("r-reverse-nordic-curl", 5, 10), r("r-sissy-squat", 4, 10))),
        Ladder("calf", "Pantorrillas", "Empuje del tobillo", setOf(Pattern.CALF), listOf(0, 1, 2), LadderGroup.DETAIL, listOf(
            r("calf_raise", 12, 25), r("r-donkey-calf-raise", 12, 20), r("r-single-leg-calf-raise", 8, 15))),
        Ladder("side", "Oblicuos y bandera", "El costado del tronco", emptySet(), listOf(0, 0, 1), LadderGroup.DETAIL, listOf(
            t("side_plank", 20, 45), r("r-supine-windshield-wipers", 6, 12), t("r-side-plank-leg-lift-hold", 15, 30), r("r-human-flag", 1, 3))),
        Ladder("back", "Puente y espalda", "Abrir el pecho y cuidar la postura", emptySet(), listOf(0, 1, 1), LadderGroup.DETAIL, listOf(
            r("superman", 8, 15), t("r-reverse-tabletop-hold", 20, 40), t("r-reverse-plank", 15, 40), r("r-thoracic-bridge", 5, 10))),
        Ladder("clap", "Flexión explosiva", "Empujar rápido", emptySet(), listOf(0, 0, 1), LadderGroup.POWER, listOf(
            r("pushup", 12, 20), r("r-plyo-push-up", 4, 8), r("r-clap-push-ups", 3, 6))),
        Ladder("jump", "Saltos", "Piernas rápidas", emptySet(), listOf(0, 0, 1), LadderGroup.POWER, listOf(
            r("squat", 15, 25), r("jump_squat", 6, 12), r("r-plyo-lunge", 6, 10))),
    )
    fun ladder(id: String): Ladder? = ladders.firstOrNull { it.id == id }
    /** Un ejercicio puede salir en dos escaleras: para tu rutina manda la primera. */
    private val where = ladders.asReversed().flatMap { l -> l.steps.mapIndexed { i, s -> s.id to (l to i) } }.toMap()

    /** Lo que se hace con una barra para colgarse o unas paralelas, sin gimnasio. */
    val barMoves = setOf("r-dead-hang", "r-scapular-pull-ups", "r-inverted-row", "r-negative-pull-ups", "r-chin-ups", "r-pull-up", "r-archer-pull-ups", "r-muscle-ups", "r-neutral-grip-pull-ups",
        "r-close-grip-pull-ups", "r-wide-grip-pull-ups", "r-commando-pull-up", "r-pause-pull-up", "r-flexed-arm-hang", "r-triceps-dip-hold-bars", "r-dips", "r-straight-bar-dips",
        "r-hanging-knee-raise", "r-hanging-leg-raise", "r-toes-to-bar", "r-hanging-tuck-hold", "r-hanging-l-sit", "r-hanging-pike", "r-l-sit", "r-front-lever", "r-back-lever")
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

    /** Lo que se suma al final: un paso de tu meta o, si no tienes, fuerza estática para quien ya domina la base. */
    fun extra(p: Profile, exclude: Collection<String>): Step? {
        Skills.get(p.skillGoal)?.let { g -> g.ladders.mapNotNull { ladder(it) }.firstNotNullOfOrNull { l -> reachable(l, p, current(l, p), exclude) }?.let { return it } }
        return ladder("lsit")!!.let { l -> if (p.level == Level.BEGINNER && l.id !in p.skills) null else reachable(l, p, current(l, p), exclude) }
    }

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

    /** Cambia en tu rutina el ejercicio de esta escalera por el escalón [to]. Si no estaba, la rutina queda igual. */
    fun move(plan: RoutinePlan, l: Ladder, to: Step, p: Profile): RoutinePlan = plan.copy(days = plan.days.map { d ->
        val old = d.main.filter { find(it.exerciseId)?.first?.id == l.id }
        if (old.isEmpty() || d.main.any { it.exerciseId == to.id }) d
        else { val out = old.maxBy { find(it.exerciseId)!!.second }; d.copy(main = d.main.map { pe -> if (pe === out) planned(to, pe.sets, p.copy(level = Level.BEGINNER), if (to.id in CaliTips.sides) "Por cada lado." else "", pe.reason) else pe }) }
    })

    /** Ubica tus escalones con una prueba corta. Lo que no probaste (null) no se toca. */
    fun place(push: Int?, pull: Int?, dip: Int?, bulgarian: Int?, plank: Int?, hang: Int?): Map<String, Int> {
        fun of(v: Int, vararg cuts: Int) = cuts.count { v >= it }
        return buildMap {
            push?.let { put("push", 1 + of(it, 1, 6, 16, 20, 30)); put("handstand", of(it, 15)) }
            val low = hang?.let { of(it, 15, 30, 45) }
            if (pull != null && pull > 0) put("pull", 3 + of(pull, 3, 8, 12)) else if (low != null) put("pull", low)
            dip?.let { put("dip", of(it, 1, 4, 12)) }
            bulgarian?.let { put("leg", 1 + of(it, 1, 8, 15)) }
            plank?.let { put("core", of(it, 20, 45, 90)) }
        }
    }
}
