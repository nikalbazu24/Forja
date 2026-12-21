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

    fun recommendedDays(p: Profile): Int = when (p.goal) {
        Goal.LOSE_WEIGHT -> 5
        Goal.ENDURANCE -> 5
        Goal.MUSCLE -> 4
        Goal.TONE -> 4
        Goal.HEALTH -> 4
    }.let { if (p.gentleOnly) minOf(it, 3) else it }

    /** El día libre más alejado de los días activos (mejor para recuperar). */
    fun suggestDay(p: Profile): Int? {
        val active = p.activeDays
        val free = (1..7).filter { it !in active }
        if (free.isEmpty()) return null
        fun dist(d: Int) = if (active.isEmpty()) 7 else active.minOf { a -> val x = kotlin.math.abs(d - a); minOf(x, 7 - x) }
        return free.maxWith(compareBy<Int> { dist(it) }.thenBy { -it })
    }

    fun advise(p: Profile): List<Advice> {
        val out = mutableListOf<Advice>()
        val active = p.activeDays.size
        val rec = recommendedDays(p)
        val weeklyMinutes = p.gymDays.size * p.minutesPerSession + p.sportPlans.sumOf { it.minutes * it.days.size }
        val benefit = when (p.goal) {
            Goal.LOSE_WEIGHT -> "bajarías de peso más rápido y sin perder músculo"
            Goal.MUSCLE -> "cada músculo se entrenaría 2 veces por semana, lo que más lo hace crecer"
            Goal.TONE -> "verías la definición antes"
            Goal.ENDURANCE -> "tu resistencia subiría mucho más rápido"
            Goal.HEALTH -> "llegarías a lo que recomienda la OMS para tu salud"
        }

        // 1) Más días, siempre motivando
        if (active < rec) {
            val day = suggestDay(p)
            val name = day?.let { dayName(it) }
            out += Advice(
                title = "¿Sumamos un día más?",
                text = "Con $active ${if (active == 1) "día" else "días"} vas bien, pero con $rec $benefit." +
                    (name?.let { " El $it está libre: puede ser algo corto, 30 minutos." } ?: ""),
                addDay = day,
            )
        }
        if (weeklyMinutes < 150) {
            out += Advice("Meta de la semana", "La OMS recomienda al menos 150 minutos de actividad a la semana y tu plan suma unos $weeklyMinutes. Una caminata de 20 minutos en tus días libres te deja en la meta.")
        }
        if (active >= 6) out += Advice("Descansar también es entrenar", "Tienes $active días activos: deja al menos uno de descanso total. Ahí es cuando el músculo se recupera y crece.")

        // 2) Recuperación y hábitos
        if (p.sleepHours < 7f) out += Advice("Tu sueño", "Duermes ${"%.1f".format(p.sleepHours)} h. Con 7 a 9 horas recuperas mejor, tienes menos hambre y rindes más. Es lo más barato que puedes mejorar.")
        when (p.goal) {
            Goal.LOSE_WEIGHT -> out += Advice("La comida manda", "El 70% de bajar de peso pasa en la cocina: marca cada día sin chatarra. Medio plato de verduras en cada comida ayuda muchísimo.")
            Goal.MUSCLE -> out += Advice("Proteína", "Incluye proteína en cada comida (huevo, pollo, legumbres, pescado, lácteos). Sin ella, el músculo no crece aunque entrenes perfecto.")
            Goal.TONE -> out += Advice("Constancia", "Tonificar es sumar semanas seguidas. Tu racha es tu mejor herramienta: no la sueltes.")
            Goal.ENDURANCE -> out += Advice("Sube de a poco", "Aumenta el tiempo de cardio máximo un 10% por semana para evitar lesiones.")
            Goal.HEALTH -> out += Advice("Muévete entre días", "En los días sin entrenamiento, camina o usa escaleras: todo suma a tu salud.")
        }
        p.sportPlans.firstOrNull()?.let { sp ->
            out += Advice("Tu ${sp.sport.label.lowercase()}", "Calienta 10 minutos antes de jugar y estira después. Toma agua durante el partido: perder 2% de agua ya baja tu rendimiento.")
        }

        // 3) Seguridad (siempre se considera)
        if (p.gentleOnly) out += Advice("Con tu médico", "Muéstrale este plan a tu médico antes de empezar y avanza solo con su visto bueno.", important = true)
        if (Condition.DIABETES in p.conditions) out += Advice("Diabetes", "Mide tu glucosa antes y después de entrenar y lleva algo dulce por si baja.", important = true)
        if (Condition.HYPERTENSION in p.conditions) out += Advice("Presión alta", "Nunca aguantes la respiración haciendo fuerza: bota el aire al empujar.", important = true)
        if (Condition.ASTHMA in p.conditions) out += Advice("Asma", "Calentamiento largo y tu inhalador siempre a mano.", important = true)
        if (p.age >= 60) out += Advice("Equilibrio", "A tu edad, el equilibrio previene caídas: los ejercicios a una pierna valen oro.")
        if (p.bmi() >= 30f) out += Advice("Cuida tus articulaciones", "Partimos con bajo impacto: bicicleta, caminata y fuerza. Los saltos llegan más adelante.")
        return out
    }

    /** Devuelve el perfil con un día de rutina extra. */
    fun withExtraDay(p: Profile, day: Int): Profile {
        val days = (p.trainingDays + day).distinct().sorted()
        return p.copy(trainingDays = days, daysPerWeek = days.size.coerceIn(2, 6))
    }
}
