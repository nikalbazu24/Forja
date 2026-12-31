package com.forja.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import com.forja.app.data.FriendProfile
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
            if (account == null) Text("Primero crea tu perfil en Equipo y agreguen sus códigos.", color = Fx.Soft)
            else {
                Text("Cada uno marca sus series y kilos en su teléfono. De ti solo ve en qué ejercicio y serie vas.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                friends.forEach { f -> SecondaryButton(f.name, Modifier.fillMaxWidth()) { run { onPick(f) } } }
                OutlinedTextField(code, { code = it.uppercase().take(10) }, Modifier.fillMaxWidth(), label = { Text("Agregar por código (FORJA-XXXX)") }, singleLine = true)
                if (code.length >= 6) PrimaryButton("Agregar", Modifier.fillMaxWidth()) { run { app.social.addFriend(code); code = "" } }
            }
            if (error.isNotBlank()) Text(error, color = Fx.Danger, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** En Inicio: aparece cuando alguien te invita. */
@Composable
internal fun DuoInviteCard(onStart: () -> Unit) {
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
    ForjaCard(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text("${i.from} te invita a entrenar", style = MaterialTheme.typography.titleLarge)
        Text("${i.title}, ${i.plan.main.size} ${if (i.plan.main.size == 1) "ejercicio" else "ejercicios"}", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
        Spacer(Modifier.height(10.dp))
        PrimaryButton("Entrenar juntos", Modifier.fillMaxWidth()) { answer(true) }
        TextButton({ answer(false) }, Modifier.align(Alignment.CenterHorizontally)) { Text("Ahora no", color = Fx.Sub) }
        if (error.isNotBlank()) Text(error, color = Fx.Danger, style = MaterialTheme.typography.bodySmall)
    }
}
