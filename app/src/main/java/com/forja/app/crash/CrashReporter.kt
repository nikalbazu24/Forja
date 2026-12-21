package com.forja.app.crash

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.forja.app.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.net.URLEncoder

/**
 * Reporte de errores sin servidores ni cuentas extra:
 * si la app se cae, guarda el error; al volver a abrirla ofrece enviarlo,
 * y se crea directamente un "issue" en el repositorio de GitHub del desarrollador.
 */
object CrashReporter {
    private const val FILE = "last_crash.txt"

    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        val appContext = context.applicationContext
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val sw = StringWriter()
                error.printStackTrace(PrintWriter(sw))
                val text = buildString {
                    appendLine("Versión: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                    appendLine("Dispositivo: ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                    appendLine("Hilo: ${thread.name}")
                    appendLine()
                    append(sw.toString().take(5000))
                }
                File(appContext.filesDir, FILE).writeText(text)
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun pending(context: Context): String? = File(context.filesDir, FILE).takeIf { it.exists() }?.readText()

    fun clear(context: Context) { File(context.filesDir, FILE).delete() }

    fun send(context: Context, report: String, userNote: String) {
        val title = "Error en Forja ${BuildConfig.VERSION_NAME}: " + report.lineSequence()
            .firstOrNull { it.contains("Exception") || it.contains("Error") }?.trim()?.take(80).orEmpty()
        val body = buildString {
            if (userNote.isNotBlank()) { appendLine("**Qué estaba haciendo:** $userNote"); appendLine() }
            appendLine("```"); appendLine(report.take(5500)); appendLine("```")
        }
        val url = "https://github.com/${BuildConfig.REPO}/issues/new?labels=bug&title=" +
            URLEncoder.encode(title, "UTF-8") + "&body=" + URLEncoder.encode(body, "UTF-8")
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        clear(context)
    }
}
