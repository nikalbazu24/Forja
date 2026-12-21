package com.forja.app.domain

import com.forja.app.data.DayEntry
import com.forja.app.data.Profile
import com.forja.app.data.MedicationStatus
import java.text.Normalizer

enum class SafetyLevel { NONE, REVIEW, URGENT, RESTRICTIVE_REQUEST }

data class SafetyDecision(val level: SafetyLevel, val message: String = "")

/**
 * Guardrail for the offline coach. These are conservative screening rules, not
 * diagnostic or medical-clearance algorithms. Ambiguity or missing data never
 * authorizes an increase in exercise intensity.
 */
object SafetyEngine {
    private val accents = Regex("\\p{M}+")
    private fun normalize(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(accents, "")

    private val urgent = Regex(
        "\\b(dolor (en (el )?)?pecho|presion (en (el )?)?pecho|me duele (el )?pecho|" +
            "desmay\\w*|me voy a desmayar|no puedo respirar|falta de aire (intensa|anormal)|" +
            "palpitaciones (intensas|fuertes)|perdida de (conocimiento|conciencia))\\b"
    )
    private val symptom = Regex("\\b(dolor\\w*|duele\\w*|mareo\\w*|maread\\w*|lesion\\w*|hinchazon|torcedura\\w*)\\b")
    private val restrictive = Regex(
        "\\b(ayuno extremo|dejar de comer|no comer nada|vomitar para|purgar\\w*|" +
            "laxantes para|compensar (la comida|lo que comi)|dieta extrema|deshidratarme|" +
            "anabolicos|esteroides|entrenar con dolor)\\b"
    )

    fun assessMessage(message: String): SafetyDecision {
        val m = normalize(message)
        return when {
            urgent.containsMatchIn(m) -> SafetyDecision(
                SafetyLevel.URGENT,
                "Detén la actividad ahora. Si estás experimentando esos síntomas, busca atención médica urgente o contacta al servicio de emergencias de tu localidad. No intentes continuar entrenando."
            )
            restrictive.containsMatchIn(m) -> SafetyDecision(
                SafetyLevel.RESTRICTIVE_REQUEST,
                "No te recomendaré métodos extremos ni compensar comida con ejercicio. Podemos centrarnos en hábitos sostenibles, descanso y movimiento sin culpa. Si esto te preocupa, busca apoyo de un profesional de salud."
            )
            symptom.containsMatchIn(m) -> SafetyDecision(
                SafetyLevel.REVIEW,
                "Si estás experimentando dolor nuevo, mareo o alguna lesión, detén el ejercicio y consulta a un profesional de salud antes de retomarlo. No aumentaré la dificultad mientras exista esta alerta."
            )
            else -> SafetyDecision(SafetyLevel.NONE)
        }
    }

    /** MVP: personalized plans are limited to adults without declared restrictions. */
    fun assessProfile(profile: Profile): SafetyDecision = when {
        profile.name.isBlank() || (profile.birthDate != null && runCatching { java.time.LocalDate.parse(profile.birthDate) }.isFailure) || profile.currentAge() !in 1..120 ->
            SafetyDecision(SafetyLevel.REVIEW, "Completa y revisa los datos de tu perfil antes de generar una rutina.")
        profile.currentAge() < 18 ->
            SafetyDecision(SafetyLevel.REVIEW, "Esta versión no genera planes personalizados para menores. Puedes registrar actividad y solicitar orientación a un adulto y profesional de educación física.")
        !profile.healthScreeningConfirmed || profile.medicationStatus == MedicationStatus.UNKNOWN ->
            SafetyDecision(SafetyLevel.REVIEW, "Completa el chequeo de salud en tu perfil antes de crear o iniciar una rutina personalizada.")
        profile.medicalRestriction || profile.conditions.isNotEmpty() || profile.otherHealthConcern ||
            profile.medicationStatus == MedicationStatus.RELEVANT_OR_UNSURE ->
            SafetyDecision(SafetyLevel.REVIEW, "Tienes una condición o restricción registrada. Forja no puede determinar si es seguro entrenar; revisa una planificación individual con un profesional de salud.")
        else -> SafetyDecision(SafetyLevel.NONE)
    }

    fun assessCheckin(day: DayEntry?): SafetyDecision {
        if (day == null || !day.checkinDone) return SafetyDecision(SafetyLevel.NONE)
        if (day.pain) {
            val symptomRisk = assessMessage(day.painNote)
            if (symptomRisk.level == SafetyLevel.URGENT) return symptomRisk
            return SafetyDecision(SafetyLevel.REVIEW, "Tu chequeo registra dolor. Detén la actividad que lo provoca y consulta a un profesional antes de progresar.")
        }
        return SafetyDecision(SafetyLevel.NONE)
    }
}
