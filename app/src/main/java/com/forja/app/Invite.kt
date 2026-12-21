package com.forja.app

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Invitaciones de amigos que llegan por link (forja://amigo/FORJA-XXXX o la página web). */
object Invite {
    const val PAGE = "https://nikalbazu24.github.io/Forja/amigo/"
    const val DOWNLOAD = "https://github.com/nikalbazu24/Forja/releases/latest"

    /** Código pendiente de agregar; la pestaña Amigos lo toma y lo limpia. */
    var code by mutableStateOf<String?>(null)

    fun link(code: String) = "$PAGE?c=$code"

    fun shareText(code: String) =
        "¡Entrena conmigo en Forja! 🔥\nMi código de amigo: $code\n\n" +
            "Agrégame directo (abre la app): ${link(code)}\n\n" +
            "¿Aún no tienes Forja? Descárgala aquí: $DOWNLOAD"

    fun parse(uri: Uri?): String? {
        uri ?: return null
        val raw = when (uri.scheme) {
            "forja" -> uri.lastPathSegment ?: uri.host
            "https", "http" -> uri.getQueryParameter("c")
            else -> null
        } ?: return null
        val c = raw.trim().uppercase()
        val full = if (c.startsWith("FORJA-")) c else "FORJA-$c"
        return full.takeIf { Regex("FORJA-[A-Z0-9]{4,8}").matches(it) }
    }
}
