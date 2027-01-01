package com.forja.app.ui.screens

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.forja.app.BuildConfig
import com.forja.app.ForjaApp
import com.forja.app.backup.BackupState
import com.forja.app.data.Blocked
import com.forja.app.data.FriendProfile
import com.forja.app.data.Report
import com.forja.app.ui.components.Avatar
import com.forja.app.ui.components.Chips
import com.forja.app.ui.components.ForjaCard
import com.forja.app.ui.components.Group
import com.forja.app.ui.components.Hair
import com.forja.app.ui.components.InfoBox
import com.forja.app.ui.components.LineRow
import com.forja.app.ui.components.PrimaryButton
import com.forja.app.ui.components.ScreenScaffold
import com.forja.app.ui.components.SecondaryButton
import com.forja.app.ui.components.SwitchRow
import com.forja.app.ui.components.pressable
import com.forja.app.ui.theme.Fx
import kotlinx.coroutines.launch

/** Las páginas públicas de Forja. */
object Pages {
    private const val ROOT = "https://nikalbazu24.github.io/Forja"
    const val PRIVACY = "$ROOT/privacidad/"
    const val TERMS = "$ROOT/condiciones/"
    const val DELETE = "$ROOT/borrar-cuenta/"
    fun open(context: Context, url: String) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}

private fun app(context: Context) = context.applicationContext as ForjaApp
private val phone get() = "Forja ${BuildConfig.VERSION_NAME} · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}"

// ─────────────────────────── Privacidad y mis datos ───────────────────────────

@Composable
fun PrivacyScreen(nav: NavController, onBack: () -> Unit) {
    val context = LocalContext.current
    val app = remember { app(context) }
    val scope = rememberCoroutineScope()
    val account by app.social.account.collectAsState(initial = null)
    val backup by app.backup.state.collectAsState(initial = BackupState(null, 0))
    var blocked by remember { mutableStateOf<List<Blocked>>(emptyList()) }
    LaunchedEffect(account?.id) { blocked = if (account == null) emptyList() else runCatching { app.social.blocked() }.getOrDefault(emptyList()) }
    var team by remember { mutableStateOf(true) }
    var cloud by remember { mutableStateOf(true) }
    var here by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    val hasTeam = account != null; val hasCloud = backup.email != null
    val picked = listOfNotNull("tu perfil de amigos y grupos".takeIf { hasTeam && team }, "tu respaldo de Google".takeIf { hasCloud && cloud }, "todo lo de este teléfono".takeIf { here })

    ScreenScaffold("Privacidad y mis datos", onBack) {
        Text("Tus registros viven en este teléfono. Al servidor de Forja solo van tu perfil para amigos y grupos, y tu respaldo, si los creaste.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
        Group {
            Entry(Icons.Rounded.Description, "Política de privacidad", "Qué se guarda, dónde y para qué", Fx.Blue) { Pages.open(context, Pages.PRIVACY) }; Hair()
            Entry(Icons.Rounded.Handshake, "Condiciones de uso", "Lo que se permite entre amigos y grupos", Fx.Gold) { Pages.open(context, Pages.TERMS) }
        }
        if (hasTeam) {
            Text("Personas bloqueadas", style = MaterialTheme.typography.titleLarge)
            if (blocked.isEmpty()) Text("No has bloqueado a nadie. Puedes hacerlo desde el perfil de un amigo o de alguien de tu grupo.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
            else Group {
                blocked.forEachIndexed { i, b ->
                    if (i > 0) Hair()
                    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(b.name, "", b.color, 40.dp); Spacer(Modifier.width(12.dp))
                        Text(b.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        TextButton({ scope.launch { runCatching { app.social.block(b.id, false) }.onSuccess { blocked = blocked - b }.onFailure { note = it.message.orEmpty() to false } } }) { Text("Desbloquear", color = Fx.Ember) }
                    }
                }
            }
        }
        Text("Borrar mis datos", style = MaterialTheme.typography.titleLarge)
        Group {
            val air = Modifier.padding(vertical = 8.dp)
            if (hasTeam) { Column(air) { SwitchRow("Mi perfil de amigos y grupos", team, "Con tus amistades, tus grupos, tu actividad y tus reacciones") { team = it } }; Hair() }
            if (hasCloud) { Column(air) { SwitchRow("Mi respaldo de Google", cloud, "La copia guardada con ${backup.email}") { cloud = it } }; Hair() }
            Column(air) { SwitchRow("Todo lo de este teléfono", here, "Rutina, rachas, comidas y medidas. La app queda como nueva") { here = it } }
        }
        PrimaryButton(if (busy) "Borrando…" else "Borrar lo elegido", Modifier.fillMaxWidth(), enabled = !busy && picked.isNotEmpty(), ink = true) { ask = true }
        note?.let { (t, ok) -> InfoBox(t, color = if (ok) Fx.Lime else Fx.Danger) }
        Group { Entry(Icons.Rounded.Language, "Borrar mi cuenta desde la web", "Sirve aunque ya no tengas la app", Fx.Sub) { Pages.open(context, Pages.DELETE) } }
    }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false }, containerColor = Fx.Surface,
        title = { Text("¿Borrar para siempre?") },
        text = { Text("Se borra ${joined(picked)}. No se puede deshacer." + if (here) " Al terminar, la app se cierra." else "") },
        confirmButton = {
            TextButton({
                ask = false; busy = true; note = null
                scope.launch {
                    // Primero lo del servidor: si algo falla, lo del teléfono queda intacto para volver a intentarlo.
                    val r = runCatching {
                        if (hasCloud && cloud) app.backup.deleteRemote()
                        if (hasTeam && team) app.social.deleteAccount()
                    }
                    busy = false
                    note = if (r.isSuccess) "Listo, se borró." to true else (r.exceptionOrNull()?.message ?: "No se pudo borrar. Revisa tu internet y prueba de nuevo.") to false
                    if (r.isSuccess && here) (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).clearApplicationUserData()
                }
            }) { Text("Borrar", color = Fx.Danger) }
        },
        dismissButton = { TextButton({ ask = false }) { Text("Cancelar", color = Fx.Sub) } },
    )
}

private fun joined(l: List<String>) = if (l.size < 2) l.joinToString() else l.dropLast(1).joinToString(", ") + " y " + l.last()

// ─────────────────────────── Condiciones del equipo ───────────────────────────

/** La casilla que se marca antes de crear un perfil. */
@Composable
internal fun TermsCheck(on: Boolean, onChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    Column {
        Row(Modifier.fillMaxWidth().pressable({ onChange(!on) }), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(on, onChange, colors = CheckboxDefaults.colors(checkedColor = Fx.Ember))
            Text("Acepto las condiciones de uso y la política de privacidad", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        }
        Row(Modifier.padding(start = 4.dp)) {
            TextButton({ Pages.open(context, Pages.TERMS) }) { Text("Leer condiciones", color = Fx.Ember) }
            TextButton({ Pages.open(context, Pages.PRIVACY) }) { Text("Leer política", color = Fx.Ember) }
        }
    }
}

/** Para quienes ya tenían perfil: se aceptan una vez. */
@Composable
internal fun TermsGate() {
    val context = LocalContext.current
    val social = remember { app(context).social }
    val scope = rememberCoroutineScope()
    val ok: Boolean? by social.terms.collectAsState(initial = null)
    var later by remember { mutableStateOf(false) }
    if (ok != false || later) return
    AlertDialog(
        onDismissRequest = { later = true }, containerColor = Fx.Surface,
        title = { Text("Las reglas para compartir") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Usa un nombre, una foto y una frase que respeten a los demás: nada sexual, violento, de odio ni de otra persona.")
                Text("Si alguien no lo cumple, puedes reportarlo o bloquearlo desde su perfil.")
                TextButton({ Pages.open(context, Pages.TERMS) }) { Text("Leer las condiciones completas", color = Fx.Ember) }
            }
        },
        confirmButton = { TextButton({ scope.launch { social.acceptTerms() } }) { Text("Acepto", color = Fx.Ember) } },
        dismissButton = { TextButton({ later = true }) { Text("Más tarde", color = Fx.Sub) } },
    )
}

// ─────────────────────────── Reportar y bloquear ───────────────────────────

/** Quitar, bloquear o reportar a un amigo. */
@Composable
internal fun FriendCare(f: FriendProfile, onRemove: () -> Unit, onGone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var block by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Group {
        LineRow(Icons.Rounded.PersonRemove, "Quitar de amigos", "Pueden volver a agregarse con el código", Fx.Sub, onClick = onRemove); Hair()
        LineRow(Icons.Rounded.Block, "Bloquear", "Dejan de verse y no podrá volver a agregarte", Fx.Danger, onClick = { block = true }); Hair()
        LineRow(Icons.Rounded.Flag, "Reportar", "Si su nombre, foto o frase no respetan las reglas", Fx.Danger, onClick = { report = true })
    }
    error?.let { InfoBox(it, color = Fx.Danger) }
    if (block) AlertDialog(
        onDismissRequest = { block = false }, containerColor = Fx.Surface,
        title = { Text("¿Bloquear a ${f.name}?") },
        text = { Text("Dejan de ser amigos y no podrá volver a agregarte. No le avisamos. Puedes desbloquear en Ajustes.") },
        confirmButton = { TextButton({ block = false; scope.launch { runCatching { app(context).social.block(f.id, true) }.onSuccess { onGone() }.onFailure { error = it.message } } }) { Text("Bloquear", color = Fx.Danger) } },
        dismissButton = { TextButton({ block = false }) { Text("Cancelar", color = Fx.Sub) } },
    )
    if (report) ReportSheet("perfil", "Reportar a ${f.name}", "Lo revisa una persona. ${f.name} no sabrá que fuiste tú.", listOf("Foto inapropiada", "Nombre o frase ofensiva", "Se hace pasar por otra persona", "Otra cosa"), about = f.id) { report = false }
}

/** Una hoja para escribir y enviar un reporte. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReportSheet(kind: String, title: String, text: String, reasons: List<String> = emptyList(), extra: String = "", about: String? = null, askContact: Boolean = false, includeDevice: Boolean = true, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reason by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(onDismissRequest = { if (!busy) onClose() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(if (sent) "Recibido, gracias" else title, style = MaterialTheme.typography.headlineSmall)
            if (sent) {
                Text(if (kind == "grupo") "Lo vamos a revisar. Si no quieres seguir ahí, puedes salir del grupo." else if (kind == "perfil") "Lo vamos a revisar. Si no quieres seguir viendo a esta persona, también puedes bloquearla." else "Lo vamos a revisar para arreglarlo.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
                PrimaryButton("Cerrar", Modifier.fillMaxWidth(), onClick = onClose)
            } else {
                Text(text, style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
                if (reasons.isNotEmpty()) Chips(reasons, listOf(reason)) { reason = it }
                SoftField(body, if (reasons.isEmpty()) "Cuéntame qué pasó" else "Detalles (opcional)", "Detalles del reporte", 5) { body = it.take(1200) }
                if (askContact) SoftField(contact, "Tu correo, si quieres respuesta", "Tu correo") { contact = it.take(120) }
                error?.let { InfoBox(it, color = Fx.Danger) }
                PrimaryButton(if (busy) "Enviando…" else "Enviar", Modifier.fillMaxWidth(), enabled = !busy && (reason.isNotBlank() || body.isNotBlank())) {
                    busy = true; error = null
                    scope.launch {
                        runCatching { app(context).social.report(kind, listOf(reason, body.trim()).filter { it.isNotBlank() }.joinToString(": "), listOf(extra, if (includeDevice) phone else "").filter { it.isNotBlank() }.joinToString("\n"), contact, about) }
                            .onSuccess { sent = true }.onFailure { error = it.message }
                        busy = false
                    }
                }
            }
        }
    }
}

// ─────────────────────────── Reportes recibidos (solo quien administra) ───────────────────────────

/** Cuántos reportes hay por revisar; null si este perfil no administra Forja. */
@Composable
internal fun rememberReportCount(): Int? {
    val context = LocalContext.current
    var n by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) { n = runCatching { app(context).social.reports()?.size }.getOrNull() }
    return n
}

private val kinds = mapOf("perfil" to "Perfil de una persona", "grupo" to "Nombre o trato en un grupo", "comida" to "Lectura de comida", "problema" to "Problema", "error" to "La app se cerró", "datos" to "Consulta sobre datos")

@Composable
fun ReportsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val social = remember { app(context).social }
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<Report>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    fun load() = scope.launch { runCatching { social.reports() }.onSuccess { list = it.orEmpty(); error = null }.onFailure { error = it.message } }
    LaunchedEffect(Unit) { load() }
    fun close(r: Report, hide: Boolean?) = scope.launch { runCatching { social.closeReport(r.id, hide) }.onSuccess { load() }.onFailure { error = it.message } }
    ScreenScaffold("Reportes recibidos", onBack) {
        error?.let { InfoBox(it, color = Fx.Danger) }
        val l = list ?: return@ScreenScaffold
        if (l.isEmpty()) Empty(Icons.Rounded.Inbox, "Nada por revisar", "Cuando alguien reporte algo, llega aquí y te aviso.")
        l.forEach { r ->
            ForjaCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (r.kind == "perfil") { Avatar(r.aboutName, r.aboutPhoto, "#FF6A2B", 56.dp); Spacer(Modifier.width(12.dp)) }
                        Column(Modifier.weight(1f)) {
                            Text(kinds[r.kind] ?: r.kind, style = MaterialTheme.typography.titleMedium)
                            Text(r.createdAt.take(10).split("-").reversed().joinToString("-"), style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                        }
                    }
                    if (r.body.isNotBlank()) Text(r.body, style = MaterialTheme.typography.bodyLarge)
                    if (r.contact.isNotBlank()) Text("Responder a ${r.contact}", style = MaterialTheme.typography.bodyMedium, color = Fx.Blue)
                    if (r.extra.isNotBlank()) Text(r.extra.take(700), style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                    if (r.kind == "perfil" || r.kind == "grupo") {
                        if (r.hidden) Text(if (r.kind == "grupo") "Tres personas lo reportaron: el nombre del grupo ya está oculto." else "Tres personas lo reportaron: su nombre, foto y frase ya están ocultos.", style = MaterialTheme.typography.bodyMedium, color = Fx.Gold)
                        PrimaryButton(if (r.hidden) "Dejarlo oculto" else "Ocultar su nombre, foto y frase", Modifier.fillMaxWidth(), ink = true) { close(r, true) }
                        SecondaryButton("Está bien, dejarlo visible", Modifier.fillMaxWidth()) { close(r, false) }
                    } else SecondaryButton("Marcar como revisado", Modifier.fillMaxWidth()) { close(r, null) }
                }
            }
        }
    }
}
