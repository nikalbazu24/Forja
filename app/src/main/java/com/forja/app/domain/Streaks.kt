package com.forja.app.domain

import com.forja.app.data.DayEntry
import java.time.LocalDate

data class StreakState(
    val train: Int = 0,
    val food: Int = 0,
    val shields: Int = 0,
    val bestTrain: Int = 0,
    val bestFood: Int = 0,
    val week: List<WeekDot> = emptyList(),
)

data class WeekDot(val date: LocalDate, val label: String, val trained: Boolean, val ateWell: Boolean, val rest: Boolean, val shield: Boolean, val isToday: Boolean, val future: Boolean)

/**
 * Reglas de racha (estilo Duolingo, pero sana):
 * - Un día de entrenamiento "cumple" si entrenaste, si era día de descanso planificado o si un escudo lo protegió.
 * - El día de hoy nunca rompe la racha hasta que termina.
 * - Cada 7 días de racha ganas un escudo (máximo 2). Si fallas un día, el escudo se usa solo.
 */
object StreakRules {
    private val labels = listOf("L", "M", "M", "J", "V", "S", "D")

    /** Descanso: día no activo en tu semana, o día que cambiaste por descanso. Un día que recibió una rutina movida deja de serlo. */
    fun isRestDay(date: LocalDate, trainingDays: List<Int>, d: DayEntry? = null): Boolean = when {
        d?.swappedRest == true -> true
        d?.swappedTraining == true -> false
        else -> trainingDays.isNotEmpty() && date.dayOfWeek.value !in trainingDays
    }

    fun trainOk(d: DayEntry?, date: LocalDate, trainingDays: List<Int>): Boolean =
        (d?.trained == true) || (d?.shieldUsedTrain == true) || isRestDay(date, trainingDays, d)

    fun foodOk(d: DayEntry?): Boolean = (d?.ateWell == true) || (d?.shieldUsedFood == true) || (d?.foodLevel == 2)

    fun compute(days: Map<Long, DayEntry>, today: LocalDate, trainingDays: List<Int>, shields: Int, bestTrain: Int, bestFood: Int): StreakState {
        fun count(ok: (LocalDate) -> Boolean, needRealDay: (LocalDate) -> Boolean): Int {
            var n = 0
            var cursor = today.minusDays(1)
            var guard = 0
            while (ok(cursor) && guard < 3650) {
                n++; cursor = cursor.minusDays(1); guard++
            }
            // Un descanso solo no crea racha: tiene que haber al menos un día real.
            val anyReal = (0 until n).any { needRealDay(today.minusDays((it + 1).toLong())) }
            if (!anyReal) n = 0
            if (ok(today) && needRealDay(today)) n++ else if (n > 0 && ok(today)) n++
            return n
        }
        val train = count(
            ok = { trainOk(days[it.toEpochDay()], it, trainingDays) },
            needRealDay = { days[it.toEpochDay()]?.let { d -> d.trained || d.shieldUsedTrain } == true },
        )
        val food = count(
            ok = { foodOk(days[it.toEpochDay()]) },
            needRealDay = { foodOk(days[it.toEpochDay()]) },
        )
        val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
        val week = (0..6).map { i ->
            val date = monday.plusDays(i.toLong())
            val d = days[date.toEpochDay()]
            WeekDot(
                date = date, label = labels[i],
                trained = d?.trained == true, ateWell = d?.ateWell == true,
                rest = isRestDay(date, trainingDays, d), shield = d?.shieldUsedTrain == true,
                isToday = date == today, future = date.isAfter(today),
            )
        }
        return StreakState(train, food, shields, maxOf(bestTrain, train), maxOf(bestFood, food), week)
    }
}
