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
    PLUS("Modo a tope", "La misma carga, con atención a la técnica."),
    EXPRESS("Versión express", "Menos ejercicios y series, sin recortar descansos."),
    SOFT("Versión suave", "Una serie menos y las versiones más fáciles de cada ejercicio."),
    REST("Descanso activo", "Movimiento opcional y suave, o descanso."),
}

object MoodRules {
    val labels = listOf("Agotado", "Bajón", "Normal", "Bien", "A tope")

    fun recommend(mood: Int, day: DayEntry?): Adaptation {
        val r = WellbeingRules.readiness(day)
        if (r == Readiness.STOP || r == Readiness.REST) return Adaptation.REST
        val byMood = when (mood) { 1 -> Adaptation.REST; 2 -> Adaptation.SOFT; 3 -> Adaptation.EXPRESS; 4 -> Adaptation.NORMAL; 5 -> Adaptation.PLUS; else -> Adaptation.NORMAL }
        if (r == Readiness.EASY && byMood !in setOf(Adaptation.SOFT, Adaptation.REST)) return Adaptation.SOFT
        return byMood
    }

    /** Recommendations never override readiness or increase dosage. */
    fun options(rec: Adaptation, day: DayEntry? = null): List<Adaptation> {
        val allowed = when (WellbeingRules.readiness(day)) {
            Readiness.STOP, Readiness.REST -> listOf(Adaptation.REST)
            Readiness.EASY -> listOf(Adaptation.SOFT, Adaptation.REST)
            else -> Adaptation.entries.toList()
        }
        return (listOf(rec) + allowed).distinct().filter { it in allowed }
    }

    fun resolve(chosen: Adaptation, day: DayEntry?): Adaptation {
        val rec = recommend(day?.mood ?: 0, day)
        return if (chosen in options(rec, day)) chosen else options(rec, day).first()
    }

    fun message(mood: Int, p: Personality, name: String, day: DayEntry? = null): String {
        val risk = SafetyEngine.assessCheckin(day)
        if (risk.level != SafetyLevel.NONE) return risk.message
        val base = when (recommend(mood, day)) {
            Adaptation.REST -> "Hoy puedes descansar. No necesitas compensar nada ni mantener una racha a costa de tu salud."
            Adaptation.SOFT -> "Considera bajar la exigencia. Si no te sientes bien, descansa."
            Adaptation.EXPRESS -> "Una versión más breve puede encajar en tu día; conserva los descansos."
            Adaptation.NORMAL -> "Si te sientes bien, conserva las cargas previstas y cuida la técnica."
            Adaptation.PLUS -> "¡Buena energía! Aprovecha para concentrarte en la técnica, sin subir automáticamente el volumen."
        }
        val prefix = when (p) {
            Personality.MOTIVATOR -> "¡Vamos a tu ritmo! "
            Personality.SERGEANT -> "Técnica y descanso primero. "
            Personality.ZEN -> "Con calma. "
            Personality.SCIENTIST -> "Consideremos tu recuperación. "
        }
        return prefix + base
    }

    fun apply(day: RoutineDay, a: Adaptation): RoutineDay {
        if (day.sport != null) return day
        val changed = when (a) {
            Adaptation.NORMAL -> day
            Adaptation.PLUS -> day.copy(title = "${day.title} · a tope")
            Adaptation.EXPRESS -> day.copy(title = "${day.title} · express",
                main = day.main.take(4).map { it.copy(sets = minOf(it.sets, 2),
                    seconds = if (it.seconds > 0) minOf(it.seconds, 300) else 0) })
            Adaptation.SOFT -> day.copy(title = "${day.title} · suave",
                main = day.main.map { it.copy(sets = (it.sets - 1).coerceAtLeast(1),
                    seconds = if (it.seconds > 0) (it.seconds * 0.7).toInt().coerceAtLeast(1) else 0) })
            Adaptation.REST -> day.copy(title = "Descanso activo", focus = "Movimiento opcional",
                warmup = emptyList(), main = listOf(PlannedExercise("brisk_walk", 1,
                    seconds = minOf(600, day.estimatedMinutes.coerceAtLeast(1) * 30), restSeconds = 0, note = "Ritmo cómodo.")), cooldown = emptyList())
        }
        val seconds = (changed.warmup + changed.main + changed.cooldown).sumOf { pe ->
            val work = if (pe.seconds > 0) pe.seconds else pe.reps * 3 + 5
            pe.sets * (work * (if (pe.note.contains("lado")) 2 else 1) + pe.restSeconds) + 30
        }
        return changed.copy(estimatedMinutes = kotlin.math.ceil(seconds / 60.0).toInt().coerceAtLeast(1))
    }
}
