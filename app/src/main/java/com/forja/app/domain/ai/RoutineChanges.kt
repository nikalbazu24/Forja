package com.forja.app.domain.ai

import com.forja.app.data.Condition
import com.forja.app.data.Equipment
import com.forja.app.data.ExKind
import com.forja.app.data.Exercise
import com.forja.app.data.ExerciseCatalog
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.PlannedExercise
import com.forja.app.data.Profile
import com.forja.app.data.RoutineDay
import com.forja.app.data.RoutinePlan
import com.forja.app.domain.Injury
import com.forja.app.domain.InjuryRules
import com.forja.app.domain.LocalCoach
import com.forja.app.domain.RoutineEngine
import com.forja.app.domain.Snapshot
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** Un cambio de la rutina semanal, listo para mostrar. No guarda nada: lo aplicas tú. */
data class PlanChange(val before: RoutinePlan, val after: RoutinePlan, val day: Int, val title: String, val from: String, val to: String) {
    val summary get() = if (title.startsWith("Quitar ")) "El ${dayName(day)} queda sin ${title.removePrefix("Quitar ")}." else if (to == title) "El ${dayName(day)} harás ${to.lowercase()} en lugar de ${from.lowercase()}." else "El ${dayName(day)}, ${title.lowercase()}: antes $from, ahora ${to.lowercase()}."
}

/** Lo que Pudo responde: texto, preguntas para tocar y cambios para elegir. */
data class PudoReply(
    val text: String, val choices: List<Choice> = emptyList(), val changes: List<PlanChange> = emptyList(), val fact: Fact? = null,
    /** La rutina que están armando. [save]: pediste guardarla. [drop]: pediste descartarla. */
    val draft: Draft? = null, val save: Boolean = false, val drop: Boolean = false,
    /** La rutina que armaban ya quedó guardada. */
    val saved: Boolean = false,
)
data class Choice(val label: String, val question: String = label)

internal fun dayName(d: Int): String = DayOfWeek.of(d.coerceIn(1, 7)).getDisplayName(TextStyle.FULL, Locale("es", "CL"))

object RoutineChanges {
    private fun gymDays(plan: RoutinePlan) = plan.days.filter { it.sport == null && it.main.isNotEmpty() }
    private fun named(message: String) = (1..7).filter { LocalCoach.plain(dayName(it)) in LocalCoach.plain(message).split(Regex("[^a-z]+")) }

    /** Los días de gimnasio desde hoy en adelante, o solo el que nombraste. */
    private fun days(plan: RoutinePlan, s: Snapshot, message: String): List<RoutineDay> {
        val said = named(message); val gym = gymDays(plan)
        if (said.isNotEmpty()) return gym.filter { it.weekday in said }
        return gym.sortedBy { Math.floorMod(it.weekday - s.today.dayOfWeek.value, 7) }
    }

    private fun sets(pe: PlannedExercise) = (if (pe.sets == 1) "1 serie" else "${pe.sets} series") + (if (pe.seconds > 0) " de ${pe.seconds} segundos" else " de ${pe.reps}")
    private fun name(id: String) = ExerciseLibrary.get(id)?.name.orEmpty()

    private fun change(plan: RoutinePlan, day: RoutineDay, main: List<PlannedExercise>, engine: RoutineEngine, title: String, from: String, to: String): PlanChange {
        val next = day.copy(main = main).let { it.copy(estimatedMinutes = engine.estimateMinutes(it)) }
        return PlanChange(plan, plan.copy(days = plan.days.map { if (it === day) next else it }), day.weekday, title, from, to)
    }

    private val removeWords = Regex("""\b(menos ejercicios?|(quita|saca|elimina|borra|sacar|quitar|eliminar)\w* (un |el |la |los |las )?(?!.*\bserie)\w+)""")

    /** Hasta 3 maneras de aliviar la semana: una serie menos o un ejercicio menos. Siempre acorta, así que vale aunque el día esté largo. */
    fun fewer(plan: RoutinePlan, s: Snapshot, engine: RoutineEngine, message: String): List<PlanChange> {
        val m = LocalCoach.plain(message); val remove = removeWords.containsMatchIn(m); val muscles = ExerciseFinder.muscle(message); val days = days(plan, s, message)
        val asked = Regex("""de \d+( series)? a (\d)""").find(m)?.groupValues?.get(2)?.toIntOrNull() ?: Regex("""\b(\d) series""").find(m)?.groupValues?.get(1)?.toIntOrNull()
        val target = ExerciseFinder.among(message, days.flatMap { it.main }.map { it.exerciseId })
        for (day in days) {
            val slots = day.main.withIndex().filter { (_, pe) -> if (remove) day.main.size > 3 else pe.sets >= 2 }
            val pick = when {
                target.isNotEmpty() -> slots.filter { it.value.exerciseId == target.first() }
                muscles.isNotEmpty() -> slots.filter { x -> ExerciseLibrary.get(x.value.exerciseId)?.primary.orEmpty().any { it in muscles } }
                else -> slots.filter { ExerciseLibrary.get(it.value.exerciseId)?.kind != ExKind.CARDIO }.sortedByDescending { it.value.sets }
            }
            if (pick.isEmpty()) continue
            return pick.take(3).map { (i, pe) ->
                if (remove) change(plan, day, day.main.filterIndexed { k, _ -> k != i }, engine, "Quitar ${name(pe.exerciseId).lowercase()}", "${name(pe.exerciseId)}, ${sets(pe)}", "sin este ejercicio")
                else {
                    val less = pe.copy(sets = asked?.takeIf { it in 1 until pe.sets } ?: (pe.sets - 1))
                    change(plan, day, day.main.mapIndexed { k, x -> if (k == i) less else x }, engine, name(pe.exerciseId), sets(pe), sets(less))
                }
            }
        }
        return emptyList()
    }

    /** Ejercicios de la misma familia que puedes hacer con tu equipamiento y sin exigir una zona lesionada. */
    fun alternatives(id: String, p: Profile, hurt: List<Injury>, exclude: Set<String>): List<Exercise> {
        val cur = ExerciseLibrary.get(id) ?: return emptyList()
        val cat = ExerciseCatalog.category(id)
        // Con corazón o embarazo solo se ofrecen los ejercicios revisados a mano.
        val strict = Condition.HEART in p.conditions || Condition.PREGNANCY in p.conditions
        val gym = Equipment.GYM in p.equipment && cur.equipment == Equipment.GYM
        return ExerciseLibrary.available(p, if (strict) ExerciseLibrary.all else ExerciseLibrary.everything)
            .filter { it.id != id && it.id !in exclude && it.kind == cur.kind && it.difficulty <= maxOf(p.level.rank + 1, cur.difficulty) && InjuryRules.conflicts(it, hurt) == null }
            .filter { (ExerciseCatalog.category(it.id) == cat || it.pattern == cur.pattern) && it.primary.any { m -> m in cur.primary } }
            .sortedByDescending {
                (if (ExerciseCatalog.category(it.id) == cat) 8 else 0) + (if (it.primary.first() == cur.primary.first()) 4 else 0) +
                    (if (gym && it.equipment == Equipment.GYM) 3 else 0) + (if (ExerciseCatalog.gear(it) == "Otros") -6 else 0) +
                    (if (ExerciseCatalog.gear(it) == "Máquina" && gym) 2 else 0) + (if (ExerciseCatalog.get(it.id) == null) 2 else 0) - it.difficulty
            }
            .distinctBy { it.name.lowercase() }.take(9)
    }

    fun replace(pe: PlannedExercise, alt: Exercise) = pe.copy(exerciseId = alt.id, reps = if (alt.timed) 0 else pe.reps.takeIf { it > 0 } ?: 12,
        seconds = if (alt.timed) pe.seconds.takeIf { it > 0 } ?: 30 else 0, note = "", reason = "")

    /** Con ejercicio: hasta 3 reemplazos. Sin ejercicio, o si no está en tu rutina: pregunta cuál. */
    fun swap(plan: RoutinePlan, s: Snapshot, engine: RoutineEngine, message: String): PudoReply {
        val days = days(plan, s, message); val said = named(message)
        if (days.isEmpty()) return PudoReply(if (said.isEmpty()) "Tu rutina no tiene días de gimnasio para cambiar." else "El ${dayName(said.first())} no tienes gimnasio en tu rutina.")
        val parts = LocalCoach.plain(message).split(" por ", " y pon ", limit = 2); val muscles = ExerciseFinder.muscle(parts[0])
        val target = ExerciseFinder.among(parts[0], days.flatMap { it.main }.map { it.exerciseId }).firstOrNull()
        val day = days.firstOrNull { d -> target != null && d.main.any { it.exerciseId == target } } ?: days.first()
        if (target == null) {
            val pool = days.flatMap { d -> d.main.map { d to it } }.filter { (_, pe) -> muscles.isEmpty() || ExerciseLibrary.get(pe.exerciseId)?.primary.orEmpty().any { it in muscles } }.ifEmpty { day.main.map { day to it } }
            val first = pool.first().first; val other = ExerciseFinder.find(parts[0])?.takeIf { muscles.isEmpty() }
            val list = pool.filter { it.first === first }.map { name(it.second.exerciseId) }.distinct().take(5)
            return PudoReply((if (other != null) "No veo ${other.name.lowercase()} en tu rutina. " else "") + "¿Cuál quieres cambiar? Estos son los del ${dayName(first.weekday)}.", list.map { Choice(it, "Cambia ${it.replaceFirstChar { c -> c.lowercase() }} el ${dayName(first.weekday)}") })
        }
        val i = day.main.indexOfFirst { it.exerciseId == target }; val pe = day.main[i]; val used = (day.warmup + day.main + day.cooldown).map { it.exerciseId }.toSet()
        val wanted = parts.getOrNull(1)?.let { ExerciseFinder.find(it) }?.takeIf { w -> w.id !in used && InjuryRules.conflicts(w, s.injuries) == null && ExerciseLibrary.available(s.profile, listOf(w)).isNotEmpty() }
        val options = (listOfNotNull(wanted) + alternatives(target, s.profile, s.injuries, used)).distinctBy { it.id }.take(3)
        if (options.isEmpty()) return PudoReply("No encuentro otro ejercicio para la misma zona con tu equipamiento. En Entrenar puedes buscar en toda la biblioteca.")
        return PudoReply("Puedes cambiar ${name(target).lowercase()} del ${dayName(day.weekday)} por uno de estos. Mantengo las series y el descanso.",
            changes = options.map { alt -> change(plan, day, day.main.mapIndexed { k, x -> if (k == i) replace(pe, alt) else x }, engine, alt.name, name(target), alt.name) })
    }

    /** Última revisión antes de guardar: la rutina es la misma que viste y el cambio sigue siendo seguro. */
    fun canApply(c: PlanChange, current: RoutinePlan?, s: Snapshot, undo: Boolean): Boolean {
        if (current != (if (undo) c.after else c.before)) return false
        if (undo) return true   // volver a tu rutina de antes siempre se puede
        val had = c.before.days.flatMap { it.main }.map { it.exerciseId }.toSet()
        return c.after.days.flatMap { it.main }.map { it.exerciseId }.filter { it !in had }
            .all { id -> ExerciseLibrary.get(id)?.let { InjuryRules.conflicts(it, s.injuries) == null && ExerciseLibrary.available(s.profile, listOf(it)).isNotEmpty() } == true }
    }
}
