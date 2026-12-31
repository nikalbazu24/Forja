package com.forja.app.crash

import android.content.Context
import android.os.Build
import com.forja.app.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Reporte de errores:
 * si la app se cae, guarda el error en el teléfono; al volver a abrirla ofrece enviarlo.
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

    /** El error y lo que estabas haciendo llegan a quien administra Forja, sin cuentas ni páginas de por medio. */
    suspend fun send(context: Context, report: String, note: String) {
        (context.applicationContext as com.forja.app.ForjaApp).social.report("error", note.ifBlank { "Forja se cerró" }, report)
        clear(context)
    }
}
