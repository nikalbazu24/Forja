package com.forja.app.domain

import com.forja.app.data.ExKind
import com.forja.app.data.Equipment
import com.forja.app.data.Exercise
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.PlannedExercise
import com.forja.app.data.SessionEntry
import com.forja.app.data.SetLog
import java.time.LocalDate

/** Avance de un ejercicio, siempre desde series que tú marcaste. */
data class Strength(val ex: Exercise, val first: SetLog, val best: SetLog, val last: SetLog, val lastDay: Long, val points: List<Pair<Long, Float>>) {
    val improved get() = Stats.order.compare(best, first) > 0
}

data class WeekStat(val monday: LocalDate, val minutes: List<Int>, val sessions: Int, val volume: Int) { val total get() = minutes.sum() }

/** Cálculos de progreso. Todo sale de lo registrado: no hay estimaciones de músculo ni porcentajes inventados. */
object Stats {
    val order = compareBy<SetLog>({ it.weight }, { it.reps })

    private fun real(sets: List<SetLog>) = sets.filter { ':' !in it.exerciseId }

    fun mark(ex: Exercise, s: SetLog): String = when {
        ex.timed || ex.kind == ExKind.CARDIO -> if (s.reps >= 120) "${s.reps / 60} min" else "${s.reps} s"
        s.weight > 0f -> "${MeasureRules.fmt(s.weight)} kg × ${s.reps}"
        else -> "${s.reps} repeticiones"
    }

    fun lastDay(sets: List<SetLog>, id: String, before: Long = Long.MAX_VALUE): List<SetLog> =
        sets.filter { it.exerciseId == id && it.epochDay < before }.let { l -> l.maxOfOrNull { it.epochDay }?.let { d -> l.filter { it.epochDay == d } } ?: emptyList() }

    fun strength(sets: List<SetLog>): List<Strength> = real(sets).groupBy { it.exerciseId }.mapNotNull { (id, l) ->
        val ex = ExerciseLibrary.get(id) ?: return@mapNotNull null
        val byDay = l.groupBy { it.epochDay }.toSortedMap()
        val weighted = l.any { it.weight > 0 }
        Strength(
            ex, byDay.values.first().maxWith(order), l.maxWith(order), byDay.values.last().maxWith(order), byDay.lastKey(),
            byDay.map { (d, s) -> d to if (weighted) s.maxOf { it.weight } else s.maxOf { it.reps }.toFloat() },
        )
    }.sortedByDescending { it.lastDay }

    fun volume(sets: List<SetLog>): Int = real(sets).sumOf { (it.weight * if (ExerciseLibrary.get(it.exerciseId)?.timed == true) 0 else it.reps).toDouble() }.toInt()

    /** Semanas de lunes a domingo; la última es la actual. */
    fun weeks(sessions: List<SessionEntry>, sets: List<SetLog>, today: LocalDate, n: Int): List<WeekStat> {
        val mon = today.minusDays((today.dayOfWeek.value - 1).toLong())
        return (n - 1 downTo 0).map { k ->
            val from = mon.minusWeeks(k.toLong()); val a = from.toEpochDay()
            val s = sessions.filter { it.epochDay in a..a + 6 }
            WeekStat(from, (0..6).map { d -> s.filter { it.epochDay == a + d }.sumOf { it.minutes } }, s.size, volume(sets.filter { it.epochDay in a..a + 6 }))
        }
    }

    /** Grupos simples de entender, por series hechas. */
    val groups = listOf("Piernas y glúteos", "Pecho", "Espalda", "Hombros", "Brazos", "Abdomen")
    private fun group(ex: Exercise): Int? = when (ex.primary.firstOrNull()?.name) {
        "QUADS", "GLUTES", "HAMSTRINGS", "ADDUCTORS", "CALVES" -> 0; "CHEST" -> 1; "BACK", "TRAPS", "LOWER_BACK" -> 2
        "SHOULDERS" -> 3; "BICEPS", "TRICEPS", "FOREARMS" -> 4; "ABS", "OBLIQUES" -> 5; else -> null
    }
    fun muscleSets(sets: List<SetLog>, from: Long): List<Int> {
        val c = IntArray(groups.size)
        real(sets).filter { it.epochDay >= from }.forEach { s -> ExerciseLibrary.get(s.exerciseId)?.let { group(it) }?.let { c[it]++ } }
        return c.toList()
    }
}

/** Sugerencia para un ejercicio, basada en tus dos últimas sesiones con él. */
data class Suggestion(val weight: Float?, val reps: Int?, val text: String, val short: String)

object Progression {
    fun step(ex: Exercise) = if (ex.equipment == Equipment.DUMBBELLS) 1f else 2.5f

    /**
     * Subir solo si en dos días distintos completaste todas las series con las repeticiones del plan y el mismo peso.
     * Con dolor, lesión en la zona o un chequeo que pide bajar, no sugiere nada.
     */
    fun suggest(pe: PlannedExercise, sets: List<SetLog>, injuries: List<Injury>, checkin: com.forja.app.data.DayEntry?, before: Long = Long.MAX_VALUE): Suggestion? {
        val ex = ExerciseLibrary.get(pe.exerciseId) ?: return null
        if (ex.timed || ex.kind == ExKind.CARDIO || ex.kind == ExKind.MOBILITY || pe.reps <= 0) return null
        if (InjuryRules.conflicts(ex, injuries) != null || WellbeingRules.readiness(checkin).let { it != null && it != Readiness.GO }) return null
        val days = sets.filter { it.exerciseId == pe.exerciseId && it.epochDay < before }.groupBy { it.epochDay }.toSortedMap(compareByDescending { it }).values.take(2)
        if (days.isEmpty()) return null
        val last = days.first(); val top = last.maxWith(Stats.order)
        val name = ex.name.lowercase()
        fun full(d: List<SetLog>) = d.size >= pe.sets && d.all { it.reps >= pe.reps }
        val low = last.count { it.reps <= pe.reps - 3 }
        return when {
            low * 2 > last.size && top.weight > 0 -> (top.weight - step(ex)).takeIf { it > 0 }?.let {
                Suggestion(it, null, "La última vez en $name te costó llegar a ${pe.reps}. Prueba ${MeasureRules.fmt(it)} kg y completa las series con buena técnica.", "${ex.name} con ${MeasureRules.fmt(it)} kg")
            }
            days.size == 2 && days.all { full(it) } && top.weight > 0 && days.last().maxOf { it.weight } == top.weight -> {
                val w = top.weight + step(ex)
                Suggestion(w, null, "Completaste ${Stats.mark(ex, top)} en $name dos sesiones seguidas. Hoy puedes probar ${MeasureRules.fmt(w)} kg.", "${ex.name} con ${MeasureRules.fmt(w)} kg")
            }
            days.size == 2 && days.all { full(it) } && top.weight == 0f -> Suggestion(null, pe.reps + 2, "Completaste tus series de $name dos veces. Hoy puedes intentar ${pe.reps + 2} repeticiones.", "${ex.name}, ${pe.reps + 2} repeticiones")
            else -> null
        }
    }
}
