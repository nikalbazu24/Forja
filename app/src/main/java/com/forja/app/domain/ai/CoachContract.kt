package com.forja.app.domain.ai

import com.forja.app.data.*
import com.forja.app.domain.*
import kotlinx.serialization.json.JsonPrimitive

fun interface CoachModel {
    suspend fun generate(system: String, message: String, grammar: String): String?
}

data class PudoReply(val text: String, val generated: Boolean = false, val change: PlanChange? = null)

// Only the exact JSON strings accepted by the grammar map to a reply.
// The model writes the framing. Facts are interpolated after validation.
class CoachContract(personality: Personality, private val fact: String, changes: List<PlanChange>) {
    private val openings = when (personality) {
        Personality.MOTIVATOR -> listOf("¡Vamos juntos!", "¡Aquí estoy!", "Cuenta conmigo.")
        Personality.SERGEANT -> listOf("Al grano.", "Vamos al punto.", "Escucha.")
        Personality.ZEN -> listOf("Vamos con calma.", "A tu ritmo.", "Paso a paso.")
        Personality.SCIENTIST -> listOf("Veamos los datos.", "Vamos por partes.", "Revisemos lo que sabemos.")
    }
    private val endings = if (changes.isEmpty() && fact.endsWith("?")) listOf("")
        else if (changes.isEmpty()) listOf("", " ¿Qué quieres revisar ahora?", " ¿Seguimos?")
        else listOf(" ¿Te sirve así?", " ¿Lo cambiamos?", " Tú decides.")
    private val actions = if (changes.isEmpty()) mapOf("null" to null) else changes.associateBy {
        if (it.replacement != null) """{"op":"sustituir","dia":${it.day},"id":"${it.id}","nuevo":"${it.replacement}","pos":${it.slot}}"""
        else """{"op":"reducir","dia":${it.day},"id":"${it.id}","pos":${it.slot}}"""
    }
    private fun quote(s: String) = JsonPrimitive(s).toString()
    private fun alternatives(parts: Collection<String>) = parts.joinToString(" | ", "(", ")") { quote(it) }
    val grammar = "root ::= " + listOf(
        quote("{\"inicio\":"), alternatives(openings.map(::quote)), quote(",\"cierre\":"),
        alternatives(endings.map(::quote)), quote(",\"cambio\":"), alternatives(actions.keys), quote("}")
    ).joinToString(" ")
    private val allowed = buildMap {
        for (a in openings) for (b in endings) for ((json, change) in actions) {
            val raw = """{"inicio":${quote(a)},"cierre":${quote(b)},"cambio":$json}"""
            put(raw, PudoReply("$a $fact$b", true, change))
        }
    }
    val example get() = allowed.keys.first()
    suspend fun reply(model: CoachModel, question: String): PudoReply? {
        if (SafetyEngine.assessMessage(question).level != SafetyLevel.NONE) return null
        val system = "Eres Pudo, el pudú de Forja. Redacta en español un inicio y un cierre para la respuesta. " +
            "Elige según el ánimo del usuario. Devuelve solo JSON. Inicios: $openings. Cierres: $endings. " +
            "Respuesta: ${fact.take(420)}. Opciones de cambio: ${actions.keys}. Ejemplo: $example"
        val raw = try {
            model.generate(system, question, grammar) ?: return null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        return allowed[raw]?.takeIf { SafetyEngine.assessMessage(it.text).level == SafetyLevel.NONE }
    }
}
