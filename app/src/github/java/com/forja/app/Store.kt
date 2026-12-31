package com.forja.app

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.forja.app.ui.screens.Entry
import com.forja.app.ui.screens.UpdateDialog
import com.forja.app.ui.screens.UpdateSession
import com.forja.app.ui.theme.Fx
import com.forja.app.update.UpdateInfo
import com.forja.app.update.Updater
import kotlinx.coroutines.launch

/** Lo que cambia según de dónde se instala Forja. Esta es la versión de GitHub: se actualiza sola. */
object Store {
    const val MIN_AGE = 0
    /** En esta versión se comparte solo el texto con el enlace. */
    const val SHARE_QR = false
    /** Se agrega al enlace de invitación, para que la página ofrezca la tienda correcta. */
    const val LINK = ""
    const val DOWNLOAD = "https://github.com/nikalbazu24/Forja/releases/latest"

    fun start(context: Context) = Updater.schedule(context)

    /** Al abrir la app: ofrece la versión nueva, si la hay. */
    @Composable
    fun OnOpen() {
        var update by remember { mutableStateOf<UpdateInfo?>(null) }
        LaunchedEffect(Unit) { Updater.check()?.let { if (it.tag != UpdateSession.postponed) update = it } }
        update?.let { UpdateDialog(it) { update = null } }
    }

    /** La fila de Ajustes. */
    @Composable
    fun VersionEntry() {
        val scope = rememberCoroutineScope()
        var update by remember { mutableStateOf<UpdateInfo?>(null) }
        var checking by remember { mutableStateOf(false) }
        var upToDate by remember { mutableStateOf(false) }
        Entry(Icons.Rounded.SystemUpdate, if (checking) "Buscando…" else if (upToDate) "Tienes la última versión" else "Buscar actualizaciones", "Versión ${BuildConfig.VERSION_NAME}", Fx.Lime) {
            if (!checking) { checking = true; scope.launch { update = Updater.check(); upToDate = update == null; checking = false } }
        }
        update?.let { UpdateDialog(it) { update = null } }
    }
}
