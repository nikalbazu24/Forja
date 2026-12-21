package com.forja.app.domain

import com.forja.app.data.DayEntry
import com.forja.app.data.Personality
import com.forja.app.data.Profile

/** Cómo llegas hoy al entrenamiento, según el chequeo diario. */
enum class Readiness(val label: String, val advice: String) {
    GO("Listo para entrenar", "Haz tu rutina normal. ¡A forjar!"),
    EASY("Hoy, versión suave", "Haz una serie menos por ejercicio, usa las versiones más fáciles y no busques récords."),
    REST("Hoy toca recuperar", "Descanso activo: camina 20 minutos suave y estira. Tu racha no se rompe en un día de descanso planificado."),
    STOP("Para y consulta", "Detén la actividad y consulta a un profesional de salud. Ante síntomas graves, busca atención urgente."),
}

object WellbeingRules {
    fun readiness(d: DayEntry?): Readiness? {
        if (d == null || !d.checkinDone) return null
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

/** Coach independent of network services; keep the existing interface for UI compatibility. */
interface CoachEngine {
    suspend fun reply(message: String, personality: Personality, profile: Profile, streak: Int): String
    suspend fun replyWithContext(message: String, personality: Personality, context: CoachContext): String =
        reply(message, personality, context.profile, context.streak)
    fun dailyTip(personality: Personality, profile: Profile, streak: Int, dayOfYear: Int): String
}

class LocalCoach : CoachEngine {
    override fun dailyTip(personality: Personality, profile: Profile, streak: Int, dayOfYear: Int): String {
        val tips = when (personality) {
            Personality.MOTIVATOR -> listOf("¡Cada día cuenta! Descansar también es parte del progreso.", "Hoy no necesitas hacerlo perfecto. Avanza a tu ritmo.")
            Personality.SERGEANT -> listOf("Técnica primero. Intensidad después. Respeta el descanso.", "Cumple tu plan cuando te sientas bien; no persigas una racha a costa de tu salud.")
            Personality.ZEN -> listOf("Paso a paso. Escucha a tu cuerpo.", "La constancia incluye días de recuperación.")
            Personality.SCIENTIST -> listOf("Registra tus sesiones para comparar tu evolución con datos.", "El esfuerzo, la técnica y la recuperación importan más que aumentar la carga sin criterio.")
        }
        return tips[Math.floorMod(dayOfYear, tips.size)]
    }

    override suspend fun reply(message: String, personality: Personality, profile: Profile, streak: Int): String =
        replyWithContext(message, personality, CoachContext(profile, streak))

    override suspend fun replyWithContext(message: String, personality: Personality, context: CoachContext): String {
        val risk = SafetyEngine.assessMessage(message)
        if (risk.level != SafetyLevel.NONE) return risk.message
        val checkin = SafetyEngine.assessCheckin(context.checkin)
        if (checkin.level != SafetyLevel.NONE) return checkin.message
        val m = message.lowercase()
        fun has(vararg w: String) = w.any { it in m }
        val profileRisk = SafetyEngine.assessProfile(context.profile)
        val base = when {
            has("racha", "constancia", "asistencia") ->
                "Tu racha de entrenamiento registrada es de ${context.streak} días. El descanso planificado también cuenta como cuidado; no entrenes solo para mantener una racha."
            has("descanso", "cansad", "sueño", "dormí", "dormi", "agotad", "fatiga") ->
                when (WellbeingRules.readiness(context.checkin)) {
                    Readiness.REST -> "Tu chequeo sugiere recuperar hoy. No compenses sesiones pendientes."
                    Readiness.EASY -> "Tu chequeo sugiere bajar la exigencia y priorizar el descanso."
                    else -> "La recuperación es individual. Registra tu sueño, energía y molestias en el chequeo diario antes de decidir la intensidad."
                }
            has("progres", "evoluc", "mejorando", "récord", "record") ->
                "Tienes ${context.recentRoutineCount} sesiones de rutina registradas en los últimos 14 días. No hay todavía registros por ejercicio suficientes para calcular aumentos de carga. Mantén el plan hasta verificar técnica, esfuerzo y recuperación."
            has("rutina", "ejercicio", "entrena", "músculo", "musculo", "fuerza", "cardio", "deporte") -> {
                if (profileRisk.level != SafetyLevel.NONE) return profileRisk.message
                val plan = context.activePlan
                if (plan != null && plan.days.isNotEmpty()) {
                    "Tu plan activo es «${plan.name}», con ${plan.days.size} días por semana. Puedes revisarlo en Rutina. Describe qué día o ejercicio quieres revisar; esta versión no aplica cambios mediante conversación."
                } else {
                    "Puedes generar un plan de entrenamiento sin conexión en la pestaña Rutina, con tu perfil y catálogo local."
                }
            }
            has("aliment", "comida", "comer", "nutri", "hambre", "proteína", "proteina", "dieta", "peso", "calor") ->
                "Busca una alimentación variada y suficiente, respetando el hambre, tus preferencias y tus necesidades. No necesitas quitar grupos de alimentos ni compensar comida con ejercicio. Para necesidades específicas, consulta a un profesional de nutrición."
            has("motiv", "flojera", "ganas", "ánimo", "animo") ->
                "Ajusta tus objetivos a lo que sea sostenible. Cumplir una sesión breve o elegir descansar cuando lo necesitas también es válido."
            else ->
                "Soy el coach local de Forja. Puedo orientarte sobre rutinas, progreso, alimentación general, descanso, deportes y rachas. Dime qué necesitas revisar."
        }
        val prefix = when (personality) {
            Personality.MOTIVATOR -> "¡Vamos a tu ritmo! "
            Personality.SERGEANT -> "Vamos al punto. "
            Personality.ZEN -> "Con calma. "
            Personality.SCIENTIST -> "Revisemos los datos. "
        }
        return prefix + base
    }
}
