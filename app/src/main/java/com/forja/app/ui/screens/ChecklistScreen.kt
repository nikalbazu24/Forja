@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.forja.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
fun usesWeight(ex: Exercise) = com.forja.app.domain.Calisthenics.find(ex.id) == null && (ex.kind == ExKind.STRENGTH || ex.kind == ExKind.CORE) && ex.equipment != Equipment.NONE && ex.equipment != Equipment.BANDS && !ex.timed

/** Marca en palabras: "11 kg × 10", "12 repeticiones" o "40 s". */
fun markText(ex: Exercise, weight: Float, reps: Int): String = Stats.mark(ex, SetLog(0, ex.id, 0, weight, reps))

private data class Item(val key: String, val pe: PlannedExercise, val ex: Exercise, val block: String, val planId: String)
private data class SetUi(val weight: Float, val reps: Int, val done: Boolean = false)
private data class Mark(val weight: Float, val reps: Int)
private data class Pr(val item: Item, val from: Mark, val to: Mark)

private fun better(a: Mark, b: Mark) = a.weight > b.weight || (a.weight == b.weight && a.reps > b.reps)
private val markOrder = compareBy<Mark>({ it.weight }, { it.reps })

/** Aplica lo que cambiaste solo por hoy: reemplazos, ejercicios quitados y agregados. */
internal fun applySwaps(day: RoutineDay, swaps: Map<String, String>): RoutineDay = sessionDay(day, WorkoutState(0, 0, "", "").copy(swaps = swaps))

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
internal fun ChecklistWorkout(plan: RoutineDay, index: Int, adapt: String, onGuided: () -> Unit, onExercise: (String) -> Unit, onExit: () -> Unit, onNoMachines: (() -> Unit)? = null) {
    val repo = LocalRepo.current
    val context = LocalContext.current
    val app = context.applicationContext as ForjaApp
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val ws by repo.workout.collectAsState(initial = null)
    val snap by repo.snapshot.collectAsState(initial = null)
    val canShare by app.social.canShare.collectAsState(initial = false)
    LaunchedEffect(Unit) { repo.openWorkout(index, adapt, plan.title) }
    val link by app.social.duo.collectAsState(initial = null)
    val duo = link?.takeIf { it.index == index }
    val bubble by repo.settings.duoBubble.collectAsState(initial = false)
    var other by remember { mutableStateOf<DuoState?>(null) }
    var declined by remember { mutableStateOf(false) }
    var inviting by remember { mutableStateOf(false) }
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
    // Dos formas de ver lo mismo: un ejercicio a la vez (con el anillo) o la lista completa.
    var asList by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(items) {
        val saved = repo.setsToday().groupBy { it.exerciseId }
        items.filter { it.key !in sets }.forEach { it ->
            val main = it.block == "Principal"
            val prev = if (main) repo.lastSets(it.key) else emptyList()
            prev.maxWithOrNull(Stats.order)?.let { m -> last[it.key] = Mark(m.weight, m.reps) }
            if (main) repo.bestSet(it.key)?.let { m -> best[it.key] = Mark(m.weight, m.reps) }
            val target = if (it.pe.seconds > 0) it.pe.seconds else it.pe.reps
            val mine = saved[it.key].orEmpty().associateBy { s -> s.setIndex }
            val chosen = if (main) repo.acceptedLoad(it.pe) else null
            val n = maxOf(it.pe.sets, (mine.keys.maxOrNull() ?: -1) + 1)
            sets[it.key] = (0 until n).map { i -> mine[i]?.let { s -> SetUi(s.weight, s.reps, true) } ?: SetUi(chosen?.weight ?: (prev.getOrNull(i) ?: prev.lastOrNull())?.weight ?: 0f, chosen?.reps ?: target) }
        }
        if (open == null || items.none { it.key == open }) {
            val started = sets.values.any { l -> l.any { it.done } }
            // Se parte por el calentamiento; si ya empezaste, por lo que sigue en la parte principal.
            open = (if (started) items.firstOrNull { i -> i.block == "Principal" && sets[i.key].orEmpty().any { !it.done } } else null)?.key ?: items.firstOrNull { i -> sets[i.key].orEmpty().any { !it.done } }?.key
        }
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
    var leaving by remember { mutableStateOf(false) }
    // Si esta rutina ya se había guardado hoy, no hay nada a medias que cancelar.
    var savedToday by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { savedToday = repo.sessionsBetween(repo.today(), repo.today()).any { it.type == com.forja.app.data.SessionType.ROUTINE.name && it.title.substringBefore(" · con ") == plan.title } }
    val exit = { RestNotice.cancel(context); onExit() }
    val leave: () -> Unit = {
        // Mirar la sesión sin marcar nada no la deja abierta.
        if (!any) scope.launch { repo.settings.setWorkout(null) }
        if (any && !savedToday) leaving = true else exit()
    }
    if (leaving) LeaveSheet({ leaving = false }, { leaving = false; exit() }) {
        leaving = false
        val d = duo; val keys = items.map { it.key }
        app.appScope.launch {
            repo.cancelWorkout(keys)
            if (d != null && !d.over) { runCatching { app.social.duoSync(d.id, null, end = true) }; app.social.duoUpdate { it.copy(over = true) } }
        }
        exit()
    }
    BackHandler { if (finishing) finishing = false else leave() }

    // Entrenar juntos: mientras la sesión está a la vista, envío mi avance y miro el del otro.
    val cur = items.firstOrNull { it.key == open }
    val mine = DuoState(cur?.ex?.name.orEmpty(), sets[cur?.key].orEmpty().count { it.done }, sets[cur?.key].orEmpty().size, doneCount, items.size)
    DuoWatch(duo?.takeIf { !it.over && ready }, mine) { r ->
        other = r.partner
        val d = duo ?: return@DuoWatch
        if (r.status == "active" && !d.joined) scope.launch { app.social.duoUpdate { it.copy(joined = true) } }
        if (r.status == "declined" || r.status == "ended") { declined = r.status == "declined"; scope.launch { app.social.duoUpdate { it.copy(over = true) } } }
    }
    val together = duo?.takeIf { !it.over }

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
        // Un tramo por ejercicio: se llena con cada serie.
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp).clearAndSetSemantics { contentDescription = "$doneCount de ${items.size} ejercicios hechos" }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items.forEach { i ->
                val l = sets[i.key].orEmpty(); val f by animateFloatAsState(if (l.isEmpty()) 0f else l.count { it.done } / l.size.toFloat(), tween(400), label = "seg")
                Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(Fx.Track)) { Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(if (i.key == open && !finishing) Fx.Ring else Fx.Ink)) }
            }
        }

        if (onNoMachines != null && ready && !any && !finishing && items.any { it.ex.equipment == com.forja.app.data.Equipment.GYM })
            TextButton({ scope.launch { repo.settings.setWorkout(null) }; onNoMachines() }, Modifier.align(Alignment.CenterHorizontally)) { Text("¿No tienes máquinas?", style = MaterialTheme.typography.labelLarge, color = Fx.Ember) }

        if (ready && !finishing) {
            if (together == null && index >= 0 && items.isNotEmpty()) TextButton({ inviting = true }, Modifier.align(Alignment.CenterHorizontally)) {
                Text(if (declined) "${duo?.partner} no puede ahora. Invitar otra vez" else "Entrenar juntos", style = MaterialTheme.typography.labelLarge, color = Fx.Ember)
            }
            if (together != null && !together.joined) Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Esperando a ${together.partner}. Que abra Forja en Inicio.", style = MaterialTheme.typography.bodySmall, color = Fx.Soft, modifier = Modifier.weight(1f))
                TextButton({ scope.launch { app.social.duoLeave(together.id) } }) { Text("Cancelar", color = Fx.Ember) }
            }
            if (together != null && together.joined && bubble) DuoBubble(together.partner, mine, other)
        }
        val lanes: @Composable () -> Unit = { if (together != null && together.joined && !bubble) DuoLanes(together.partner, mine, other) }

        val prs = items.mapNotNull { prOf(it) }
        when {
            finishing -> {
                var share by remember { mutableStateOf(false) }
                var sending by remember { mutableStateOf(false) }
                val vol = volume(sets, items)
                FinishView(day, ((ws?.elapsedMs() ?: 0L) / 60000L).toInt().coerceAtLeast(1), { e -> Insights.afterWorkout(doneCount, items.size, prs.size, vol, e) }, extra = {
                    FinishExtras(doneCount, items.size, vol, prs)
                    duo?.takeIf { it.joined }?.let { InfoBox("Solo tus series y tus kilos quedan en tu historial. ${it.partner} no ve tus pesos.", title = "Hecha con ${it.partner}") }
                    // Si no la hicieron juntos, igual se la puedes mandar.
                    if (canShare && duo?.joined != true) SecondaryButton("Enviar esta rutina a un amigo", Modifier.fillMaxWidth(), icon = Icons.Rounded.Share) { sending = true }
                    if (sending) SendRoutineSheet(com.forja.app.data.SessionEntry(epochDay = repo.today().toEpochDay(), type = com.forja.app.data.SessionType.ROUTINE.name, title = plan.title, minutes = day.estimatedMinutes, effort = 7)) { sending = false }
                    if (canShare) ForjaCard(Modifier.fillMaxWidth()) {
                        SwitchRow("Contarlo a mis amigos y grupos", share, "Verán: ${shareText(prs, doneCount, items.size, day.title, showKilos)}") { share = it }
                        if (share && prs.any { it.to.weight > 0 }) SwitchRow("Mostrar los kilos", showKilos) { showKilos = it }
                    }
                }) { minutes, effort, notes, feel ->
                    scope.launch {
                        val d = duo
                        repo.finishRoutine(if (d != null && d.joined) "${day.title} · con ${d.partner}" else day.title, minutes, effort, notes, feel); RestNotice.cancel(context)
                        if (d != null && !d.over) {
                            val end = mine.copy(finished = true)
                            app.appScope.launch { runCatching { app.social.duoSync(d.id, end, end = !d.joined) }; app.social.duoUpdate { it.copy(over = true) } }
                        }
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
            !asList && items.isNotEmpty() -> {
                val at = items.indexOfFirst { it.key == open }.takeIf { it >= 0 } ?: items.lastIndex
                val i = items[at]; val l = sets[i.key].orEmpty()
                val tip = remember(snap, i.pe) { snap?.let { x -> if (i.block == "Principal") Progression.suggest(i.pe, x.sets, x.injuries, x.entry, x.today.toEpochDay()) else null } }
                Focus(
                    i, at, items.size, l, last[i.key], prOf(i) != null, tip, ws, doneCount == items.size, Modifier.weight(1f),
                    onPrev = { open = items[at - 1].key }, onNext = { open = items[at + 1].key }, onMenu = { menu = i }, onTechnique = { onExercise(i.ex.id) },
                    onList = { asList = true }, onSkipWarmup = { items.firstOrNull { it.block == "Principal" }?.let { open = it.key } },
                    onTip = { t -> update(i) { x -> x.map { y -> if (y.done) y else y.copy(weight = t.weight ?: y.weight, reps = t.reps ?: y.reps) } } },
                    onMoreRest = { ws?.let { rest(((it.restUntil - System.currentTimeMillis()) / 1000).toInt().coerceAtLeast(0) + 15) } }, onEndRest = { endRest() },
                    together = together?.joined == true && !bubble, lanes = lanes,
                )
                AnimatedVisibility(banner != null) { banner?.let { pr -> RecordRow(pr, canShare && pr.item.key !in shared, { shared = shared + pr.item.key; banner = null; val text = shareText(listOf(pr), 0, 0, day.title, showKilos); app.appScope.launch { runCatching { app.social.shareProgress("marca:${pr.item.key}", text) } } }) { banner = null } } }
                val n = l.indexOfFirst { !it.done }
                // Una serie ya marcada que estás corrigiendo.
                var fixing by remember(i.key) { mutableStateOf<Int?>(null) }
                val edit = fixing?.takeIf { it in l.indices && l[it].done }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)).background(Fx.Surface).padding(horizontal = 18.dp).padding(top = 18.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (l.any { it.done }) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        l.forEachIndexed { k, s -> if (s.done) Chip("${k + 1}: ${markText(i.ex, s.weight, s.reps)}", edit == k, onClick = { fixing = if (edit == k) null else k }) }
                    }
                    val at2 = edit ?: n
                    when {
                        at2 >= 0 -> {
                            val x = l[at2]; val timed = i.pe.seconds > 0; val step = if (timed) (if (i.pe.seconds >= 120) 60 else 5) else 1
                            // Cambiar el peso de esta serie también cambia el de las que faltan.
                            fun put(v: SetUi) = update(i) { all -> all.mapIndexed { k, y -> if (k == at2) v else if (k > at2 && !y.done && v.weight != x.weight) y.copy(weight = v.weight) else y } }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (usesWeight(i.ex)) BigStepper(null, x.weight, "kg", "peso", Modifier.weight(1f), { put(x.copy(weight = it)) }, { put(x.copy(weight = (x.weight - Progression.step(i.ex)).coerceAtLeast(0f))) }) { put(x.copy(weight = x.weight + Progression.step(i.ex))) }
                                BigStepper(if (timed) formatTime(x.reps) else "${x.reps}", 0f, if (timed) "tiempo" else "reps", if (timed) "tiempo" else "repeticiones", Modifier.weight(1f), {}, { put(x.copy(reps = (x.reps - step).coerceAtLeast(step))) }) { put(x.copy(reps = x.reps + step)) }
                            }
                            if (edit != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                SecondaryButton("Desmarcar", Modifier.weight(1f)) { fixing = null; update(i) { all -> all.mapIndexed { k, y -> if (k == edit) y.copy(done = false) else y } } }
                                PrimaryButton("Guardar", Modifier.weight(1f), ink = true) { fixing = null }
                            } else PrimaryButton(if (l.size > 1) "Serie lista" else "Listo", Modifier.fillMaxWidth(), icon = Icons.Rounded.Check, ink = true) { update(i) { all -> all.mapIndexed { k, y -> if (k == n) y.copy(done = true) else y } } }
                        }
                        doneCount == items.size -> PrimaryButton("Terminar la sesión", Modifier.fillMaxWidth()) { finishing = true }
                        else -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SecondaryButton("Otra serie", Modifier.weight(1f), icon = Icons.Rounded.Add) { update(i) { all -> all + all.last().copy(done = false) } }
                            PrimaryButton("Siguiente", Modifier.weight(1f), ink = true) { open = (items.drop(at + 1) + items).firstOrNull { !allDone(it.key) }?.key }
                        }
                    }
                }
            }
            else -> {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (items.isNotEmpty()) SecondaryButton("Ver de a uno", Modifier.fillMaxWidth(), icon = Icons.Rounded.DonutLarge) { asList = false }
                    if (items.isEmpty()) Empty(Icons.Rounded.Spa, "Hoy es mejor descansar", pudo = PudoMood.CARE, text = "Por la molestia que marcaste, hoy esta rutina queda vacía. Si te sientes bien, camina suave y vuelve mañana.")
                    lanes()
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
                    banner?.let { pr -> RecordRow(pr, canShare && pr.item.key !in shared, { shared = shared + pr.item.key; banner = null; val text = shareText(listOf(pr), 0, 0, day.title, showKilos); app.appScope.launch { runCatching { app.social.shareProgress("marca:${pr.item.key}", text) } } }) { banner = null } }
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
        onSwap = { to, always -> menu = null; scope.launch {
            // "Siempre" cambia el plan; si no está en el plan (lesión, clase o agregado hoy), queda solo por hoy.
            if (!(always && repo.swapAlways(index, i.ex.id, to.id))) repo.updateWorkout { w -> if (w.added.any { it.exerciseId == i.ex.id }) w.copy(added = w.added.map { if (it.exerciseId == i.ex.id) it.copy(exerciseId = to.id) else it }) else w.copy(swaps = w.swaps + (i.planId to to.id)) }
        } },
        onRemove = { menu = null; scope.launch { repo.updateWorkout { w -> if (w.added.any { it.exerciseId == i.ex.id }) w.copy(added = w.added.filter { it.exerciseId != i.ex.id }) else w.copy(removed = w.removed + i.planId) } } }) }
    if (inviting) DuoPicker(onDismiss = { inviting = false }) { friend ->
        inviting = false; declined = false; other = null
        app.social.duoInvite(friend, index, day)
    }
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
private fun restLeft(w: WorkoutState, onEnd: () -> Unit): Int {
    val haptic = LocalHapticFeedback.current
    var left by remember(w.restUntil) { mutableIntStateOf(((w.restUntil - System.currentTimeMillis() + 999) / 1000).toInt()) }
    LaunchedEffect(w.restUntil) {
        while (true) {
            left = ((w.restUntil - System.currentTimeMillis() + 999) / 1000).toInt()
            if (left <= 0) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); delay(180); haptic.performHapticFeedback(HapticFeedbackType.LongPress); onEnd(); break }
            delay(250)
        }
    }
    return left.coerceAtLeast(0)
}

@Composable
private fun RestBar(w: WorkoutState, onMore: () -> Unit, onEnd: () -> Unit) {
    val left = restLeft(w, onEnd)
    Box(Modifier.fillMaxWidth().height(60.dp).background(Fx.Surface2)) {
        Box(Modifier.fillMaxWidth((left / w.restTotal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)).fillMaxHeight().background(Fx.Ring.copy(alpha = 0.28f)))
        Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Descansa ${formatTime(left)}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onMore) { Text("+15 s", style = MaterialTheme.typography.labelLarge, color = Fx.Text) }
            TextButton(onEnd) { Text("Saltar", style = MaterialTheme.typography.labelLarge, color = Fx.Ember) }
        }
    }
}

@Composable
private fun RecordRow(pr: Pr, canShare: Boolean, onShare: () -> Unit, onClose: () -> Unit) {
    Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp).fillMaxWidth().clip(Rx.Card).background(Fx.EmberDeep).padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Medal(true, 36.dp); Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("¡Nueva marca!", style = MaterialTheme.typography.titleSmall, color = Fx.Ember)
            Text("${pr.item.ex.name}: ${markText(pr.item.ex, pr.to.weight, pr.to.reps)}. Antes ${markText(pr.item.ex, pr.from.weight, pr.from.reps)}.", style = MaterialTheme.typography.bodySmall)
        }
        if (canShare) TextButton(onShare) { Text("Compartir", color = Fx.Ember) }
        IconButton(onClose) { Icon(Icons.Rounded.Close, "Cerrar aviso", tint = Fx.Sub) }
    }
}

/** Un ejercicio a la vez: el anillo cuenta las series y el cuerpo muestra qué trabaja. En el descanso, el anillo muestra el reloj. */
@Composable
private fun Focus(
    i: Item, at: Int, total: Int, sets: List<SetUi>, last: Mark?, pr: Boolean, tip: Suggestion?, ws: WorkoutState?, allDone: Boolean, modifier: Modifier,
    onPrev: () -> Unit, onNext: () -> Unit, onMenu: () -> Unit, onTechnique: () -> Unit, onList: () -> Unit, onSkipWarmup: () -> Unit,
    onTip: (Suggestion) -> Unit, onMoreRest: () -> Unit, onEndRest: () -> Unit,
    together: Boolean = false, lanes: @Composable () -> Unit = {},
) {
    val glow = Fx.Coach
    var muscles by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Fx.Bg, glow[1].copy(alpha = if (Fx.dark) 0.45f else 0.5f), Fx.Bg)))) {
        val ring = minOf(maxHeight * (if (together) 0.44f else 0.56f), 290.dp).coerceAtLeast(if (together) 160.dp else 190.dp)
        Column(Modifier.fillMaxWidth().heightIn(min = maxHeight).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.Rounded.ChevronLeft, "Ejercicio anterior", enabled = at > 0, onClick = onPrev)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Ejercicio ${at + 1} de $total", style = MaterialTheme.typography.titleSmall)
                    Text(when (i.block) { "Calentar" -> "Calentamiento"; "Calma" -> "Vuelta a la calma"; else -> "Parte principal" }, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                }
                RoundButton(Icons.Rounded.ChevronRight, "Ejercicio siguiente", enabled = at < total - 1, onClick = onNext)
            }
            Segmented(listOf("Cómo se hace", "Músculos"), if (muscles) 1 else 0) { muscles = it == 1 }
            val done = sets.count { it.done }
            SegRing(sets.size, done, ring, 11.dp, "$done de ${sets.size} series hechas", disc = Fx.Surface, discGap = 9.dp) {
                val resting = ws?.takeIf { it.restUntil > 0 }
                if (resting != null) {
                    val left = restLeft(resting, onEndRest)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (ring >= 270.dp) Pudo(PudoMood.STRONG, Modifier.size(112.dp), moving = true)
                        else Text("Descansa", style = MaterialTheme.typography.bodyLarge, color = Fx.Sub)
                        Text(formatTime(left), style = MaterialTheme.typography.displayLarge)
                        Row { TextButton(onMoreRest) { Text("+15 s", style = MaterialTheme.typography.labelLarge, color = Fx.Text) }; TextButton(onEndRest) { Text("Saltar", style = MaterialTheme.typography.labelLarge, color = Fx.Ember) } }
                    }
                } else if (muscles) BodyFigure(i.ex.primary, i.ex.secondary, seenFromBack(i.ex.primary), ring * 0.8f, Modifier.pressable(onTechnique))
                else com.forja.app.ui.components.ExerciseAnim(i.ex.id, i.ex.name, Modifier.size(ring - 46.dp).clip(CircleShape).pressable(onTechnique), inset = 14.dp)
            }
            Text(i.ex.name, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            lanes()
            Text(
                when { allDone -> "Completaste todo. Buen trabajo."; done == sets.size -> "Ejercicio listo"; sets.size > 1 -> "Serie ${done + 1} de ${sets.size}"; else -> dose(i.pe) } + if (pr) ". ¡Nueva marca!" else if (last != null && !allDone) ". La vez pasada: ${markText(i.ex, last.weight, last.reps)}" else "",
                style = MaterialTheme.typography.bodyMedium, color = if (pr) Fx.Ember else Fx.Soft, textAlign = TextAlign.Center,
            )
            if (i.pe.note.isNotBlank()) Text(i.pe.note, style = MaterialTheme.typography.bodyMedium, color = Fx.Gold, textAlign = TextAlign.Center)
            if (tip != null && sets.any { !it.done && (tip.weight != null && it.weight != tip.weight || tip.reps != null && it.reps != tip.reps) }) {
                Row(Modifier.padding(top = 8.dp).fillMaxWidth().clip(Rx.Card).background(Brush.linearGradient(Fx.Coach)).padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tip.text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Text(if (tip.weight != null) "Usar ${MeasureRules.fmt(tip.weight)} kg" else "Usar ${tip.reps}", style = MaterialTheme.typography.labelMedium, color = Fx.OnInk, modifier = Modifier.padding(start = 8.dp).pressable({ onTip(tip) }).clip(Rx.Round).background(Fx.Ink).padding(horizontal = 16.dp, vertical = 14.dp))
                }
            }
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                if (i.block == "Calentar" && done == 0) TextButton(onSkipWarmup) { Text("Saltar calentamiento", style = MaterialTheme.typography.labelMedium, color = Fx.Ember) }
                else TextButton(onMenu) { Text("Cambiar", style = MaterialTheme.typography.labelMedium, color = Fx.Ember) }
                TextButton(onTechnique) { Text("Cómo se hace", style = MaterialTheme.typography.labelMedium, color = Fx.Ember) }
                TextButton(onList) { Text("Ver lista", style = MaterialTheme.typography.labelMedium, color = Fx.Ember) }
            }
        }
    }
}

/** Control grande de la sesión: se usa con una mano. El peso también se puede escribir. */
@Composable
private fun BigStepper(value: String?, weight: Float, unit: String, name: String, modifier: Modifier, onType: (Float) -> Unit, onMinus: () -> Unit, onPlus: () -> Unit) {
    var text by remember { mutableStateOf(MeasureRules.fmt(weight)) }
    LaunchedEffect(weight) { if ((text.replace(',', '.').toFloatOrNull() ?: 0f) != weight) text = MeasureRules.fmt(weight) }
    Row(modifier.clip(Rx.Round).background(Fx.Surface2).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(Icons.Rounded.Remove, "Menos $name", onClick = onMinus)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            val st = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center, color = Fx.Text)
            if (value != null) Text(value, style = st, maxLines = 1)
            else BasicTextField(text, { t -> if (t.length <= 5 && t.all { it.isDigit() || it == ',' || it == '.' }) { text = t; onType(t.replace(',', '.').toFloatOrNull() ?: 0f) } }, textStyle = st, singleLine = true, cursorBrush = SolidColor(Fx.Ember),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Peso en kilos" })
            Text(unit, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        }
        RoundButton(Icons.Rounded.Add, "Más $name", color = Fx.Ink, tint = Fx.OnInk, onClick = onPlus)
    }
}

@Composable
private fun ExerciseMenu(i: Item, used: Set<String>, onDismiss: () -> Unit, onTechnique: () -> Unit, onSwap: (Exercise, Boolean) -> Unit, onRemove: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Fx.Surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text(i.ex.name, style = MaterialTheme.typography.headlineSmall)
            LineRow(Icons.Rounded.MenuBook, "Ver la técnica", "Pasos, errores comunes y cuidados", Fx.Sky, onClick = onTechnique); Hair()
            LineRow(Icons.Rounded.RemoveCircleOutline, "Quitarlo solo por hoy", "Tu plan no cambia", Fx.Danger, onClick = onRemove); Hair()
            Text("Cambiarlo", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
            SwapPicker(i.ex, used, canKeep = true, canToday = true, onDone = onSwap)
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
        LineRow(Icons.Rounded.Check, "Ejercicios hechos", color = Fx.Ember, value = "$done de $total")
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
    val bg by animateColorAsState(if (all) Fx.EmberDeep else Fx.Surface, label = "ebg")
    Column(Modifier.fillMaxWidth().sheet(bg, elevation = if (open) 5.dp else 2.dp).then(if (open) Modifier.border(2.dp, Fx.Ink, Rx.Card) else Modifier)) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(58.dp).pressable(onCheckAll), contentAlignment = Alignment.Center) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(if (all) Fx.Ember else Color.Transparent).border(2.5.dp, if (all) Fx.Ember else Fx.Sub, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, if (all) "${i.ex.name}, hecho" else "Marcar ${i.ex.name}", tint = if (all) Fx.Bg else Color.Transparent, modifier = Modifier.size(22.dp))
                }
            }
            Column(Modifier.weight(1f).pressable(onToggleOpen).padding(vertical = 12.dp)) {
                Text(i.ex.name, style = MaterialTheme.typography.titleSmall)
                Text(when { pr -> "¡Nueva marca!"; last != null -> "La vez pasada: ${markText(i.ex, last.weight, last.reps)}"; else -> dose(i.pe) }, style = MaterialTheme.typography.bodySmall, color = if (pr) Fx.Ember else Fx.Sub)
            }
            if (sets.size > 1) Text("${sets.count { it.done }} de ${sets.size}", style = MaterialTheme.typography.titleSmall, color = if (all) Fx.Ember else Fx.Soft)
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
                        Box(Modifier.size(52.dp).pressable({ onSet(n, s.copy(done = !s.done)) }).clip(Rx.Small).background(if (s.done) Fx.Ember else Fx.Surface2), contentAlignment = Alignment.Center) {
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

