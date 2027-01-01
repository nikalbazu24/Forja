package com.forja.app.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.forja.app.BuildConfig
import com.forja.app.ForjaActivity
import com.forja.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

data class UpdateInfo(val tag: String, val build: Int, val apkUrl: String, val notes: String, val sizeBytes: Long)

/**
 * Actualizador: revisa la última versión publicada en GitHub Releases,
 * avisa con una notificación y descarga e instala el APK desde la app.
 */
object Updater {
    private const val CHANNEL = "forja_updates"
    private const val API = "https://api.github.com/repos/${BuildConfig.REPO}/releases/latest"

    /** Número de compilación desde una etiqueta tipo "v0.1.12" → 12. */
    private fun buildOf(tag: String): Int = tag.substringAfterLast('.').toIntOrNull() ?: 0

    suspend fun check(): UpdateInfo? = withContext(Dispatchers.IO) {
        if (BuildConfig.IA_TEST) return@withContext null   // «Forja IA» no debe ofrecer la Forja normal como actualización
        runCatching {
            val conn = (URL(API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000; readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Forja-Android")
            }
            if (conn.responseCode != 200) return@runCatching null
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = json.getString("tag_name")
            val assets = json.getJSONArray("assets")
            var url: String? = null; var size = 0L
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk")) { url = a.getString("browser_download_url"); size = a.optLong("size") }
            }
            val build = buildOf(tag)
            if (url == null || build <= BuildConfig.VERSION_CODE) null
            else UpdateInfo(tag, build, url, json.optString("body").take(600), size)
        }.getOrNull()
    }

    /** Descarga el APK informando el progreso (0..1). Devuelve el archivo listo para instalar. */
    suspend fun download(context: Context, info: UpdateInfo, onProgress: (Float) -> Unit): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val out = File(dir, "Forja-${info.tag}.apk")
            var link = info.apkUrl
            var conn: HttpURLConnection
            var hops = 0
            while (true) {
                conn = (URL(link).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false; connectTimeout = 15_000; readTimeout = 30_000
                    setRequestProperty("User-Agent", "Forja-Android")
                }
                val code = conn.responseCode
                if (code in 300..399 && hops < 5) { link = conn.getHeaderField("Location"); hops++; conn.disconnect(); continue }
                break
            }
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: info.sizeBytes
            conn.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024); var read: Int; var done = 0L
                    while (input.read(buf).also { read = it } != -1) {
                        output.write(buf, 0, read); done += read
                        if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            out
        }.getOrNull()
    }

    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun notify(context: Context, info: UpdateInfo) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Actualizaciones", NotificationManager.IMPORTANCE_DEFAULT))
        val pi = PendingIntent.getActivity(
            context, 2, Intent(context, ForjaActivity::class.java).putExtra("open_update", true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_mono)
            .setContentTitle("Nueva versión de Forja: ${info.tag}")
            .setLargeIcon(com.forja.app.ui.components.PudoArt.portrait(context, com.forja.app.domain.PudoMood.READY))
            .setContentText("Toca para actualizar. Tus datos y rachas se mantienen.")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(7, n) }
    }

    fun schedule(context: Context) {
        val req = PeriodicWorkRequestBuilder<UpdateWorker>(6, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("forja_update", ExistingPeriodicWorkPolicy.KEEP, req)
    }
}

class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val info = Updater.check() ?: return Result.success()
        val prefs = applicationContext.getSharedPreferences("forja_update", Context.MODE_PRIVATE)
        if (prefs.getString("notified", null) != info.tag) {
            Updater.notify(applicationContext, info)
            prefs.edit().putString("notified", info.tag).apply()
        }
        return Result.success()
    }
}
