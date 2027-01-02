@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forja.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.forja.app.LocalRepo
import com.forja.app.data.FoodAi
import com.forja.app.data.FoodException
import com.forja.app.data.GearAi
import com.forja.app.data.GearSpot
import com.forja.app.data.ForjaRepository
import com.forja.app.data.RoutineDay
import com.forja.app.domain.*
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Lo que la cámara de implementos le deja a la pantalla de casa. */
object GearFlow {
    /** La cámara pidió abrir la lista para elegir a mano. */
    var openList by mutableStateOf(false)
}

private val cl = Locale("es", "CL")
private val dayName = DateTimeFormatter.ofPattern("EEEE d", cl)
/** «sábado 26». */
internal fun dayLabel(d: LocalDate): String = d.format(dayName)
private fun dayShort(d: LocalDate) = d.format(DateTimeFormatter.ofPattern("EEE", cl)).replace(".", "").replaceFirstChar { it.uppercase() }

// ─────────────────────────── La hoja «Cambiar lo de hoy» ───────────────────────────

@Composable
internal fun ChangeTodaySheet(
    routineIndex: Int, onDismiss: () -> Unit, onOtherActivity: () -> Unit, seconds: List<com.forja.app.domain.ai.SecondRoutine> = emptyList(), back: Boolean = false,
    onSecond: (com.forja.app.domain.ai.SecondRoutine?) -> Unit = {}, onBuild: () -> Unit = {}, onPick: (String) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 28.dp)) {
            Text("Cambiar lo de hoy", style = MaterialTheme.typography.headlineMedium)
            Text("Tu racha sigue igual.", style = MaterialTheme.typography.bodyLarge, color = Fx.Sub, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
            if (routineIndex >= 0) {
                if (back) ChangeOption(Icons.Rounded.Replay, "Volver a tu plan", "La rutina que tocaba hoy", Fx.Glow, Fx.Ember) { onSecond(null) }
                seconds.forEach { s -> ChangeOption(Icons.Rounded.SwapHoriz, s.day.title, "Tu segunda opción, ${s.day.estimatedMinutes} min", Fx.Glow, Fx.Ember) { onSecond(s) } }
                if (seconds.isEmpty() && !back) ChangeOption(Icons.Rounded.AutoAwesome, "Armar otra opción con Pudo", "Calistenia, en casa u otra de gimnasio", Fx.Glow, Fx.Ember, onBuild)
                ChangeOption(Icons.Rounded.EditCalendar, "Hoy no puedo", "Muévelo a otro día", Fx.Glow, Fx.Ember) { onPick("mover") }
                ChangeOption(Icons.Rounded.Home, "No puedo ir al gimnasio", "Hazlo en casa, con o sin implementos", Fx.Lime.copy(alpha = 0.18f), Fx.LimeDeep) { onPick("casa") }
                ChangeOption(Icons.AutoMirrored.Rounded.DirectionsRun, "Prefiero salir", "Trote, caminata o bicicleta", Fx.Surface2, Fx.Text) { onPick("salir") }
            }
            ChangeOption(Icons.Rounded.Check, "Ya hice otra cosa", "Anota básquetbol, fútbol u otra", Fx.Surface2, Fx.Text, onOtherActivity)
        }
    }
}

@Composable
private fun ChangeOption(icon: ImageVector, title: String, sub: String, bg: Color, tint: Color, onClick: () -> Unit) {
    Column {
        Hair()
        Row(Modifier.fillMaxWidth().pressable(onClick).heightIn(min = 76.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(sub, style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
            }
        }
    }
}

/** El botón grande de abajo, sobre una franja fija. */
@Composable
private fun Foot(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).background(Fx.Surface).navigationBarsPadding().padding(horizontal = 18.dp, vertical = 16.dp)) {
        PrimaryButton(text, Modifier.fillMaxWidth(), enabled = enabled, onClick = onClick)
    }
}

@Composable
private fun PlanBPage(title: String, onBack: () -> Unit, foot: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding()) {
        TopBar(title, onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
        foot()
    }
}

/** Lo que tocaba hoy, ya ajustado por lesiones y clases. */
@Composable
private fun rememberToday(): Pair<Int, RoutineDay?>? {
    val repo = LocalRepo.current
    var r by remember { mutableStateOf<Pair<Int, RoutineDay?>?>(null) }
    LaunchedEffect(Unit) { val x = repo.resolvedToday(); r = x.index to x.day?.takeIf { it.sport == null } }
    return r
}

// ─────────────────────────── Reagendar ───────────────────────────

@Composable
fun MoveScreen(onDone: () -> Unit, onBack: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val today = rememberToday()
    var days by remember { mutableStateOf<List<ForjaRepository.MoveDay>>(emptyList()) }
    var why by rememberSaveable { mutableStateOf("") }
    var pick by remember { mutableStateOf<LocalDate?>(null) }
    var shiftAll by rememberSaveable { mutableStateOf(true) }
    var preview by remember { mutableStateOf<Map<LocalDate, Int>>(emptyMap()) }
    var titles by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(Unit) {
        days = repo.moveDays()
        pick = days.firstOrNull { !it.fixed }?.date
        titles = repo.activeRoutineTitles()
    }
    val (index, day) = today ?: (-1 to null)
    val chosen = days.firstOrNull { it.date == pick }
    LaunchedEffect(pick, shiftAll, index) { val p = pick; if (p != null && index >= 0) preview = repo.previewMove(index, p, shiftAll) }

    PlanBPage("Reagendar", onBack, foot = {
        Foot(if (chosen != null) "Mover al ${dayLabel(chosen.date)}" else "Elige un día", enabled = chosen != null && !chosen.fixed && index >= 0) {
            val p = pick ?: return@Foot
            scope.launch { repo.moveTodayTo(p, index, shiftAll, why); onDone() }
        }
    }) {
        Text("¿Qué pasó?", style = MaterialTheme.typography.titleLarge)
        Text("Es opcional y queda solo en tu teléfono.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub, modifier = Modifier.offset(y = (-8).dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PlanBRules.reasons.forEach { r -> Pill(r, why == r, Modifier.semantics { selected = why == r }) { why = if (why == r) "" else r } }
        }
        Text("¿Para cuándo?", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 6.dp))
        ForjaCard(padding = PaddingValues(horizontal = 10.dp, vertical = 14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                days.forEach { d ->
                    val on = d.date == pick
                    Column(
                        Modifier.weight(1f).pressable({ pick = d.date }, !d.fixed).semantics(mergeDescendants = true) { selected = on; contentDescription = "${dayLabel(d.date)}, ${if (d.free) "libre" else if (d.fixed) "tienes ${d.what.lowercase()}" else "toca ${d.what.lowercase()}"}" },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(dayShort(d.date), style = MaterialTheme.typography.labelLarge, color = if (d.fixed) Fx.Sub else Fx.Text)
                        Box(Modifier.size(48.dp).clip(CircleShape).background(if (on) Fx.Ink else Fx.Surface2), contentAlignment = Alignment.Center) {
                            Text("${d.date.dayOfMonth}", style = MaterialTheme.typography.titleMedium, color = if (on) Fx.OnInk else if (d.fixed) Fx.Sub else Fx.Text)
                        }
                        Dot(if (d.free) Color.Transparent else if (d.fixed) Fx.Sub else Fx.Action)
                    }
                }
            }
            chosen?.let { c ->
                Text(dayLabel(c.date).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                Text(if (c.free) "Está libre" else if (c.fixed) "Tienes ${c.what.lowercase()}: ese día no se mueve" else "Toca ${c.what.lowercase()}", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
        if (chosen != null && !chosen.free && !chosen.fixed) {
            Text("Ese día ya tienes ${chosen.what.lowercase()}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 4.dp))
            ModeCard("Correr todo un día", "Nada se pierde, el plan sigue en el mismo orden", shiftAll) { shiftAll = true }
            ModeCard("Cambiar solo ese día", "${chosen.what} pasa al próximo día libre", !shiftAll) { shiftAll = false }
        }
        if (chosen != null && !chosen.fixed && day != null) {
            val lines = preview.entries.drop(1).map { (d, i) -> "${titles.getOrNull(i) ?: "Tu rutina"} queda para el ${dayLabel(d)}." }
            val lost = !chosen.free && preview.size == 1
            InfoBox(
                "Hoy descansas y ${day.title.lowercase()} pasa al ${dayLabel(chosen.date)}. " + lines.joinToString(" ") +
                    if (lost) " No queda un día libre cerca, así que ${chosen.what.lowercase()} se salta esta vez." else " Tu racha sigue.",
                color = Fx.Blue,
            )
        }
        if (index < 0) InfoBox("Hoy no tienes una rutina para mover.", color = Fx.Gold)
    }
}

@Composable
private fun ModeCard(title: String, sub: String, on: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().pressable(onClick).semantics(mergeDescendants = true) { selected = on }.clip(Rx.Control).background(Fx.Surface)
            .border(2.dp, if (on) Fx.Ink else Color.Transparent, Rx.Control).padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(sub, style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
    }
}

// ─────────────────────────── En casa ───────────────────────────

@Composable
fun HomeTrainScreen(onDone: () -> Unit, onPhoto: () -> Unit, onBack: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val today = rememberToday()
    val profile by repo.profile.collectAsState(initial = null)
    val injuries by repo.activeInjuries.collectAsState(initial = null)
    val saved by repo.gear.collectAsState(initial = null)
    var useGear by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var minutes by rememberSaveable { mutableIntStateOf(25) }
    var off by remember { mutableStateOf(setOf<Int>()) }
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(GearFlow.openList) { if (GearFlow.openList) { editing = true; GearFlow.openList = false } }
    val gearAll = saved.orEmpty()
    // Con implementos, si ya tienes alguno guardado.
    LaunchedEffect(saved != null) { if (saved != null && useGear == null) useGear = gearAll.any { it.gear != Gear.OTHER } }
    val con = useGear == true
    val gear = if (con) gearAll.filterIndexed { i, _ -> i !in off } else emptyList()
    val (index, day) = today ?: (-1 to null)
    val p = profile; val hurt = injuries
    val home = remember(day, p, hurt, gear, minutes) { if (day != null && p != null && hurt != null) PlanBRules.homeDay(day, p, hurt, gear, minutes) else null }

    PlanBPage(day?.let { "${it.title} en casa" } ?: "En casa", onBack, foot = {
        Foot("Usar esta rutina hoy", enabled = home != null && home.main.isNotEmpty()) { val h = home ?: return@Foot; scope.launch { repo.useHomeDay(index, h, con && gear.isNotEmpty()); onDone() } }
    }) {
        Segmented(listOf("Sin implementos", "Con lo que tengo"), if (con) 1 else 0) { useGear = it == 1 }
        if (con) ForjaCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Mis implementos", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                RoundButton(Icons.Rounded.Edit, "Elegir de la lista", color = Fx.Surface2) { editing = true }
                Spacer(Modifier.width(8.dp))
                Row(Modifier.pressable(onPhoto).clip(Rx.Round).background(Fx.Ink).heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.PhotoCamera, null, tint = Fx.OnInk, modifier = Modifier.size(21.dp)); Spacer(Modifier.width(8.dp))
                    Text("Foto", style = MaterialTheme.typography.labelLarge, color = Fx.OnInk)
                }
            }
            if (gearAll.isEmpty()) Text("Sácales una foto a tus cosas y Forja arma la rutina con ellas. Sirven mancuernas, bandas, una silla o hasta una mochila.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft, modifier = Modifier.padding(top = 10.dp))
            else {
                FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    gearAll.forEachIndexed { i, g ->
                        val on = i !in off
                        Row(Modifier.pressable({ off = if (on) off + i else off - i }).semantics { selected = on }.clip(Rx.Round).background(if (on) Fx.Lime.copy(alpha = 0.24f) else Fx.Surface2).heightIn(min = 46.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (on) Icons.Rounded.Check else Icons.Rounded.Close, null, tint = if (on) Fx.Text else Fx.Sub, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                            Text(g.title, style = MaterialTheme.typography.labelMedium, color = if (on) Fx.Text else Fx.Sub)
                        }
                    }
                }
                Text("Toca uno para no usarlo hoy.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub, modifier = Modifier.padding(top = 8.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlanBRules.homeMinutes.forEach { m -> Pill("$m min", minutes == m, Modifier.weight(1f).semantics { selected = minutes == m }) { minutes = m } }
        }
        when {
            today == null || home == null -> Text("Cargando…", color = Fx.Sub)
            day == null -> InfoBox("Hoy no tienes una rutina de gimnasio para cambiar.", color = Fx.Gold)
            home.main.isEmpty() -> InfoBox("Con las molestias que marcaste no encontré ejercicios cómodos para hacer en casa. Prueba con una caminata suave.", color = Fx.Gold)
            else -> ForjaCard(padding = PaddingValues(horizontal = 18.dp, vertical = 4.dp)) {
                PlanBRules.lines(home).forEachIndexed { i, l ->
                    if (i > 0) Hair()
                    Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(l.name, style = MaterialTheme.typography.titleMedium)
                            if (l.change.isNotBlank()) Text(l.change, style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
                        }
                        Text(PlanBRules.dose(l.pe), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 10.dp))
                    }
                }
            }
        }
        if (home != null && home.main.isNotEmpty()) Text("Solo cambia hoy. Tu plan del gimnasio queda igual.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
    }
    if (editing) GearListSheet(gearAll, onDismiss = { editing = false }) { g -> scope.launch { repo.setGear(g); off = emptySet(); useGear = true; editing = false } }
}

/** Un implemento en la lista para editar: se puede quitar, y a las pesas se les cambia el peso. */
@Composable
private fun GearRow(title: String, sub: String, kg: Float?, onKg: (Float) -> Unit, button: String, onButton: () -> Unit) {
    Column {
        Hair()
        Row(Modifier.fillMaxWidth().heightIn(min = 66.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(sub, style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
            }
            if (kg != null) {
                RoundButton(Icons.Rounded.Remove, "Menos peso", color = Fx.Surface2) { onKg((kg - 1f).coerceAtLeast(1f)) }
                Text("${MeasureRules.fmt(kg)} kg", style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 56.dp))
                RoundButton(Icons.Rounded.Add, "Más peso", color = Fx.Surface2) { onKg((kg + 1f).coerceAtMost(60f)) }
                Spacer(Modifier.width(8.dp))
            }
            Box(Modifier.pressable(onButton).clip(Rx.Round).background(Fx.Surface2).heightIn(min = 46.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { Text(button, style = MaterialTheme.typography.labelMedium) }
        }
    }
}

/** Editor de implementos: lo que hay queda marcado, lo demás se agrega con un toque. */
@Composable
private fun GearEditor(items: List<GearItem>, onChange: (List<GearItem>) -> Unit, showMissing: Boolean) {
    Column {
        items.forEachIndexed { i, g ->
            val weight = (g.gear == Gear.DUMBBELLS || g.gear == Gear.KETTLEBELL)
            GearRow(g.gear.label.takeIf { g.gear != Gear.OTHER } ?: g.title, if (weight) "Peso de cada una" else g.gear.sub, if (weight) (g.kg.takeIf { it > 0f } ?: 5f) else null, { k -> onChange(items.mapIndexed { j, x -> if (j == i) x.copy(kg = k) else x }) }, "Quitar") {
                onChange(items.filterIndexed { j, _ -> j != i })
            }
        }
        if (showMissing) Gear.entries.filter { e -> e != Gear.OTHER && items.none { it.gear == e } }.forEach { e ->
            GearRow(e.label, e.sub, null, {}, "Agregar") { onChange(items + GearItem(e, if (e == Gear.DUMBBELLS || e == Gear.KETTLEBELL) 5f else 0f)) }
        }
    }
}

@Composable
private fun GearListSheet(start: List<GearItem>, onDismiss: () -> Unit, onSave: (List<GearItem>) -> Unit) {
    var items by remember { mutableStateOf(start.map { if ((it.gear == Gear.DUMBBELLS || it.gear == Gear.KETTLEBELL) && it.kg <= 0f) it.copy(kg = 5f) else it }) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Mis implementos", style = MaterialTheme.typography.headlineMedium)
            Text("Marca lo que tienes en casa. Queda guardado para la próxima vez.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
            GearEditor(items, { items = it }, showMissing = true)
            PrimaryButton("Guardar", Modifier.fillMaxWidth()) { onSave(items) }
        }
    }
}

/** Junta lo que vio la cámara con lo que ya tenías guardado: lo nuevo reemplaza a lo del mismo tipo. */
internal fun mergeGear(old: List<GearItem>, found: List<GearItem>): List<GearItem> =
    found + old.filter { o -> found.none { f -> f.gear == o.gear && (o.gear != Gear.OTHER || f.name.equals(o.name, ignoreCase = true)) } }

// ─────────────────────────── Foto a tus implementos ───────────────────────────

private enum class GearPhase { AIM, READING, DONE, FAILED }

@Composable
fun GearCameraScreen(onClose: () -> Unit) {
    val repo = LocalRepo.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profile by repo.profile.collectAsState(initial = null)
    val saved by repo.gear.collectAsState(initial = emptyList())
    val p = profile ?: return
    val ai = GearAi.enabled && p.currentAge() >= 18
    var granted by remember { mutableStateOf(!Lenses.needsPermission || ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var asked by remember { mutableStateOf(false) }
    val lens = remember { Lenses.make(context) }
    var phase by remember { mutableStateOf(GearPhase.AIM) }
    var still by remember { mutableStateOf<Bitmap?>(null) }
    var spots by remember { mutableStateOf<List<GearSpot>>(emptyList()) }
    var items by remember { mutableStateOf<List<GearItem>>(emptyList()) }
    var error by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> granted = ok; asked = true }
    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.CAMERA) }
    DisposableEffect(Unit) { onDispose { job?.cancel() } }
    fun manual() { job?.cancel(); GearFlow.openList = true; onClose() }
    fun read(b: Bitmap?) {
        if (b == null) { error = "No se pudo sacar la foto. Prueba de nuevo."; phase = GearPhase.FAILED; return }
        still = b; spots = emptyList(); phase = GearPhase.READING
        job = scope.launch {
            try {
                val s = FoodAi.shot(b)
                spots = GearAi.photo(repo.settings.foodWho(), s)
                items = spots.map { it.item }.map { if ((it.gear == Gear.DUMBBELLS || it.gear == Gear.KETTLEBELL) && it.kg <= 0f) it.copy(kg = 5f) else it }
                phase = GearPhase.DONE
            } catch (e: CancellationException) { throw e } catch (e: FoodException) { error = e.message.orEmpty(); phase = GearPhase.FAILED } catch (_: Exception) { error = "No se pudo leer la foto. Prueba de nuevo o elige tus cosas de la lista."; phase = GearPhase.FAILED }
        }
    }
    fun snap() { if (phase != GearPhase.AIM || job?.isActive == true) return; job = scope.launch { val b = lens.shoot(); job = null; read(b) } }
    fun again() { job?.cancel(); job = null; still = null; spots = emptyList(); phase = GearPhase.AIM }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) { job?.cancel(); job = scope.launch { val b = FoodAi.open(context, uri); job = null; if (b == null) { error = "No pude abrir esa foto. Prueba con otra."; phase = GearPhase.FAILED } else read(b) } } }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val w = maxWidth; val h = maxHeight
        val photo = still
        if (photo != null) Image(remember(photo) { photo.asImageBitmap() }, "Tu foto", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (granted && ai) lens.View(Modifier.fillMaxSize()) { _, _ -> }
        Box(Modifier.fillMaxWidth().height(160.dp).background(Brush.verticalGradient(listOf(Color(0xAA000000), Color.Transparent))))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(260.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xDD000000)))))
        if (photo != null && phase == GearPhase.DONE) {
            // Cada etiqueta sobre su implemento (aproximado: la foto se recorta para llenar la pantalla).
            // Las que quedarían encima de otra se corren hacia abajo.
            var last = 0f
            spots.sortedBy { it.y }.forEach { s ->
                val y = maxOf(s.y.coerceIn(0.12f, 0.36f), if (last == 0f) 0f else last + 0.065f); last = y
                Text(s.item.title, style = MaterialTheme.typography.titleSmall, color = Color(0xFF18181B),
                    modifier = Modifier.offset(x = (w * s.x.coerceIn(0.06f, 0.55f)), y = (h * y)).clip(RoundedCornerShape(20.dp)).background(Color.White).padding(horizontal = 14.dp, vertical = 8.dp))
            }
        }
        Row(Modifier.statusBarsPadding().padding(18.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(50.dp).pressable({ job?.cancel(); onClose() }).clip(CircleShape).background(Color(0x99000000)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, "Cerrar la cámara", tint = Color.White) }
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f).clip(Rx.Round).background(Color(0x99000000)).heightIn(min = 50.dp).padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite }, contentAlignment = Alignment.Center) {
                Text(when (phase) { GearPhase.AIM -> "Junta tus cosas y saca la foto"; GearPhase.READING -> "Reconociendo…"; GearPhase.DONE -> if (spots.size == 1) "Encontré 1 cosa" else "Encontré ${spots.size} cosas"; GearPhase.FAILED -> "No resultó" },
                    style = MaterialTheme.typography.labelLarge, color = Color.White, textAlign = TextAlign.Center)
            }
        }
        if (!ai) Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("La lectura de fotos no está disponible aquí", style = MaterialTheme.typography.titleLarge, color = Color.White, textAlign = TextAlign.Center)
            Text("Puedes elegir tus cosas de una lista. Toma 10 segundos.", style = MaterialTheme.typography.bodyLarge, color = Color.White, textAlign = TextAlign.Center)
            Box(Modifier.pressable({ manual() }).clip(Rx.Round).background(Color.White).padding(horizontal = 22.dp, vertical = 15.dp)) { Text("Elegir de la lista", style = MaterialTheme.typography.titleSmall, color = Color(0xFF18181B)) }
        } else if (!granted && photo == null && asked) Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Forja necesita la cámara para esto", style = MaterialTheme.typography.titleLarge, color = Color.White, textAlign = TextAlign.Center)
            Text("También puedes elegir una foto de tu galería o tus cosas de una lista.", style = MaterialTheme.typography.bodyLarge, color = Color.White, textAlign = TextAlign.Center)
        }
        if (ai && (phase == GearPhase.AIM || phase == GearPhase.READING)) Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 32.dp).fillMaxWidth().padding(horizontal = 30.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            CamRound(Icons.Rounded.PhotoLibrary, "Elegir de mi galería") { if (phase == GearPhase.AIM) gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            Box(Modifier.size(88.dp).pressable({ snap() }, granted && phase == GearPhase.AIM).semantics { contentDescription = "Sacar la foto" }.clip(CircleShape).border(6.dp, Color.White, CircleShape).padding(10.dp).clip(CircleShape).background(if (phase == GearPhase.READING) Fx.Action else if (granted) Color.White else Color(0x66FFFFFF)))
            CamRound(Icons.Rounded.Checklist, "Elegir de la lista") { manual() }
        }
        if (phase == GearPhase.DONE || phase == GearPhase.FAILED) Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = h * 0.62f).clip(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)).background(Fx.Surface).navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (phase == GearPhase.FAILED) {
                Text(error, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Otra foto", Modifier.weight(1f)) { again() }
                    PrimaryButton("Elegir de la lista", Modifier.weight(1f)) { manual() }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("¿Está bien?", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    SecondaryButton("Otra foto") { again() }
                }
                GearEditor(items, { items = it }, showMissing = false)
                PrimaryButton("Guardar y armar rutina", Modifier.fillMaxWidth(), enabled = items.isNotEmpty()) { scope.launch { repo.setGear(mergeGear(saved, items)); onClose() } }
            }
        }
    }
}

@Composable
private fun CamRound(icon: ImageVector, label: String, onClick: () -> Unit) =
    Box(Modifier.size(58.dp).pressable(onClick).clip(CircleShape).background(Color(0xAA000000)), contentAlignment = Alignment.Center) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(26.dp)) }

// ─────────────────────────── Salir a moverse ───────────────────────────

@Composable
fun OutingScreen(onDone: () -> Unit, onBack: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val today = rememberToday()
    val profile by repo.profile.collectAsState(initial = null)
    val injuries by repo.activeInjuries.collectAsState(initial = null)
    val p = profile; val hurt = injuries
    val kinds = remember(p, hurt) { if (p != null && hurt != null) PlanBRules.outings(p, hurt) else emptyList() }
    var kind by rememberSaveable { mutableStateOf<Outing?>(null) }
    var minutes by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(kinds, today) {
        if (kind == null && kinds.isNotEmpty()) kind = kinds.first()
        if (minutes == 0 && today != null) minutes = PlanBRules.clampMinutes(today.second?.estimatedMinutes ?: 30)
    }
    val k = kind
    PlanBPage("Salir a moverse", onBack, foot = {
        Foot("Hacer esto hoy", enabled = k != null && minutes > 0) { val o = k ?: return@Foot; scope.launch { repo.useOuting(today?.first ?: -1, OutingPlan(o, minutes)); onDone() } }
    }) {
        if (kinds.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            kinds.forEach { o -> Pill(o.label, kind == o, Modifier.weight(1f).semantics { selected = kind == o }) { kind = o } }
        }
        if (kinds.isNotEmpty() && Outing.JOG !in kinds) InfoBox("Por lo que marcaste en tu salud o tus molestias, el trote queda fuera por ahora. Caminar o pedalear es más suave.", color = Fx.Gold)
        ForjaCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.Rounded.Remove, "Menos minutos", color = Fx.Surface2) { minutes = (minutes - 5).coerceAtLeast(15) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$minutes", style = MaterialTheme.typography.displayMedium)
                    Text("minutos", style = MaterialTheme.typography.bodyLarge, color = Fx.Sub)
                }
                RoundButton(Icons.Rounded.Add, "Más minutos", color = Fx.Surface2) { minutes = (minutes + 5).coerceAtMost(90) }
            }
        }
        if (k != null && minutes > 0) {
            val parts = PlanBRules.stretches(OutingPlan(k, minutes))
            val colors = listOf(Fx.Gold, Fx.Action, Fx.Blue)
            Text("Cómo va", style = MaterialTheme.typography.titleLarge)
            Row(Modifier.fillMaxWidth().height(22.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                parts.forEachIndexed { i, t -> Box(Modifier.weight(t.minutes.toFloat()).fillMaxHeight().clip(Rx.Round).background(colors[i])) }
            }
            ForjaCard(padding = PaddingValues(horizontal = 18.dp, vertical = 4.dp)) {
                parts.forEachIndexed { i, t ->
                    if (i > 0) Hair()
                    Row(Modifier.fillMaxWidth().heightIn(min = 66.dp), verticalAlignment = Alignment.CenterVertically) {
                        Dot(colors[i], 14.dp); Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) { Text(t.title, style = MaterialTheme.typography.titleMedium); Text(t.sub, style = MaterialTheme.typography.bodyMedium, color = Fx.Sub) }
                        Text("${t.minutes} min", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            Text("Cuenta como tu entrenamiento de hoy. Al volver, márcalo en Inicio.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
        }
    }
}
