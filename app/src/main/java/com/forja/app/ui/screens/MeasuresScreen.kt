@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.forja.app.ui.screens

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.forja.app.LocalRepo
import com.forja.app.data.MeasureEntry
import com.forja.app.data.Profile
import com.forja.app.data.SessionType
import com.forja.app.domain.MeasureRules
import com.forja.app.domain.Metric
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val longD = DateTimeFormatter.ofPattern("d 'de' MMMM", Locale("es", "CL"))
private val shortD = DateTimeFormatter.ofPattern("d MMM", Locale("es", "CL"))

private fun copyPhoto(context: Context, uri: Uri): String? = runCatching {
    val dir = File(context.filesDir, "medidas").apply { mkdirs() }
    val f = File(dir, "${System.currentTimeMillis()}.jpg")
    context.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
    f.absolutePath
}.getOrNull()

private fun loadPhoto(path: String) = runCatching {
    val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, b)
    var s = 1
    while (maxOf(b.outWidth, b.outHeight) / s > 1600) s *= 2
    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s })
}.getOrNull()

@Composable
fun MeasuresScreen(startAdding: Boolean = false, onBack: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val list by repo.measures.collectAsState(initial = null)
    val profile by repo.profile.collectAsState(initial = Profile())
    val weeks by repo.settings.measureWeeks.collectAsState(initial = 4)
    var seg by remember { mutableIntStateOf(0) }
    var key by remember { mutableStateOf("peso") }
    var adding by remember { mutableStateOf(startAdding) }
    var detail by remember { mutableStateOf<MeasureEntry?>(null) }
    var between by remember { mutableStateOf("") }
    val all = list ?: return
    val today = repo.today()
    val vals = remember(all) { all.map { it to MeasureRules.values(it) } }
    LaunchedEffect(all) {
        // Lo hecho entre las dos últimas evaluaciones; si hay una sola, desde ella hasta hoy.
        val from = (if (all.size >= 2) all[all.size - 2] else all.lastOrNull())?.let { LocalDate.ofEpochDay(it.epochDay) } ?: return@LaunchedEffect
        val to = if (all.size >= 2) LocalDate.ofEpochDay(all.last().epochDay) else today
        val s = repo.sessionsBetween(from, to)
        val days = s.map { it.epochDay }.distinct().size
        val cls = s.count { it.type == SessionType.CLASS.name }
        val good = repo.goodFoodDays(from, to)
        between = "Entre el ${from.format(longD)} y ${if (to == today) "hoy" else "el ${to.format(longD)}"} entrenaste $days ${if (days == 1) "día" else "días"}" +
            (if (cls > 0) ", fuiste a $cls ${if (cls == 1) "clase" else "clases"}" else "") + " y comiste sano $good ${if (good == 1) "día" else "días"}."
    }

    ScreenScaffold("Mis medidas", onBack) {
        val last = all.lastOrNull()
        if (last == null) {
            InfoBox("Peso, grasa, músculo, contornos: anota lo que te den en tu gimnasio o lo que midas en casa. Cada $weeks semanas te aviso para medirte de nuevo y ver qué cambió.", title = "Guarda aquí tus evaluaciones")
            PrimaryButton("Agregar mi primera evaluación", Modifier.fillMaxWidth()) { adding = true }
        } else {
            val passed = (today.toEpochDay() - last.epochDay).toInt()
            val due = passed >= weeks * 7
            ForjaCard(border = if (due) Fx.Gold.copy(alpha = 0.6f) else Fx.Line) {
                Text(if (due) "Ya pasaron ${passed / 7} semanas" else "Última evaluación: ${LocalDate.ofEpochDay(last.epochDay).format(longD)}", style = MaterialTheme.typography.titleMedium)
                Text(if (due) "Es buen momento para medirte de nuevo y ver qué cambió." else "La próxima toca el ${LocalDate.ofEpochDay(last.epochDay + weeks * 7).format(longD)}.", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
                Spacer(Modifier.height(10.dp))
                if (due) PrimaryButton("Agregar evaluación", Modifier.fillMaxWidth()) { adding = true } else SecondaryButton("Agregar evaluación", Modifier.fillMaxWidth()) { adding = true }
            }
            Segmented(MeasureRules.groups.map { it.first }, seg) { seg = it; key = "" }
            val metrics = MeasureRules.groups[seg].second.filter { m -> vals.any { m.key in it.second } }
            if (metrics.isEmpty()) Text("Aún no anotas nada de esta sección.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
            val sel = metrics.firstOrNull { it.key == key } ?: metrics.firstOrNull()
            metrics.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { m -> MetricCard(m, vals.mapNotNull { (e, v) -> v[m.key]?.let { e.epochDay to it } }, profile, m == sel, Modifier.weight(1f)) { key = m.key } }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            if (sel != null) {
                val pts = vals.mapNotNull { (e, v) -> v[sel.key]?.let { e.epochDay to it } }
                if (pts.size >= 2) ForjaCard {
                    Row { Text(sel.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f)); Text("en ${sel.unit.ifBlank { "cantidad" }}", style = MaterialTheme.typography.bodySmall, color = Fx.Sub) }
                    LineChart(pts.takeLast(6))
                }
            }
            if (between.isNotBlank()) ForjaCard(border = Fx.Lime.copy(alpha = 0.45f)) {
                Text("Lo que hiciste ${if (all.size >= 2) "entre medio" else "desde entonces"}", style = MaterialTheme.typography.titleMedium, color = Fx.Lime)
                Text(between, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
                if (vals.size >= 2) { Spacer(Modifier.height(6.dp)); Text(MeasureRules.reading(vals[vals.size - 2].second, vals.last().second, profile.allGoals), style = MaterialTheme.typography.bodyMedium, color = Fx.Soft) }
            }
            SectionTitle("Evaluaciones")
            all.asReversed().forEach { m ->
                ForjaCard(onClick = { detail = m }) {
                    Text(LocalDate.ofEpochDay(m.epochDay).format(longD), style = MaterialTheme.typography.titleSmall)
                    val v = MeasureRules.values(m)
                    Text(MeasureRules.groups.flatMap { it.second }.filter { it.key in v }.take(3).joinToString(" · ") { "${it.name} ${MeasureRules.fmt(v.getValue(it.key))} ${it.unit}".trim() }, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                }
            }
        }
        WatchBody()
        Text("Recordarme cada", style = MaterialTheme.typography.titleSmall)
        Chips(listOf("3 semanas", "4 semanas"), listOf("$weeks semanas")) { t -> scope.launch { repo.settings.setMeasureWeeks(t.first().digitToInt()) } }
        Text("Las balanzas de gimnasio varían con el agua y la hora del día. Mídete en condiciones parecidas y mira la tendencia, no un número suelto.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
    }
    if (adding) MeasureForm(vals.lastOrNull()?.second.orEmpty(), onDismiss = { adding = false }) { m -> adding = false; scope.launch { repo.saveMeasure(m) } }
    detail?.let { m -> MeasureDetail(m, onDismiss = { detail = null }) { detail = null; scope.launch { repo.deleteMeasure(m.id) } } }
}

@Composable
private fun MetricCard(m: Metric, pts: List<Pair<Long, Float>>, p: Profile, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val now = pts.last().second
    val diff = if (pts.size >= 2) now - pts[pts.size - 2].second else null
    val dir = MeasureRules.direction(m, p.allGoals)
    Column(
        modifier.pressable(onClick).clip(Rx.Control).background(Fx.Surface).border(1.5.dp, if (on) Fx.Ember else Fx.Line, Rx.Control).padding(14.dp),
    ) {
        Text(m.name, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(MeasureRules.fmt(now), style = MaterialTheme.typography.titleLarge); Spacer(Modifier.width(4.dp))
            Text(m.unit, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        }
        val c = when { diff == null || kotlin.math.abs(diff) < 0.05f || dir == 0 -> Fx.Sub; diff * dir > 0 -> Fx.Lime; else -> Fx.Gold }
        Text(when { diff == null -> "Primera medida"; kotlin.math.abs(diff) < 0.05f -> "Se mantiene"; else -> (if (diff > 0) "+" else "−") + MeasureRules.fmt(kotlin.math.abs(diff)) + " vs. anterior" }, style = MaterialTheme.typography.labelMedium, color = c)
    }
}

@Composable
internal fun LineChart(pts: List<Pair<Long, Float>>) {
    val mn = pts.minOf { it.second }; val mx = pts.maxOf { it.second }; val span = (mx - mn).takeIf { it > 0f } ?: 1f
    Column {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp)) { pts.forEach { Text(MeasureRules.fmt(it.second), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, maxLines = 1) } }
        Canvas(Modifier.fillMaxWidth().height(90.dp)) {
            val step = size.width / pts.size
            val xy = pts.mapIndexed { i, p -> Offset(step * (i + 0.5f), size.height * 0.88f - (p.second - mn) / span * size.height * 0.74f) }
            val path = Path().apply { xy.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
            drawPath(path, Fx.Ember, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            xy.forEach { drawCircle(Fx.Surface, 7.dp.toPx(), it); drawCircle(Fx.Ember, 5.dp.toPx(), it) }
        }
        Row(Modifier.fillMaxWidth()) { pts.forEach { Text(LocalDate.ofEpochDay(it.first).format(shortD), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = Fx.Sub, maxLines = 1) } }
    }
}

@Composable
private fun MeasureForm(prev: Map<String, Float>, onDismiss: () -> Unit, onSave: (MeasureEntry) -> Unit) {
    val context = LocalContext.current
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val text = remember { mutableStateMapOf<String, String>() }
    var ago by remember { mutableIntStateOf(0) }
    var notes by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { photo = withContext(Dispatchers.IO) { copyPhoto(context, uri) }.orEmpty() }
    }
    val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Fx.Ember, unfocusedBorderColor = Fx.Line)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
        Column(Modifier.verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Nueva evaluación", style = MaterialTheme.typography.headlineSmall)
            Text("Llena solo lo que te dieron. Lo demás queda en blanco.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            val whenOpts = listOf("Hoy" to 0, "Ayer" to 1, "Hace 1 semana" to 7, "Hace 2 semanas" to 14)
            Chips(whenOpts.map { it.first }, whenOpts.filter { it.second == ago }.map { it.first }) { t -> ago = whenOpts.first { it.first == t }.second }
            MeasureRules.groups.forEach { (title, metrics) ->
                Text(title, style = MaterialTheme.typography.titleSmall, color = Fx.Gold)
                metrics.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { m ->
                            OutlinedTextField(
                                text[m.key].orEmpty(), { t -> text[m.key] = t.filter { it.isDigit() || it == ',' || it == '.' }.take(6) }, Modifier.weight(1f), singleLine = true, colors = colors,
                                label = { Text(m.name + if (m.unit.isNotBlank()) " (${m.unit})" else "", maxLines = 1) },
                                placeholder = prev[m.key]?.let { v -> { Text(MeasureRules.fmt(v), color = Fx.Sub) } },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            OutlinedTextField(notes, { notes = it.take(300) }, Modifier.fillMaxWidth(), label = { Text("Notas del evaluador (opcional)") }, colors = colors)
            SecondaryButton(if (photo.isBlank()) "Guardar foto de la hoja de evaluación" else "Foto agregada, cambiarla", Modifier.fillMaxWidth(), icon = Icons.Rounded.PhotoLibrary) {
                pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            val values = text.mapNotNull { (k, v) -> v.replace(',', '.').toFloatOrNull()?.takeIf { it > 0 }?.let { k to it } }.toMap()
            PrimaryButton("Guardar evaluación", Modifier.fillMaxWidth(), enabled = values.isNotEmpty()) {
                onSave(MeasureEntry(epochDay = repo.today().toEpochDay() - ago, valuesJson = MeasureRules.encode(values), notes = notes, photo = photo))
            }
        }
    }
}

@Composable
private fun MeasureDetail(m: MeasureEntry, onDismiss: () -> Unit, onDelete: () -> Unit) {
    val v = MeasureRules.values(m)
    var confirm by remember { mutableStateOf(false) }
    val bmp = remember(m.photo) { if (m.photo.isBlank()) null else loadPhoto(m.photo) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Evaluación del ${LocalDate.ofEpochDay(m.epochDay).format(longD)}", style = MaterialTheme.typography.headlineSmall)
            MeasureRules.groups.flatMap { it.second }.filter { it.key in v }.forEach { x ->
                Row { Text(x.name, style = MaterialTheme.typography.bodyLarge, color = Fx.Soft, modifier = Modifier.weight(1f)); Text("${MeasureRules.fmt(v.getValue(x.key))} ${x.unit}", style = MaterialTheme.typography.titleSmall) }
            }
            if (m.notes.isNotBlank()) InfoBox(m.notes, title = "Notas")
            bmp?.let { Image(it.asImageBitmap(), "Hoja de evaluación", Modifier.fillMaxWidth().clip(Rx.Control)) }
            if (confirm) {
                Text("¿Borrar esta evaluación? No se puede deshacer.", style = MaterialTheme.typography.bodyMedium)
                Row { TextButton(onDelete) { Text("Sí, borrar", color = Fx.Danger) }; TextButton({ confirm = false }) { Text("Cancelar", color = Fx.Sub) } }
            } else TextButton({ confirm = true }) { Text("Borrar evaluación", color = Fx.Danger) }
        }
    }
}
