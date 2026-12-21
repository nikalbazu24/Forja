package com.forja.app.domain

import com.forja.app.data.Condition
import com.forja.app.data.Goal
import com.forja.app.data.Profile
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** Un consejo del coach. Si [addDay] no es nulo, se puede aplicar con un toque (sumar ese día al plan). */
data class Advice(val title: String, val text: String, val addDay: Int? = null, val important: Boolean = false)

/**
 * Revisa TODO el perfil y entrega consejos concretos y motivadores.
 * Siempre empuja, con cariño, hacia más días activos cuando falta.
 */
object Coaching {
    private val es = Locale("es", "CL")
    private fun dayName(d: Int) = DayOfWeek.of(d).getDisplayName(TextStyle.FULL, es)

    fun recommendedDays(p: Profile): Int = if (p.level == com.forja.app.data.Level.BEGINNER) 2 else 3

    /** El día libre más alejado de los días activos (mejor para recuperar). */
    fun suggestDay(p: Profile): Int? {
        val active = p.activeDays
        val free = (1..7).filter { it !in active }
        if (free.isEmpty()) return null
        fun dist(d: Int) = if (active.isEmpty()) 7 else active.minOf { a -> val x = kotlin.math.abs(d - a); minOf(x, 7 - x) }
        return free.maxWith(compareBy<Int> { dist(it) }.thenBy { -it })
    }

    fun advise(p: Profile, checkin: com.forja.app.data.DayEntry? = null): List<Advice> {
        val risk = SafetyEngine.assessProfile(p)
        if (risk.level != SafetyLevel.NONE) return listOf(Advice("Revisión de salud", risk.message, important = true))
        val daily = SafetyEngine.assessCheckin(checkin)
        if (daily.level != SafetyLevel.NONE) return listOf(Advice("Pausa", daily.message, important = true))
        val out = mutableListOf<Advice>()
        val active = p.activeDays.size
        val weeklyMinutes = p.gymDays.size * p.minutesPerSession + p.sportPlans.sumOf { it.minutes * it.days.size }
        out += Advice("Tu semana", "$active días activos y unos $weeklyMinutes minutos planificados, contando tus deportes. Son estimaciones, no una obligación.")
        if (active < recommendedDays(p) && p.sleepHours >= 6f && WellbeingRules.readiness(checkin) !in setOf(Readiness.REST, Readiness.EASY, Readiness.STOP)) {
            suggestDay(p)?.let { day -> out += Advice("¿Revisamos otro día?", "El ${dayName(day)} está libre. Agrégalo solo si encaja con tu tiempo y recuperación.", day) }
        }
        if (active >= 6) out += Advice("Recuperación", "Tienes una semana ocupada. Reserva tiempo para descansar y no compenses sesiones perdidas.")
        if (p.sleepHours < 7f) out += Advice("Tu sueño", "Has registrado poco sueño. Prioriza el descanso y evita subir la exigencia.")
        if (p.sportPlans.isNotEmpty()) out += Advice("Deportes", "Los deportes registrados desplazan el gimnasio ese día. Revisa cómo te recuperas entre sesiones.")
        return out
    }

    fun withExtraDay(p: Profile, day: Int): Profile {
        if (day !in 1..7 || day in p.activeDays || p.activeDays.size >= 6 ||
            SafetyEngine.assessProfile(p).level != SafetyLevel.NONE) return p
        val days = (p.trainingDays + day).distinct().sorted()
        return p.copy(trainingDays = days, daysPerWeek = days.size)
    }
}
