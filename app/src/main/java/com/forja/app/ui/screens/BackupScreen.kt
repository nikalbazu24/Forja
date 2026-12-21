package com.forja.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.forja.app.ForjaApp
import com.forja.app.backup.BackupState
import com.forja.app.backup.GoogleBackup
import com.forja.app.ui.components.ForjaCard
import com.forja.app.ui.components.InfoBox
import com.forja.app.ui.components.PrimaryButton
import com.forja.app.ui.components.SecondaryButton
import com.forja.app.ui.components.TopBar
import com.forja.app.ui.theme.Fx
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

fun formatBackup(ms: Long): String =
    DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm").format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

@Composable
fun BackupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val backup = (context.applicationContext as ForjaApp).backup
    val scope = rememberCoroutineScope()
    val st by backup.state.collectAsState(initial = BackupState(null, 0))
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }
    fun run(block: suspend () -> String) {
        busy = true; msg = null
        scope.launch { msg = runCatching { block() }.getOrElse { it.message ?: "Algo falló." }; busy = false }
    }
    Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding()) {
        TopBar("Respaldo con Google", onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (!GoogleBackup.enabled) {
                InfoBox("El inicio con Google llegará en una próxima actualización.", title = "Muy pronto")
                return@Column
            }
            Text("Guarda una copia de tus rachas, sesiones, rutina, foto y cuenta de amigos. Si cambias de teléfono, la recuperas con tu cuenta de Google.",
                style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
            if (st.email == null) {
                PrimaryButton(if (busy) "Conectando…" else "Iniciar sesión con Google", Modifier.fillMaxWidth(), enabled = !busy) {
                    run {
                        val email = backup.signIn(context)
                        val remote = runCatching { backup.remoteBackupAt() }.getOrNull()
                        if (remote != null) { confirmRestore = true; "Encontré un respaldo del ${formatBackup(remote)}." }
                        else { backup.backupNow(); "¡Listo, $email! Hice tu primer respaldo." }
                    }
                }
            } else {
                ForjaCard {
                    Text("Conectado como", style = MaterialTheme.typography.labelMedium, color = Fx.Sub)
                    Text(st.email.orEmpty(), style = MaterialTheme.typography.titleMedium)
                    Text(if (st.lastBackup > 0) "Último respaldo: ${formatBackup(st.lastBackup)}" else "Aún sin respaldo", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                    Text("Se respalda solo cuando registras algo y una vez al día.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                }
                PrimaryButton(if (busy) "Respaldando…" else "Respaldar ahora", Modifier.fillMaxWidth(), enabled = !busy, icon = Icons.Rounded.CloudUpload) {
                    run { backup.backupNow(); "Respaldo guardado." }
                }
                SecondaryButton("Restaurar desde la nube", Modifier.fillMaxWidth(), icon = Icons.Rounded.CloudDownload) { confirmRestore = true }
                TextButton({ scope.launch { backup.signOut(); msg = "Sesión cerrada. Tus datos siguen en este teléfono." } }) { Text("Cerrar sesión de Google", color = Fx.Sub) }
            }
            msg?.let { InfoBox(it, color = if (it.startsWith("¡") || it.startsWith("Respaldo") || it.startsWith("Encontr") || it.startsWith("Sesión") || it.startsWith("Datos")) Fx.Lime else Fx.Danger) }
        }
    }
    if (confirmRestore) AlertDialog(
        onDismissRequest = { confirmRestore = false },
        title = { Text("¿Restaurar tu respaldo?") },
        text = { Text("Se reemplaza lo que hay en este teléfono por la copia de la nube.") },
        confirmButton = { TextButton({ confirmRestore = false; run { if (backup.restore()) "Datos restaurados. ¡Bienvenido de vuelta!" else "No hay respaldo en tu cuenta." } }) { Text("Restaurar", color = Fx.Ember) } },
        dismissButton = { TextButton({ confirmRestore = false; run { backup.backupNow(); "Respaldo guardado con lo de este teléfono." } }) { Text("No, respaldar este", color = Fx.Sub) } },
    )
}

/** Botón de la introducción: recuperar todo con Google sin repetir el registro. */
@Composable
fun RestoreFromGoogleButton() {
    if (!GoogleBackup.enabled) return
    val context = LocalContext.current
    val backup = (context.applicationContext as ForjaApp).backup
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    TextButton(enabled = !busy, onClick = {
        busy = true
        scope.launch {
            msg = runCatching {
                backup.signIn(context)
                if (backup.restore()) null else { backup.signOut(); "Esa cuenta no tiene respaldo de Forja." }
            }.getOrElse { it.message }
            busy = false
        }
    }) { Text(if (busy) "Buscando tu respaldo…" else "¿Ya usabas Forja? Restaurar con Google", color = Fx.Gold) }
    msg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Fx.Danger, modifier = Modifier.padding(horizontal = 24.dp)) }
}
