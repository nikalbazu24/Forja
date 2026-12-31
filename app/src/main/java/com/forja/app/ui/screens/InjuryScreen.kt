@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forja.app.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.forja.app.LocalRepo
import com.forja.app.data.BodyAtlas
import com.forja.app.domain.Injury
import com.forja.app.domain.InjuryRules
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val levelColors get() = listOf(Fx.Lime, Fx.Gold, Fx.Danger)
private val shortDate = DateTimeFormatter.ofPattern("d 'de' MMMM", java.util.Locale("es", "CL"))
private const val DISCLAIMER = "Este informe ordena lo que sientes. No es un diagnóstico ni reemplaza la evaluación de un médico o kinesiólogo."

/** Dolores y lesiones: lista con seguimiento, y el paso a paso para agregar una. */
@Composable
fun InjuryScreen(openId: Long = 0, onBack: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val list by repo.injuries.collectAsState(initial = null)
    var adding by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(openId.takeIf { it > 0 }) }
    val all = list ?: return
    if (adding || all.isEmpty()) {
        InjuryFlow(onBack = { if (all.isEmpty()) onBack() else adding = false }) { i -> scope.launch { val id = repo.saveInjury(i); adding = false; open = id } }
        return
    }
    val sel = all.firstOrNull { it.id == open }
    if (sel != null) {
        val leave = { if (openId > 0) onBack() else open = null }
        BackHandler { leave() }
        ScreenScaffold(sel.title, leave) { InjuryReport(sel, saved = true) { open = null } }
        return
    }
    ScreenScaffold("Dolor o lesión", onBack) {
        PrimaryButton("Agregar dolor o lesión", Modifier.fillMaxWidth()) { adding = true }
        val today = repo.today().toEpochDay()
        all.filter { it.active }.forEach { i ->
            ForjaCard(border = levelColors[i.level].copy(alpha = 0.5f), onClick = { open = i.id }) {
                Text(i.title, style = MaterialTheme.typography.titleMedium)
                Text(InjuryRules.levelTitle(i.level), style = MaterialTheme.typography.labelMedium, color = levelColors[i.level])
                Text("Dolor ${i.pain} de 10 · desde el ${LocalDate.ofEpochDay(i.day).format(shortDate)}", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
            if (InjuryRules.due(i, today)) FollowUpCard(i)
        }
        val healed = all.filter { !it.active }
        if (healed.isNotEmpty()) {
            SectionTitle("Superadas")
            healed.forEach { i ->
                ForjaCard(onClick = { open = i.id }) {
                    Text(i.title, style = MaterialTheme.typography.titleSmall)
                    Text("Empezó el ${LocalDate.ofEpochDay(i.day).format(shortDate)}", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                }
            }
        }
        Text(DISCLAIMER, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
    }
}

/** ¿Cómo está hoy? Un toque abre el registro del día; la respuesta ajusta la carga. */
@Composable
fun FollowUpCard(i: Injury) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val today = repo.today().toEpochDay()
    var answer by remember(i.id) { mutableStateOf("") }
    val last = InjuryRules.notes(i).lastOrNull()
    val done = last?.day == today
    ForjaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.forja.app.ui.components.Pudo(com.forja.app.domain.PudoMood.CARE, Modifier.size(88.dp), moving = true); Spacer(Modifier.width(8.dp))
            Text(if (done) "¿Cambió algo?" else "¿Cómo está ${InjuryRules.label(i)} hoy?", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        }
        Text(if (last == null) "Partió con dolor ${i.pain} de 10" else "${if (done) "Hoy" else if (last.day == today - 1) "Ayer" else "El ${LocalDate.ofEpochDay(last.day).format(shortDate)}"}: ${last.answer.lowercase()}, dolor ${last.pain} de 10", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
        Spacer(Modifier.height(12.dp))
        listOf("Mejor", "Igual", "Peor", "Ya no me duele").chunked(2).forEachIndexed { k, row ->
            Row(Modifier.padding(top = if (k > 0) 8.dp else 0.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { a -> PainOption(a, false, Modifier.weight(1f)) { answer = a } } }
        }
    }
    if (answer == "Ya no me duele") AlertDialog(
        onDismissRequest = { answer = "" }, containerColor = Fx.Surface, title = { Text("¿Ya no te duele?") }, text = { Text("Tu rutina vuelve a la normalidad y dejo de preguntarte. El registro se guarda.") },
        confirmButton = { TextButton({ answer = ""; scope.launch { repo.saveInjury(InjuryRules.followUp(i, "Ya no me duele", 0, today)) } }) { Text("Sí, estoy bien", color = Fx.Ember) } },
        dismissButton = { TextButton({ answer = "" }) { Text("Cancelar", color = Fx.Sub) } },
    ) else if (answer.isNotBlank()) PainSheet(i, answer, { answer = "" }) { n -> answer = ""; scope.launch { repo.saveInjury(n) } }
}

@Composable
private fun PainOption(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) = Box(modifier.pressable(onClick).semantics { selected = on }.clip(Rx.Round).background(if (on) Fx.Ink else Fx.Surface2).heightIn(min = 50.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) { Text(text, style = MaterialTheme.typography.labelMedium, color = if (on) Fx.OnInk else Fx.Text, maxLines = 1) }

/** El registro de hoy: cómo sigue, cuánto duele, qué se siente y si limitó. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PainSheet(i: Injury, start: String, onDismiss: () -> Unit, onSave: (Injury) -> Unit) {
    val today = LocalRepo.current.today().toEpochDay()
    val before = InjuryRules.notes(i).lastOrNull()?.takeIf { it.day == today }
    var answer by remember { mutableStateOf(start) }
    var pain by remember { mutableIntStateOf(i.pain) }
    var signs by remember { mutableStateOf(before?.signs.orEmpty().toSet()) }
    var limit by remember { mutableStateOf(before?.limit.orEmpty()) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("${InjuryRules.label(i).replaceFirstChar { it.uppercase() }}, hoy", style = MaterialTheme.typography.headlineSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Mejor", "Igual", "Peor").forEach { a -> PainOption(a, answer == a, Modifier.weight(1f)) { answer = a } } }
            Text("¿Cuánto duele?", style = MaterialTheme.typography.titleSmall); PainScale(pain) { pain = it }
            Text("¿Qué sientes?", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InjuryRules.signOptions.forEach { s -> PainOption(s, s in signs) { signs = if (s in signs) signs - s else if (s == "Nada nuevo") setOf(s) else signs - "Nada nuevo" + s } }
            }
            Text("¿Te limitó hoy?", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { InjuryRules.limitOptions.forEach { a -> PainOption(a, limit == a, Modifier.weight(1f)) { limit = if (limit == a) "" else a } } }
            if (InjuryRules.worrying(answer, pain, signs, limit)) Text("Con esto, mejor que te vea un profesional de salud. Tu rutina deja descansar esa zona.", style = MaterialTheme.typography.titleSmall, color = Fx.Danger)
            PrimaryButton("Guardar", Modifier.fillMaxWidth()) { onSave(InjuryRules.followUp(i, answer, pain, today, InjuryRules.signOptions.filter { it in signs }, limit)) }
        }
    }
}

/** El dolor de cada día en barras; tocar una muestra ese día y qué entrenaste. */
@Composable
private fun PainLog(i: Injury) {
    val repo = LocalRepo.current
    val notes = remember(i) { InjuryRules.notes(i).associateBy { it.day } }
    val today = repo.today().toEpochDay()
    if (notes.isEmpty()) return
    val to = if (i.active) maxOf(today.takeIf { it in notes } ?: (today - 1), notes.keys.max()) else notes.keys.max()
    val days = ((minOf(i.day, notes.keys.min()))..to).toList().takeLast(60)
    var pick by remember(i.id, to) { mutableLongStateOf(notes.keys.max()) }
    val sessions by repo.sessions.collectAsState(initial = emptyList())
    val scroll = rememberScrollState()
    LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    fun pain(d: Long): Int? = notes[d]?.pain ?: i.firstPain.takeIf { d == i.day && it >= 0 }
    val now = notes[notes.keys.max()]!!
    ForjaCard {
        Text(if (now.day == today) "Dolor de hoy" else "Último registro", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
        Text("${now.pain} de 10", style = MaterialTheme.typography.displayMedium, color = painColor(now.pain))
        if (i.firstPain >= 0 && now.day > i.day) Text("Partió en ${i.firstPain}, hace ${today - i.day} ${if (today - i.day == 1L) "día" else "días"}", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
        Row(Modifier.padding(top = 14.dp).fillMaxWidth().horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            days.forEach { d ->
                val x = pain(d); val on = d == pick
                Column(Modifier.width(34.dp).pressable({ pick = d }).semantics(mergeDescendants = true) { selected = on; contentDescription = "${LocalDate.ofEpochDay(d).format(shortDate)}, ${if (x == null) "sin anotar" else "dolor $x"}" }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(x?.toString() ?: "", style = MaterialTheme.typography.labelMedium)
                    Box(Modifier.fillMaxWidth().height(if (x == null) 6.dp else (8 + x * 9).dp).clip(Rx.Small).background(if (x == null) Fx.Surface2 else painColor(x).copy(alpha = if (on) 1f else 0.28f)))
                    Text("${LocalDate.ofEpochDay(d).dayOfMonth}", style = MaterialTheme.typography.labelMedium, color = if (on) Fx.Text else Fx.Sub)
                }
            }
        }
    }
    val n = notes[pick]
    ForjaCard {
        Text(if (pick == today) "Hoy" else LocalDate.ofEpochDay(pick).format(shortDate), style = MaterialTheme.typography.titleLarge)
        val trained = sessions.filter { it.epochDay == pick }.joinToString(" y ") { it.title }.ifBlank { "Sin entreno" }
        (if (n == null) listOf("Cómo siguió" to if (pick == i.day) "Primer día" else "Sin anotar", "Entreno" to trained)
        else listOf("Cómo siguió" to n.answer, "Qué sentiste" to n.signs.joinToString(", ").ifBlank { "Sin anotar" }, "¿Te limitó?" to n.limit.ifBlank { "Sin anotar" }, "Entreno" to trained)).forEachIndexed { k, (a, b) ->
            if (k > 0) Hair()
            Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { Text(a, style = MaterialTheme.typography.titleSmall); Text(b, style = MaterialTheme.typography.bodyLarge, color = Fx.Sub, textAlign = TextAlign.End, modifier = Modifier.weight(1f).padding(start = 14.dp)) }
        }
    }
}
@Composable private fun painColor(n: Int) = if (n < 4) Fx.Lime else if (n < 7) Fx.Gold else Fx.Danger

/** La pregunta diaria en Inicio y, una vez respondida, su resumen. */
@Composable
internal fun PainHome(injuries: List<Injury>, today: Long, onOpen: (Long) -> Unit) {
    injuries.firstOrNull { InjuryRules.due(it, today) }?.let { FollowUpCard(it); return }
    injuries.firstOrNull { i -> InjuryRules.notes(i).lastOrNull()?.day == today }?.let { i ->
        val n = InjuryRules.notes(i).last()
        Group { LineRow(Icons.Rounded.CheckCircle, "${InjuryRules.label(i).replaceFirstChar { it.uppercase() }}: ${n.answer.lowercase()}, dolor ${n.pain}", "Anotado hoy. Ver mi registro", Fx.Lime, onClick = { onOpen(i.id) }) }
    }
}

@Composable
private fun PainScale(value: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        (0..10).forEach { n ->
            val c = painColor(n)
            Box(
                Modifier.weight(1f).height(46.dp).clip(Rx.Small).background(if (n == value) c else c.copy(alpha = 0.16f)).pressable({ onPick(n) }),
                contentAlignment = Alignment.Center,
            ) { Text("$n", style = MaterialTheme.typography.labelMedium, color = if (n == value) Fx.Bg else c) }
        }
    }
}

@Composable
private fun InjuryFlow(onBack: () -> Unit, onSave: (Injury) -> Unit) {
    val repo = LocalRepo.current
    var step by remember { mutableIntStateOf(0) }
    var seg by remember { mutableIntStateOf(0) }
    var back by remember { mutableStateOf(false) }
    var zoom by remember { mutableIntStateOf(0) }
    var sel by remember { mutableStateOf(listOf<String>()) }
    var how by remember { mutableStateOf("") }
    var since by remember { mutableStateOf("") }
    var pain by remember { mutableIntStateOf(4) }
    var worse by remember { mutableStateOf(setOf<String>()) }
    var flags by remember { mutableStateOf(setOf<String>()) }
    var note by remember { mutableStateOf("") }
    val goBack: () -> Unit = { if (step > 0) step -= 1 else onBack() }
    BackHandler { goBack() }

    val draft = remember(step, sel, how, since, pain, worse, flags, note) {
        val (noteFlags, noteGroups) = InjuryRules.readNote(note)
        val fl = InjuryRules.flagOptions.filter { it in flags || it in noteFlags }
        val zones = sel.mapNotNull { BodyAtlas.get(it) }
        val today = repo.today().toEpochDay()
        val lv = InjuryRules.level(pain, fl)
        Injury(
            day = today, zones = sel, names = zones.map { it.name }.distinct(), groups = (zones.map { it.group } + noteGroups).distinct(),
            how = how, since = since, pain = pain, worse = worse.toList(), flags = fl, note = note, level = lv, nextCheck = today + 1,
        )
    }
    key(step) {
        ScreenScaffold(listOf("¿Dónde te duele?", "Cuéntame qué pasó", "Tu informe")[step], goBack) {
            when (step) {
                0 -> {
                    Text("Toca la zona en el cuerpo. Puedes marcar más de una.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
                    Segmented(listOf("Músculos", "Huesos y articulaciones"), seg) { seg = it }
                    Chips(listOf("Todo", "Torso", "Brazo der.", "Brazo izq.", "Piernas"), listOf(listOf("Todo", "Torso", "Brazo der.", "Brazo izq.", "Piernas")[zoom])) { t ->
                        zoom = listOf("Todo", "Torso", "Brazo der.", "Brazo izq.", "Piernas").indexOf(t)
                    }
                    Box(Modifier.fillMaxWidth().height(500.dp).clip(Rx.Card).background(Fx.Surface)) {
                        BodyPicker((if (seg == 0) "m" else "b") + (if (back) "b" else "f"), bodyZoom(zoom, back), sel.toSet(), Modifier.fillMaxSize().padding(vertical = 8.dp)) { id ->
                            sel = if (id in sel) sel - id else sel + id
                        }
                        Text(if (back) "Izquierda" else "Derecha", style = MaterialTheme.typography.labelSmall, color = Fx.Sub, modifier = Modifier.align(Alignment.TopStart).padding(14.dp))
                        Text(if (back) "Derecha" else "Izquierda", style = MaterialTheme.typography.labelSmall, color = Fx.Sub, modifier = Modifier.align(Alignment.TopEnd).padding(14.dp))
                        Box(Modifier.align(Alignment.BottomEnd).padding(12.dp)) { Pill(if (back) "Ver de frente" else "Ver de espalda", false) { back = !back } }
                    }
                    sel.mapNotNull { BodyAtlas.get(it) }.forEach { z ->
                        Row(
                            Modifier.fillMaxWidth().clip(Rx.Control).background(Color(0x14FF5C4A)).border(1.5.dp, Color(0x77FF5C4A), Rx.Control).padding(start = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                                Text(z.name, style = MaterialTheme.typography.titleSmall)
                                Text(z.hint.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                            }
                            IconButton({ sel = sel - z.id }) { Icon(Icons.Rounded.Close, "Quitar ${z.name}", tint = Fx.Sub) }
                        }
                    }
                    PrimaryButton("Continuar", Modifier.fillMaxWidth(), enabled = sel.isNotEmpty()) { step = 1 }
                }
                1 -> {
                    OutlinedTextField(
                        note, { note = it.take(400) }, Modifier.fillMaxWidth(), minLines = 3,
                        placeholder = { Text("Con tus palabras. Ej.: después del básquetbol me empezó a doler al bajar escaleras", color = Fx.Sub) },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Fx.Ember, unfocusedBorderColor = Fx.Line),
                    )
                    Label("¿Cómo empezó?"); Chips(InjuryRules.howOptions, listOf(how)) { how = it }
                    Label("¿Hace cuánto?"); Chips(InjuryRules.sinceOptions, listOf(since)) { since = it }
                    Label("¿Cuánto duele de 0 a 10?"); PainScale(pain) { pain = it }
                    Label("¿Cuándo duele más?"); Chips(InjuryRules.worseOptions, worse) { worse = if (it in worse) worse - it else worse + it }
                    Label("¿Notas algo de esto?"); Chips(InjuryRules.flagOptions, draft.flags, Fx.Danger) { flags = if (it in flags) flags - it else flags + it }
                    PrimaryButton("Ver mi informe", Modifier.fillMaxWidth()) { step = 2 }
                }
                else -> {
                    InjuryReport(draft, saved = false) { onSave(draft) }
                }
            }
        }
    }
}

@Composable
private fun Label(t: String) = Text(t, style = MaterialTheme.typography.titleSmall, color = Fx.Sub)

@Composable
private fun InjuryReport(i: Injury, saved: Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    val c = levelColors[i.level]
    if (!saved) Text(i.title, style = MaterialTheme.typography.titleLarge)
    if (saved && i.active) FollowUpCard(i)
    if (saved) PainLog(i)
    if (i.active) ForjaCard(border = c.copy(alpha = 0.7f)) {
        Text(InjuryRules.levelTitle(i.level), style = MaterialTheme.typography.titleMedium, color = c)
        Text(InjuryRules.levelText(i), style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
    } else InfoBox("Marcaste que ya no te duele. Tu rutina volvió a la normalidad.", color = Fx.Lime, title = "Superada")
    ForjaCard {
        Text("Lo que me contaste", style = MaterialTheme.typography.titleMedium)
        Text(InjuryRules.story(i), style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
    }
    if (i.active) ForjaCard {
        Text("Cómo cambia tu rutina", style = MaterialTheme.typography.titleMedium)
        InjuryRules.changes(i).forEach { (k, t) ->
            Spacer(Modifier.height(8.dp))
            Row {
                Text(k, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(58.dp).padding(top = 2.dp),
                    color = when (k) { "Entra", "Sigue" -> Fx.Lime; "Ojo" -> Fx.Gold; else -> Fx.Danger })
                Text(t, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft, modifier = Modifier.weight(1f))
            }
        }
    }
    if (!saved) {
        Text("Cada día te pregunto cómo sigue y lo dejo anotado. Si mejora, vuelvo a sumar de a poco. Si empeora o no cambia, te sugiero ir a evaluarte.", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
        PrimaryButton("Guardar y ajustar mi rutina", Modifier.fillMaxWidth(), onClick = onDone)
    }
    SecondaryButton("Compartir con mi kinesiólogo", Modifier.fillMaxWidth(), icon = Icons.Rounded.Share) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, InjuryRules.report(i))
        context.startActivity(Intent.createChooser(send, "Compartir informe"))
    }
    if (saved) TextButton({ confirmDelete = true }, Modifier.fillMaxWidth()) { Text("Borrar este registro", color = Fx.Danger, textAlign = TextAlign.Center) }
    Text(DISCLAIMER, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("¿Borrar este registro?") }, text = { Text("Se borra el informe y su seguimiento. No se puede deshacer.") },
        confirmButton = { TextButton({ confirmDelete = false; scope.launch { repo.deleteInjury(i.id); onDone() } }) { Text("Borrar") } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text("Cancelar") } },
    )
}
