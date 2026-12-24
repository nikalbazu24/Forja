package com.forja.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import androidx.exifinterface.media.ExifInterface
import com.forja.app.BuildConfig
import com.forja.app.domain.FoodItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

@Serializable
data class FoodGuess(val is_food: Boolean = false, val name: String = "", val items: List<FoodItem> = emptyList(), val left: Int = 0)

class FoodException(message: String) : Exception(message)

/** Una foto lista para enviar ([big]) y su miniatura para guardar ([thumb]), ambas en JPEG base64. */
class FoodShot(val big: String, val thumb: String)

/** Pide al servidor de Forja que identifique una comida. La clave de la IA nunca está en la app. */
object FoodAi {
    val enabled: Boolean get() = SocialApi.enabled
    /** Reemplazable en las pruebas: recibe el cuerpo y devuelve el código HTTP con su respuesta. */
    var transport: suspend (String) -> Pair<Int, String> = ::post

    suspend fun photo(who: String, shot: FoodShot) = ask(buildJsonObject { put("who", who); put("image", shot.big) }.toString())
    suspend fun text(who: String, text: String) = ask(buildJsonObject { put("who", who); put("text", text.take(300)) }.toString())

    private suspend fun ask(body: String): FoodGuess {
        val (code, res) = try { transport(body) } catch (e: IOException) { throw FoodException("No hay conexión. Puedes anotarlo a mano.") }
        if (code !in 200..299) throw FoodException(explain(code, runCatching { ForjaJson.parseToJsonElement(res).jsonObject["error"]?.jsonPrimitive?.content }.getOrNull()))
        val g = runCatching { ForjaJson.decodeFromString<FoodGuess>(res) }.getOrNull() ?: throw FoodException(explain(500, null))
        if (!g.is_food || g.items.isEmpty()) throw FoodException("No reconocí comida ahí. Prueba con otra foto, más de cerca y con luz.")
        return g
    }

    internal fun explain(code: Int, error: String?) = when (error) {
        "person" -> "Llegaste al máximo de fotos de hoy. Mañana se renueva; por ahora puedes anotarlo a mano."
        "quota" -> "El cupo gratis de hoy se acabó para todos. Mañana se renueva; por ahora puedes anotarlo a mano."
        "config" -> "La lectura de fotos aún no está encendida. Falta poner la clave de Gemini en Supabase. Puedes anotarlo a mano."
        "big" -> "La foto es demasiado grande. Prueba con otra."
        else -> "No se pudo leer la comida ($code). Prueba de nuevo o anótala a mano."
    }

    private suspend fun post(body: String): Pair<Int, String> = withContext(Dispatchers.IO) {
        val c = (URL("${BuildConfig.SUPABASE_URL}/functions/v1/food").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; doOutput = true; connectTimeout = 15_000; readTimeout = 70_000
            setRequestProperty("apikey", BuildConfig.SUPABASE_KEY); setRequestProperty("Authorization", "Bearer ${BuildConfig.SUPABASE_KEY}"); setRequestProperty("Content-Type", "application/json")
        }
        try {
            c.outputStream.use { it.write(body.toByteArray()) }
            val code = c.responseCode
            code to (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        } finally { c.disconnect() }
    }

    /** Lee la foto derecha y la reduce. Al volver a comprimirla se pierden la ubicación y los demás datos ocultos. */
    suspend fun read(context: Context, uri: Uri): FoodShot? = withContext(Dispatchers.IO) {
        runCatching {
            val r = context.contentResolver
            val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, b) }
            var sample = 1; while (maxOf(b.outWidth, b.outHeight) / (sample * 2) >= 1024) sample *= 2
            val src = r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return@runCatching null
            val turn = r.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0
            val k = minOf(1f, 1024f / maxOf(src.width, src.height))
            val big = Bitmap.createBitmap(src, 0, 0, src.width, src.height, Matrix().apply { postScale(k, k); postRotate(turn.toFloat()) }, true)
            val side = minOf(big.width, big.height)
            val thumb = Bitmap.createScaledBitmap(Bitmap.createBitmap(big, (big.width - side) / 2, (big.height - side) / 2, side, side), 220, 220, true)
            FoodShot(jpeg(big, 82), jpeg(thumb, 70))
        }.getOrNull()
    }
    private fun jpeg(b: Bitmap, q: Int) = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, q, it) }.toByteArray().let { Base64.encodeToString(it, Base64.NO_WRAP) }
}
