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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.forja.app.ForjaApp
import com.forja.app.LocalRepo
import com.forja.app.data.*
import com.forja.app.domain.MeasureRules
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Cómo se anota un ejercicio: con peso, solo repeticiones o por tiempo. */
fun usesWeight(ex: Exercise) = (ex.kind == ExKind.STRENGTH || ex.kind == ExKind.CORE) && ex.equipment != Equipment.NONE && ex.equipment != Equipment.BANDS && !ex.timed

/** Marca en palabras: "11 kg × 10", "12 repeticiones" o "40 s". */
fun markText(ex: Exercise, weight: Float, reps: Int): String = when {
    ex.timed || ex.kind == ExKind.CARDIO -> if (reps >= 120) "${reps / 60} min" else "$reps s"
    weight > 0f -> "${MeasureRules.fmt(weight)} kg × $reps"
    else -> "$reps repeticiones"
}

private data class Item(val key: String, val pe: PlannedExercise, val ex: Exercise, val block: String)
private data class SetUi(val weight: Float, val reps: Int, val done: Boolean = false)
private data class Mark(val weight: Float, val reps: Int)
private data class Pr(val item: Item, val from: Mark, val to: Mark)

private fun better(a: Mark, b: Mark) = a.weight > b.weight || (a.weight == b.weight && a.reps > b.reps)

/** Rutina como lista: marcas cada serie, ajustas pesos y Forja compara con tu mejor marca. */
@Composable
internal fun ChecklistWorkout(day: RoutineDay, onGuided: () -> Unit, onExit: () -> Unit) {
    val repo = LocalRepo.current
    val context = LocalContext.current
    val social = (context.applicationContext as ForjaApp).social
    val scope = rememberCoroutineScope()
    val ids = (day.warmup + day.main + day.cooldown).joinToString { it.exerciseId }
    val items = remember(ids) {
        fun block(l: List<PlannedExercise>, name: String, prefix: String) = l.mapNotNull { pe -> ExerciseLibrary.get(pe.exerciseId)?.let { Item(prefix + it.id, pe, it, name) } }
        (block(day.warmup, "Calentar", "cal:") + block(day.main, "Principal", "") + block(day.cooldown, "Calma", "cool:")).distinctBy { it.key }
    }
    val sets = remember(ids) { mutableStateMapOf<String, List<SetUi>>() }
    val last = remember(ids) { mutableStateMapOf<String, Mark>() }
    val best = remember(ids) { mutableStateMapOf<String, Mark>() }
    var ready by remember(ids) { mutableStateOf(false) }
    var startedAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var open by remember(ids) { mutableStateOf<String?>(null) }
    var popup by remember { mutableStateOf<Pr?>(null) }
    var seen by remember { mutableStateOf(setOf<String>()) }
    var shared by remember { mutableStateOf(setOf<String>()) }
    var showKilos by remember { mutableStateOf(true) }
    var finishing by remember { mutableStateOf(false) }
    var rest by remember { mutableIntStateOf(0) }
    val canShare by social.canShare.collectAsState(initial = false)

    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }

    LaunchedEffect(ids) {
        val saved = repo.setsToday().groupBy { it.exerciseId }
        items.forEach { it ->
            val prev = if (it.block == "Principal") repo.lastSets(it.key) else emptyList()
            prev.maxWithOrNull(compareBy<SetLog>({ s -> s.weight }, { s -> s.reps }))?.let { m -> last[it.key] = Mark(m.weight, m.reps) }
            if (it.block == "Principal") repo.bestSet(it.key)?.let { m -> best[it.key] = Mark(m.weight, m.reps) }
            val target = if (it.pe.seconds > 0) it.pe.seconds else it.pe.reps
            val mine = saved[it.key].orEmpty().associateBy { s -> s.setIndex }
            val n = maxOf(it.pe.sets, (mine.keys.maxOrNull() ?: -1) + 1)
            sets[it.key] = (0 until n).map { i ->
                mine[i]?.let { s -> SetUi(s.weight, s.reps, true) }
                    ?: SetUi((prev.getOrNull(i) ?: prev.lastOrNull())?.weight ?: 0f, target)
            }
        }
        // Si vuelves a entrar, el reloj sigue desde la primera serie de hoy (máximo 3 horas).
        saved.values.flatten().minOfOrNull { it.createdAt }?.let { startedAt = maxOf(it, System.currentTimeMillis() - 3 * 3600_000L) }
        open = items.firstOrNull { i -> i.block == "Principal" && sets[i.key].orEmpty().any { !it.done } }?.key
        ready = true
    }
    LaunchedEffect(rest) { if (rest > 0) { delay(1000); rest -= 1 } }

    fun allDone(k: String) = sets[k].orEmpty().let { l -> l.isNotEmpty() && l.all { it.done } }
    fun topToday(k: String): Mark? = sets[k].orEmpty().filter { it.done }.map { Mark(it.weight, it.reps) }.maxWithOrNull(compareBy<Mark>({ it.weight }, { it.reps }))
    fun prOf(i: Item): Pr? { val b = best[i.key] ?: return null; val t = topToday(i.key) ?: return null; return if (better(t, b)) Pr(i, b, t) else null }

    fun update(i: Item, change: (List<SetUi>) -> List<SetUi>) {
        val before = sets[i.key].orEmpty(); val was = allDone(i.key)
        val after = change(before)
        sets[i.key] = after
        scope.launch {
            after.forEachIndexed { n, s ->
                val b = before.getOrNull(n)
                if (s.done && s != b) repo.markSet(i.key, n, s.weight, s.reps)
                if (!s.done && b?.done == true) repo.unmarkSet(i.key, n)
            }
        }
        if (allDone(i.key) && !was) {
            val pr = prOf(i)
            if (pr != null && i.key !in seen) { popup = pr; seen = seen + i.key }
            open = items.firstOrNull { o -> o.key != i.key && o.block == i.block && !allDone(o.key) }?.key
        }
    }

    val doneCount = items.count { allDone(it.key) }
    BackHandler { if (finishing) finishing = false else onExit() }

    Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ if (finishing) finishing = false else onExit() }) { Icon(Icons.Rounded.Close, "Salir", tint = Fx.Text) }
            Column(Modifier.weight(1f)) {
                Text(day.title, style = MaterialTheme.typography.bodySmall, color = Fx.Sub, maxLines = 1)
                Text(if (finishing) "¡A guardar!" else "$doneCount de ${items.size} listos", style = MaterialTheme.typography.headlineSmall)
            }
            if (!finishing) TextButton({ finishing = true }, enabled = sets.values.any { l -> l.any { it.done } }) { Text("Terminar", color = if (sets.values.any { l -> l.any { it.done } }) Fx.Ember else Fx.Sub) }
        }
        val p by animateFloatAsState(if (items.isEmpty()) 0f else doneCount / items.size.toFloat(), tween(400), label = "cp")
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Fx.Surface2)) {
            Box(Modifier.fillMaxWidth(p).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(Fx.brandH))
        }
        if (finishing) {
            val prs = items.mapNotNull { prOf(it) }
            var share by remember { mutableStateOf(true) }
            Box(Modifier.weight(1f)) {
                FinishView(day, startedAt, extra = {
                    FinishExtras(items.count { allDone(it.key) }, items.size, volume(sets, items), prs)
                    if (canShare) ForjaCard(Modifier.fillMaxWidth()) {
                        Text("Así lo verá tu equipo", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        Text(shareText(prs, doneCount, items.size, day.title, showKilos), style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
                        SwitchRow("Compartir con mi equipo", share) { share = it }
                        if (share && prs.any { it.to.weight > 0 }) SwitchRow("Mostrar los kilos", showKilos) { showKilos = it }
                    }
                }) { minutes, effort, notes, feel ->
                    scope.launch {
                        repo.finishRoutine(day.title, minutes, effort, notes, feel)
                        val fresh = prs.filter { it.item.key !in shared }
                        if (share && canShare && (prs.isEmpty() || fresh.isNotEmpty())) {
                            val text = shareText(fresh, doneCount, items.size, day.title, showKilos)
                            (context.applicationContext as ForjaApp).appScope.launch { runCatching { social.shareProgress("avance", text) } }
                        }
                        onExit()
                    }
                }
            }
        } else if (!ready) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text("Cargando…", color = Fx.Sub) }
        } else {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (items.isEmpty()) InfoBox("Por tu lesión, hoy es mejor descansar. Si te sientes bien, camina suave y vuelve mañana.", color = Fx.Gold, title = "Hoy no queda nada seguro que hacer")
                items.groupBy { it.block }.forEach { (block, list) ->
                    Text(block, style = MaterialTheme.typography.titleSmall, color = when (block) { "Calentar" -> SkyBlue; "Calma" -> Fx.Lime; else -> Fx.Ember })
                    list.forEach { i ->
                        ExerciseCheck(
                            i, sets[i.key].orEmpty(), last[i.key], prOf(i) != null, open == i.key,
                            onToggleOpen = { open = if (open == i.key) null else i.key },
                            onCheckAll = { val all = allDone(i.key); update(i) { l -> l.map { it.copy(done = !all) } } },
                            onSet = { n, s ->
                                val wasDone = sets[i.key]!![n].done
                                update(i) { l ->
                                    // Cambiar el peso de una serie lo copia a las que faltan.
                                    l.mapIndexed { k, x -> if (k == n) s else if (k > n && !x.done && s.weight != l[n].weight) x.copy(weight = s.weight) else x }
                                }
                                if (s.done && !wasDone && !allDone(i.key)) rest = i.pe.restSeconds
                            },
                            onAddSet = { update(i) { l -> l + (l.lastOrNull()?.copy(done = false) ?: SetUi(0f, 10)) } },
                        )
                    }
                }
                Text("Toca el círculo para marcar todo el ejercicio, o ábrelo para cambiar pesos y repeticiones. Todo se guarda solo.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                if (items.isNotEmpty()) SecondaryButton("Prefiero que me guíes paso a paso", Modifier.fillMaxWidth(), onClick = onGuided)
            }
            AnimatedVisibility(rest > 0) {
                Row(Modifier.fillMaxWidth().background(Fx.Surface2).padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Descanso ${formatTime(rest)}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextButton({ rest += 15 }) { Text("+15 s", color = Fx.Sub) }
                    TextButton({ rest = 0 }) { Text("Saltar", color = Fx.Ember) }
                }
            }
        }
    }

    popup?.let { pr ->
        Dialog(onDismissRequest = { popup = null }) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Fx.Surface).border(1.5.dp, Fx.Gold.copy(alpha = 0.6f), RoundedCornerShape(28.dp)).padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(88.dp).clip(CircleShape).background(Fx.Gold.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.EmojiEvents, null, tint = Fx.Gold, modifier = Modifier.size(52.dp)) }
                Text("¡Nueva marca!", style = MaterialTheme.typography.headlineLarge)
                Text("${pr.item.ex.name}: pasaste de ${markText(pr.item.ex, pr.from.weight, pr.from.reps)} a", style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                Text(markText(pr.item.ex, pr.to.weight, pr.to.reps), style = MaterialTheme.typography.headlineMedium, color = Fx.Lime)
                Text(if (pr.to.weight > pr.from.weight) "La próxima vez partimos desde ahí." else "Mismo peso y más trabajo: tu fuerza está subiendo.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub, textAlign = TextAlign.Center)
                if (canShare) PrimaryButton("Contarle a mi equipo", Modifier.fillMaxWidth()) {
                    shared = shared + pr.item.key; popup = null
                    val text = shareText(listOf(pr), 0, 0, day.title, showKilos)
                    (context.applicationContext as ForjaApp).appScope.launch { runCatching { social.shareProgress("marca:${pr.item.key}", text) } }
                }
                SecondaryButton("Seguir entrenando", Modifier.fillMaxWidth()) { popup = null }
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
    ForjaCard(Modifier.fillMaxWidth()) {
        Row { Text("Ejercicios hechos", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft, modifier = Modifier.weight(1f)); Text("$done de $total", style = MaterialTheme.typography.titleSmall) }
        if (volume > 0) Row(Modifier.padding(top = 6.dp)) { Text("Peso total movido", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft, modifier = Modifier.weight(1f)); Text("%,d kg".format(java.util.Locale("es", "CL"), volume), style = MaterialTheme.typography.titleSmall) }
    }
    if (prs.isNotEmpty()) ForjaCard(Modifier.fillMaxWidth(), border = Fx.Gold.copy(alpha = 0.6f)) {
        Text("Tus avances de hoy", style = MaterialTheme.typography.titleMedium, color = Fx.Gold)
        prs.forEach { p ->
            Column(Modifier.padding(top = 8.dp)) {
                Text(p.item.ex.name, style = MaterialTheme.typography.titleSmall)
                Row { Text(markText(p.item.ex, p.from.weight, p.from.reps), style = MaterialTheme.typography.bodyMedium, color = Fx.Sub); Spacer(Modifier.width(10.dp)); Text("ahora ${markText(p.item.ex, p.to.weight, p.to.reps)}", style = MaterialTheme.typography.titleSmall, color = Fx.Lime) }
            }
        }
    }
}

@Composable
private fun ExerciseCheck(
    i: Item, sets: List<SetUi>, last: Mark?, pr: Boolean, open: Boolean,
    onToggleOpen: () -> Unit, onCheckAll: () -> Unit, onSet: (Int, SetUi) -> Unit, onAddSet: () -> Unit,
) {
    val all = sets.isNotEmpty() && sets.all { it.done }
    val bd by animateColorAsState(if (open) Fx.Ember else if (all) Fx.Lime.copy(alpha = 0.4f) else Fx.Line, label = "ebd")
    var how by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (all) Fx.LimeDeep else Fx.Surface).border(1.5.dp, bd, RoundedCornerShape(20.dp))) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).pressable(onCheckAll), contentAlignment = Alignment.Center) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(if (all) Fx.Lime else Color.Transparent).border(2.5.dp, if (all) Fx.Lime else Fx.Sub, CircleShape), contentAlignment = Alignment.Center) {
                    if (all) Icon(Icons.Rounded.Check, "Hecho", tint = Fx.Bg, modifier = Modifier.size(20.dp))
                }
            }
            Column(Modifier.weight(1f).pressable(onToggleOpen).padding(vertical = 10.dp)) {
                Text(i.ex.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    when { pr -> "¡Nueva marca!"; last != null -> "La vez pasada: ${markText(i.ex, last.weight, last.reps)}"; else -> dose(i.pe) },
                    style = MaterialTheme.typography.bodySmall, color = if (pr) Fx.Lime else Fx.Sub,
                )
            }
            Text("${sets.count { it.done }}/${sets.size}", style = MaterialTheme.typography.titleSmall, color = Fx.Gold)
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val w = usesWeight(i.ex)
                val timed = i.pe.seconds > 0
                if (i.pe.note.isNotBlank()) Text(i.pe.note, style = MaterialTheme.typography.bodySmall, color = Fx.Gold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(22.dp))
                    if (w) Text("Peso (kg)", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
                    Text(if (timed) "Tiempo" else "Repeticiones", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
                    Text("Hecha", Modifier.width(52.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
                }
                sets.forEachIndexed { n, s ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${n + 1}", Modifier.width(14.dp), style = MaterialTheme.typography.labelLarge, color = Fx.Sub)
                        if (w) WeightField(s.weight, if (i.ex.equipment == Equipment.DUMBBELLS) 1f else 2.5f, Modifier.weight(1f)) { onSet(n, s.copy(weight = it)) }
                        val step = if (timed) (if (i.pe.seconds >= 120) 60 else 5) else 1
                        Stepper(if (timed) formatTime(s.reps) else "${s.reps}", Modifier.weight(1f), { onSet(n, s.copy(reps = (s.reps - step).coerceAtLeast(step))) }) { onSet(n, s.copy(reps = s.reps + step)) }
                        Box(Modifier.width(44.dp).height(48.dp).pressable({ onSet(n, s.copy(done = !s.done)) }).clip(RoundedCornerShape(14.dp)).background(if (s.done) Fx.Lime else Fx.Line), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Check, "Serie ${n + 1} hecha", tint = if (s.done) Fx.Bg else Fx.Sub)
                        }
                    }
                }
                Row {
                    TextButton(onAddSet) { Text("+ Serie", color = Fx.Ember) }
                    TextButton({ how = !how }) { Text(if (how) "Ocultar" else "¿Cómo se hace?", color = Fx.Sub) }
                }
                if (how) {
                    i.ex.steps.forEachIndexed { n, t -> Text("${n + 1}. $t", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft) }
                    InfoBox(i.ex.safety, color = Fx.Gold, title = "Cuidado")
                }
            }
        }
    }
}

@Composable
private fun Stepper(value: String, modifier: Modifier, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(modifier.height(48.dp).clip(RoundedCornerShape(14.dp)).background(Fx.Bg), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(38.dp).fillMaxHeight().pressable(onMinus), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Remove, "Menos", tint = Fx.Sub, modifier = Modifier.size(18.dp)) }
        Text(value, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        Box(Modifier.width(38.dp).fillMaxHeight().pressable(onPlus), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Más", tint = Fx.Text, modifier = Modifier.size(18.dp)) }
    }
}

/** Peso con − y +, y también se puede escribir tocando el número. */
@Composable
private fun WeightField(value: Float, step: Float, modifier: Modifier, onChange: (Float) -> Unit) {
    var text by remember { mutableStateOf(if (value > 0) MeasureRules.fmt(value) else "") }
    LaunchedEffect(value) { if ((text.replace(',', '.').toFloatOrNull() ?: 0f) != value) text = if (value > 0) MeasureRules.fmt(value) else "" }
    Row(modifier.height(48.dp).clip(RoundedCornerShape(14.dp)).background(Fx.Bg), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(38.dp).fillMaxHeight().pressable({ onChange((value - step).coerceAtLeast(0f)) }), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Remove, "Menos peso", tint = Fx.Sub, modifier = Modifier.size(18.dp)) }
        BasicTextField(
            text, { t -> text = t.filter { it.isDigit() || it == ',' || it == '.' }.take(5); onChange(text.replace(',', '.').toFloatOrNull()?.coerceIn(0f, 999f) ?: 0f) },
            Modifier.weight(1f), singleLine = true, cursorBrush = SolidColor(Fx.Ember),
            textStyle = MaterialTheme.typography.titleSmall.copy(color = Fx.Text, textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            decorationBox = { inner -> Box(contentAlignment = Alignment.Center) { if (text.isEmpty()) Text("0", style = MaterialTheme.typography.titleSmall, color = Fx.Sub); inner() } },
        )
        Box(Modifier.width(38.dp).fillMaxHeight().pressable({ onChange(value + step) }), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Más peso", tint = Fx.Text, modifier = Modifier.size(18.dp)) }
    }
}

/** Mis marcas: la mejor de cada ejercicio y cuánto ha subido desde la primera vez. */
@Composable
fun RecordsScreen(onBack: () -> Unit) {
    val repo = LocalRepo.current
    val logs by repo.allSets.collectAsState(initial = null)
    val l = logs ?: return
    val fmt = remember { java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale("es", "CL")) }
    ScreenScaffold("Mis marcas", onBack) {
        val by = l.filter { ':' !in it.exerciseId }.groupBy { it.exerciseId }
        if (by.isEmpty()) InfoBox("Marca las series de tu rutina con su peso y aquí verás tu mejor marca de cada ejercicio y cuánto has avanzado.", title = "Tus marcas aparecerán aquí")
        val order = compareBy<SetLog>({ it.weight }, { it.reps })
        by.entries.sortedByDescending { e -> e.value.maxOf { it.epochDay } }.forEach { (id, s) ->
            val ex = ExerciseLibrary.get(id) ?: return@forEach
            val top = s.maxWith(order)
            val firstDay = s.minOf { it.epochDay }
            val first = s.filter { it.epochDay == firstDay }.maxWith(order)
            ForjaCard {
                Text(ex.name, style = MaterialTheme.typography.titleMedium)
                Text(markText(ex, top.weight, top.reps), style = MaterialTheme.typography.titleLarge, color = Fx.Gold)
                val d = java.time.LocalDate.ofEpochDay(top.epochDay).format(fmt)
                Text(if (order.compare(top, first) > 0) "El $d. Partiste con ${markText(ex, first.weight, first.reps)}." else "El $d. Es tu marca base.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
        }
    }
}
