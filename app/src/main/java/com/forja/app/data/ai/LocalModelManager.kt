package com.forja.app.data.ai

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import com.forja.app.domain.CoachTopic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

enum class ForjaModel(
    val label: String, val sizeLabel: String, val fileName: String,
    val url: String, val sha256: String, val maxBytes: Long, val minMemory: Long
) {
    LIGHT(
        "Qwen 0,5B · Ligero", "491 MB", "qwen2.5-0.5b-instruct-q4_k_m.gguf",
        "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf",
        "74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db",
        550_000_000L, 3_000_000_000L
    ),
    STANDARD(
        "Qwen 1,5B · Estándar", "1,12 GB", "qwen2.5-1.5b-instruct-q4_k_m.gguf",
        "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf",
        "6a1a2eb6d15622bf3c96857206351ba97e1af16c30d7a74ee38970e434e9407e",
        1_250_000_000L, 5_000_000_000L
    );

    companion object {
        fun byHash(hash: String): ForjaModel? = entries.firstOrNull { it.sha256 == hash }
    }
}

data class ModelState(
    val nativeAvailable: Boolean,
    val installed: Set<ForjaModel> = emptySet(),
    val active: ForjaModel? = null,
    val busy: Boolean = false,
    val percent: Int? = null,
    val notice: String? = null
)

/**
 * All installed weights are in app-private, non-backup storage. Only pinned,
 * publisher-provided SHA-256 digests may reach the native GGUF parser.
 * Downloading weights is optional and never transmits conversation/profile data.
 */
class LocalModelManager(context: Context) {
    private val app = context.applicationContext
    private val directory = File(app.noBackupFilesDir, "forja_models")
    private val prefs = app.getSharedPreferences("forja_model_selection", Context.MODE_PRIVATE)
    private val lock = Mutex()
    private val verified = mutableSetOf<ForjaModel>()
    private val rejected = mutableSetOf<ForjaModel>()
    private val systemPrompt by lazy { app.assets.open("ai/coach_router_v1.txt").bufferedReader().use { it.readText() } }
    private fun file(model: ForjaModel) = File(directory, model.fileName)
    private fun installed() = ForjaModel.entries.filter { it !in rejected && file(it).isFile }.toSet()
    private fun snapshot(notice: String? = null, busy: Boolean = false, percent: Int? = null): ModelState {
        val installed = installed()
        val selected = ForjaModel.entries.firstOrNull { it.name == prefs.getString("active", null) && it in installed }
        return ModelState(NativeLocalAi.available, installed, selected, busy, percent, notice)
    }
    // Native process termination cannot be caught as a Kotlin exception. On a
    // following launch, disable the selected model after an interrupted native call.
    private val previousInterrupted = prefs.getBoolean("native_inference_pending", false).also {
        if (it) prefs.edit().remove("active").remove("native_inference_pending").apply()
    }
    private val mutableState = MutableStateFlow(snapshot(
        if (previousInterrupted) "La inferencia anterior quedó interrumpida. El coach básico se activó por seguridad." else null
    ))
    val state: StateFlow<ModelState> = mutableState.asStateFlow()

    private fun update(notice: String? = null, busy: Boolean = false, percent: Int? = null) {
        mutableState.value = snapshot(notice, busy, percent)
    }

    private fun memoryIssue(model: ForjaModel): String? {
        if (!NativeLocalAi.available) return "Este APK o dispositivo no tiene un motor nativo compatible. El coach básico sigue disponible."
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        if (mem.totalMem < model.minMemory) return "La memoria total de este teléfono es insuficiente para el perfil seleccionado. Usa el coach básico o el modelo más ligero."
        if (mem.lowMemory || mem.availMem < (if (model == ForjaModel.LIGHT) 750_000_000L else 1_600_000_000L))
            return "Hay poca memoria disponible. Cierra otras aplicaciones o usa el coach básico."
        return null
    }

    suspend fun select(model: ForjaModel?) = withContext(Dispatchers.IO) {
        lock.withLock {
            if (model != null && model !in installed()) { update("Primero instala el modelo."); return@withLock }
            prefs.edit().putString("active", model?.name).apply()
            update(if (model == null) "El coach básico activo." else "Modelo seleccionado. Se verificará antes de usar.")
        }
    }

    suspend fun remove(model: ForjaModel) = withContext(Dispatchers.IO) {
        lock.withLock {
            if (file(model).exists() && !file(model).delete()) {
                update("No se pudo eliminar el archivo."); return@withLock
            }
            verified.remove(model)
            rejected.remove(model)
            if (prefs.getString("active", null) == model.name) prefs.edit().remove("active").apply()
            update("Modelo eliminado del almacenamiento de Forja.")
        }
    }

    suspend fun download(model: ForjaModel) = withContext(Dispatchers.IO) {
        lock.withLock {
            memoryIssue(model)?.let { update(it); return@withLock }
            var connection: HttpURLConnection? = null
            try {
                directory.mkdirs()
                if (directory.usableSpace < model.maxBytes + 100_000_000L) {
                    update("No hay espacio libre suficiente para descargar el modelo."); return@withLock
                }
                update("Descargando pesos desde el repositorio oficial…", true, 0)
                val conn = URL(model.url).openConnection() as HttpURLConnection
                connection = conn
                conn.connectTimeout = 20000
                conn.readTimeout = 20000
                conn.instanceFollowRedirects = true
                conn.connect()
                if (conn.responseCode !in 200..299 || conn.url.protocol != "https") {
                    update("No se pudo descargar el archivo oficial. Puedes importarlo manualmente."); return@withLock
                }
                if (conn.contentLengthLong > model.maxBytes) {
                    update("El archivo supera el tamaño admitido."); return@withLock
                }
                conn.inputStream.use { copyVerified(it, model, conn.contentLengthLong) }
            } catch (e: CancellationException) {
                update("Descarga cancelada."); throw e
            } catch (_: Exception) {
                update("Descarga fallida. Puedes intentar nuevamente o importar el GGUF oficial.")
            } finally { connection?.disconnect() }
        }
    }

    suspend fun importModel(uri: Uri) = withContext(Dispatchers.IO) {
        lock.withLock {
            if (!NativeLocalAi.available) { update("Este APK no incluye el motor nativo."); return@withLock }
            try {
                directory.mkdirs()
                update("Verificando archivo local…", true)
                val stream = app.contentResolver.openInputStream(uri)
                if (stream == null) { update("No se pudo abrir el archivo."); return@withLock }
                stream.use { copyVerified(it, null, -1L) }
            } catch (e: CancellationException) {
                update("Importación cancelada."); throw e
            } catch (_: Exception) {
                update("No se pudo importar el archivo. Selecciona un GGUF oficial compatible.")
            }
        }
    }

    private suspend fun copyVerified(input: InputStream, expected: ForjaModel?, totalLength: Long) {
        val temp = File.createTempFile("weights-", ".part", directory)
        try {
            val cap = expected?.maxBytes ?: ForjaModel.entries.maxOf { it.maxBytes }
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(256 * 1024)
            var total = 0L
            var lastPercent = -1
            temp.outputStream().buffered().use { out ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    total += read
                    require(total <= cap) { "file too large" }
                    digest.update(buffer, 0, read)
                    out.write(buffer, 0, read)
                    if (totalLength > 0) {
                        val percent = ((total * 100L) / totalLength).toInt().coerceIn(0, 99)
                        if (percent != lastPercent) {
                            lastPercent = percent
                            update("Descargando y verificando pesos…", true, percent)
                        }
                    }
                }
            }
            val hash = digest.digest().hex()
            val model = ForjaModel.byHash(hash)
            if (model == null || (expected != null && expected != model)) {
                update("El SHA-256 no corresponde a los pesos oficiales admitidos. Archivo rechazado."); return
            }
            memoryIssue(model)?.let { update(it); return }
            currentCoroutineContext().ensureActive()
            val target = file(model)
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            verified.add(model)
            rejected.remove(model)
            prefs.edit().putString("active", model.name).apply()
            update("Modelo verificado e instalado. Ya puedes usarlo sin internet.", false, 100)
        } finally {
            temp.delete()
        }
    }

    /** No model-generated message is exposed. A missing/failed runtime returns null for deterministic fallback. */
    suspend fun topic(message: String): CoachTopic? = CoachTopic.parse(infer(systemPrompt, message, ""))

    suspend fun infer(system: String, message: String, schema: String): String? = withContext(Dispatchers.IO) {
        if (lock.isLocked) return@withContext null
        lock.withLock {
            val active = mutableState.value.active ?: return@withLock null
            memoryIssue(active)?.let { update(it); return@withLock null }
            try {
                if (active !in verified) {
                    update("Verificando integridad del modelo…", true)
                    val digest = MessageDigest.getInstance("SHA-256")
                    val buffer = ByteArray(256 * 1024)
                    file(active).inputStream().buffered().use { input ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            if (n > 0) digest.update(buffer, 0, n)
                        }
                    }
                    if (digest.digest().hex() != active.sha256) {
                        rejected.add(active)
                        prefs.edit().remove("active").apply()
                        update("El archivo instalado no supera la verificación. El coach básico sigue activo.")
                        return@withLock null
                    }
                    verified.add(active)
                }
                update("Procesando en el teléfono…", true)
                // Commit before entering JNI. A native abort/kill leaves the marker
                // and prevents automatic reuse after a process restart.
                if (!prefs.edit().putBoolean("native_inference_pending", true).commit()) {
                    update("No se pudo preparar la inferencia segura. Respuesta del coach básico.")
                    return@withLock null
                }
                val result = try {
                    NativeLocalAi.generate(file(active).absolutePath, system, message, schema)
                } finally {
                    prefs.edit().remove("native_inference_pending").commit()
                }
                if (result == null) {
                    update("No se completó la inferencia local; respuesta del coach básico.")
                } else {
                    update("Consulta interpretada localmente por ${active.label}.")
                }
                result
            } catch (e: CancellationException) {
                NativeLocalAi.cancel()
                update("Consulta cancelada."); throw e
            } catch (_: Exception) {
                update("No se pudo utilizar el modelo; respuesta del coach básico.")
                null
            } catch (_: OutOfMemoryError) {
                update("Falta memoria. Sigo con el coach básico.")
                null
            } catch (_: LinkageError) {
                update("Motor nativo no disponible; respuesta del coach básico.")
                null
            }
        }
    }

    fun cancelInference() = NativeLocalAi.cancel()

    private fun ByteArray.hex(): String = joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
