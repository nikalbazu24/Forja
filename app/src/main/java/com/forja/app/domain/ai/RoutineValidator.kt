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
    val label get() = DayOfWeek.of(day).getDisplayName(TextStyle.FULL, Locale("es", "CL")) +
        " · " + ExerciseLibrary.get(id)!!.name
    val summary get() = "$label\nAntes: ${old.sets} series\nDespués: ${new.sets} " +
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
        val m = LocalCoach.plain(message)
        val gym = plan.days.filter { it.sport == null }
        val named = gym.filter {
            LocalCoach.plain(DayOfWeek.of(it.weekday).getDisplayName(TextStyle.FULL, Locale("es"))) in m
        }
        if (named.size > 1) return emptyList()
        if (named.isEmpty() && DayOfWeek.values().any {
            LocalCoach.plain(it.getDisplayName(TextStyle.FULL, Locale("es"))) in m
        }) return emptyList()
        val weekday = named.singleOrNull()?.weekday ?: gym.minBy {
            Math.floorMod(it.weekday - s.today.dayOfWeek.value, 7)
        }.weekday
        val d = gym.single { it.weekday == weekday }
        return d.main.mapIndexedNotNull { i, pe ->
            if (pe.sets < 2 || !pe.exerciseId.matches(Regex("[a-zA-Z0-9_-]{1,80}"))) return@mapIndexedNotNull null
            val reduced = d.copy(main = d.main.mapIndexed { j, e -> if (j == i) e.copy(sets = e.sets - 1) else e })
            val next = reduced.copy(estimatedMinutes = engine.estimateMinutes(reduced))
            val after = plan.copy(days = plan.days.map { if (it == d) next else it })
            if (valid(after, s, engine)) PlanChange(plan, after, weekday, i) else null
        }.take(6)
    }

    fun canApply(change: PlanChange, current: RoutinePlan?, s: Snapshot, engine: RoutineEngine, undo: Boolean): Boolean {
        if (current != (if (undo) change.after else change.before) ||
            s.entry?.pain == true || s.injuries.any { it.active }) return false
        if (change.day !in 1..7) return false
        val day = DayOfWeek.of(change.day).getDisplayName(TextStyle.FULL, Locale("es"))
        return change in options(change.before, s, engine, day)
    }
}
