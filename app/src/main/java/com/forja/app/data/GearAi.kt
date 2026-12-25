package com.forja.app.data

import com.forja.app.BuildConfig
import com.forja.app.domain.Gear
import com.forja.app.domain.GearItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Un implemento que la IA vio en la foto, y dónde (de 0 a 1). */
@Serializable
data class GearSpot(val kind: String = "", val name: String = "", val kg: Float = 0f, val x: Float = 0.5f, val y: Float = 0.5f) {
    val item: GearItem get() {
        val g = runCatching { Gear.valueOf(kind.uppercase()) }.getOrDefault(Gear.OTHER)
        return GearItem(g, if (g == Gear.DUMBBELLS || g == Gear.KETTLEBELL) kg.coerceIn(0f, 60f) else 0f, if (g == Gear.OTHER) name.take(30) else "")
    }
}

@Serializable
private data class GearReply(val items: List<GearSpot> = emptyList())

/** Pide al servidor de Forja que reconozca los implementos de una foto. Usa la misma IA gratis de Comida; la clave nunca está en la app. */
object GearAi {
    val enabled: Boolean get() = SocialApi.enabled
    /** Reemplazable en las pruebas. */
    var transport: suspend (String) -> Pair<Int, String> = ::post

    suspend fun photo(who: String, shot: FoodShot): List<GearSpot> {
        val body = buildJsonObject { put("who", who); put("image", shot.big) }.toString()
        val (code, res) = try { transport(body) } catch (e: IOException) { throw FoodException("No hay conexión. Elige tus cosas de la lista.") }
        if (code !in 200..299) throw FoodException(explain(code, runCatching { ForjaJson.parseToJsonElement(res).jsonObject["error"]?.jsonPrimitive?.content }.getOrNull()))
        val r = runCatching { ForjaJson.decodeFromString<GearReply>(res) }.getOrNull() ?: throw FoodException(explain(500, null))
        if (r.items.isEmpty()) throw FoodException("No vi implementos ahí. Prueba con otra foto, con todo junto y con luz, o elígelos de la lista.")
        return r.items.take(10)
    }

    internal fun explain(code: Int, error: String?) = when (error) {
        "person" -> "Llegaste al máximo de fotos de hoy. Mañana se renueva; por ahora elige tus cosas de la lista."
        "quota" -> "El cupo gratis de hoy se acabó para todos. Mañana se renueva; por ahora elige tus cosas de la lista."
        "config" -> "La lectura de fotos aún no está encendida. Elige tus cosas de la lista."
        "big" -> "La foto es demasiado grande. Prueba con otra."
        else -> "No se pudo leer la foto ($code). Prueba de nuevo o elige tus cosas de la lista."
    }

    private suspend fun post(body: String): Pair<Int, String> = withContext(Dispatchers.IO) {
        val c = (URL("${BuildConfig.SUPABASE_URL}/functions/v1/gear").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; doOutput = true; connectTimeout = 15_000; readTimeout = 40_000
            setRequestProperty("apikey", BuildConfig.SUPABASE_KEY); setRequestProperty("Authorization", "Bearer ${BuildConfig.SUPABASE_KEY}"); setRequestProperty("Content-Type", "application/json")
        }
        try {
            c.outputStream.use { it.write(body.toByteArray()) }
            val code = c.responseCode
            code to (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        } finally { c.disconnect() }
    }
}
