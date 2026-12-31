package com.forja.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.forja.app.BuildConfig
import com.forja.app.ui.components.LogoMark
import com.forja.app.ui.theme.Fx
import com.forja.app.update.UpdateInfo
import com.forja.app.update.Updater
import kotlinx.coroutines.launch

/** Recuerda, solo mientras la app está abierta, que el usuario dijo "más tarde". */
object UpdateSession { var postponed: String? = null }

@Composable
fun UpdateDialog(info: UpdateInfo, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var failed by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!downloading) { UpdateSession.postponed = info.tag; onClose() } },
        icon = { com.forja.app.ui.components.Pudo(com.forja.app.domain.PudoMood.READY, Modifier.size(112.dp), moving = true) },
        title = { Text("Nueva versión: ${info.tag}") },
        text = {
            Column {
                Text("Tienes la v${BuildConfig.VERSION_NAME}. La nueva se instala encima: tus datos y rachas se mantienen.")
                if (downloading) {
                    Spacer(Modifier.height(14.dp))
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Fx.Surface2)) {
                        Box(Modifier.fillMaxWidth(progress).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Fx.brandH))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Descargando… ${(progress * 100).toInt()}%", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                }
                if (failed) {
                    Spacer(Modifier.height(8.dp))
                    Text("No se pudo descargar. Revisa tu conexión e inténtalo de nuevo.", color = Fx.Danger, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(8.dp))
                Text("Si Android lo pide, permite instalar apps desde Forja.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
        },
        confirmButton = {
            TextButton(enabled = !downloading, onClick = {
                downloading = true; failed = false
                scope.launch {
                    val apk = Updater.download(context, info) { progress = it }
                    downloading = false
                    if (apk != null) { Updater.install(context, apk); onClose() } else failed = true
                }
            }) { Text(if (failed) "Reintentar" else "Actualizar ahora", color = Fx.Ember) }
        },
        dismissButton = {
            TextButton(enabled = !downloading, onClick = { UpdateSession.postponed = info.tag; onClose() }) { Text("Más tarde", color = Fx.Sub) }
        },
    )
}
