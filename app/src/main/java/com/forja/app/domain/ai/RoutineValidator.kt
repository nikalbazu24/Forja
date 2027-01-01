package com.forja.app.domain.ai

import com.forja.app.data.*
import com.forja.app.domain.*
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

data class PlanChange(val before: RoutinePlan, val after: RoutinePlan, val day: Int, val slot: Int) {
    private val old get() = before.days.single { it.weekday == day }.main[slot]
    private val new get() = after.days.single { it.weekday == day }.main[slot]
    val id get() = old.exerciseId
    val replacement get() = new.exerciseId.takeIf { it != id }
    val label get() = DayOfWeek.of(day).getDisplayName(TextStyle.FULL, Locale("es", "CL")) +
        " · " + ExerciseLibrary.get(id)!!.name
    val summary get() = if (replacement != null) {
        val weekday = DayOfWeek.of(day).getDisplayName(TextStyle.FULL, Locale("es", "CL"))
        "$weekday\nAntes: ${ExerciseLibrary.get(id)!!.name}\nDespués: ${ExerciseLibrary.get(new.exerciseId)!!.name}"
    } else "$label\nAntes: ${old.sets} series\nDespués: ${new.sets} " +
        if (new.sets == 1) "serie" else "series"
}

object RoutineValidator {
    fun valid(plan: RoutinePlan, s: Snapshot, engine: RoutineEngine): Boolean {
        val p = s.profile
        val gym = plan.days.filter { it.sport == null }
        if (gym.isEmpty() || gym.map { it.weekday }.sorted() != p.gymDays.sorted()) return false
        if (plan.days.filter { it.sport != null }.map { it.weekday }.sorted() != p.sportDays.sorted()) return false
        val ids = ExerciseLibrary.available(p).map { it.id }.toSet()
        return plan.days.all { d ->
            if (d.weekday !in 1..7) return@all false
            if (d.sport != null) {
                val sport = p.sportOn(d.weekday)
                return@all sport?.sport == d.sport && sport?.minutes == d.estimatedMinutes &&
                    d.main.isEmpty() && d.warmup.isEmpty() && d.cooldown.isEmpty()
            }
            d.main.isNotEmpty() &&
                d.estimatedMinutes in 1..p.minutesPerSession &&
                (d.warmup + d.main + d.cooldown).all {
                    (it.exerciseId in ids || ExerciseCatalog.get(it.exerciseId) != null) &&
                        it.sets in 1..100 && it.reps in 0..1000 && it.seconds in 0..3600 &&
                        it.restSeconds in 0..3600 && (it.reps > 0 || it.seconds > 0)
                } && engine.estimateMinutes(d) in 1..p.minutesPerSession &&
                InjuryRules.apply(d, s.injuries, p) == d
        }
    }

    fun options(plan: RoutinePlan?, s: Snapshot, engine: RoutineEngine, message: String): List<PlanChange> {
        if (plan == null || !valid(plan, s, engine)) return emptyList()
        val m = CoachContextBuilder.normalize(message)
        val swap = CoachContextBuilder.wantsSwap(m)
        val target = ExerciseLibrary.all.filter { LocalCoach.plain(it.name) in m }.maxByOrNull { it.name.length }
        if (swap && target == null && "un ejercicio" !in m && "otra variante" !in m) return emptyList()
        val gym = plan.days.filter { it.sport == null }
        val named = gym.filter {
            LocalCoach.plain(DayOfWeek.of(it.weekday).getDisplayName(TextStyle.FULL, Locale("es"))) in m
        }
        if (named.size > 1) return emptyList()
        if (named.isEmpty() && DayOfWeek.values().any {
            LocalCoach.plain(it.getDisplayName(TextStyle.FULL, Locale("es"))) in m
        }) return emptyList()
        val possible = gym.filter { day -> target == null || day.main.any { it.exerciseId == target.id } }
        if (possible.isEmpty()) return emptyList()
        val weekday = named.singleOrNull()?.weekday ?: possible.minBy {
            Math.floorMod(it.weekday - s.today.dayOfWeek.value, 7)
        }.weekday
        val d = gym.single { it.weekday == weekday }
        val used = (d.warmup + d.main + d.cooldown).map { it.exerciseId }.toSet()
        val pool = ExerciseLibrary.available(s.profile)
        return d.main.mapIndexedNotNull { i, pe ->
            if (target != null && pe.exerciseId != target.id) return@mapIndexedNotNull null
            if ((!swap && pe.sets < 2) || !pe.exerciseId.matches(Regex("[a-zA-Z0-9_-]{1,80}"))) return@mapIndexedNotNull null
            val updated = if (swap) {
                val old = ExerciseLibrary.get(pe.exerciseId) ?: return@mapIndexedNotNull null
                val alt = pool.firstOrNull {
                    it.id !in used && it.pattern == old.pattern && it.kind == old.kind && it.timed == old.timed &&
                        it.difficulty <= old.difficulty && !it.impact && it.equipment == Equipment.NONE &&
                        it.primary.intersect(old.primary.toSet()).isNotEmpty()
                } ?: return@mapIndexedNotNull null
                pe.copy(exerciseId = alt.id, note = "", reason = "Alternativa que elegiste con Pudo.")
            } else pe.copy(sets = pe.sets - 1)
            val modified = d.copy(main = d.main.mapIndexed { j, e -> if (j == i) updated else e })
            val next = modified.copy(estimatedMinutes = engine.estimateMinutes(modified))
            val after = plan.copy(days = plan.days.map { if (it == d) next else it })
            if (valid(after, s, engine)) PlanChange(plan, after, weekday, i) else null
        }.take(6)
    }

    fun canApply(change: PlanChange, current: RoutinePlan?, s: Snapshot, engine: RoutineEngine, undo: Boolean): Boolean {
        if (current != (if (undo) change.after else change.before) ||
            s.entry?.pain == true || s.injuries.any { it.active }) return false
        if (change.day !in 1..7) return false
        val day = DayOfWeek.of(change.day).getDisplayName(TextStyle.FULL, Locale("es"))
        return listOf(day, "cambia un ejercicio el $day").any {
            change in options(change.before, s, engine, it)
        }
    }
}
