package com.forja.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.forja.app.ui.screens.Entry
import com.forja.app.ui.theme.Fx

/** Lo que cambia según de dónde se instala Forja. Esta es la versión de Google Play: la actualiza la tienda. */
object Store {
    const val MIN_AGE = 18
    /** Al invitar amigos se comparte una imagen con el QR, más el código escrito. */
    const val SHARE_QR = true
    /** Se agrega al enlace de invitación, para que la página ofrezca la tienda correcta. */
    const val LINK = "&t=play"
    const val DOWNLOAD = "https://play.google.com/store/apps/details?id=com.forja.pudo"

    fun start(context: Context) = Unit

    @Composable
    fun OnOpen() = Unit

    @Composable
    fun VersionEntry() {
        val context = LocalContext.current
        Entry(Icons.Rounded.SystemUpdate, "Versión ${BuildConfig.VERSION_NAME}", "Se actualiza desde Google Play", Fx.Lime) {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(DOWNLOAD))) }
        }
    }
}
