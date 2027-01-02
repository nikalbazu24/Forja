@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forja.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.forja.app.LocalRepo
import com.forja.app.data.Personality
import com.forja.app.domain.CoachTips
import com.forja.app.domain.Coaching
import com.forja.app.domain.Tip
import com.forja.app.domain.TipArea
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.LocalBarSpace
import com.forja.app.ui.theme.Rx
import com.forja.app.domain.ai.*
import com.forja.app.domain.ai.Draft
import com.forja.app.domain.PudoMood
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** [closed]: la rutina de este mensaje ya se guardó (verdadero) o se descartó (falso). */
internal data class Msg(val fromUser: Boolean, val text: String, val reply: PudoReply? = null, val undo: PlanChange? = null, val closed: Boolean? = null)

private fun areaColor(a: TipArea): Color = when (a) { TipArea.TRAIN -> Fx.Ember; TipArea.PROGRESS -> Fx.Violet; TipArea.RECOVER -> Fx.Sky; TipArea.FOOD -> Fx.Lime; TipArea.CARE -> Fx.Danger }

private fun tipIcon(id: String): ImageVector = when (id) {
    "up" -> Icons.AutoMirrored.Rounded.TrendingUp; "gym" -> Icons.Rounded.FitnessCenter; "calendar" -> Icons.Rounded.CalendarMonth; "walk" -> Icons.AutoMirrored.Rounded.DirectionsWalk
    "spa" -> Icons.Rounded.Spa; "moon" -> Icons.Rounded.Bedtime; "food" -> Icons.Rounded.Restaurant; "medical" -> Icons.Rounded.MedicalServices; "sport" -> Icons.Rounded.SportsBasketball
    "chart" -> Icons.Rounded.BarChart; "trophy" -> Icons.Rounded.EmojiEvents; "balance" -> Icons.Rounded.SwapVert; "body" -> Icons.Rounded.Accessibility; "healing" -> Icons.Rounded.Healing; else -> Icons.Rounded.Shield
}

/** Coach: todos los consejos de la app en un lugar, y un espacio aparte para preguntar. Todo ocurre en el teléfono. */
@Composable
fun CoachScreen(nav: NavController, goToTab: (Int) -> Unit = {}) {
    val repo = LocalRepo.current
    val personality by repo.settings.personality.collectAsState(initial = Personality.MOTIVATOR)
    val tips by repo.tips.collectAsState(initial = null)
    val seen by repo.settings.tipsSeen.collectAsState(initial = null)
    var settings by remember { mutableStateOf(false) }
    val chat = rememberChat()
    // Con una conversación a medias, vuelves a ella.
    var view by rememberSaveable { mutableIntStateOf(if (chat.messages.isEmpty()) 0 else 1) }
    val keyboard = keyboardHeight() > 0.dp
    LaunchedEffect(PudoAsk.waiting) { if (PudoAsk.waiting) view = 1 }
    // Lo nuevo se marca como visto al abrirlo aquí, pero la etiqueta queda mientras estás en la pantalla.
    var fresh by remember { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(tips, view) {
        val l = tips ?: return@LaunchedEffect
        if (view != 0) return@LaunchedEffect
        val before = repo.settings.tipsSeen.first()
        if (before != null) fresh = fresh.orEmpty() + l.map { it.key }.filter { it !in before }
        val now = l.map { it.key }.toSet()
        if (before != now) repo.settings.setTipsSeen(now)
    }
    val pending = tips?.let { l -> seen?.let { s -> l.count { it.key !in s } } } ?: 0

    Column(Modifier.fillMaxSize()) {
        // Con el teclado abierto, todo el espacio es para la conversación.
        if (!(view == 1 && keyboard)) Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 18.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Tu coach", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
            RoundButton(Icons.Rounded.Tune, "Ajustes del coach") { settings = true }
        }
        if (!(view == 1 && keyboard)) Segmented(listOf(if (view == 1 && pending > 0) "Consejos, ${if (pending == 1) "1 nuevo" else "$pending nuevos"}" else "Consejos", "Preguntar"), view, Modifier.padding(horizontal = 18.dp)) { view = it }
        if (view == 0) tips?.let { Tips(it, fresh.orEmpty(), nav, goToTab) } else Chat(chat, personality) { nav.navigate("exercise/$it") }
    }
    if (settings) CoachSettings(personality) { settings = false }
}

// ─────────────────────────── Consejos ───────────────────────────

@Composable
private fun Tips(tips: List<Tip>, fresh: Set<String>, nav: NavController, goToTab: (Int) -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val day = remember { repo.today().toEpochDay() }
    val marks by remember { repo.settings.tipsToday(day) }.collectAsState(initial = null)
    val saved by repo.settings.tipsSaved.collectAsState(initial = emptyList())
    val m = marks ?: return
    var area by rememberSaveable { mutableStateOf("Todos") }
    var open by rememberSaveable { mutableStateOf("") }
    var later by remember { mutableStateOf<Tip?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var askDay by remember { mutableStateOf<Tip?>(null) }

    val load = tips.firstOrNull { it.id == "load" }
    val using = load != null && "usar:${load.cmd.removePrefix("load:")}" in m
    val top = if (later != null || using) null else CoachTips.top(tips, m.filter { it.startsWith("luego:") }.map { it.removePrefix("luego:") }.toSet())

    fun run(t: Tip) {
        val arg = t.cmd.substringAfter(":")
        when (t.cmd.substringBefore(":")) {
            "go" -> nav.navigate(arg)
            "tab" -> goToTab(if (arg == "2") 3 else arg.toInt())   // "tab:2" es Progreso, que ahora va después de Comida
            "day" -> askDay = t
            "load" -> scope.launch { repo.settings.markTip(day, "usar:$arg", true) }
            "goal" -> scope.launch { repo.settings.setFoodGoal(arg); note = "Meta guardada: máximo ${arg.substringAfter("|")} días de chatarra." }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(top = 14.dp, bottom = 28.dp + LocalBarSpace.current), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (area == "Todos") Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (using) Confirm("Listo: hoy usas ${load!!.sub.replaceFirstChar { it.lowercase() }}.") { scope.launch { repo.settings.markTip(day, "usar:${load.cmd.removePrefix("load:")}", false) } }
            later?.let { t -> Confirm("Lo dejamos para otro día.") { later = null; scope.launch { repo.settings.markTip(day, "luego:${t.key}", false) } } }
            top?.let { t -> Hero(t, onAction = { run(t) }) { later = t; scope.launch { repo.settings.markTip(day, "luego:${t.key}", true) } } }
        }
        note?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = Fx.Lime, modifier = Modifier.padding(horizontal = 24.dp)) }

        // Lo destacado no se repite en la lista.
        val list = tips.filter { it.key != top?.key && !(using && it.id == "load") }
        val pinned = saved.map { s -> tips.firstOrNull { it.id == s.id } ?: if (s.cmd.startsWith("go:") || s.cmd.startsWith("tab:")) s else s.copy(action = "", cmd = "") }
        val shown = when (area) { "Todos" -> list; "Guardados" -> pinned; else -> tips.filter { it.area.label == area } }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val areas = TipArea.entries.filter { a -> tips.any { it.area == a } }
            (listOf("Todos" to tips.size) + areas.map { a -> a.label to tips.count { it.area == a } } + ("Guardados" to saved.size)).forEach { (t, n) ->
                val on = area == t
                Row(Modifier.pressable({ area = t }).semantics { selected = on }.clip(Rx.Round).background(if (on) Fx.Ink else Fx.Surface).heightIn(min = 48.dp).padding(horizontal = 17.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(t, style = MaterialTheme.typography.labelMedium, color = if (on) Fx.OnInk else Fx.Text)
                    Text("$n", style = MaterialTheme.typography.labelMedium, color = (if (on) Fx.OnInk else Fx.Sub))
                }
            }
        }
        if (area == "Guardados" && saved.isEmpty()) Text("Aún no guardas consejos. Abre uno y toca Guardar para tenerlo siempre a mano.", style = MaterialTheme.typography.bodyLarge, color = Fx.Sub, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 30.dp, vertical = 20.dp))
        TipArea.entries.forEach { a ->
            val l = shown.filter { it.area == a }
            if (l.isNotEmpty()) Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(a.label, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
                Group {
                    l.forEachIndexed { i, t ->
                        if (i > 0) Hair()
                        TipRow(t, open == t.id, t.key in fresh, saved.any { it.id == t.id }, onToggle = { open = if (open == t.id) "" else t.id }, onAction = { run(t) }) { scope.launch { repo.settings.toggleTip(t) } }
                    }
                }
            }
        }
        Text("Son orientaciones a partir de tus registros. No reemplazan a un profesional de salud.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 30.dp))
    }

    askDay?.let { t ->
        val d = t.cmd.removePrefix("day:").toInt()
        AlertDialog(
            onDismissRequest = { askDay = null }, containerColor = Fx.Surface,
            title = { Text("¿${t.action}?") }, text = { Text("Armo una rutina nueva con ese día. Reemplaza la actual, con los cambios que le hayas hecho.") },
            confirmButton = { TextButton({
                askDay = null
                scope.launch { val np = Coaching.withExtraDay(repo.profile.first(), d); repo.generateRoutine(np); repo.settings.saveProfile(np); note = "Listo: sumé el ${Coaching.dayName(d)} a tu semana." }
            }) { Text(t.action, color = Fx.Ember) } },
            dismissButton = { TextButton({ askDay = null }) { Text("Cancelar", color = Fx.Sub) } },
        )
    }
}

private fun heroMood(t: Tip) = when (t.area) {
    TipArea.FOOD -> com.forja.app.domain.PudoMood.FOOD; TipArea.CARE -> com.forja.app.domain.PudoMood.CARE; TipArea.RECOVER -> com.forja.app.domain.PudoMood.REST
    TipArea.PROGRESS -> com.forja.app.domain.PudoMood.PROUD; else -> com.forja.app.domain.PudoMood.READY
}

/** El consejo más importante de hoy. */
@Composable
private fun Hero(t: Tip, onAction: () -> Unit, onLater: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(Rx.Card).background(Brush.linearGradient(Fx.Coach)).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { com.forja.app.ui.components.Pudo(heroMood(t), Modifier.size(84.dp), moving = true); Spacer(Modifier.width(10.dp)); Column { Text("Para hoy", style = MaterialTheme.typography.titleMedium); Text("De parte de Pudo", style = MaterialTheme.typography.bodySmall, color = Fx.Soft) } }
        Text(t.title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        Text(t.text, style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
        Text(t.source, style = MaterialTheme.typography.bodySmall, color = Fx.Soft, modifier = Modifier.padding(top = 8.dp))
        FlowRow(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (t.action.isNotBlank()) Box(Modifier.pressable(onAction).clip(Rx.Round).background(Fx.Action).heightIn(min = 54.dp).padding(horizontal = 22.dp), contentAlignment = Alignment.Center) { Text(t.action, style = MaterialTheme.typography.labelLarge, color = Fx.OnAction) }
            // Una pausa por salud no se puede dejar para después.
            if (t.id != "stop") Box(Modifier.pressable(onLater).clip(Rx.Round).background(Fx.Surface).heightIn(min = 54.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) { Text("Ahora no", style = MaterialTheme.typography.titleSmall) }
        }
    }
}

@Composable
private fun Confirm(text: String, onUndo: () -> Unit) = Row(Modifier.fillMaxWidth().clip(Rx.Card).background(Fx.Surface).padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
    Badge(Icons.Rounded.Check, Fx.Lime); Spacer(Modifier.width(14.dp))
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
    Text("Deshacer", style = MaterialTheme.typography.labelLarge, color = Fx.Ember, modifier = Modifier.pressable(onUndo).padding(start = 12.dp, top = 14.dp, bottom = 14.dp))
}

@Composable
private fun TipRow(t: Tip, open: Boolean, fresh: Boolean, saved: Boolean, onToggle: () -> Unit, onAction: () -> Unit, onSave: () -> Unit) {
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "abrir")
    Column {
        Row(Modifier.fillMaxWidth().pressable(onToggle).semantics { stateDescription = if (open) "Abierto" else "Cerrado" }.heightIn(min = 72.dp).padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Badge(tipIcon(t.icon), areaColor(t.area)); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) { Text(t.title, style = MaterialTheme.typography.titleSmall); Text(t.sub, style = MaterialTheme.typography.bodySmall, color = Fx.Sub) }
            if (fresh && !open) Text("Nuevo", style = MaterialTheme.typography.labelMedium, color = Fx.Ember, modifier = Modifier.padding(start = 8.dp))
            Icon(Icons.Rounded.ExpandMore, null, tint = Fx.Sub, modifier = Modifier.padding(start = 6.dp).rotate(turn))
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(bottom = 16.dp)) {
                Text(t.text, style = MaterialTheme.typography.bodyLarge)
                Text(t.source, style = MaterialTheme.typography.bodySmall, color = Fx.Sub, modifier = Modifier.padding(top = 10.dp))
                FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (t.action.isNotBlank()) SoftPill(t.action, true, onAction)
                    SoftPill(if (saved) "Guardado" else "Guardar", false, onSave)
                }
            }
        }
    }
}

// ─────────────────────────── Preguntar ───────────────────────────

internal class ChatState {
    val messages = mutableStateListOf<Msg>()
    var input by mutableStateOf("")
    var typing by mutableStateOf(false)
    /** Los mensajes cuya rutina ya se escribió en pantalla: no se repite al volver. */
    val played = mutableSetOf<Int>()
    /** El último error al responder, para las pruebas. */
    var failure: Exception? = null
    fun clear() { messages.clear(); played.clear() }
    /** La última vez que la viste: pasada media hora, parte de cero. */
    var left = 0L
}

/** La conversación sigue ahí si cambias de pestaña. Vive en la memoria del teléfono y nunca se guarda en disco. */
@Composable private fun rememberChat(): ChatState {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as? com.forja.app.ForjaApp; val repo = LocalRepo.current
    return remember { (app?.chat ?: ChatState()).also { c -> if (c.left > 0 && System.currentTimeMillis() - c.left > 30 * 60_000L) { c.clear(); c.input = ""; repo.resetCoach() }; c.left = 0 } }
}

private val questions = listOf(
    Triple("¿Qué me toca hoy?", "gym", TipArea.TRAIN), Triple("¿Cómo voy?", "up", TipArea.PROGRESS), Triple("¿Cuándo subo el peso?", "chart", TipArea.PROGRESS),
    Triple("Ármame otra rutina para cuando no pueda ir al gimnasio", "up", TipArea.TRAIN), Triple("Cambia un ejercicio", "gym", TipArea.TRAIN), Triple("Estoy cansado", "moon", TipArea.RECOVER), Triple("Quiero una serie menos", "gym", TipArea.TRAIN), Triple("Quiero retomar", "spa", TipArea.CARE),
)

@Composable
internal fun ColumnScope.Chat(c: ChatState, personality: Personality, onExercise: (String) -> Unit = {}) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val profile by repo.profile.collectAsState(initial = null)
    var report by remember { mutableStateOf<String?>(null) }
    report?.let { answer ->
        ReportSheet("problema", "Reportar respuesta", "Se envía solo esta respuesta y lo que escribas aquí. El resto del chat no sale de tu teléfono.\n\n$answer",
            listOf("El dato está mal", "No entendió mi pregunta", "El consejo es inseguro"), extra = answer, includeDevice = false) { report = null }
    }
    val list = rememberLazyListState()
    val focus = androidx.compose.ui.platform.LocalFocusManager.current; val view = androidx.compose.ui.platform.LocalView.current
    val keyboard = keyboardHeight()
    LaunchedEffect(c.messages.size, c.typing, keyboard > 0.dp) { if (c.messages.isNotEmpty()) list.animateScrollToItem((c.messages.size - 1).coerceAtLeast(0)) }
    // Al salir en medio de una respuesta, el campo no queda bloqueado.
    DisposableEffect(Unit) { onDispose { c.typing = false; c.left = System.currentTimeMillis() } }

    fun work(block: suspend () -> Msg) {
        c.typing = true
        scope.launch {
            try { c.messages += block() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { c.failure = e; c.messages += Msg(false, "No pude leer tus registros. Prueba de nuevo en un momento.") }
            finally { c.typing = false }
        }
    }
    /** La rutina del chat ya quedó resuelta: se ve, pero no se toca más. */
    fun close(saved: Boolean) {
        val now = c.messages.indexOfLast { it.reply?.draft != null }
        for (i in c.messages.indices) { val m = c.messages[i]; if (m.reply?.draft != null && m.closed == null) c.messages[i] = m.copy(closed = saved && i == now) }
    }
    fun send(t: String) {
        val text = t.trim(); if (text.isEmpty() || c.typing) return
        c.messages += Msg(true, text); c.input = ""
        work {
            repo.ask(text, personality).let {
                if (it.saved || it.drop || "*4141" in it.text || "131" in it.text) close(it.saved)
                // La rutina necesita la pantalla completa: el teclado vuelve cuando quieras escribir.
                if (it.draft != null) view.post { focus.clearFocus() }
                Msg(false, it.text, it)
            }
        }
    }
    fun save(d: Draft, now: Boolean) {
        if (c.typing) return
        c.messages += Msg(true, if (now) "Guárdala y la hago hoy" else "Guárdala")
        work { repo.saveDraft(d, now).let { close(true); Msg(false, it.text, it) } }
    }
    fun touch(i: Int, d: Draft, id: String, to: String?) {
        if (c.typing) return
        scope.launch { val x = repo.touchDraft(d, id, to); c.messages.getOrNull(i)?.let { m -> c.messages[i] = m.copy(reply = m.reply?.copy(draft = x)) } }
    }
    LaunchedEffect(PudoAsk.waiting) {
        PudoAsk.text?.let { PudoAsk.text = null; send(it) }
        PudoAsk.second?.let { s -> PudoAsk.second = null; c.messages += Msg(true, "Ajustemos ${s.day.title.replaceFirstChar(Char::lowercase)}"); work { repo.reopenSecond(s).let { Msg(false, it.text, it) } } }
    }
    /** Solo un toque tuyo guarda un cambio: el modelo nunca lo hace por su cuenta. */
    fun apply(change: PlanChange, undo: Boolean) {
        if (c.typing) return
        c.messages += Msg(true, if (undo) "Deshacer el cambio" else change.title)
        work {
            when {
                !repo.applyChange(change, undo) -> Msg(false, "No hice el cambio: tienes una sesión abierta o tu rutina ya no es la misma. Revísala en Entrenar y vuelve a pedírmelo.")
                undo -> Msg(false, "Listo, tu rutina quedó como estaba.")
                else -> Msg(false, "Listo. ${change.summary}", undo = change)
            }
        }
    }

    Column(Modifier.weight(1f).then(if (keyboard > 0.dp) Modifier.padding(bottom = keyboard) else Modifier.navigationBarsPadding().padding(bottom = LocalBarSpace.current))) {
        if (keyboard == 0.dp) Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Pudo(if (c.typing) PudoMood.CARE else PudoMood.READY, Modifier.size(56.dp))
            Column(Modifier.padding(start = 10.dp)) {
                Text("Pudo", style = MaterialTheme.typography.titleMedium)
                Text(if (c.typing) "Revisando tus registros" else "Responde con tus datos y con estudios. Puede equivocarse", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (c.messages.isEmpty()) item(key = "titulo") { Text("¿En qué te ayudo${profile?.name?.takeIf { it.isNotBlank() }?.let { ", $it" }.orEmpty()}?", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) }
            items(c.messages.size, key = { "mensaje-$it" }) { i ->
                val m = c.messages[i]; val last = i == c.messages.lastIndex && !c.typing
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Bubble(m)
                    m.reply?.draft?.let { d ->
                        if (m.closed == null && i == c.messages.indexOfLast { it.reply?.draft != null }) {
                            val today by produceState(false, d.weekday) { value = repo.canUseToday(d.weekday) }
                            DraftCard(d, play = remember { c.played.add(i) }, live = !c.typing, today = today, busy = c.typing, onTouch = { id, to -> touch(i, d, id, to) }, onExercise) { save(d, it) }
                        } else DraftPast(d, m.closed == true)
                    }
                    if (last) m.reply?.let { r ->
                        if (r.changes.isNotEmpty()) Changes(r.changes) { apply(it, false) }
                        if (r.draft == null) r.choices.forEach { x -> AskRow(x.label, null, Fx.Ember) { send(x.question) } }
                        else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { r.choices.forEach { x -> Tap(x.label) { send(x.question) } } }
                    }
                    if (last) m.undo?.let { u -> TextButton({ apply(u, true) }) { Text("Deshacer", color = Fx.Ember) } }
                }
            }
            if (c.typing) item(key = "escribiendo") { TypingDots() }
            // Tras un mensaje de ayuda no se ofrecen preguntas de entrenamiento: quedan solo los teléfonos.
            val answer = c.messages.lastOrNull()?.takeIf { !it.fromUser }; val helping = answer?.let { "*4141" in it.text || "131" in it.text } == true
            val offered = answer?.reply?.let { it.choices.isNotEmpty() || it.changes.isNotEmpty() } == true
            val left = if (helping || offered || c.typing) emptyList() else questions.filter { q -> c.messages.none { it.fromUser && it.text == q.first } }.take(if (c.messages.isEmpty()) 5 else 2)
            items(left, key = { "pregunta-" + it.first }) { (q, icon, area) -> AskRow(q, tipIcon(icon), areaColor(area)) { send(q) } }
            if (!helping) item(key = "ayuda") { HelpLine() }
            if (c.messages.isNotEmpty() && !c.typing) item(key = "pie") {
                Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    Text("Borrar conversación", style = MaterialTheme.typography.labelLarge, color = Fx.Sub, modifier = Modifier.pressable({ c.clear(); repo.resetCoach() }).padding(vertical = 12.dp, horizontal = 4.dp))
                    if (answer != null) Text("Reportar respuesta", style = MaterialTheme.typography.labelLarge, color = Fx.Sub, modifier = Modifier.pressable({ report = answer.text }).padding(vertical = 12.dp, horizontal = 4.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp).clip(RoundedCornerShape(32.dp)).background(Fx.Surface).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                c.input, { c.input = it.take(1000) }, Modifier.weight(1f).semantics { contentDescription = "Escribe tu pregunta" }, maxLines = 4,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Fx.Text), cursorBrush = SolidColor(Fx.Ember), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send(c.input) }),
                decorationBox = { inner -> Box(Modifier.heightIn(min = 50.dp).padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) { if (c.input.isEmpty()) Text("Escribe tu pregunta", style = MaterialTheme.typography.bodyLarge, color = Fx.Sub); inner() } },
            )
            val can = !c.typing && c.input.isNotBlank()
            RoundButton(Icons.Rounded.ArrowUpward, "Enviar", size = 50.dp, color = if (can) Fx.Action else Fx.Surface2, tint = Fx.OnAction, enabled = can) { send(c.input) }
        }
    }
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
            Text("Pudo entiende tu pregunta con un modelo pequeño hecho para Forja y responde con reglas y tus registros. Todo pasa en tu teléfono, sin internet, y la conversación no se guarda: se borra sola. Puede equivocarse y no reemplaza a un profesional de salud.", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
            ModelSection()
        }
    }
}

/** El modelo grande ya no se usa: si lo descargaste, aquí recuperas el espacio. */
@Composable
private fun ModelSection() {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val st by repo.localModels.state.collectAsState()
    if (st.installed.isEmpty()) return
    Text("Ya no hace falta el modelo que descargaste", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp))
    Text("Pudo entiende tus preguntas con un modelo pequeño que viene en la app. Borra el anterior y recupera el espacio.", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
    st.installed.forEach { m -> SecondaryButton("Borrar ${m.sizeLabel}", Modifier.fillMaxWidth()) { scope.launch { repo.localModels.remove(m) } } }
}

@Composable
private fun Bubble(m: Msg) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start) {
        Column(Modifier.widthIn(max = 310.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                m.text, style = MaterialTheme.typography.bodyLarge, color = if (m.fromUser) Fx.OnInk else Fx.Text,
                modifier = Modifier.sheet(if (m.fromUser) Fx.Ink else Fx.Surface, RoundedCornerShape(24.dp)).padding(horizontal = 17.dp, vertical = 13.dp),
            )
            m.reply?.fact?.let { Sources(it) }
            if (!m.fromUser) HelpCalls(m.text)
        }
    }
}

@Composable
private fun Tap(text: String, onClick: () -> Unit) = Box(Modifier.pressable(onClick).clip(Rx.Round).background(Fx.Surface).heightIn(min = 48.dp).padding(horizontal = 17.dp), contentAlignment = Alignment.Center) { Text(text, style = MaterialTheme.typography.labelLarge) }

@Composable
private fun AskRow(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, color: Color, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().pressable(onClick).clip(Rx.Control).background(Fx.Surface).heightIn(min = if (icon == null) 54.dp else 66.dp).padding(horizontal = if (icon == null) 18.dp else 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Badge(icon, color); Spacer(Modifier.width(14.dp)) }
        Text(text, style = MaterialTheme.typography.titleSmall)
    }
}

/** Los cambios que Pudo propone: eliges uno, ves cómo queda y recién ahí se guarda. */
@Composable
private fun Changes(list: List<PlanChange>, onApply: (PlanChange) -> Unit) {
    var chosen by remember(list) { mutableStateOf(if (list.size == 1) 0 else -1) }
    Column(Modifier.fillMaxWidth().clip(Rx.Card).background(Fx.Surface).padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        list.forEachIndexed { i, x ->
            Row(Modifier.fillMaxWidth().pressable({ chosen = i }).clip(Rx.Control).background(if (chosen == i) Fx.Surface2 else Color.Transparent).heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 10.dp).semantics { selected = chosen == i }, verticalAlignment = Alignment.CenterVertically) {
                Icon(if (chosen == i) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked, null, tint = if (chosen == i) Fx.Ember else Fx.Sub, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(12.dp))
                Column { Text(x.title, style = MaterialTheme.typography.titleSmall); Text(if (x.to == x.title) "En lugar de ${x.from.lowercase()}" else if (x.to.startsWith("sin ")) x.from.substringAfter(", ") else "De ${x.from} a ${x.to}", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft) }
            }
        }
        PrimaryButton("Aplicar a mi rutina", Modifier.fillMaxWidth().padding(top = 6.dp), enabled = chosen >= 0) { onApply(list[chosen]) }
    }
}

/** De dónde sale la respuesta: qué tan firme es y cada estudio, a un toque. */
@Composable
private fun Sources(f: com.forja.app.domain.ai.Fact) {
    var open by remember(f.topic) { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxWidth().clip(Rx.Control).background(Fx.Surface).animateContentSize()) {
        Row(Modifier.fillMaxWidth().pressable({ open = !open }).heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(f.evidence.label, style = MaterialTheme.typography.titleSmall, color = when (f.evidence) { com.forja.app.domain.ai.Evidence.SOLID -> Fx.Lime; com.forja.app.domain.ai.Evidence.MODERATE -> Fx.Sky; else -> Fx.Gold })
                Text(if (open) f.evidence.sub else if (f.sources.size == 1) "Ver la fuente" else "Ver las ${f.sources.size} fuentes", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
            Icon(if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, if (open) "Cerrar" else "Abrir", tint = Fx.Sub)
        }
        if (open) f.sources.forEach { x ->
            Column(Modifier.fillMaxWidth().pressable({ runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(x.url))) } }).heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(x.who, style = MaterialTheme.typography.bodyMedium, color = Fx.Ember)
                Text(x.what, style = MaterialTheme.typography.bodySmall, color = Fx.Soft)
            }
        }
    }
}

/** Abre el teléfono con el número puesto; la persona decide si llama. */
private fun dial(context: android.content.Context, number: String) {
    runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.fromParts("tel", number, null))) }
}

/** Si la respuesta nombra un teléfono de ayuda, queda a un toque. */
@Composable
private fun HelpCalls(text: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val numbers = listOf("*4141", "131").filter { it in text }.sortedBy { text.indexOf(it) }
    numbers.forEachIndexed { i, n ->
        val label = if (n == "131") "Llamar a emergencias, 131" else "Llamar al *4141"
        if (i == 0) PrimaryButton(label, Modifier.fillMaxWidth()) { dial(context, n) } else SecondaryButton(label, Modifier.fillMaxWidth()) { dial(context, n) }
    }
}

/** Siempre a la vista: ninguna regla reconoce todas las formas de pedir ayuda. */
@Composable
private fun HelpLine() {
    val context = androidx.compose.ui.platform.LocalContext.current
    Row(Modifier.fillMaxWidth().pressable({ dial(context, "*4141") }).heightIn(min = 48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Call, null, tint = Fx.Soft, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp))
        Text("¿Lo estás pasando mal? Llama gratis al *4141, a toda hora", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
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
