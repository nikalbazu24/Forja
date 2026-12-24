@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forja.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.forja.app.LocalRepo
import com.forja.app.data.Personality
import com.forja.app.data.ai.ForjaModel
import com.forja.app.domain.Insights
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private data class Msg(val fromUser: Boolean, val text: String)

/** Coach: lo que notó en tus datos y una conversación corta. Todo ocurre en el teléfono. */
@Composable
fun CoachScreen(nav: NavController) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val personality by repo.settings.personality.collectAsState(initial = Personality.MOTIVATOR)
    val snap by repo.snapshot.collectAsState(initial = null)
    val messages = remember { mutableStateListOf<Msg>() }
    var input by rememberSaveable { mutableStateOf("") }
    var typing by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    LaunchedEffect(messages.size, typing) { if (messages.isNotEmpty()) list.animateScrollToItem(list.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1) }

    fun send(t: String) {
        val text = t.trim(); if (text.isEmpty() || typing) return
        messages += Msg(true, text); input = ""; typing = true
        scope.launch {
            try { messages += Msg(false, repo.coachReply(text, personality)) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { messages += Msg(false, "No pude leer tus registros. Prueba de nuevo en un momento.") }
            finally { typing = false }
        }
    }

    Column(Modifier.fillMaxSize().then(if (SessionFlags.typing && WindowInsets.isImeVisible) Modifier.imePadding() else Modifier.navigationBarsPadding().padding(bottom = com.forja.app.ui.theme.LocalBarSpace.current))) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Tu coach", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
            IconButton({ settings = true }) { Icon(Icons.Rounded.Tune, "Ajustes del coach", tint = Fx.Text) }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            snap?.let { s ->
                val found = Insights.all(s).take(3)
                item(key = "titulo") { Text("Lo que veo en tus registros", style = MaterialTheme.typography.titleLarge) }
                items(found, key = { "nota-" + it.title }) { i -> CoachNote(i.title, i.text, i.action) { i.route?.let { nav.navigate(it) } } }
            }
            item(key = "preguntas") {
                Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pregúntame", style = MaterialTheme.typography.titleLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("¿Qué me toca hoy?", "¿Cómo voy?", "¿Cuándo subo el peso?", "Estoy cansado", "Quiero retomar").forEach { q -> Chip(q, false) { send(q) } }
                    }
                }
            }
            items(messages.size, key = { "mensaje-$it" }) { i -> Bubble(messages[i]) }
            if (typing) item(key = "escribiendo") { TypingDots() }
            if (messages.isNotEmpty() && !typing) item(key = "borrar") { Text("Borrar conversación", style = MaterialTheme.typography.labelLarge, color = Fx.Sub, modifier = Modifier.pressable({ messages.clear(); repo.resetCoach() }).padding(vertical = 10.dp)) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                input, { input = it.take(1000) }, modifier = Modifier.weight(1f).onFocusChanged { SessionFlags.typing = it.isFocused }, placeholder = { Text("Escribe tu pregunta") }, maxLines = 4, shape = Rx.Control,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send(input) }),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Fx.Ember, unfocusedBorderColor = Fx.Line, focusedContainerColor = Fx.Surface, unfocusedContainerColor = Fx.Surface),
            )
            IconButton({ send(input) }, enabled = !typing && input.isNotBlank()) { Icon(Icons.AutoMirrored.Rounded.Send, "Enviar", tint = if (input.isNotBlank()) Fx.Ember else Fx.Sub) }
        }
    }
    if (settings) CoachSettings(personality) { settings = false }
}

@Composable
private fun CoachSettings(personality: Personality, onDismiss: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("¿Cómo quieres que te hable?", style = MaterialTheme.typography.headlineSmall)
            Personality.entries.forEach { p -> ChoiceCard(p.label, p.sub, personality == p, Modifier.fillMaxWidth()) { scope.launch { repo.settings.setPersonality(p) } } }
            Text("Cómo funciona", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp))
            Text("El coach responde con reglas propias sobre tus registros, sin internet y sin enviar nada. No es un chat libre ni reemplaza a un profesional de salud.", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
            ModelSection()
        }
    }
}

/** Modelo local opcional: ayuda a entender preguntas escritas de otra forma. */
@Composable
private fun ModelSection() {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val st by repo.localModels.state.collectAsState()
    var job by remember { mutableStateOf<Job?>(null) }
    var open by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) job = scope.launch { repo.localModels.importModel(uri) } }
    if (!st.nativeAvailable) return
    Text(if (open) "Ocultar opción experimental" else "Opción experimental: entender mejor lo que escribo", style = MaterialTheme.typography.labelLarge, color = Fx.Ember, modifier = Modifier.pressable({ open = !open }).padding(vertical = 10.dp))
    if (!open) return
    Text("Puedes descargar un modelo que corre dentro del teléfono. Solo interpreta tu pregunta; las respuestas siguen saliendo de tus datos. Ocupa bastante espacio y batería, y conviene bajarlo con wifi.", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
    st.notice?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Fx.Blue) }
    if (st.busy) { st.percent?.let { LinearProgressIndicator(progress = { it / 100f }, modifier = Modifier.fillMaxWidth(), color = Fx.Action, trackColor = Fx.Surface2) }; SecondaryButton("Cancelar", Modifier.fillMaxWidth()) { job?.cancel(); repo.localModels.cancelInference() } }
    ForjaModel.entries.forEach { m ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(if (m == ForjaModel.LIGHT) "Ligero" else "Completo", style = MaterialTheme.typography.titleSmall); Text(m.sizeLabel, style = MaterialTheme.typography.bodySmall, color = Fx.Sub) }
            if (m in st.installed) TextButton({ job = scope.launch { repo.localModels.remove(m) } }, enabled = !st.busy) { Text("Eliminar", color = Fx.Danger) }
            TextButton({ job = scope.launch { if (m in st.installed) repo.localModels.select(if (st.active == m) null else m) else repo.localModels.download(m) } }, enabled = !st.busy) { Text(if (st.active == m) "Desactivar" else if (m in st.installed) "Activar" else "Descargar", color = Fx.Ember) }
        }
    }
    TextButton({ picker.launch(arrayOf("*/*")) }, enabled = !st.busy) { Text("Ya tengo el archivo: importarlo", color = Fx.Sub) }
}

@Composable
private fun Bubble(m: Msg) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start) {
        Text(
            m.text, style = MaterialTheme.typography.bodyLarge, color = if (m.fromUser) Fx.OnInk else Fx.Text,
            modifier = Modifier.widthIn(max = 310.dp).sheet(if (m.fromUser) Fx.Blue else Fx.Surface, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = if (m.fromUser) 16.dp else 4.dp, bottomEnd = if (m.fromUser) 4.dp else 16.dp), 2.dp).padding(horizontal = 15.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun TypingDots() {
    val t = rememberInfiniteTransition(label = "typing")
    Row(Modifier.clip(Rx.Control).background(Fx.Surface).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(3) { i ->
            val a by t.animateFloat(0.25f, 1f, infiniteRepeatable(tween(500, delayMillis = i * 150), RepeatMode.Reverse), label = "d$i")
            Box(Modifier.size(8.dp).alpha(a).clip(CircleShape).background(Fx.Blue))
        }
    }
}
