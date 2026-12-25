package com.forja.app.domain

import com.forja.app.data.DayEntry
import com.forja.app.data.Profile

/** Cómo llegas hoy al entrenamiento, según el chequeo diario. */
enum class Readiness(val label: String, val advice: String) {
    GO("Listo para entrenar", "Haz tu rutina normal. ¡A forjar!"),
    EASY("Hoy, versión suave", "Haz una serie menos por ejercicio, usa las versiones más fáciles y no busques récords."),
    REST("Hoy toca recuperar", "Descanso activo: camina 20 minutos suave y estira. Tu racha no se rompe en un día de descanso planificado."),
    STOP("Para y consulta", "Con dolor agudo no entrenes esa zona. Si el dolor es fuerte, aparece con hinchazón o dura más de 48 horas, consulta a un profesional de salud."),
}

object WellbeingRules {
    fun readiness(d: DayEntry?): Readiness? {
        if (d == null) return null
        // Sin chequeo, el sueño que trajo el reloj solo avisa cuando fue poco. Lo demás no se supone.
        if (!d.checkinDone) return if (d.sleepHours > 0f && d.sleepHours < 6.5f) Readiness.EASY else null
        if (d.pain) return Readiness.STOP
        var score = 0
        if (d.sleepHours in 0.1f..4.9f) score -= 2 else if (d.sleepHours < 6.5f) score -= 1
        score += when (d.energy) { 1 -> -2; 2 -> -1; 4, 5 -> 1; else -> 0 }
        score += when (d.soreness) { 5 -> -2; 4 -> -1; else -> 0 }
        score += when (d.stress) { 5 -> -1; 4 -> -1; else -> 0 }
        return when {
            score <= -3 -> Readiness.REST
            score <= -1 -> Readiness.EASY
            else -> Readiness.GO
        }
    }

    /** Recomendación de agua: unos 35 ml por kilo (aprox. vasos de 250 ml). */
    fun waterGoal(p: Profile): Int {
        val kg = p.weightKg ?: 70f
        return ((kg * 35f) / 250f).toInt().coerceIn(6, 14)
    }
}

