package com.forja.app.domain

import com.forja.app.data.DayEntry
import com.forja.app.data.ExKind
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.Personality
import com.forja.app.data.PlannedExercise
import com.forja.app.data.RoutineDay

/** Formas de adaptar la rutina de hoy según cómo te sientes. Todas cuentan para la racha. */
enum class Adaptation(val label: String, val sub: String) {
    NORMAL("Rutina original", "Tal como está en tu plan."),
    PLUS("Modo a tope", "Una serie extra en los ejercicios principales."),
    EXPRESS("Express 20 min", "Lo esencial: los 4 ejercicios más importantes en superserie."),
    SOFT("Versión suave", "Una serie menos y las versiones más fáciles de cada ejercicio."),
    LIGHT("Una serie menos", "Tu misma rutina, con una serie menos por ejercicio."),
    REST("Descanso activo", "Caminata de 20 minutos y movilidad. Cuenta para tu racha."),
}

object MoodRules {
    val labels = listOf("Agotado", "Bajón", "Normal", "Bien", "A tope")

    fun recommend(mood: Int, day: DayEntry?): Adaptation {
        val r = WellbeingRules.readiness(day)
        if (r == Readiness.STOP || r == Readiness.REST) return Adaptation.REST
        val byMood = when (mood) { 1 -> Adaptation.REST; 2 -> Adaptation.SOFT; 3 -> Adaptation.EXPRESS; 4 -> Adaptation.NORMAL; 5 -> Adaptation.PLUS; else -> Adaptation.NORMAL }
        if (r == Readiness.EASY && byMood in setOf(Adaptation.NORMAL, Adaptation.PLUS)) return Adaptation.SOFT
        return byMood
    }

    /** Opciones a mostrar: la recomendada primero. */
    fun options(rec: Adaptation): List<Adaptation> = listOf(rec) + Adaptation.entries.filter { it != rec }

    fun message(mood: Int, p: Personality, name: String): String {
        val n = name.ifBlank { "campeón" }
        return when (p) {
            Personality.MOTIVATOR -> when (mood) {
                1 -> "Gracias por decírmelo, $n. Hoy no se trata de rendir: moverte suave también cuenta y mañana vuelves con todo."
                2 -> "Los días grises pasan, y el ejercicio es de lo que más ayuda a que pasen. Hagamos algo suave: vas a salir mejor de lo que entraste."
                3 -> "Día normal, cuerpo listo. Si andas con poco tiempo, la versión express mantiene tu racha en 20 minutos."
                4 -> "¡Buena energía, $n! Es un gran día para tu rutina completa. ¡A forjar!"
                else -> "¡Hoy estás encendido! Aprovechemos: una serie extra en lo principal."
            }
            Personality.SERGEANT -> when (mood) {
                1 -> "Recibido. Hoy descanso activo, sin excusas para no moverte. Mañana, con todo."
                2 -> "El ánimo sigue a la acción, no al revés. Versión suave y cumples."
                3 -> "Normal sirve. Express si no hay tiempo, completa si lo hay. Tú decides, pero se entrena."
                4 -> "Bien. Rutina completa. Técnica limpia."
                else -> "Así me gusta. Serie extra. Vamos."
            }
            Personality.ZEN -> when (mood) {
                1 -> "Escuchar al cuerpo es sabiduría. Hoy, movimiento suave y respiración."
                2 -> "Está bien no estar bien. Unos minutos de movimiento pueden darte un poco de calma."
                3 -> "Un día tranquilo. Elige lo que te haga sentir bien hoy."
                4 -> "Qué bueno sentirte así. Disfruta cada repetición."
                else -> "Mucha energía: úsala con atención y buena técnica."
            }
            Personality.SCIENTIST -> when (mood) {
                1 -> "Con fatiga alta, el descanso activo mejora la recuperación más que el reposo total."
                2 -> "El ejercicio libera endorfinas y mejora el ánimo en minutos: la evidencia es clara. Versión suave."
                3 -> "Un entrenamiento corto e intenso conserva casi todo el estímulo de uno largo."
                4 -> "Buena disposición = mejor rendimiento. Día ideal para la rutina completa."
                else -> "Con alta energía puedes tolerar más volumen: una serie extra suma estímulo."
            }
        }
    }

    fun apply(day: RoutineDay, a: Adaptation): RoutineDay = when (a) {
        Adaptation.NORMAL -> day
        Adaptation.PLUS -> day.copy(
            title = "${day.title} · a tope",
            main = day.main.map { pe -> if (isStrength(pe)) pe.copy(sets = (pe.sets + 1).coerceAtMost(5)) else pe },
        )
        Adaptation.EXPRESS -> {
            val core = day.main.filter { isStrength(it) }.take(4).mapIndexed { i, pe ->
                pe.copy(sets = 2, restSeconds = if (i % 2 == 0) 15 else 45,
                    note = if (i % 2 == 0) "Superserie: pasa directo al siguiente." else pe.note)
            }
            day.copy(title = "${day.title} · express", warmup = day.warmup.take(1).map { it.copy(seconds = 120) },
                main = core, cooldown = day.cooldown.take(1).map { it.copy(seconds = 60) }, estimatedMinutes = 20)
        }
        Adaptation.SOFT -> day.copy(
            title = "${day.title} · suave",
            main = day.main.filter { ExerciseLibrary.get(it.exerciseId)?.difficulty != 3 }.map { pe ->
                val ex = ExerciseLibrary.get(pe.exerciseId)
                when {
                    ex == null -> pe
                    ex.kind == ExKind.CARDIO -> pe.copy(seconds = (pe.seconds * 0.7).toInt())
                    else -> pe.copy(sets = (pe.sets - 1).coerceAtLeast(1), restSeconds = pe.restSeconds + 15,
                        note = "Versión fácil: ${ex.easier}")
                }
            },
            estimatedMinutes = (day.estimatedMinutes * 0.7).toInt(),
        )
        Adaptation.LIGHT -> day.copy(main = day.main.map { pe -> if (isStrength(pe)) pe.copy(sets = (pe.sets - 1).coerceAtLeast(1)) else pe }, estimatedMinutes = (day.estimatedMinutes * 0.8).toInt())
        Adaptation.REST -> day.copy(
            title = "Descanso activo", focus = "Caminata y movilidad",
            warmup = emptyList(),
            main = listOfNotNull(
                PlannedExercise("brisk_walk", 1, seconds = 20 * 60, restSeconds = 0, note = "Ritmo cómodo, conversando.", reason = "Mueve la sangre y acelera la recuperación."),
            ),
            cooldown = listOf("cat_cow", "hip_flexor_stretch", "thoracic_rotation", "hamstring_stretch").map {
                PlannedExercise(it, 1, seconds = 60, restSeconds = 0, reason = "Suelta tensiones del cuerpo.")
            },
            estimatedMinutes = 25,
        )
    }

    private fun isStrength(pe: PlannedExercise) = ExerciseLibrary.get(pe.exerciseId)?.kind.let { it == ExKind.STRENGTH || it == ExKind.CORE }
}
