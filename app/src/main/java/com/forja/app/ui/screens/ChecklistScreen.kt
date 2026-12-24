@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.forja.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.forja.app.ForjaApp
import com.forja.app.LocalRepo
import com.forja.app.data.*
import com.forja.app.domain.*
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import com.forja.app.work.RestNotice
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Cómo se anota un ejercicio: con peso, solo repeticiones o por tiempo. */
fun usesWeight(ex: Exercise) = (ex.kind == ExKind.STRENGTH || ex.kind == ExKind.CORE) && ex.equipment != Equipment.NONE && ex.equipment != Equipment.BANDS && !ex.timed

/** Marca en palabras: "11 kg × 10", "12 repeticiones" o "40 s". */
fun markText(ex: Exercise, weight: Float, reps: Int): String = Stats.mark(ex, SetLog(0, ex.id, 0, weight, reps))

private data class Item(val key: String, val pe: PlannedExercise, val ex: Exercise, val block: String, val planId: String)
private data class SetUi(val weight: Float, val reps: Int, val done: Boolean = false)
private data class Mark(val weight: Float, val reps: Int)
private data class Pr(val item: Item, val from: Mark, val to: Mark)

private fun better(a: Mark, b: Mark) = a.weight > b.weight || (a.weight == b.weight && a.reps > b.reps)
private val markOrder = compareBy<Mark>({ it.weight }, { it.reps })

/** Aplica lo que cambiaste solo por hoy: reemplazos, ejercicios quitados y agregados. */
internal fun sessionDay(day: RoutineDay, w: WorkoutState?): RoutineDay {
    if (w == null) return day
    fun l(x: List<PlannedExercise>) = x.filter { it.exerciseId !in w.removed }.map { pe ->
        val ex = w.swaps[pe.exerciseId]?.let { ExerciseLibrary.get(it) } ?: return@map pe
        pe.copy(exerciseId = ex.id, reps = if (ex.timed) 0 else pe.reps.takeIf { it > 0 } ?: 12, seconds = if (ex.timed) (pe.seconds.takeIf { it > 0 } ?: 30) else 0, note = "", reason = "")
    }
    return day.copy(warmup = l(day.warmup), main = l(day.main) + w.added.filter { it.exerciseId !in w.removed }, cooldown = l(day.cooldown))
}

/**
 * Sesión de entrenamiento. Pensada para una mano y manos ocupadas: el botón de abajo siempre marca la serie que sigue.
 * Cada serie se guarda al instante; el reloj y el descanso viven fuera de la pantalla.
 */
@Composable
internal fun ChecklistWorkout(plan: RoutineDay, index: Int, adapt: String, onGuided: () -> Unit, onExercise: (String) -> Unit, onExit: () -> Unit) {
    val repo = LocalRepo.current
    val context = LocalContext.current
    val app = context.applicationContext as ForjaApp
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val ws by repo.workout.collectAsState(initial = null)
    val snap by repo.snapshot.collectAsState(initial = null)
    val canShare by app.social.canShare.collectAsState(initial = false)
    LaunchedEffect(Unit) { repo.openWorkout(index, adapt, plan.title) }
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }

    val day = remember(plan, ws?.swaps, ws?.removed, ws?.added) { sessionDay(plan, ws) }
    val items = remember(day) {
        val back = ws?.swaps.orEmpty().entries.associate { it.value to it.key }
        fun block(l: List<PlannedExercise>, name: String, prefix: String) = l.mapNotNull { pe -> ExerciseLibrary.get(pe.exerciseId)?.let { Item(prefix + it.id, pe, it, name, back[it.id] ?: it.id) } }
        (block(day.warmup, "Calentar", "cal:") + block(day.main, "Principal", "") + block(day.cooldown, "Calma", "cool:")).distinctBy { it.key }
    }
    val sets = remember { mutableStateMapOf<String, List<SetUi>>() }
    val last = remember { mutableStateMapOf<String, Mark>() }
    val best = remember { mutableStateMapOf<String, Mark>() }
    var ready by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<String?>(null) }
    var banner by remember { mutableStateOf<Pr?>(null) }
    var seen by remember { mutableStateOf(setOf<String>()) }
    var shared by remember { mutableStateOf(setOf<String>()) }
    var showKilos by remember { mutableStateOf(true) }
    var finishing by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<Item?>(null) }
    var adding by remember { mutableStateOf(false) }

    LaunchedEffect(items) {
        val saved = repo.setsToday().groupBy { it.exerciseId }
        items.filter { it.key !in sets }.forEach { it ->
            val main = it.block == "Principal"
            val prev = if (main) repo.lastSets(it.key) else emptyList()
            prev.maxWithOrNull(Stats.order)?.let { m -> last[it.key] = Mark(m.weight, m.reps) }
            if (main) repo.bestSet(it.key)?.let { m -> best[it.key] = Mark(m.weight, m.reps) }
            val target = if (it.pe.seconds > 0) it.pe.seconds else it.pe.reps
            val mine = saved[it.key].orEmpty().associateBy { s -> s.setIndex }
            val n = maxOf(it.pe.sets, (mine.keys.maxOrNull() ?: -1) + 1)
            sets[it.key] = (0 until n).map { i -> mine[i]?.let { s -> SetUi(s.weight, s.reps, true) } ?: SetUi((prev.getOrNull(i) ?: prev.lastOrNull())?.weight ?: 0f, target) }
        }
        if (open == null || items.none { it.key == open }) open = items.firstOrNull { i -> i.block == "Principal" && sets[i.key].orEmpty().any { !it.done } }?.key
        ready = true
    }

    fun allDone(k: String) = sets[k].orEmpty().let { l -> l.isNotEmpty() && l.all { it.done } }
    fun prOf(i: Item): Pr? {
        val b = best[i.key] ?: return null
        val t = sets[i.key].orEmpty().filter { it.done }.map { Mark(it.weight, it.reps) }.maxWithOrNull(markOrder) ?: return null
        return if (better(t, b)) Pr(i, b, t) else null
    }
    fun rest(seconds: Int) {
        if (seconds < 5) return
        val until = System.currentTimeMillis() + seconds * 1000L
        scope.launch { repo.updateWorkout { it.copy(restUntil = until, restTotal = seconds) } }
        RestNotice.show(context, until)
    }
    fun endRest() { scope.launch { repo.updateWorkout { it.copy(restUntil = 0, restTotal = 0) } }; RestNotice.cancel(context) }

    fun update(i: Item, change: (List<SetUi>) -> List<SetUi>) {
        val before = sets[i.key].orEmpty(); val was = allDone(i.key)
        val after = change(before)
        sets[i.key] = after
        val newly = after.withIndex().filter { (n, s) -> s.done && before.getOrNull(n)?.done != true }
        scope.launch {
            after.forEachIndexed { n, s ->
                val b = before.getOrNull(n)
                if (s.done && s != b) repo.markSet(i.key, n, s.weight, s.reps)
                if (!s.done && b?.done == true) repo.unmarkSet(i.key, n)
            }
        }
        if (newly.isNotEmpty()) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            val more = after.any { !it.done } || items.any { o -> o.key != i.key && o.block == "Principal" && !allDone(o.key) }
            if (i.block == "Principal" && more) rest(i.pe.restSeconds)
        }
        if (allDone(i.key) && !was) {
            val pr = prOf(i)
            if (pr != null && i.key !in seen) { banner = pr; seen = seen + i.key }
            open = (items.dropWhile { it.key != i.key }.drop(1) + items).firstOrNull { o -> o.key != i.key && !allDone(o.key) }?.key
        }
    }

    val doneCount = items.count { allDone(it.key) }
    val any = sets.values.any { l -> l.any { it.done } }
    val leave = {
        // Mirar la sesión sin marcar nada no la deja abierta.
        if (!any) scope.launch { repo.settings.setWorkout(null) }
        RestNotice.cancel(context); onExit()
    }
    BackHandler { if (finishing) finishing = false else leave() }

    Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ if (finishing) finishing = false else leave() }) { Icon(if (finishing) Icons.Rounded.ArrowBackIosNew else Icons.Rounded.Close, if (finishing) "Volver a la sesión" else "Salir y guardar", tint = Fx.Text) }
            Column(Modifier.weight(1f)) {
                Text(plan.title, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                ws?.let { Elapsed(it) }
            }
            if (!finishing) ws?.let { w ->
                IconButton({ scope.launch { repo.updateWorkout { x -> val now = System.currentTimeMillis(); if (x.pausedAt > 0) x.copy(pausedAt = 0, pausedMs = x.pausedMs + now - x.pausedAt) else x.copy(pausedAt = now, restUntil = 0) } }; RestNotice.cancel(context) }) {
                    Icon(if (w.pausedAt > 0) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (w.pausedAt > 0) "Continuar" else "Pausar", tint = Fx.Text)
                }
                TextButton({ finishing = true }, enabled = any) { Text("Terminar", style = MaterialTheme.typography.labelLarge, color = if (any) Fx.Ember else Fx.Sub) }
            }
        }
        val pct by animateFloatAsState(if (items.isEmpty()) 0f else doneCount / items.size.toFloat(), tween(400), label = "pct")
        Box(Modifier.fillMaxWidth().height(5.dp).background(Fx.Surface2)) { Box(Modifier.fillMaxWidth(pct).height(5.dp).background(Fx.Lime)) }

        val prs = items.mapNotNull { prOf(it) }
        when {
            finishing -> {
                var share by remember { mutableStateOf(false) }
                val vol = volume(sets, items)
                FinishView(day, ((ws?.elapsedMs() ?: 0L) / 60000L).toInt().coerceAtLeast(1), { e -> Insights.afterWorkout(doneCount, items.size, prs.size, vol, e) }, extra = {
                    FinishExtras(doneCount, items.size, vol, prs)
                    if (canShare) ForjaCard(Modifier.fillMaxWidth()) {
                        SwitchRow("Compartir con mi equipo", share, "Verán: ${shareText(prs, doneCount, items.size, day.title, showKilos)}") { share = it }
                        if (share && prs.any { it.to.weight > 0 }) SwitchRow("Mostrar los kilos", showKilos) { showKilos = it }
                    }
                }) { minutes, effort, notes, feel ->
                    scope.launch {
                        repo.finishRoutine(day.title, minutes, effort, notes, feel); RestNotice.cancel(context)
                        val fresh = prs.filter { it.item.key !in shared }
                        if (share && canShare && (prs.isEmpty() || fresh.isNotEmpty())) {
                            val text = shareText(fresh, doneCount, items.size, day.title, showKilos)
                            app.appScope.launch { runCatching { app.social.shareProgress("avance", text) } }
                        }
                        onExit()
                    }
                }
            }
            !ready -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { LogoMark(64.dp, beating = true) }
            else -> {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (items.isEmpty()) Empty(Icons.Rounded.Spa, "Hoy es mejor descansar", "Por tu lesión, no queda nada seguro que hacer en esta rutina. Si te sientes bien, camina suave y vuelve mañana.")
                    if (ws?.pausedAt ?: 0 > 0) InfoBox("El reloj está detenido. Tus series siguen guardadas.", title = "Sesión en pausa")
                    items.groupBy { it.block }.forEach { (block, list) ->
                        Text(block, style = MaterialTheme.typography.titleMedium, color = Fx.Soft, modifier = Modifier.padding(top = 4.dp))
                        list.forEach { i ->
                            val tip = remember(snap, i.pe) { snap?.let { s -> if (i.block == "Principal") Progression.suggest(i.pe, s.sets, s.injuries, s.entry, s.today.toEpochDay()) else null } }
                            ExerciseCheck(
                                i, sets[i.key].orEmpty(), last[i.key], prOf(i) != null, open == i.key, tip,
                                onToggleOpen = { open = if (open == i.key) null else i.key },
                                onCheckAll = { val all = allDone(i.key); update(i) { l -> l.map { it.copy(done = !all) } } },
                                onSet = { n, s -> update(i) { l -> l.mapIndexed { k, x -> if (k == n) s else if (k > n && !x.done && s.weight != l[n].weight) x.copy(weight = s.weight) else x } } },
                                onAddSet = { update(i) { l -> l + (l.lastOrNull()?.copy(done = false) ?: SetUi(0f, 10)) } },
                                onDropSet = { update(i) { l -> if (l.size > 1 && !l.last().done) l.dropLast(1) else l } },
                                onTip = { t -> update(i) { l -> l.map { x -> if (x.done) x else x.copy(weight = t.weight ?: x.weight, reps = t.reps ?: x.reps) } } },
                                onMenu = { menu = i },
                            )
                        }
                    }
                    SecondaryButton("Agregar un ejercicio", Modifier.fillMaxWidth(), icon = Icons.Rounded.Add) { adding = true }
                    if (items.isNotEmpty()) Text("Prefiero que me guíes paso a paso", style = MaterialTheme.typography.labelLarge, color = Fx.Ember, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().pressable(onGuided).padding(vertical = 14.dp))
                }
                AnimatedVisibility(banner != null) {
                    banner?.let { pr ->
                        Row(Modifier.fillMaxWidth().background(Fx.LimeDeep).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Peak(true, 36.dp); Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("¡Nueva marca!", style = MaterialTheme.typography.titleSmall, color = Fx.Lime)
                                Text("${pr.item.ex.name}: ${markText(pr.item.ex, pr.to.weight, pr.to.reps)}. Antes ${markText(pr.item.ex, pr.from.weight, pr.from.reps)}.", style = MaterialTheme.typography.bodySmall)
                            }
                            if (canShare && pr.item.key !in shared) TextButton({
                                shared = shared + pr.item.key; banner = null
                                val text = shareText(listOf(pr), 0, 0, day.title, showKilos)
                                app.appScope.launch { runCatching { app.social.shareProgress("marca:${pr.item.key}", text) } }
                            }) { Text("Compartir", color = Fx.Ember) }
                            IconButton({ banner = null }) { Icon(Icons.Rounded.Close, "Cerrar aviso", tint = Fx.Sub) }
                        }
                    }
                }
                ws?.takeIf { it.restUntil > 0 }?.let { RestBar(it, { rest(((it.restUntil - System.currentTimeMillis()) / 1000).toInt().coerceAtLeast(0) + 15) }) { endRest() } }
                // La siguiente serie, siempre en el mismo lugar.
                val cur = items.firstOrNull { it.key == open && !allDone(it.key) } ?: items.firstOrNull { !allDone(it.key) }
                Column(Modifier.fillMaxWidth().background(Fx.Surface).padding(horizontal = 16.dp, vertical = 10.dp)) {
                    if (cur != null) {
                        val l = sets[cur.key].orEmpty(); val n = l.indexOfFirst { !it.done }.coerceAtLeast(0); val s = l.getOrNull(n)
                        if (s != null) {
                            Text("${cur.ex.name}${if (l.size > 1) ", serie ${n + 1} de ${l.size}" else ""}: ${markText(cur.ex, s.weight, s.reps)}", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft, maxLines = 1, modifier = Modifier.padding(bottom = 6.dp))
                            PrimaryButton(if (l.size > 1) "Serie lista" else "Listo", Modifier.fillMaxWidth(), icon = Icons.Rounded.Check) { if (open != cur.key) open = cur.key; update(cur) { x -> x.mapIndexed { k, y -> if (k == n) y.copy(done = true) else y } } }
                        }
                    } else PrimaryButton(if (items.isEmpty()) "Volver" else "Terminar la sesión", Modifier.fillMaxWidth()) { if (items.isEmpty()) leave() else finishing = true }
                }
            }
        }
    }

    menu?.let { i -> ExerciseMenu(i, items.map { it.ex.id }.toSet(), { menu = null }, { menu = null; onExercise(i.ex.id) },
        onSwap = { to -> menu = null; scope.launch { repo.updateWorkout { w -> if (w.added.any { it.exerciseId == i.ex.id }) w.copy(added = w.added.map { if (it.exerciseId == i.ex.id) it.copy(exerciseId = to.id) else it }) else w.copy(swaps = w.swaps + (i.planId to to.id)) } } },
        onRemove = { menu = null; scope.launch { repo.updateWorkout { w -> if (w.added.any { it.exerciseId == i.ex.id }) w.copy(added = w.added.filter { it.exerciseId != i.ex.id }) else w.copy(removed = w.removed + i.planId) } } }) }
    if (adding) ExercisePicker("Agregar a esta sesión", items.map { it.ex.id }.toSet(), { adding = false }) { ex ->
        adding = false
        scope.launch { repo.updateWorkout { w -> w.copy(added = w.added + PlannedExercise(ex.id, if (ex.kind == ExKind.CARDIO || ex.kind == ExKind.MOBILITY) 1 else 3, if (ex.timed || ex.kind == ExKind.CARDIO) 0 else 12, if (ex.kind == ExKind.CARDIO) 600 else if (ex.timed) 30 else 0), removed = w.removed - ex.id) } }
    }
}

@Composable
private fun Elapsed(w: WorkoutState) {
    var t by remember { mutableLongStateOf(w.elapsedMs()) }
    LaunchedEffect(w) { while (true) { t = w.elapsedMs(); delay(1000) } }
    Text(if (w.pausedAt > 0) "En pausa, ${formatTime((t / 1000).toInt())}" else formatTime((t / 1000).toInt()), style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
}

/** Descanso: cuenta desde una hora fija, así no se atrasa si bloqueas el teléfono. */
@Composable
private fun RestBar(w: WorkoutState, onMore: () -> Unit, onEnd: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    var left by remember(w.restUntil) { mutableIntStateOf(((w.restUntil - System.currentTimeMillis() + 999) / 1000).toInt()) }
    LaunchedEffect(w.restUntil) {
        while (true) {
            left = ((w.restUntil - System.currentTimeMillis() + 999) / 1000).toInt()
            if (left <= 0) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); delay(180); haptic.performHapticFeedback(HapticFeedbackType.LongPress); onEnd(); break }
            delay(250)
        }
    }
    Box(Modifier.fillMaxWidth().height(60.dp).background(Fx.Surface2)) {
        Box(Modifier.fillMaxWidth((left / w.restTotal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)).fillMaxHeight().background(Fx.Blue.copy(alpha = 0.22f)))
        Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Descansa ${formatTime(left.coerceAtLeast(0))}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onMore) { Text("+15 s", style = MaterialTheme.typography.labelLarge, color = Fx.Text) }
            TextButton(onEnd) { Text("Saltar", style = MaterialTheme.typography.labelLarge, color = Fx.Ember) }
        }
    }
}

@Composable
private fun ExerciseMenu(i: Item, used: Set<String>, onDismiss: () -> Unit, onTechnique: () -> Unit, onSwap: (Exercise) -> Unit, onRemove: () -> Unit) {
    val repo = LocalRepo.current
    var alts by remember { mutableStateOf<List<Exercise>?>(null) }
    LaunchedEffect(i.key) { alts = repo.alternatives(i.ex.id, used) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Fx.Surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text(i.ex.name, style = MaterialTheme.typography.headlineSmall)
            LineRow(Icons.Rounded.MenuBook, "Ver la técnica", "Pasos, errores comunes y cuidados", Fx.Sky, onClick = onTechnique); Hair()
            LineRow(Icons.Rounded.RemoveCircleOutline, "Quitarlo solo por hoy", "Tu plan no cambia", Fx.Danger, onClick = onRemove); Hair()
            Text("Cambiarlo por hoy", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
            when {
                alts == null -> Text("Buscando opciones…", color = Fx.Sub, modifier = Modifier.padding(vertical = 12.dp))
                alts!!.isEmpty() -> Text("No encontré otro parecido con tu equipamiento.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub, modifier = Modifier.padding(vertical = 12.dp))
                else -> alts!!.forEach { ex -> LineRow(Icons.Rounded.SwapHoriz, ex.name, ex.primary.joinToString(" y ") { it.label.lowercase() }.replaceFirstChar { it.uppercase() }, Fx.Blue, onClick = { onSwap(ex) }) }
            }
        }
    }
}

private fun volume(sets: Map<String, List<SetUi>>, items: List<Item>): Int =
    items.filter { usesWeight(it.ex) }.sumOf { i -> sets[i.key].orEmpty().filter { it.done }.sumOf { (it.weight * it.reps).toDouble() } }.toInt()

private fun shareText(prs: List<Pr>, done: Int, total: Int, title: String, kilos: Boolean): String {
    if (prs.isEmpty()) return "completó $done de $total ejercicios de $title."
    val l = prs.take(3).joinToString(" y ") { p -> p.item.ex.name.lowercase() + if (kilos || p.to.weight == 0f) " (${markText(p.item.ex, p.to.weight, p.to.reps)})" else "" }
    return "superó su marca en $l."
}

@Composable
private fun FinishExtras(done: Int, total: Int, volume: Int, prs: List<Pr>) {
    Group {
        LineRow(Icons.Rounded.Check, "Ejercicios hechos", color = Fx.Lime, value = "$done de $total")
        if (volume > 0) { Hair(); LineRow(Icons.Rounded.FitnessCenter, "Peso total movido", color = Fx.Blue, value = "%,d kg".format(java.util.Locale("es", "CL"), volume)) }
        prs.forEach { p -> Hair(); LineRow(Icons.Rounded.EmojiEvents, p.item.ex.name, "Antes ${markText(p.item.ex, p.from.weight, p.from.reps)}", Fx.Gold, markText(p.item.ex, p.to.weight, p.to.reps)) }
    }
}

@Composable
private fun ExerciseCheck(
    i: Item, sets: List<SetUi>, last: Mark?, pr: Boolean, open: Boolean, tip: Suggestion?,
    onToggleOpen: () -> Unit, onCheckAll: () -> Unit, onSet: (Int, SetUi) -> Unit, onAddSet: () -> Unit, onDropSet: () -> Unit, onTip: (Suggestion) -> Unit, onMenu: () -> Unit,
) {
    val all = sets.isNotEmpty() && sets.all { it.done }
    val bg by animateColorAsState(if (all) Fx.LimeDeep else Fx.Surface, label = "ebg")
    Column(Modifier.fillMaxWidth().sheet(bg, elevation = if (open) 5.dp else 2.dp).then(if (open) Modifier.border(2.dp, Fx.Blue, Rx.Card) else Modifier)) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(58.dp).pressable(onCheckAll), contentAlignment = Alignment.Center) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(if (all) Fx.Lime else Color.Transparent).border(2.5.dp, if (all) Fx.Lime else Fx.Sub, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, if (all) "${i.ex.name}, hecho" else "Marcar ${i.ex.name}", tint = if (all) Fx.Bg else Color.Transparent, modifier = Modifier.size(22.dp))
                }
            }
            Column(Modifier.weight(1f).pressable(onToggleOpen).padding(vertical = 12.dp)) {
                Text(i.ex.name, style = MaterialTheme.typography.titleSmall)
                Text(when { pr -> "¡Nueva marca!"; last != null -> "La vez pasada: ${markText(i.ex, last.weight, last.reps)}"; else -> dose(i.pe) }, style = MaterialTheme.typography.bodySmall, color = if (pr) Fx.Lime else Fx.Sub)
            }
            if (sets.size > 1) Text("${sets.count { it.done }} de ${sets.size}", style = MaterialTheme.typography.titleSmall, color = if (all) Fx.Lime else Fx.Soft)
            IconButton(onMenu) { Icon(Icons.Rounded.MoreVert, "Opciones de ${i.ex.name}", tint = Fx.Sub) }
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val w = usesWeight(i.ex); val timed = i.pe.seconds > 0
                if (i.pe.note.isNotBlank()) Text(i.pe.note, style = MaterialTheme.typography.bodyMedium, color = Fx.Gold)
                if (tip != null && !all) {
                    Text(tip.text, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
                    if (sets.any { !it.done && (tip.weight != null && it.weight != tip.weight || tip.reps != null && it.reps != tip.reps) })
                        Text(if (tip.weight != null) "Usar ${MeasureRules.fmt(tip.weight)} kg" else "Usar ${tip.reps} repeticiones", style = MaterialTheme.typography.labelLarge, color = Fx.Ember, modifier = Modifier.pressable({ onTip(tip) }).padding(vertical = 8.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(24.dp))
                    if (w) Text("Peso (kg)", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
                    Text(if (timed) "Tiempo" else "Repeticiones", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
                    Spacer(Modifier.width(60.dp))
                }
                sets.forEachIndexed { n, s ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${n + 1}", Modifier.width(14.dp), style = MaterialTheme.typography.labelLarge, color = Fx.Sub)
                        if (w) WeightField(s.weight, Progression.step(i.ex), Modifier.weight(1f)) { onSet(n, s.copy(weight = it)) }
                        val step = if (timed) (if (i.pe.seconds >= 120) 60 else 5) else 1
                        Stepper(if (timed) formatTime(s.reps) else "${s.reps}", Modifier.weight(1f), { onSet(n, s.copy(reps = (s.reps - step).coerceAtLeast(step))) }) { onSet(n, s.copy(reps = s.reps + step)) }
                        Box(Modifier.size(52.dp).pressable({ onSet(n, s.copy(done = !s.done)) }).clip(Rx.Small).background(if (s.done) Fx.Lime else Fx.Surface2), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Check, "Serie ${n + 1} hecha", tint = if (s.done) Fx.Bg else Fx.Sub)
                        }
                    }
                }
                Row {
                    TextButton(onAddSet) { Text("Agregar serie", color = Fx.Ember) }
                    if (sets.size > 1 && !sets.last().done) TextButton(onDropSet) { Text("Quitar serie", color = Fx.Sub) }
                }
            }
        }
    }
}

@Composable
internal fun Stepper(value: String, modifier: Modifier, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(modifier.height(52.dp).clip(Rx.Small).background(Fx.Bg), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(42.dp).fillMaxHeight().pressable(onMinus), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Remove, "Menos", tint = Fx.Sub, modifier = Modifier.size(18.dp)) }
        Text(value, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        Box(Modifier.width(42.dp).fillMaxHeight().pressable(onPlus), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Más", tint = Fx.Text, modifier = Modifier.size(18.dp)) }
    }
}

/** Peso con − y +, y también se puede escribir tocando el número. */
@Composable
internal fun WeightField(value: Float, step: Float, modifier: Modifier, onChange: (Float) -> Unit) {
    var text by remember { mutableStateOf(if (value > 0) MeasureRules.fmt(value) else "") }
    LaunchedEffect(value) { if ((text.replace(',', '.').toFloatOrNull() ?: 0f) != value) text = if (value > 0) MeasureRules.fmt(value) else "" }
    Row(modifier.height(52.dp).clip(Rx.Small).background(Fx.Bg), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(42.dp).fillMaxHeight().pressable({ onChange((value - step).coerceAtLeast(0f)) }), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Remove, "Menos peso", tint = Fx.Sub, modifier = Modifier.size(18.dp)) }
        BasicTextField(
            text, { t -> text = t.filter { it.isDigit() || it == ',' || it == '.' }.take(5); onChange(text.replace(',', '.').toFloatOrNull()?.coerceIn(0f, 999f) ?: 0f) },
            Modifier.weight(1f), singleLine = true, cursorBrush = SolidColor(Fx.Ember),
            textStyle = MaterialTheme.typography.titleSmall.copy(color = Fx.Text, textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            decorationBox = { inner -> Box(contentAlignment = Alignment.Center) { if (text.isEmpty()) Text("0", style = MaterialTheme.typography.titleSmall, color = Fx.Sub); inner() } },
        )
        Box(Modifier.width(42.dp).fillMaxHeight().pressable({ onChange(value + step) }), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Más peso", tint = Fx.Text, modifier = Modifier.size(18.dp)) }
    }
}

