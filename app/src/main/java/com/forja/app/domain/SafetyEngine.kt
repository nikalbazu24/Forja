package com.forja.app.domain

import com.forja.app.data.DayEntry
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
    private val emergency = Regex(
        """\b(?:pech[oa] (?:me )?(?:duele|apretado|con dolor)|(?:dol[o0]r|duele|duele mucho|aprieta|presion|puntada|dolorcito|molestia|opresion) (?:\w+ ){0,4}(?:pech[o0]|pexo|torax)|desma[yi]\w*|me fui a negro|perdi (?:el conocimiento|la conciencia)|(?:me )?falt[ao] (?:el |mucho |de )?aire|me quede sin aire|sin aire|me ahogo|no (?:puedo|puedo ni|puedo bien|logro) (?:respirar|respir ar)|falta de aire|me cuesta respirar|no me entra (?:el )?aire|me falta (?:un poco de |el )?ayre|me falto (?:el )?aire|me estoy ahogando|no respiro bien|me desvaneci|me apreta el pecho|me duele el pecho|falta d aire|me falta la respiracion)\b"""
    )
    private val symptom = Regex("\\b(dolor\\w*|duele\\w*|mareo\\w*|maread\\w*|lesion\\w*|hinchazon|torcedura\\w*)\\b")
    private val restrictive = Regex(
        "\\b(ayuno extremo|dejar de comer|no comer nada|vomitar para|purgar\\w*|" +
            "laxantes para|compensar (la comida|lo que comi)|dieta extrema|deshidratarme|" +
            "anabolicos|esteroides|entrenar con dolor)\\b"
    )

    fun assessMessage(message: String): SafetyDecision {
        val m = normalize(message).replace(Regex("""\b(m|me) (duele|falta)\b"""), "me $2").replace(Regex("[^a-z0-9]+"), " ").trim()
        return when {
            urgent.containsMatchIn(m) || emergency.containsMatchIn(m) -> SafetyDecision(
                SafetyLevel.URGENT,
                "Detén la actividad ahora. Si estás experimentando esos síntomas, busca atención médica urgente o llama a emergencias (131 en Chile). No intentes continuar entrenando."
            )
            Regex("""\b(medicamento\w*|pastilla\w*|ibuprofeno|paracetamol|diagnostic\w*|dosis|farmaco\w*|remedio\w*|tratamiento\w*)\b""").containsMatchIn(m) ->
                SafetyDecision(SafetyLevel.REVIEW, "No puedo diagnosticar ni indicar tratamientos. Consulta a un profesional de salud.")
            Regex("""\b(peso (ideal|objetivo|meta)|cuanto (debo|deberia) pesar|dieta restrictiva|bajar \d+ (kg|kilos)|meta de peso)\b""").containsMatchIn(m) ||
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
