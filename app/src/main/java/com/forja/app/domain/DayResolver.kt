package com.forja.app.domain

import com.forja.app.data.ClassMode
import com.forja.app.data.ClassPlan
import com.forja.app.data.ClassWork
import com.forja.app.data.DayEntry
import com.forja.app.data.ExKind
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.GymClasses
import com.forja.app.data.Pattern
import com.forja.app.data.Profile
import com.forja.app.data.RoutineDay
import com.forja.app.data.RoutinePlan
import java.time.LocalDate

/** Lo que toca un día: rutina (o deporte), más las clases, ya ajustado por clases y lesiones. */
data class ResolvedDay(val index: Int, val day: RoutineDay?, val classes: List<ClassPlan>, val replaced: Boolean)

object DayResolver {
    fun resolve(plan: RoutinePlan?, p: Profile, e: DayEntry?, date: LocalDate, injuries: List<Injury>): ResolvedDay {
        val classes = p.classesOn(date)
        val replaced = classes.any { it.mode == ClassMode.REPLACE }
        val idx = when {
            plan == null || replaced -> -1
            e?.swappedTraining == true && e.routineOverride in plan.days.indices -> e.routineOverride
            e?.swappedRest == true -> -1
            else -> plan.days.indexOfFirst { it.weekday == date.dayOfWeek.value }
        }
        if (InjuryRules.stopsAll(injuries)) return ResolvedDay(-1, null, classes, replaced)
        val raw = plan?.days?.getOrNull(idx)
        return ResolvedDay(idx, raw?.let { if (it.sport != null) it else adjust(it, classes, injuries, p) }, classes, replaced)
    }

    fun adjust(day: RoutineDay, classes: List<ClassPlan>, injuries: List<Injury>, p: Profile): RoutineDay {
        var d = day
        classes.filter { it.mode == ClassMode.ADJUST }.forEach { d = lighten(d, GymClasses.get(it.name).work) }
        d = InjuryRules.apply(d, injuries, p)
        if (d === day) return day
        val before = (day.warmup + day.main + day.cooldown).sumOf { cost(it) }.coerceAtLeast(1)
        val after = (d.warmup + d.main + d.cooldown).sumOf { cost(it) }
        return d.copy(estimatedMinutes = (day.estimatedMinutes * after / before).coerceIn(5, day.estimatedMinutes.coerceAtLeast(5)))
    }

    private fun cost(pe: com.forja.app.data.PlannedExercise) = pe.sets * ((if (pe.seconds > 0) pe.seconds else pe.reps * 3 + 5) + pe.restSeconds)

    /** Saca de la rutina lo que la clase ya trabaja. */
    private fun lighten(d: RoutineDay, work: ClassWork): RoutineDay {
        fun kind(id: String) = ExerciseLibrary.get(id)?.kind
        fun pattern(id: String) = ExerciseLibrary.get(id)?.pattern
        return when (work) {
            ClassWork.MOBILITY -> d.copy(cooldown = emptyList())
            ClassWork.CARDIO -> d.copy(main = d.main.filter { kind(it.exerciseId) != ExKind.CARDIO })
            ClassWork.STRENGTH -> {
                val strength = d.main.filter { kind(it.exerciseId) == ExKind.STRENGTH }.take(3)
                val core = d.main.filter { kind(it.exerciseId) == ExKind.CORE }.take(1)
                d.copy(main = d.main.filter { it in strength || it in core })
            }
            ClassWork.LEGS -> {
                val legs = setOf(Pattern.SQUAT, Pattern.HINGE, Pattern.LUNGE, Pattern.CALF)
                val rest = d.main.filter { pattern(it.exerciseId) !in legs && kind(it.exerciseId) != ExKind.CARDIO }
                val main = if (rest.size >= 2) rest else rest + d.main.filter { it !in rest && kind(it.exerciseId) != ExKind.CARDIO }.take(2).map { it.copy(sets = 2) }
                d.copy(main = main)
            }
        }
    }
}
