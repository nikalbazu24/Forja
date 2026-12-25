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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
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

/** Un alimento reconocido y dónde está en la foto (de 0 a 1), si se sabe. */
class FoodSpot(val item: FoodItem, val x: Float?, val y: Float?)
class FoodEnd(val name: String, val cut: Boolean)

/** Pide al servidor de Forja que identifique una comida. La clave de la IA nunca está en la app. */
object FoodAi {
    val enabled: Boolean get() = SocialApi.enabled
    /** Reemplazable en las pruebas: recibe el cuerpo y devuelve el código HTTP con su respuesta. */
    var transport: suspend (String) -> Pair<Int, String> = ::post

    suspend fun photo(who: String, shot: FoodShot) = ask(buildJsonObject { put("who", who); put("image", shot.big) }.toString())
    suspend fun text(who: String, text: String) = ask(buildJsonObject { put("who", who); put("text", text.take(300)) }.toString())

    /** Como [transport], pero entrega cada línea apenas llega. */
    var lines: suspend (String, suspend (String) -> Unit) -> Int = ::stream

    /** Lee la foto y avisa cada alimento apenas se reconoce. */
    suspend fun live(who: String, shot: FoodShot, onItem: (FoodSpot) -> Unit): FoodEnd {
        var end: FoodEnd? = null; var error: String? = null; var n = 0
        val code = try {
            lines(buildJsonObject { put("who", who); put("image", shot.big); put("live", true) }.toString()) { l ->
                val o = runCatching { ForjaJson.parseToJsonElement(l).jsonObject }.getOrNull() ?: return@lines
                o["error"]?.let { error = it.jsonPrimitive.content }
                o["item"]?.let { i -> runCatching { ForjaJson.decodeFromString<FoodItem>(i.toString()) }.getOrNull()?.let { n++; onItem(FoodSpot(it, o["x"]?.jsonPrimitive?.floatOrNull, o["y"]?.jsonPrimitive?.floatOrNull)) } }
                if (o["done"] != null) end = FoodEnd(o["name"]?.jsonPrimitive?.content.orEmpty(), o["cut"]?.jsonPrimitive?.booleanOrNull == true)
            }
        } catch (e: IOException) { if (n == 0) throw FoodException("No hay conexión. Puedes anotarlo a mano."); 200 }
        if (n > 0) return end ?: FoodEnd("", true)
        // Si la lectura en vivo no estuvo disponible, se intenta una vez de la forma normal.
        if (end == null && (error == "server" || (error == null && code in 200..299))) return photo(who, shot).let { g -> g.items.forEach { onItem(FoodSpot(it, null, null)) }; FoodEnd(g.name, false) }
        if (end == null) throw FoodException(explain(code, error))
        throw FoodException(NOTHING)
    }
    private const val NOTHING = "No reconocí comida ahí. Prueba con otra foto, más de cerca y con luz."

    private suspend fun stream(body: String, onLine: suspend (String) -> Unit): Int = coroutineScope {
        val c = connect()
        // Al cerrar la cámara se corta la conexión de inmediato.
        val watch = launch { try { awaitCancellation() } finally { c.disconnect() } }
        try {
            val out = Channel<String>(Channel.UNLIMITED)
            val code = async(Dispatchers.IO) {
                try {
                    c.outputStream.use { it.write(body.toByteArray()) }
                    val code = c.responseCode
                    (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { r -> while (true) { val l = r.readLine() ?: break; if (l.isNotBlank()) out.trySend(l) } }
                    code
                } finally { out.close() }
            }
            for (l in out) onLine(l)
            code.await()
        } finally { watch.cancel() }
    }

    private suspend fun ask(body: String): FoodGuess {
        val (code, res) = try { transport(body) } catch (e: IOException) { throw FoodException("No hay conexión. Puedes anotarlo a mano.") }
        if (code !in 200..299) throw FoodException(explain(code, runCatching { ForjaJson.parseToJsonElement(res).jsonObject["error"]?.jsonPrimitive?.content }.getOrNull()))
        val g = runCatching { ForjaJson.decodeFromString<FoodGuess>(res) }.getOrNull() ?: throw FoodException(explain(500, null))
        if (!g.is_food || g.items.isEmpty()) throw FoodException(NOTHING)
        return g
    }

    internal fun explain(code: Int, error: String?) = when (error) {
        "person" -> "Llegaste al máximo de fotos de hoy. Mañana se renueva; por ahora puedes anotarlo a mano."
        "quota" -> "El cupo gratis de hoy se acabó para todos. Mañana se renueva; por ahora puedes anotarlo a mano."
        "config" -> "La lectura de fotos aún no está encendida. Falta poner la clave de Gemini en Supabase. Puedes anotarlo a mano."
        "big" -> "La foto es demasiado grande. Prueba con otra."
        else -> "No se pudo leer la comida ($code). Prueba de nuevo o anótala a mano."
    }

    private fun connect() = (URL("${BuildConfig.SUPABASE_URL}/functions/v1/food").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"; doOutput = true; connectTimeout = 15_000; readTimeout = 40_000
        setRequestProperty("apikey", BuildConfig.SUPABASE_KEY); setRequestProperty("Authorization", "Bearer ${BuildConfig.SUPABASE_KEY}"); setRequestProperty("Content-Type", "application/json")
    }

    private suspend fun post(body: String): Pair<Int, String> = withContext(Dispatchers.IO) {
        val c = connect()
        try {
            c.outputStream.use { it.write(body.toByteArray()) }
            val code = c.responseCode
            code to (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        } finally { c.disconnect() }
    }

    /** Abre una foto de la galería, derecha y ya reducida. */
    suspend fun open(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val r = context.contentResolver
            val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, b) }
            var sample = 1; while (maxOf(b.outWidth, b.outHeight) / (sample * 2) >= 1000) sample *= 2
            val src = r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return@runCatching null
            upright(src, r.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0)
        }.getOrNull()
    }
    /** Endereza y reduce a lo que cabe bien en la pantalla. */
    fun upright(src: Bitmap, turn: Int): Bitmap {
        val k = minOf(1f, 1600f / maxOf(src.width, src.height))
        return if (k == 1f && turn == 0) src else Bitmap.createBitmap(src, 0, 0, src.width, src.height, Matrix().apply { postScale(k, k); postRotate(turn.toFloat()) }, true)
    }
    /** Lo que se envía y la miniatura. Al volver a comprimir se pierden la ubicación y los demás datos ocultos. */
    suspend fun shot(b: Bitmap): FoodShot = withContext(Dispatchers.Default) {
        val k = minOf(1f, 800f / maxOf(b.width, b.height)); val big = if (k == 1f) b else Bitmap.createScaledBitmap(b, (b.width * k).toInt(), (b.height * k).toInt(), true)
        val side = minOf(big.width, big.height)
        FoodShot(jpeg(big, 76), jpeg(Bitmap.createScaledBitmap(Bitmap.createBitmap(big, (big.width - side) / 2, (big.height - side) / 2, side, side), 220, 220, true), 70))
    }
    private fun jpeg(b: Bitmap, q: Int) = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, q, it) }.toByteArray().let { Base64.encodeToString(it, Base64.NO_WRAP) }
}
