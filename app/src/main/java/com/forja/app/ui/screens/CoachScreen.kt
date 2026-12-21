package com.forja.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.forja.app.LocalRepo
import com.forja.app.data.Personality
import com.forja.app.data.ai.ForjaModel
import com.forja.app.data.Profile
import com.forja.app.domain.StreakState
import com.forja.app.ui.components.ChoiceCard
import com.forja.app.ui.components.InfoBox
import com.forja.app.ui.components.LogoMark
import com.forja.app.ui.theme.Fx
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private data class Msg(val fromUser: Boolean, val text: String)

@Composable
fun CoachScreen() {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val personality by repo.settings.personality.collectAsState(initial = Personality.MOTIVATOR)
    val profile by repo.profile.collectAsState(initial = Profile())
    val streak by repo.streaks.collectAsState(initial = StreakState())
    val messages = remember { mutableStateListOf<Msg>() }
    var input by rememberSaveable { mutableStateOf("") }
    var typing by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val modelState by repo.localModels.state.collectAsState()
    var modelJob by remember { mutableStateOf<Job?>(null) }
    val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) modelJob = scope.launch { repo.localModels.importModel(uri) }
    }

    LaunchedEffect(messages.size, typing) { if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size + 1) }

    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(), state = listState,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LogoMark(48.dp, beating = typing)
                        Spacer(Modifier.size(12.dp))
                        Column {
                            Text("Tu coach", style = MaterialTheme.typography.headlineLarge)
                            Text("Entrenamiento, deportes, ánimo y progreso.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Personality.entries.forEach { p ->
                            ChoiceCard(p.label, p.sub, selected = personality == p, modifier = Modifier.widthIn(min = 140.dp)) {
                                scope.launch { repo.settings.setPersonality(p) }
                            }
                        }
                    }
                    val mode = if (modelState.active != null) "Forja AI · local" else "Forja Lite · local"
                    InfoBox(
                        modelState.notice ?: if (modelState.active != null)
                            "El modelo interpreta tus consultas en este teléfono; las respuestas utilizan reglas y datos verificados."
                        else "El coach funciona sin modelos ni internet. Instala pesos oficiales para mejorar la comprensión de tus mensajes.",
                        title = mode
                    )
                    Text("Puedes preguntar: ¿Qué toca hoy?, ¿cuántas sesiones llevo?, ¿qué deportes tengo?, ¿cómo adapto mi rutina?", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                    TextButton(enabled = !typing, onClick = { messages.clear(); input = ""; repo.resetCoachContext() }) { Text("Nueva conversación") }
                    if (modelState.nativeAvailable) {
                        if (modelState.busy && modelState.percent != null) {
                            LinearProgressIndicator(progress = (modelState.percent ?: 0) / 100f, modifier = Modifier.fillMaxWidth())
                        }
                        val locked = typing || modelState.busy
                        ForjaModel.entries.forEach { model ->
                            val installed = model in modelState.installed
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${model.label} · ${model.sizeLabel}", style = MaterialTheme.typography.titleSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    OutlinedButton(
                                        enabled = !locked && modelState.active != model,
                                        onClick = {
                                            modelJob = scope.launch {
                                                if (installed) repo.localModels.select(model) else repo.localModels.download(model)
                                            }
                                        },
                                    ) { Text(if (modelState.active == model) "Activo" else if (installed) "Activar" else "Descargar") }
                                    if (installed) TextButton(
                                        enabled = !locked,
                                        onClick = { modelJob = scope.launch { repo.localModels.remove(model) } }
                                    ) { Text("Eliminar") }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(enabled = !locked, onClick = { modelPicker.launch(arrayOf("*/*")) }) { Text("Importar GGUF") }
                            if (modelState.active != null) TextButton(enabled = !locked, onClick = {
                                modelJob = scope.launch { repo.localModels.select(null) }
                            }) { Text("Usar Lite") }
                        }
                        if (modelState.busy && !typing) TextButton(onClick = { modelJob?.cancel() }) { Text("Cancelar instalación") }
                        if (typing) TextButton(onClick = { repo.localModels.cancelInference() }) { Text("Detener inferencia") }
                    } else {
                        Text("Este APK no incluye un motor nativo compatible. Las funciones básicas siguen disponibles.", color = Fx.Sub, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Bubble(Msg(false, repo.coach.dailyTip(personality, profile, streak.train, java.time.LocalDate.now().dayOfYear)))
            }
            items(messages) { m -> Bubble(m) }
            item { AnimatedVisibility(typing) { TypingDots() } }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                input, { input = it.take(1000) }, modifier = Modifier.weight(1f),
                placeholder = { Text("Escribe a tu coach…") }, maxLines = 4,
                shape = RoundedCornerShape(22.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Fx.Ember, unfocusedBorderColor = Fx.Line),
            )
            IconButton(
                enabled = !typing && !modelState.busy,
                onClick = {
                    val text = input.trim()
                    if (text.isEmpty() || typing) return@IconButton
                    messages += Msg(true, text); input = ""; typing = true
                    scope.launch {
                        try {
                            messages += Msg(false, repo.coachReply(text, personality))
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            messages += Msg(false, "No pude acceder a tus datos locales. Intenta nuevamente.")
                        } finally {
                            typing = false
                        }
                    }
                },
            ) { Icon(Icons.AutoMirrored.Rounded.Send, "Enviar", tint = Fx.Ember) }
        }
    }
}

@Composable
private fun Bubble(m: Msg) {
    AnimatedVisibility(visible = true, enter = fadeIn() + slideInVertically { it / 2 }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start) {
            Text(
                m.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (m.fromUser) Fx.Text else Fx.Bg,
                modifier = Modifier.widthIn(max = 300.dp)
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = if (m.fromUser) 20.dp else 4.dp, bottomEnd = if (m.fromUser) 4.dp else 20.dp))
                    .background(if (m.fromUser) Fx.Surface2 else Fx.Ember)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
            )
        }
    }
}

@Composable
private fun TypingDots() {
    val t = rememberInfiniteTransition(label = "typing")
    Row(Modifier.clip(RoundedCornerShape(20.dp)).background(Fx.Surface).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(3) { i ->
            val a by t.animateFloat(0.25f, 1f, infiniteRepeatable(tween(500, delayMillis = i * 150), RepeatMode.Reverse), label = "d$i")
            Box(Modifier.size(8.dp).alpha(a).clip(CircleShape).background(Fx.Ember))
        }
    }
}
