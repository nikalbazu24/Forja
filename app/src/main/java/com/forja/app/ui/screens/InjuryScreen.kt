@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forja.app.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.forja.app.LocalRepo
import com.forja.app.data.BodyAtlas
import com.forja.app.domain.Injury
import com.forja.app.domain.InjuryRules
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val levelColors = listOf(Fx.Lime, Fx.Gold, Color(0xFFFF7A66))
private val shortDate = DateTimeFormatter.ofPattern("d 'de' MMMM", java.util.Locale("es", "CL"))
private const val DISCLAIMER = "Este informe ordena lo que sientes. No es un diagnóstico ni reemplaza la evaluación de un médico o kinesiólogo."

/** Dolores y lesiones: lista con seguimiento, y el paso a paso para agregar una. */
@Composable
fun InjuryScreen(onBack: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val list by repo.injuries.collectAsState(initial = null)
    var adding by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<Long?>(null) }
    val all = list ?: return
    if (adding || all.isEmpty()) {
        InjuryFlow(onBack = { if (all.isEmpty()) onBack() else adding = false }) { i -> scope.launch { val id = repo.saveInjury(i); adding = false; open = id } }
        return
    }
    val sel = all.firstOrNull { it.id == open }
    if (sel != null) {
        BackHandler { open = null }
        ScreenScaffold(sel.title, { open = null }) { InjuryReport(sel, saved = true) { open = null } }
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
            if (today >= i.nextCheck) FollowUpCard(i)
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

/** ¿Cómo sigue? Con la respuesta se ajusta la carga. */
@Composable
fun FollowUpCard(i: Injury) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    var answer by remember(i.id) { mutableStateOf("") }
    var pain by remember(i.id) { mutableIntStateOf(i.pain) }
    ForjaCard(border = Fx.Ember.copy(alpha = 0.6f)) {
        Text("¿Cómo sigue ${InjuryRules.label(i)}?", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        Chips(listOf("Mejor", "Igual", "Peor", "Ya no me duele"), listOf(answer)) { answer = it }
        if (answer.isNotBlank() && answer != "Ya no me duele") {
            Spacer(Modifier.height(12.dp))
            Text("¿Cuánto duele hoy?", style = MaterialTheme.typography.labelMedium, color = Fx.Sub)
            Spacer(Modifier.height(6.dp))
            PainScale(pain) { pain = it }
        }
        if (answer.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            PrimaryButton("Guardar", Modifier.fillMaxWidth()) {
                scope.launch { repo.saveInjury(InjuryRules.followUp(i, answer, pain, repo.today().toEpochDay())) }
            }
        }
    }
}

@Composable
private fun PainScale(value: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        (0..10).forEach { n ->
            val c = if (n < 4) Fx.Lime else if (n < 8) Fx.Gold else Color(0xFFFF5C4A)
            Box(
                Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(10.dp)).background(if (n == value) c else c.copy(alpha = 0.16f)).pressable({ onPick(n) }),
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
            how = how, since = since, pain = pain, worse = worse.toList(), flags = fl, note = note, level = lv, nextCheck = today + if (lv == 2) 2 else 5,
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
                    Box(Modifier.fillMaxWidth().height(500.dp).clip(RoundedCornerShape(24.dp)).background(Fx.Surface)) {
                        BodyPicker((if (seg == 0) "m" else "b") + (if (back) "b" else "f"), bodyZoom(zoom, back), sel.toSet(), Modifier.fillMaxSize().padding(vertical = 8.dp)) { id ->
                            sel = if (id in sel) sel - id else sel + id
                        }
                        Text(if (back) "Izquierda" else "Derecha", style = MaterialTheme.typography.labelSmall, color = Fx.Sub, modifier = Modifier.align(Alignment.TopStart).padding(14.dp))
                        Text(if (back) "Derecha" else "Izquierda", style = MaterialTheme.typography.labelSmall, color = Fx.Sub, modifier = Modifier.align(Alignment.TopEnd).padding(14.dp))
                        Box(Modifier.align(Alignment.BottomEnd).padding(12.dp)) { Pill(if (back) "Ver de frente" else "Ver de espalda", false) { back = !back } }
                    }
                    sel.mapNotNull { BodyAtlas.get(it) }.forEach { z ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x14FF5C4A)).border(1.5.dp, Color(0x77FF5C4A), RoundedCornerShape(16.dp)).padding(start = 14.dp),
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
                    Label("¿Notas algo de esto?"); Chips(InjuryRules.flagOptions, draft.flags, Color(0xFFFF5C4A)) { flags = if (it in flags) flags - it else flags + it }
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
                    color = when (k) { "Entra", "Sigue" -> Fx.Lime; "Ojo" -> Fx.Gold; else -> Color(0xFFFF7A66) })
                Text(t, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft, modifier = Modifier.weight(1f))
            }
        }
    }
    if (i.history.isNotEmpty()) ForjaCard {
        Text("Seguimiento", style = MaterialTheme.typography.titleMedium)
        i.history.forEach { h ->
            val p = h.split("|")
            Text("${LocalDate.ofEpochDay(p[0].toLong()).format(shortDate)}: ${p.getOrElse(2) { "" }.lowercase()}, dolor ${p.getOrElse(1) { "-" }} de 10", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
        }
    }
    if (!saved) {
        Text("En ${if (i.level == 2) "2" else "5"} días te pregunto cómo sigue. Si mejora, vuelvo a sumar de a poco. Si empeora o no cambia, te sugiero ir a evaluarte.", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
        PrimaryButton("Guardar y ajustar mi rutina", Modifier.fillMaxWidth(), onClick = onDone)
    } else if (i.active) FollowUpCard(i)
    SecondaryButton("Compartir informe", Modifier.fillMaxWidth(), icon = Icons.Rounded.Share) {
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
