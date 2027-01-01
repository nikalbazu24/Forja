package com.forja.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.forja.app.ForjaApp
import com.forja.app.data.DuoInvite
import com.forja.app.data.DuoLink
import com.forja.app.data.DuoReply
import com.forja.app.data.DuoState
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.FriendProfile
import com.forja.app.data.RoutineDay
import com.forja.app.data.SessionEntry
import com.forja.app.data.SocialApi
import com.forja.app.ui.components.ForjaCard
import com.forja.app.ui.components.PrimaryButton
import com.forja.app.ui.components.SecondaryButton
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Cada 4 segundos, y apenas marcas algo. Se detiene cuando la app no está a la vista. */
@Composable
internal fun DuoWatch(link: DuoLink?, mine: DuoState, onReply: (DuoReply) -> Unit) {
    if (link == null) return
    val app = LocalContext.current.applicationContext as ForjaApp
    val owner = LocalLifecycleOwner.current
    val reply by rememberUpdatedState(onReply)
    LaunchedEffect(link.id, mine) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                runCatching { app.social.duoSync(link.id, mine) }.onSuccess { reply(it) }
                delay(4000)
            }
        }
    }
}

@Composable
private fun Dots(done: Int, of: Int, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(of.coerceIn(0, 8)) { Box(Modifier.size(11.dp).clip(CircleShape).background(if (it < done) color else Fx.Track)) }
    }
}

private fun where(mine: DuoState, other: DuoState?) = when {
    other == null || other.total == 0 -> "Aún no parte"
    other.finished -> "Ya terminó"
    other.name != mine.name -> "Va en ${other.name}"
    else -> "${other.n} de ${other.of} series"
}

/** Opción B: dos carriles bajo el ejercicio. */
@Composable
internal fun DuoLanes(partner: String, mine: DuoState, other: DuoState?) {
    val label = "$partner: ${where(mine, other)}"
    Column(Modifier.fillMaxWidth().clip(Rx.Card).background(Fx.Surface).padding(horizontal = 14.dp, vertical = 10.dp).clearAndSetSemantics { contentDescription = label }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Yo", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(72.dp))
            Dots(mine.n, mine.of, Fx.Ember)
            Spacer(Modifier.weight(1f))
            Text("${mine.done}/${mine.total}", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(partner, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(72.dp))
            if (other != null && other.total > 0 && !other.finished) Dots(other.n, other.of, Fx.Sky)
            Spacer(Modifier.weight(1f))
            other?.takeIf { it.total > 0 }?.let { Text("${it.done}/${it.total}", style = MaterialTheme.typography.bodySmall, color = Fx.Sub) }
        }
        if (other == null || other.total == 0 || other.finished || other.name != mine.name) Text("$partner: ${where(mine, other).replaceFirstChar { it.lowercase() }}", style = MaterialTheme.typography.bodySmall, color = Fx.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Opción A: burbuja arriba. */
@Composable
internal fun DuoBubble(partner: String, mine: DuoState, other: DuoState?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp).clip(Rx.Round).background(Fx.Surface).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(Fx.Ink), contentAlignment = Alignment.Center) { Text(partner.take(1).uppercase(), style = MaterialTheme.typography.labelLarge, color = Fx.OnInk) }
        Text("$partner: ${where(mine, other).replaceFirstChar { it.lowercase() }}", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
        if (other != null && !other.finished) Dots(other.n, other.of, Fx.Sky)
        Spacer(Modifier.width(6.dp))
    }
}

/** Con quién: tus amigos en Forja, o agregar uno con su código. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DuoPicker(onDismiss: () -> Unit, onPick: suspend (FriendProfile) -> Unit) {
    val app = LocalContext.current.applicationContext as ForjaApp
    val scope = rememberCoroutineScope()
    val account by app.social.account.collectAsState(initial = null)
    val friends by app.social.friends.collectAsState()
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(account) { if (account != null) runCatching { app.social.loadCache(); app.social.refreshAll() } }
    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true; error = ""
        scope.launch { runCatching { block() }.onFailure { error = it.message ?: "No se pudo conectar. Revisa tu internet." }; busy = false }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Fx.Surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("¿Con quién?", style = MaterialTheme.typography.headlineSmall)
            if (account == null) Text("Primero crea tu perfil en Amigos y agreguen sus códigos.", color = Fx.Soft)
            else {
                Text("Cada uno marca sus series y kilos en su teléfono. De ti solo ve en qué ejercicio y serie vas.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                friends.sortedBy { it.away }.forEach { f -> SecondaryButton(friendLabel(f, friends), Modifier.fillMaxWidth()) { run { onPick(f) } } }
                OutlinedTextField(code, { code = it.uppercase().take(12) }, Modifier.fillMaxWidth(), label = { Text("Agregar por código") }, singleLine = true)
                if (code.length >= 6) PrimaryButton("Agregar", Modifier.fillMaxWidth()) { run { app.social.addFriend(code); code = "" } }
            }
            if (error.isNotBlank()) Text(error, color = Fx.Danger, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** En Inicio: aparece cuando alguien te invita. */
@Composable
internal fun DuoInviteCard(onShared: (Long) -> Unit = {}, onStart: () -> Unit) {
    if (!SocialApi.enabled) return
    val app = LocalContext.current.applicationContext as ForjaApp
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var invite by remember { mutableStateOf<DuoInvite?>(null) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                runCatching { app.social.duoInbox() }.onSuccess { invite = it }
                delay(8000)
            }
        }
    }
    val i = invite ?: return
    fun answer(yes: Boolean) = scope.launch {
        error = ""
        runCatching { app.social.duoAnswer(i, yes) }.onSuccess { invite = null; if (yes) onStart() }.onFailure { error = it.message ?: "No se pudo conectar." }
    }
    val done = i.plan.done
    ForjaCard(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(if (done) "${i.from} te compartió su rutina" else "${i.from} te invita a entrenar", style = MaterialTheme.typography.titleLarge)
        Text("${i.title}, ${i.plan.main.size} ${if (i.plan.main.size == 1) "ejercicio" else "ejercicios"}", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
        Spacer(Modifier.height(10.dp))
        PrimaryButton(if (done) "Ver la rutina" else "Entrenar juntos", Modifier.fillMaxWidth()) { if (done) { invite = null; onShared(i.id) } else answer(true) }
        TextButton({ answer(false) }, Modifier.align(Alignment.CenterHorizontally)) { Text(if (done) "No, gracias" else "Ahora no", color = Fx.Sub) }
        if (error.isNotBlank()) Text(error, color = Fx.Danger, style = MaterialTheme.typography.bodySmall)
    }
}

/** Mandar una rutina ya hecha: a un amigo de Forja, o como texto por otra app. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SendRoutineSheet(session: SessionEntry, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as ForjaApp
    val scope = rememberCoroutineScope()
    val account by app.social.account.collectAsState(initial = null)
    val friends by app.social.friends.collectAsState()
    val groups by app.social.groups.collectAsState()
    var day by remember { mutableStateOf<RoutineDay?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(setOf<String>()) }
    var busy by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var looking by remember { mutableStateOf(true) }
    LaunchedEffect(session.id) { day = app.repo.routineDone(session); loaded = true }
    LaunchedEffect(account) { if (account != null) { runCatching { app.social.loadCache() }; runCatching { app.social.refreshAll() }; looking = false } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Compartir tu rutina", style = MaterialTheme.typography.headlineSmall)
            val d = day
            if (loaded && d == null) { Text("Este entreno se marcó sin ejercicios, así que no hay una rutina que enviar.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft); return@Column }
            Text("${session.title.substringBefore(" · con ")}. Van los ejercicios, las series y las repeticiones, nunca tus kilos.", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
            groups.orEmpty().filter { g -> g.members.any { !it.me && !it.blocked } }.forEach { g ->
                val ok = g.id in sent
                SecondaryButton(if (ok) "Enviada a ${g.name}" else if (busy == g.id) "Enviando…" else "Todo el grupo: ${g.name}", Modifier.fillMaxWidth(), icon = if (ok) Icons.Rounded.Check else Icons.Rounded.Groups) {
                    if (ok || busy.isNotEmpty() || d == null) return@SecondaryButton
                    busy = g.id; error = ""
                    scope.launch { runCatching { app.social.sendRoutine(g, d, java.time.LocalDate.ofEpochDay(session.epochDay)) }.onSuccess { sent = sent + g.id }.onFailure { error = it.message ?: "No se pudo enviar. Revisa tu internet." }; busy = "" }
                }
            }
            friends.sortedBy { it.away }.forEach { f ->
                val ok = f.id in sent
                SecondaryButton(if (ok) "Enviada a ${f.name}" else if (busy == f.id) "Enviando…" else friendLabel(f, friends), Modifier.fillMaxWidth(), icon = if (ok) Icons.Rounded.Check else null) {
                    if (ok || busy.isNotEmpty() || d == null) return@SecondaryButton
                    busy = f.id; error = ""
                    scope.launch { runCatching { app.social.sendRoutine(f, d, java.time.LocalDate.ofEpochDay(session.epochDay)) }.onSuccess { sent = sent + f.id }.onFailure { error = it.message ?: "No se pudo enviar. Revisa tu internet." }; busy = "" }
                }
            }
            if (sent.isNotEmpty()) Text("La verán al abrir Forja, en Inicio, y quedará 30 días en Amigos.", style = MaterialTheme.typography.bodyMedium, color = Fx.Lime)
            if (account == null) Text("Para enviarla dentro de Forja, crea tu perfil en Amigos y agrega a tu gente.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            else if (friends.isEmpty()) Text(if (looking) "Buscando a tus amigos…" else "Aún no tienes amigos agregados.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            if (error.isNotBlank()) Text(error, color = Fx.Danger, style = MaterialTheme.typography.bodySmall)
            if (d != null) TextButton({
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, routineText(d)), "Compartir rutina"))
            }, Modifier.align(Alignment.CenterHorizontally)) { Text("Enviar por otra app", color = Fx.Ember) }
        }
    }
}

/** Si un perfil lleva tiempo sin usarse se dice aquí: así nadie le escribe a la cuenta antigua de alguien. */
internal fun friendLabel(f: FriendProfile, all: List<FriendProfile>): String = if (!f.away) f.name
    else if (all.any { it.id != f.id && !it.away && it.name.trim().equals(f.name.trim(), true) }) "${f.name}, perfil antiguo" else "${f.name}, hace días que no entra"

internal fun routineText(d: RoutineDay): String = buildString {
    append("Mi rutina de hoy en Forja: ${d.title}\n")
    d.main.forEach { pe -> ExerciseLibrary.get(pe.exerciseId)?.let { append("\n• ${it.name}: ${dose(pe)}") } }
}

/** Al salir con la sesión a medias: seguir después, o cancelarla. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LeaveSheet(onBack: () -> Unit, onLater: () -> Unit, onCancel: () -> Unit) {
    var sure by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onBack, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (sure) "¿Cancelar la rutina?" else "¿Dejas la rutina aquí?", style = MaterialTheme.typography.headlineSmall)
            if (sure) {
                Text("Se borran las series que marcaste hoy y el día queda sin entrenar. No se puede deshacer.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
                PrimaryButton("Sí, cancelarla", Modifier.fillMaxWidth(), ink = true, onClick = onCancel)
                SecondaryButton("No, volver", Modifier.fillMaxWidth()) { sure = false }
            } else {
                Text("Si sigues después, lo que marcaste queda guardado.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
                PrimaryButton("Seguir después", Modifier.fillMaxWidth(), onClick = onLater)
                SecondaryButton("Volver a la rutina", Modifier.fillMaxWidth(), onClick = onBack)
                TextButton({ sure = true }, Modifier.align(Alignment.CenterHorizontally)) { Text("Cancelar la rutina", color = Fx.Danger) }
            }
        }
    }
}
