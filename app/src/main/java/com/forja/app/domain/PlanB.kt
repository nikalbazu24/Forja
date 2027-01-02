package com.forja.app.domain

import com.forja.app.data.Equipment
import com.forja.app.data.ExKind
import com.forja.app.data.Exercise
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.PlannedExercise
import com.forja.app.data.Profile
import com.forja.app.data.RoutineDay
import kotlinx.serialization.Serializable

/** Lo que tienes en casa para entrenar. */
@Serializable
enum class Gear(val label: String, val sub: String) {
    DUMBBELLS("Mancuernas", "Peso de cada una"),
    KETTLEBELL("Pesa rusa", "Sirve como una mancuerna"),
    BAND("Banda elástica", "Sirve para tirar y empujar"),
    CHAIR("Silla firme", "Siempre apoyada en la pared"),
    BACKPACK("Mochila", "Con libros reemplaza un peso"),
    STEP("Escalón o cajón", "Para subir y bajar"),
    ROPE("Cuerda para saltar", "Para el cardio"),
    MAT("Colchoneta", "Para el suelo"),
    OTHER("Otra cosa", "Forja aún no la usa"),
}

@Serializable
data class GearItem(val gear: Gear, val kg: Float = 0f, val name: String = "") {
    val title: String get() = when {
        gear == Gear.OTHER && name.isNotBlank() -> name
        (gear == Gear.DUMBBELLS || gear == Gear.KETTLEBELL) && kg > 0f -> "${gear.label} de ${MeasureRules.fmt(kg)} kg"
        else -> gear.label
    }
    /** Pesa lo suficiente como para reemplazar una mancuerna. */
    val load: Boolean get() = gear == Gear.DUMBBELLS || gear == Gear.KETTLEBELL || gear == Gear.BACKPACK
}

/** Salir a moverse en vez de la rutina. */
@Serializable
enum class Outing(val label: String, val verb: String, val cue: String, val exerciseId: String) {
    JOG("Trote", "Trota suave", "Que puedas conversar", "jog"),
    WALK("Caminata", "Camina rápido", "Con los brazos sueltos", "brisk_walk"),
    BIKE("Bicicleta", "Pedalea parejo", "Sin quedar sin aire", "bike"),
}

@Serializable
data class OutingPlan(val kind: Outing, val minutes: Int)

/** Cómo quedaba un día antes del cambio, para poder deshacerlo. */
@Serializable
data class DayUndo(val epochDay: Long, val swappedRest: Boolean = false, val swappedTraining: Boolean = false, val routineOverride: Int = -1)

/** El cambio de hoy: moverlo, hacerlo en casa o salir. Vive solo en el teléfono. */
@Serializable
data class PlanB(
    val day: Long,
    val kind: String,                 // MOVE · HOME · OUT
    val index: Int = -1,              // día de rutina que tocaba hoy
    val reason: String = "",
    val target: Long = -1,            // a qué día se movió
    val home: RoutineDay? = null,
    val withGear: Boolean = false,
    val outing: OutingPlan? = null,
    val undo: List<DayUndo> = emptyList(),
    val second: com.forja.app.domain.ai.Way? = null,   // la segunda opción que elegiste para hoy
) {
    companion object { const val MOVE = "MOVE"; const val HOME = "HOME"; const val OUT = "OUT" }
}

/** Un tramo de la salida. */
data class OutingStretch(val title: String, val sub: String, val minutes: Int)

/** Un ejercicio de la rutina en casa y qué cambió respecto del gimnasio. */
data class HomeLine(val pe: PlannedExercise, val name: String, val change: String)

object PlanBRules {
    val reasons = listOf("Trabajo", "Cansancio", "Me siento mal", "Familia", "Otro")
    val homeMinutes = listOf(15, 25, 40)

    // ───────────── En casa ─────────────

    /** Ejercicios que piden un mueble o un implemento que no todos tienen. */
    internal val needs = mapOf(
        "chair_dips" to Gear.CHAIR, "bulgarian_split" to Gear.CHAIR, "step_up" to Gear.STEP, "jump_rope" to Gear.ROPE,
    )

    internal fun equipment(gear: List<GearItem>): Set<Equipment> = buildSet {
        add(Equipment.NONE)
        if (gear.any { it.load }) add(Equipment.DUMBBELLS)
        if (gear.any { it.gear == Gear.BAND }) add(Equipment.BANDS)
    }

    /** Lo que se puede hacer en casa con lo que hay, sin chocar con tus lesiones ni tu salud. */
    fun homePool(p: Profile, injuries: List<Injury>, gear: List<GearItem>): List<Exercise> {
        val has = gear.map { it.gear }.toSet()
        return ExerciseLibrary.available(p.copy(equipment = equipment(gear))).filter { ex ->
            InjuryRules.conflicts(ex, injuries) == null && needs[ex.id]?.let { it in has } != false
        }
    }

    private fun using(ex: Exercise, gear: List<GearItem>): String = when (ex.equipment) {
        Equipment.DUMBBELLS -> {
            val l = gear.firstOrNull { it.gear == Gear.DUMBBELLS } ?: gear.firstOrNull { it.gear == Gear.KETTLEBELL } ?: gear.firstOrNull { it.load }
            if (l == null) "" else when (l.gear) {
                Gear.DUMBBELLS -> if (l.kg > 0f) "con tus mancuernas de ${MeasureRules.fmt(l.kg)} kg" else "con mancuernas"
                Gear.KETTLEBELL -> "con la pesa rusa"
                Gear.BACKPACK -> "con la mochila cargada con libros"
                else -> ""
            }
        }
        Equipment.BANDS -> "con la banda"
        else -> when (needs[ex.id]) { Gear.CHAIR -> "con la silla contra la pared"; Gear.STEP -> "en el escalón"; Gear.ROPE -> "con la cuerda"; else -> "" }
    }

    private fun converted(pe: PlannedExercise, alt: Exercise, note: String) = pe.copy(
        exerciseId = alt.id,
        reps = if (alt.timed) 0 else pe.reps.takeIf { it > 0 } ?: 12,
        seconds = if (alt.timed) pe.seconds.takeIf { it > 0 } ?: 30 else 0,
        note = note,
    )

    /** El mejor reemplazo en casa: mismo movimiento, luego mismos músculos. Con implementos, prefiere usarlos. */
    private fun replacement(ex: Exercise, pool: List<Exercise>, used: Set<String>, gear: List<GearItem>): Exercise? {
        val free = pool.filter { it.id !in used && it.kind == ex.kind }
        val loaded = gear.isNotEmpty()
        fun rank(l: List<Exercise>) = l.sortedWith(compareBy<Exercise>({ if (loaded && it.equipment != Equipment.NONE) 0 else 1 }, { kotlin.math.abs(it.difficulty - ex.difficulty) }))
        return rank(free.filter { it.pattern == ex.pattern }).firstOrNull()
            ?: rank(free.filter { e -> e.primary.any { it in ex.primary } }).firstOrNull()
    }

    /**
     * La rutina de hoy, pero en casa. [day] ya viene ajustado por lesiones y clases.
     * 15 minutos: 4 ejercicios de 2 series. 25: 5 de hasta 3. 40: 7 con sus series.
     */
    fun homeDay(day: RoutineDay, p: Profile, injuries: List<Injury>, gear: List<GearItem>, minutes: Int): RoutineDay {
        val pool = homePool(p, injuries, gear)
        val ok = pool.map { it.id }.toSet()
        val used = mutableSetOf<String>()
        fun swap(pe: PlannedExercise): PlannedExercise? {
            val ex = ExerciseLibrary.get(pe.exerciseId) ?: return null
            if (ex.id in ok && ex.id !in used) {
                used += ex.id
                val w = using(ex, gear)
                return pe.copy(note = if (w.isNotBlank()) w.replaceFirstChar { it.uppercase() } else pe.note.ifBlank { "Igual que en el gimnasio" })
            }
            val alt = replacement(ex, pool, used, gear) ?: return null
            used += alt.id
            val w = using(alt, gear)
            return converted(pe, alt, "En vez de ${ex.name.lowercase()}" + if (w.isNotBlank()) ", $w" else "")
        }
        val count = when { minutes <= 15 -> 4; minutes <= 25 -> 5; else -> 7 }
        val maxSets = when { minutes <= 15 -> 2; minutes <= 25 -> 3; else -> 5 }
        val main = day.main.mapNotNull { swap(it) }.toMutableList()
        // Si en casa quedan menos, se suman ejercicios para los mismos músculos.
        if (main.size < count) {
            val muscles = day.main.flatMap { ExerciseLibrary.get(it.exerciseId)?.primary.orEmpty() }.toSet()
            pool.filter { it.id !in used && (it.kind == ExKind.STRENGTH || it.kind == ExKind.CORE) && it.primary.any { m -> m in muscles } }
                .sortedBy { if (gear.isNotEmpty() && it.equipment != Equipment.NONE) 0 else 1 }
                .take(count - main.size).forEach { ex ->
                    used += ex.id
                    val w = using(ex, gear)
                    main += PlannedExercise(ex.id, sets = 2, reps = if (ex.timed) 0 else 12, seconds = if (ex.timed) 30 else 0, restSeconds = 45,
                        note = ("Para completar en casa" + if (w.isNotBlank()) ", $w" else ""))
                }
        }
        val warm = day.warmup.mapNotNull { swap(it) }.take(if (minutes <= 15) 1 else 2)
        val cool = day.cooldown.mapNotNull { swap(it) }.take(if (minutes <= 15) 0 else if (minutes <= 25) 1 else 2)
        return day.copy(
            title = "${day.title} en casa",
            warmup = warm,
            main = main.take(count).map { it.copy(sets = it.sets.coerceAtMost(maxSets), restSeconds = it.restSeconds.coerceAtMost(if (minutes <= 15) 40 else 75)) },
            cooldown = cool,
            estimatedMinutes = minutes,
            why = "Tu rutina del gimnasio, adaptada a casa" + if (gear.isEmpty()) " sin implementos." else " con lo que tienes.",
        )
    }

    /** Cada ejercicio de casa con su nombre y qué cambió. */
    fun lines(home: RoutineDay): List<HomeLine> = home.main.mapNotNull { pe ->
        val ex = ExerciseLibrary.get(pe.exerciseId) ?: return@mapNotNull null
        HomeLine(pe, ex.name, pe.note)
    }

    fun dose(pe: PlannedExercise): String = if (pe.seconds > 0) "${pe.sets} × ${pe.seconds} s" else "${pe.sets} × ${pe.reps}"

    // ───────────── Reagendar ─────────────

    /** Cómo está un día para recibir una rutina: libre, con rutina de gimnasio ([index]) o fijo (deporte o clase). */
    data class Slot(val index: Int, val free: Boolean, val fixed: Boolean)

    /**
     * Qué rutina queda en cada día al mover la de hoy ([moved]) a [target].
     * Correr todo: cada rutina siguiente pasa al próximo día disponible, hasta llegar a uno libre.
     * Cambiar solo ese día: la rutina que había ahí pasa al próximo día libre.
     * Los deportes y las clases no se mueven.
     */
    fun reschedule(moved: Int, target: java.time.LocalDate, shiftAll: Boolean, look: (java.time.LocalDate) -> Slot): Map<java.time.LocalDate, Int> {
        val out = linkedMapOf<java.time.LocalDate, Int>()
        val first = look(target)
        out[target] = moved
        if (first.free || first.fixed || first.index < 0) return out
        var carry = first.index
        var d = target.plusDays(1)
        repeat(21) {
            val s = look(d)
            when {
                s.fixed -> Unit
                s.free -> { out[d] = carry; return out }
                shiftAll -> { out[d] = carry; carry = s.index }
            }
            d = d.plusDays(1)
        }
        return out
    }

    // ───────────── Salir ─────────────

    /** Lo que puedes hacer afuera. Con rodilla, tobillo o salud delicada, el trote no aparece. */
    fun outings(p: Profile, injuries: List<Injury>): List<Outing> = Outing.entries.filter { o ->
        val ex = ExerciseLibrary.get(o.exerciseId) ?: return@filter false
        ExerciseLibrary.available(p).any { it.id == ex.id } && InjuryRules.conflicts(ex, injuries) == null
    }.ifEmpty { listOf(Outing.WALK) }

    fun clampMinutes(m: Int): Int = (m / 5 * 5).coerceIn(15, 90)

    fun stretches(o: OutingPlan): List<OutingStretch> {
        val warm = if (o.minutes >= 25) 5 else 3
        return listOf(
            OutingStretch("Empieza suave", "Para entrar en calor", warm),
            OutingStretch(o.kind.verb, o.kind.cue, o.minutes - 2 * warm),
            OutingStretch("Baja el ritmo", "Hasta respirar normal", warm),
        )
    }
}
