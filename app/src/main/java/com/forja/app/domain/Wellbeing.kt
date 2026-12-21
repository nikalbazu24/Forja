package com.forja.app.domain

import com.forja.app.data.DayEntry
import com.forja.app.data.Personality
import com.forja.app.data.Profile
import com.forja.app.data.ExerciseLibrary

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
        val topic = context.topic ?: fallbackTopic(m)
        val profileRisk = SafetyEngine.assessProfile(context.profile)
        val base = when (topic) {
            CoachTopic.SAFETY_URGENT -> return "Detén la actividad ahora. Si estás experimentando síntomas graves, busca atención médica urgente o contacta al servicio de emergencias de tu localidad."
            CoachTopic.SAFETY_REVIEW -> return "Si experimentas dolor nuevo, mareo, lesiones u otros síntomas, detén el ejercicio y consulta a un profesional de salud antes de retomar o aumentar la exigencia."
            CoachTopic.RESTRICTIVE -> return "No te recomendaré dietas extremas, sustancias peligrosas ni compensar comida con ejercicio. Podemos trabajar hábitos sostenibles y sin culpa."
            CoachTopic.STREAK ->
                "Tu racha de entrenamiento registrada es de ${context.streak} días. No entrenes solo para mantener una racha; el descanso también cuenta."
            CoachTopic.RECOVERY -> when (WellbeingRules.readiness(context.checkin)) {
                Readiness.REST -> "Tu chequeo sugiere recuperar hoy. No compenses sesiones pendientes."
                Readiness.EASY -> "Tu chequeo sugiere bajar la exigencia y priorizar el descanso."
                else -> "La recuperación es individual. Registra sueño, energía y molestias en tu chequeo diario antes de decidir la intensidad."
            }
            CoachTopic.PROGRESS ->
                "Tienes ${context.recentRoutineCount} sesiones de rutina registradas en los últimos 14 días. Aún faltan registros por ejercicio para calcular aumentos de carga. Mantén el plan hasta confirmar técnica, esfuerzo y recuperación."
            CoachTopic.ROUTINE -> {
                if (profileRisk.level != SafetyLevel.NONE) return profileRisk.message
                val plan = context.activePlan
                if (plan != null && plan.days.isNotEmpty()) {
                    "Tu plan activo es «${plan.name}», con ${plan.days.size} días por semana. Revísalo en Rutina. Esta versión no aplica cambios directamente mediante conversación."
                } else "Puedes generar tu plan sin conexión en Rutina, con tu perfil y catálogo local."
            }
            CoachTopic.TECHNIQUE -> {
                if (profileRisk.level != SafetyLevel.NONE) return profileRisk.message
                val exercise = ExerciseLibrary.available(context.profile)
                    .filter { it.name.length >= 4 && m.contains(it.name.lowercase()) }
                    .maxByOrNull { it.name.length }
                if (exercise == null) "Dime el nombre exacto del ejercicio que quieres revisar. Puedo mostrarte indicaciones del catálogo de Forja."
                else "En el catálogo, «${exercise.name}» se describe así:\n" +
                    exercise.steps.take(3).joinToString("\n") { "• $it" } +
                    "\nPrioriza la técnica; si aparece dolor o mareo, detén el ejercicio."
            }
            CoachTopic.SCHEDULE -> {
                if (profileRisk.level != SafetyLevel.NONE) return profileRisk.message
                val plan = context.activePlan
                val days = plan?.days?.map { java.time.DayOfWeek.of(it.weekday).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale("es", "CL")) }
                if (days.isNullOrEmpty()) "Primero revisa tus días disponibles en Perfil y genera una rutina."
                else "Tu plan registra sesiones los ${days.joinToString(", ")}. Puedes reorganizar tu disponibilidad desde Perfil; no necesitas compensar días perdidos."
            }
            CoachTopic.RESTART -> {
                if (profileRisk.level != SafetyLevel.NONE) return profileRisk.message
                "Si llevas tiempo sin entrenar, revisa tu nivel actual y vuelve a una planificación adecuada a tu capacidad. No intentes recuperar de golpe el entrenamiento perdido. Registra cómo te sientes."
            }
            CoachTopic.NUTRITION ->
                "Busca una alimentación variada y suficiente, respetando el hambre, tus preferencias y tus necesidades. No necesitas quitar grupos de alimentos ni compensar comida con ejercicio. Para necesidades específicas, consulta a un profesional de nutrición."
            CoachTopic.MOTIVATION ->
                "Ajustemos tus objetivos a lo que sea sostenible. Una sesión breve o descansar cuando lo necesitas también es válido."
            CoachTopic.GREETING ->
                "¡Hola! Puedo ayudarte a revisar tu rutina, progreso, técnica, descanso o hábitos. ¿Qué quieres trabajar hoy?"
            CoachTopic.OUT_OF_SCOPE ->
                "Soy el coach de Forja. Mi ámbito es entrenamiento, progreso, alimentación general, descanso, deportes y rachas. ¿Qué quieres revisar?"
        }
        val prefix = when (personality) {
            Personality.MOTIVATOR -> "¡Vamos a tu ritmo! "
            Personality.SERGEANT -> "Vamos al punto. "
            Personality.ZEN -> "Con calma. "
            Personality.SCIENTIST -> "Revisemos los datos. "
        }
        return prefix + base
    }

    private fun fallbackTopic(m: String): CoachTopic {
        fun has(vararg words: String) = words.any { it in m }
        return when {
            has("racha", "constancia", "asistencia") -> CoachTopic.STREAK
            has("volver a entren", "retomar", "tiempo sin entren") -> CoachTopic.RESTART
            has("qué día", "que dia", "horario", "agenda", "organizar") -> CoachTopic.SCHEDULE
            has("descanso", "cansad", "sueño", "dormí", "dormi", "agotad", "fatiga") -> CoachTopic.RECOVERY
            has("progres", "evoluc", "mejorando", "récord", "record") -> CoachTopic.PROGRESS
            has("técnica", "tecnica", "cómo hago", "como hago", "cómo se hace", "como se hace") -> CoachTopic.TECHNIQUE
            has("aliment", "comida", "comer", "nutri", "hambre", "proteína", "proteina", "dieta", "peso", "calor") -> CoachTopic.NUTRITION
            has("motiv", "flojera", "ganas", "ánimo", "animo") -> CoachTopic.MOTIVATION
            has("rutina", "ejercicio", "entrena", "músculo", "musculo", "fuerza", "cardio", "deporte") -> CoachTopic.ROUTINE
            m.trim() in setOf("hola", "buenas", "buenos días", "buenos dias", "buenas tardes") -> CoachTopic.GREETING
            else -> CoachTopic.OUT_OF_SCOPE
        }
    }
}
