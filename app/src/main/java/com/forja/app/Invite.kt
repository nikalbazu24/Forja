package com.forja.app

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Invitaciones de amigos que llegan por link (forja://amigo/FORJA-XXXX o la página web). */
object Invite {
    const val PAGE = "https://nikalbazu24.github.io/Forja/amigo/"
    const val DOWNLOAD = Store.DOWNLOAD

    /** Código pendiente de agregar; la pestaña Amigos lo toma y lo limpia. */
    var code by mutableStateOf<String?>(null)

    /** Código de un grupo al que te invitaron; la pestaña Grupo lo toma y lo limpia. */
    var group by mutableStateOf<String?>(null)

    fun groupLink(code: String) = "$PAGE?g=$code${Store.LINK}"

    fun groupText(code: String, name: String) =
        "Únete a «$name» en Forja. Cada uno entrena lo suyo y cuidamos la racha juntos.\nCódigo del grupo: $code\n\n" +
            "Entra directo (abre la app): ${groupLink(code)}\n\n" +
            "¿Aún no tienes Forja? Descárgala aquí: $DOWNLOAD"

    fun groupCode(raw: String): String? {
        val c = raw.trim().uppercase().filter { it.isLetterOrDigit() }.removePrefix("GRUPO")
        return if (Regex("[A-Z0-9]{6}").matches(c)) "GRUPO-$c" else null
    }

    fun parseGroup(uri: Uri?): String? = when (uri?.scheme) {
        "forja" -> if (uri.host == "grupo") uri.lastPathSegment else null
        "https", "http" -> uri.getQueryParameter("g")
        else -> null
    }?.let { groupCode(it) }

    fun link(code: String) = "$PAGE?c=$code${Store.LINK}"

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
