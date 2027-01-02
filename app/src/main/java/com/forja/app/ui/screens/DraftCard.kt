@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forja.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.forja.app.LocalRepo
import com.forja.app.data.Exercise
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.PlannedExercise
import com.forja.app.domain.ai.dayName
import com.forja.app.domain.ai.Draft
import com.forja.app.domain.ai.SecondRoutine
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.launch

/** Lo que otra pantalla le deja pedido a Pudo: al abrir el chat, se envía solo. */
internal object PudoAsk {
    var text by mutableStateOf<String?>(null)
    var second by mutableStateOf<SecondRoutine?>(null)
    val waiting get() = text != null || second != null
    fun open(weekday: Int) { text = "Ármame otra opción para el ${dayName(weekday)}" }
    fun open(s: SecondRoutine) { second = s }
}

/** La rutina que arman Pudo y tú. Se escribe ejercicio por ejercicio y cada uno se puede tocar para cambiarlo. */
@Composable
internal fun DraftCard(d: Draft, play: Boolean, live: Boolean, today: Boolean, busy: Boolean, onTouch: (String, String?) -> Unit, onExercise: (String) -> Unit, onSave: (Boolean) -> Unit) {
    val total = d.day.main.size
    // Al armarla, aparece de a un ejercicio. Cuando solo cambia una parte, lo demás ya está.
    val first = remember { play && (d.fresh.isEmpty() || d.fresh.size >= total) }
    val shown = remember { Animatable(if (first) 0f else total.toFloat()) }
    LaunchedEffect(Unit) { if (first) shown.animateTo(total.toFloat(), tween(260 * total, easing = LinearEasing)) }
    val done = !first || shown.value >= total
    var open by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().clip(Rx.Card).background(Fx.Surface).padding(vertical = 16.dp)) {
        Column(Modifier.padding(horizontal = 18.dp)) {
            Text(d.day.title, style = MaterialTheme.typography.titleLarge)
            Text("${dayName(d.weekday).replaceFirstChar(Char::uppercase)}, ${d.day.estimatedMinutes} min con calentamiento", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
        }
        Spacer(Modifier.height(8.dp))
        d.day.main.forEachIndexed { i, pe ->
            key(pe.exerciseId) {
                val a = if (first) (shown.value - i).coerceIn(0f, 1f) else 1f
                if (a > 0f) Line(pe, pe.exerciseId in d.fresh && d.fresh.size < total, open == pe.exerciseId, live && done, Modifier.alpha(a), { open = if (open == pe.exerciseId) null else pe.exerciseId }) {
                    Options(d, pe.exerciseId, total > 2, busy, onExercise) { to -> open = null; onTouch(pe.exerciseId, to) }
                }
            }
        }
        if (live && done) Column(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("Guardar para mis ${plural(d.weekday)}", Modifier.fillMaxWidth(), enabled = !busy) { onSave(false) }
            if (today) SecondaryButton("Guardar y hacerla hoy", Modifier.fillMaxWidth()) { if (!busy) onSave(true) }
        }
    }
}

internal fun plural(weekday: Int) = dayName(weekday).let { if (it.endsWith("s")) it else it + "s" }

@Composable
private fun Line(pe: PlannedExercise, fresh: Boolean, open: Boolean, live: Boolean, modifier: Modifier, onToggle: () -> Unit, more: @Composable () -> Unit) {
    val ex = ExerciseLibrary.get(pe.exerciseId) ?: return
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "abrir")
    Column(modifier.fillMaxWidth().background(if (open) Fx.Surface2 else Color.Transparent)) {
        Row(Modifier.fillMaxWidth().then(if (live) Modifier.pressable(onToggle).semantics { stateDescription = if (open) "Abierto" else "Cerrado" } else Modifier).heightIn(min = 70.dp).padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(Color.White)) { ExerciseAnim(ex.id, ex.name, Modifier.fillMaxSize(), paused = true, inset = 3.dp) }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(ex.name, style = MaterialTheme.typography.titleSmall)
                Text(if (fresh) "Recién cambiado" else pe.reason.ifBlank { ex.primary.take(2).joinToString(" y ") { it.label.lowercase() }.replaceFirstChar(Char::uppercase) }, style = MaterialTheme.typography.bodySmall, color = if (fresh) Fx.Ember else Fx.Sub, maxLines = 2)
            }
            Text(dose(pe), style = MaterialTheme.typography.titleSmall, color = Fx.Soft)
            if (live) Icon(Icons.Rounded.ExpandMore, null, tint = Fx.Sub, modifier = Modifier.padding(start = 4.dp).size(22.dp).rotate(turn))
        }
        AnimatedVisibility(open && live) { more() }
    }
}

/** Lo que puedes hacer con un ejercicio: hasta tres reemplazos del mismo movimiento, sacarlo o ver cómo se hace. */
@Composable
private fun Options(d: Draft, id: String, canRemove: Boolean, busy: Boolean, onExercise: (String) -> Unit, onPick: (String?) -> Unit) {
    val repo = LocalRepo.current
    val list by produceState<List<Exercise>?>(null, d, id) { value = runCatching { repo.draftOptions(d, id) }.getOrDefault(emptyList()) }
    FlowRow(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp, top = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        list.orEmpty().forEach { x -> Option("Cambiar por ${x.name.replaceFirstChar(Char::lowercase)}", true) { if (!busy) onPick(x.id) } }
        if (canRemove) Option("Quitar", false) { if (!busy) onPick(null) }
        Option("Cómo se hace", false) { onExercise(id) }
    }
}

@Composable
private fun Option(text: String, strong: Boolean, onClick: () -> Unit) = Box(Modifier.pressable(onClick).clip(Rx.Round).background(if (strong) Fx.Ink else Fx.Surface).heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = if (strong) Fx.OnInk else Fx.Text)
}

/** Una versión anterior de la rutina: queda en el hilo, sin botones. */
@Composable
internal fun DraftPast(d: Draft, saved: Boolean) = Row(Modifier.fillMaxWidth().clip(Rx.Control).background(Fx.Surface).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(if (saved) Icons.Rounded.CheckCircle else Icons.Rounded.History, null, tint = if (saved) Fx.Lime else Fx.Sub, modifier = Modifier.size(22.dp))
    Column(Modifier.padding(start = 12.dp)) {
        Text(d.day.title, style = MaterialTheme.typography.titleSmall)
        Text((if (saved) "Guardada" else "Versión anterior") + ", ${d.day.estimatedMinutes} min, ${d.day.main.size} ejercicios", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
    }
}

/** En Entrenar: las otras rutinas de ese día y cómo armar una. */
@Composable
internal fun SecondOptions(weekday: Int, list: List<SecondRoutine>, isToday: Boolean, used: com.forja.app.domain.ai.Way?, onExercise: (String) -> Unit, onPudo: () -> Unit) {
    val repo = LocalRepo.current; val scope = rememberCoroutineScope()
    var look by remember { mutableStateOf<SecondRoutine?>(null) }
    Group {
        list.forEach { s ->
            LineRow(Icons.Rounded.SwapHoriz, s.day.title, if (isToday && used == s.way) "Es la que haces hoy" else "Otra opción para el ${dayName(weekday)}, ${s.day.estimatedMinutes} min", Fx.Violet, onClick = { look = s }); Hair()
        }
        LineRow(Icons.Rounded.AutoAwesome, if (list.isEmpty()) "Armar otra opción para el ${dayName(weekday)}" else "Armar otra con Pudo", if (list.isEmpty()) "Por si no puedes ir al gimnasio. La hacen juntos en el chat" else "Calistenia, en casa u otra de gimnasio", Fx.Ember, onClick = { PudoAsk.open(weekday); onPudo() })
    }
    look?.let { s ->
        var can by remember { mutableStateOf(false) }
        LaunchedEffect(s) { can = isToday && used != s.way && repo.canUseToday(s.weekday) }
        RoutinePeek(s.day, { look = null; onExercise(it) }, { look = null; scope.launch { repo.useSecond(s) } }, start = if (can) "Hacer esta hoy" else null, sub = "Otra opción para tus ${plural(s.weekday)}, ${s.day.estimatedMinutes} min", more = {
            SecondaryButton("Ajustarla con Pudo", Modifier.fillMaxWidth().padding(top = 10.dp)) { look = null; PudoAsk.open(s); onPudo() }
            TextButton({ look = null; scope.launch { repo.deleteSecond(s) } }, Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp)) { Text("Eliminar esta opción", color = Fx.Danger) }
        }) { look = null }
    }
}
