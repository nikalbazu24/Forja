package com.forja.app.domain

import java.time.LocalDate

/** Un logro reconoce algo que hiciste de verdad. Se calcula desde tus registros: no se pierde ni se compra. */
data class Achievement(val id: String, val title: String, val how: String, val now: Int, val goal: Int, val date: Long? = null) { val earned get() = now >= goal }

object Achievements {
    fun all(s: Snapshot): List<Achievement> {
        val days = s.sessions.map { it.epochDay }.distinct().sorted()
        fun nth(n: Int) = days.getOrNull(n - 1)
        val strength = Stats.strength(s.sets)
        val improved = strength.filter { it.improved }
        // Semanas (lunes a domingo) en que hiciste al menos los días que te propusiste (o 3).
        val target = s.profile.activeDays.size.coerceIn(1, 3)
        fun monday(d: Long) = LocalDate.ofEpochDay(d).let { it.minusDays((it.dayOfWeek.value - 1).toLong()).toEpochDay() }
        val weeks = days.groupBy { monday(it) }.filter { it.value.size >= target }.keys.sorted()
        var run = 0; var best = 0; var bestEnd: Long? = null; var prev: Long? = null
        weeks.forEach { w -> run = if (prev != null && w - prev!! == 7L) run + 1 else 1; if (run > best) { best = run; if (run == 4) bestEnd = w + 6 }; prev = w }
        val comeback = days.zipWithNext().firstOrNull { (a, b) -> b - a >= 10 }?.second
        val rested = s.days.count { d -> !d.trained && StreakRules.isRestDay(LocalDate.ofEpochDay(d.epochDay), s.profile.activeDays, d) && (d.ateWell || d.checkinDone || d.mood > 0) }
        val food = s.days.count { it.ateWell }
        return listOf(
            Achievement("first", "Primer paso", "Registra tu primer entrenamiento", days.size.coerceAtMost(1), 1, nth(1)),
            Achievement("ten", "Ya es costumbre", "Entrena 10 días", days.size.coerceAtMost(10), 10, nth(10)),
            Achievement("fifty", "Cincuenta días", "Entrena 50 días", days.size.coerceAtMost(50), 50, nth(50)),
            Achievement("hundred", "Cien días", "Entrena 100 días", days.size.coerceAtMost(100), 100, nth(100)),
            Achievement("month", "Un mes constante", "Cumple 4 semanas seguidas con $target ${if (target == 1) "día" else "días"} o más", best.coerceAtMost(4), 4, bestEnd),
            Achievement("record", "Tu primera marca superada", "Mejora tu peso o repeticiones en un ejercicio", improved.size.coerceAtMost(1), 1, improved.minOfOrNull { it.best.epochDay }),
            Achievement("five", "Más fuerte en todo", "Mejora en 5 ejercicios distintos", improved.size.coerceAtMost(5), 5),
            Achievement("back", "Volver también cuenta", "Retoma después de una pausa de 10 días o más", if (comeback != null) 1 else 0, 1, comeback),
            Achievement("rest", "Descanso bien hecho", "Respeta 8 días de descanso y anota cómo estuviste", rested.coerceAtMost(8), 8),
            Achievement("food", "Veinte días comiendo sano", "Marca 20 días de comida sana", food.coerceAtMost(20), 20),
            Achievement("measure", "Mirar el camino", "Guarda 2 evaluaciones de medidas", s.measures.coerceAtMost(2), 2),
        )
    }
}
