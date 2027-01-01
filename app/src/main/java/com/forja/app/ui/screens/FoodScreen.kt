@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forja.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.forja.app.LocalRepo
import com.forja.app.data.FoodAi
import com.forja.app.data.FoodException
import com.forja.app.data.FoodGuess
import com.forja.app.data.FoodShot
import com.forja.app.data.ForjaJson
import com.forja.app.data.MealEntry
import com.forja.app.data.Profile
import com.forja.app.domain.FoodItem
import com.forja.app.domain.FoodPrefs
import com.forja.app.domain.FoodTable
import com.forja.app.domain.MealRules
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.LocalBarSpace
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val slotIcons = listOf(Icons.Rounded.WbSunny, Icons.Rounded.Restaurant, Icons.Rounded.LocalCafe, Icons.Rounded.DarkMode, Icons.Rounded.Cookie)
private val levelColor get() = listOf(Fx.Lime, Fx.Gold, Fx.Pink)
private val esFood = Locale("es", "CL")

/** Una comida mientras se anota o se corrige. */
data class Draft(val id: Long = 0, val slot: Int, val name: String = "", val level: Int = 0, val items: List<FoodItem> = emptyList(), val photo: String = "", val createdAt: Long = System.currentTimeMillis(),
    /** La marca sale sola del catálogo, hasta que la cambias a mano. */
    val auto: Boolean = true,
    /** Viene de la lectura automática de una foto o un texto. */
    val read: Boolean = false) {
    fun with(l: List<FoodItem>) = copy(items = l, level = if (auto) MealRules.autoLevel(l) else level)
    fun entry(day: Long): MealEntry {
        val on = items.filter { it.count > 0f }
        val title = name.trim().ifBlank { on.take(3).joinToString(", ") { it.name }.ifBlank { MealRules.slots[slot] } }.take(60)
        return MealEntry(id, day, slot, title, level, ForjaJson.encodeToString(on), photo, createdAt)
    }
}

private sealed interface FoodStep {
    data class Add(val slot: Int) : FoodStep
    data class Write(val slot: Int) : FoodStep
    data class Repeat(val slot: Int) : FoodStep
    data class Scan(val slot: Int, val photo: String) : FoodStep
    data class Failed(val slot: Int, val photo: String, val message: String, val again: () -> Unit) : FoodStep
    data class Edit(val draft: Draft) : FoodStep
    data class Pick(val draft: Draft) : FoodStep
    data object Options : FoodStep
}

/** Comida: qué comiste hoy, cuánto fue y cómo lo marcaste. Sin consejos: esos viven en Coach. */
@Composable
fun FoodScreen(nav: NavController) {
    val repo = LocalRepo.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = remember { repo.today() }
    var date by remember { mutableStateOf(today) }
    var view by rememberSaveable { mutableIntStateOf(0) }
    val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
    val profile by repo.profile.collectAsState(initial = null)
    val prefs by repo.settings.foodPrefs.collectAsState(initial = null)
    val meals by remember(date) { repo.meals(date, date) }.collectAsState(initial = null)
    val week by remember { repo.meals(monday, today) }.collectAsState(initial = emptyList())
    val watch by repo.healthDays.collectAsState(initial = emptyList())
    val watchPrefs by repo.settings.health.collectAsState(initial = com.forja.app.domain.HealthPrefs())
    var step by remember { mutableStateOf<FoodStep?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var askFirst by remember { mutableStateOf<(() -> Unit)?>(null) }
    var slotAsked by rememberSaveable { mutableIntStateOf(0) }
    val p = profile ?: return; val f = prefs ?: return
    // La IA de fotos es solo para mayores de 18, por las condiciones de Google.
    val ai = FoodAi.enabled && p.currentAge() >= 18

    fun guess(slot: Int, photo: String, call: suspend (String) -> FoodGuess) {
        step = FoodStep.Scan(slot, photo)
        job?.cancel()
        job = scope.launch {
            step = try { val g = call(repo.settings.foodWho()); FoodStep.Edit(Draft(slot = slot, name = g.name, photo = photo, read = true).with(g.items)) }
            catch (e: CancellationException) { throw e }
            catch (e: FoodException) { FoodStep.Failed(slot, photo, e.message.orEmpty()) { guess(slot, photo, call) } }
            catch (_: Exception) { FoodStep.Failed(slot, photo, "No se pudo leer la comida. Prueba de nuevo o anótala a mano.") { guess(slot, photo, call) } }
        }
    }
    fun open(slot: Int, uri: Uri) {
        step = FoodStep.Scan(slot, "")
        job?.cancel()
        job = scope.launch {
            val shot: FoodShot? = FoodAi.open(context, uri)?.let { FoodAi.shot(it) }
            if (shot == null) step = FoodStep.Failed(slot, "", "No pude abrir esa foto. Prueba con otra.") { step = FoodStep.Add(slot) }
            else if (ai) guess(slot, shot.thumb) { who -> FoodAi.photo(who, shot) }
            else step = FoodStep.Edit(Draft(slot = slot, photo = shot.thumb))
        }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) open(slotAsked, uri) }
    fun allowed(run: () -> Unit) { if (ai && !f.consent) askFirst = run else run() }
    fun shoot(slot: Int) = allowed { nav.navigate("food_camera/${date.toEpochDay()}/$slot") }
    fun now() = if (date == today) MealRules.slotFor(LocalTime.now().hour) else 1
    // Lo que dejó la cámara: una comida por corregir, o ganas de escribirla.
    LaunchedEffect(FoodFlow.draft, FoodFlow.write) {
        FoodFlow.draft?.let { FoodFlow.draft = null; step = FoodStep.Edit(it) }
        if (FoodFlow.write >= 0) { step = FoodStep.Write(FoodFlow.write); FoodFlow.write = -1 }
    }
    LaunchedEffect(SessionFlags.shootFood) { if (SessionFlags.shootFood) { SessionFlags.shootFood = false; date = today; view = 0; shoot(now()) } }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 18.dp).padding(top = 12.dp, bottom = 96.dp + LocalBarSpace.current), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Comida", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f).padding(start = 2.dp))
                RoundButton(Icons.Rounded.Tune, "Ajustes de comida") { step = FoodStep.Options }
            }
            val dayName = when (date) { today -> "Hoy"; today.minusDays(1) -> "Ayer"; else -> date.format(DateTimeFormatter.ofPattern("EEEE d", esFood)).replaceFirstChar { it.uppercase() } }
            Segmented(listOf(dayName, "Mi semana"), view) { view = it }
            if (view == 0) {
                val list = meals ?: return@Column
                if (list.isEmpty() && date == today) com.forja.app.ui.components.PudoSays(com.forja.app.domain.PudoMood.FOOD, com.forja.app.domain.PudoRules.line(com.forja.app.domain.PudoMood.FOOD, today.toEpochDay()), "Aún no anotas comidas hoy", size = 124.dp)
                Summary(list, p, f, com.forja.app.domain.HealthRules.food(watch.firstOrNull { it.epochDay == date.toEpochDay() }, watchPrefs, f))
                (0..4).forEach { slot ->
                    val here = list.filter { it.slot == slot }
                    here.forEach { m -> MealCard(m, f.showKcal(p)) { step = FoodStep.Edit(Draft(m.id, m.slot, m.name, m.level, MealRules.items(m), m.photo, m.createdAt, auto = m.level == MealRules.autoLevel(MealRules.items(m)))) } }
                    if (here.isEmpty()) EmptyMeal(slot) { step = FoodStep.Add(slot) }
                }
            } else {
                WeekCard(week, monday, today) { date = it; view = 0 }
                AverageCard(week, f.showKcal(p))
                Group { LineRow(Icons.Rounded.CalendarMonth, "Ver mi mes", "Día por día, con tus marcas", Fx.Lime, onClick = { nav.navigate("diary?tab=1") }) }
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 18.dp).padding(bottom = 8.dp + LocalBarSpace.current).widthIn(max = 460.dp).fillMaxWidth().pressable({ if (view == 1) { view = 0; date = today }; shoot(now()) })
                .shadow(12.dp, Rx.Round).clip(Rx.Round).background(Fx.Action).heightIn(min = 60.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) { Icon(Icons.Rounded.PhotoCamera, null, tint = Fx.OnAction); Spacer(Modifier.width(10.dp)); Text("Foto de mi comida", style = MaterialTheme.typography.titleMedium, color = Fx.OnAction) }
    }

    askFirst?.let { go ->
        AlertDialog(
            onDismissRequest = { askFirst = null }, containerColor = Fx.Surface, title = { Text("Antes de la primera foto") },
            text = { Text("Para identificar tu comida, la foto o lo que escribas se envía a Gemini, la IA de Google. En su plan gratis, Google puede usarlo para mejorar sus productos y podrían verlo personas.\n\nQue salga solo la comida: sin caras, documentos ni lugares. Le quito la ubicación a la foto antes de enviarla, y el servidor de Forja no la guarda.") },
            confirmButton = { TextButton({ askFirst = null; scope.launch { repo.settings.setFoodPrefs(f.copy(consent = true)) }; go() }) { Text("Acepto", color = Fx.Ember) } },
            dismissButton = { TextButton({ askFirst = null; step = FoodStep.Edit(Draft(slot = now())) }) { Text("Anotar a mano", color = Fx.Sub) } },
        )
    }

    fun close() { job?.cancel(); step = null }
    step?.let { s ->
        ModalBottomSheet(onDismissRequest = { close() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
            Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (s) {
                    is FoodStep.Add -> {
                        Text(MealRules.slots[s.slot], style = MaterialTheme.typography.headlineSmall)
                        Way(Icons.Rounded.PhotoCamera, "Sacar una foto", if (ai) "Identifico qué es y cuánto hay" else "Queda junto a lo que anotes") { step = null; shoot(s.slot) }
                        Way(Icons.Rounded.PhotoLibrary, "Elegir de mi galería", "Una foto que ya tomaste") { step = null; allowed { slotAsked = s.slot; gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }
                        if (ai) Way(Icons.Rounded.Edit, "Escribir qué comí", "Por ejemplo: dos tostadas con huevo") { step = null; allowed { step = FoodStep.Write(s.slot) } }
                        Way(Icons.AutoMirrored.Rounded.List, "Elegir de la lista", "Funciona sin internet") { step = FoodStep.Pick(Draft(slot = s.slot)) }
                        Way(Icons.Rounded.Replay, "Repetir una comida", "Las que ya anotaste") { step = FoodStep.Repeat(s.slot) }
                    }
                    is FoodStep.Write -> {
                        var text by remember { mutableStateOf("") }
                        Text("¿Qué comiste?", style = MaterialTheme.typography.headlineSmall)
                        SoftField(text, "Dos tostadas con huevo y un té", "Qué comiste", lines = 4) { text = it.take(300) }
                        PrimaryButton("Identificar", Modifier.fillMaxWidth(), enabled = text.isNotBlank()) { val t = text; guess(s.slot, "") { who -> FoodAi.text(who, t) } }
                    }
                    is FoodStep.Repeat -> {
                        val recent by produceState<List<MealEntry>?>(null) { value = repo.recentMeals() }
                        Text("Repetir una comida", style = MaterialTheme.typography.headlineSmall)
                        recent?.let { l ->
                            if (l.isEmpty()) Text("Aún no anotas comidas. Cuando lo hagas, podrás repetirlas aquí.", style = MaterialTheme.typography.bodyLarge, color = Fx.Sub)
                            l.forEach { m -> MealCard(m, f.showKcal(p), soft = true) { step = FoodStep.Edit(Draft(slot = s.slot, name = m.name, level = m.level, items = MealRules.items(m), photo = m.photo, auto = m.level == MealRules.autoLevel(MealRules.items(m)))) } }
                        }
                    }
                    is FoodStep.Scan -> Scanning(s.photo)
                    is FoodStep.Failed -> {
                        if (s.photo.isNotBlank()) Thumb(s.photo, 0, 92.dp)
                        Text(s.message, style = MaterialTheme.typography.titleMedium)
                        PrimaryButton("Anotar a mano", Modifier.fillMaxWidth()) { step = FoodStep.Edit(Draft(slot = s.slot, photo = s.photo)) }
                        Box(Modifier.fillMaxWidth().pressable({ s.again() }).heightIn(min = 50.dp), contentAlignment = Alignment.Center) { Text("Probar de nuevo", style = MaterialTheme.typography.titleSmall, color = Fx.Ember) }
                    }
                    is FoodStep.Edit -> MealEditor(s.draft, f.showKcal(p), onChange = { step = FoodStep.Edit(it) }, onAdd = { step = FoodStep.Pick(s.draft) }, onDelete = {
                        val d = s.draft; step = null; scope.launch { repo.deleteMeal(MealEntry(d.id, date.toEpochDay(), d.slot, d.name, d.level)) }
                    }) { d ->
                        step = null; scope.launch { repo.saveMeal(d.entry(date.toEpochDay())) }
                    }
                    is FoodStep.Pick -> Picker(f.showKcal(p)) { item -> step = FoodStep.Edit(s.draft.with(s.draft.items + item)) }
                    FoodStep.Options -> Options(p, f, { scope.launch { repo.settings.setFoodPrefs(it) } }) { step = null }
                }
            }
        }
    }
}

// ─────────────────────────── Piezas ───────────────────────────

@Composable
private fun Summary(meals: List<MealEntry>, p: Profile, f: FoodPrefs, moved: Int = 0) {
    val t = MealRules.totalOf(meals); val kcal = f.showKcal(p)
    if (!kcal && !f.protein && !f.veg) return
    ForjaCard {
        if (kcal) {
            val goal = f.kcalGoal.takeIf { it > 0 } ?: MealRules.kcalGoal(p, moved)
            Row {
                Text(MealRules.kcal(t.kcal), style = MaterialTheme.typography.displayMedium, modifier = Modifier.alignByBaseline()); Spacer(Modifier.width(8.dp))
                Text(if (goal != null) "de unas ${MealRules.kcal(goal.toFloat())} kcal" else "kcal aproximadas", style = MaterialTheme.typography.bodyLarge, color = Fx.Sub, modifier = Modifier.alignByBaseline())
            }
            if (moved > 0 && goal != null) Text("Incluye ${MealRules.num(moved.toFloat())} kcal de tu movimiento", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
        }
        if (f.protein) { val g = MealRules.proteinGoal(p); Meter("Proteína", if (g != null) "${MealRules.num(t.protein)} de $g g" else "${MealRules.num(t.protein)} g", g?.let { t.protein / it }, Fx.Ring) }
        if (f.veg) Meter("Verduras y frutas", "${MealRules.one(t.veg)} de ${MealRules.VEG_GOAL} porciones", t.veg / MealRules.VEG_GOAL, Fx.Lime)
    }
}

@Composable
private fun Meter(name: String, value: String, part: Float?, color: Color) = Column(Modifier.padding(top = 10.dp)) {
    Row { Text(name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f)); Text(value, style = MaterialTheme.typography.bodyMedium, color = Fx.Sub) }
    if (part != null) Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(10.dp).clip(Rx.Round).background(Fx.Surface2)) { Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).height(10.dp).clip(Rx.Round).background(color)) }
}

@Composable
private fun Thumb(photo: String, slot: Int, size: Dp) {
    val img = rememberPhoto(photo)
    Box(Modifier.size(size).clip(Rx.Small).background(Fx.Surface2), contentAlignment = Alignment.Center) {
        if (img != null) Image(img, "Foto de la comida", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon(slotIcons[slot], null, tint = Fx.Sub, modifier = Modifier.size(size * 0.4f))
    }
}

@Composable
private fun MealCard(m: MealEntry, kcal: Boolean, soft: Boolean = false, onClick: () -> Unit) {
    val t = remember(m) { MealRules.total(MealRules.items(m)) }
    Row(Modifier.fillMaxWidth().pressable(onClick).clip(Rx.Card).background(if (soft) Fx.Surface2 else Fx.Surface).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Thumb(m.photo, m.slot, 72.dp); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(MealRules.slots[m.slot], style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            Text(m.name, style = MaterialTheme.typography.titleSmall, maxLines = 2)
            val parts = listOfNotNull(MealRules.levels.getOrNull(m.level - 1), if (kcal && t.kcal > 0) "${MealRules.kcal(t.kcal)} kcal" else null)
            if (parts.isNotEmpty()) Text(parts.joinToString(", "), style = MaterialTheme.typography.labelMedium, color = levelColor.getOrElse(m.level - 1) { Fx.Sub })
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = Fx.Sub)
    }
}

@Composable
private fun EmptyMeal(slot: Int, onAdd: () -> Unit) = Row(Modifier.fillMaxWidth().pressable(onAdd).clip(Rx.Card).background(Fx.Surface).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(56.dp).clip(Rx.Small).background(Fx.Surface2), contentAlignment = Alignment.Center) { Icon(slotIcons[slot], null, tint = Fx.Sub) }; Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) { Text(MealRules.slots[slot], style = MaterialTheme.typography.titleSmall); Text("Sin anotar", style = MaterialTheme.typography.bodySmall, color = Fx.Sub) }
    Box(Modifier.size(46.dp).clip(Rx.Round).background(Fx.Ink), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Agregar ${MealRules.slots[slot].lowercase()}", tint = Fx.OnInk) }
}

@Composable
private fun WeekCard(week: List<MealEntry>, monday: LocalDate, today: LocalDate, onDay: (LocalDate) -> Unit) = ForjaCard {
    Text("Cómo comiste", style = MaterialTheme.typography.titleLarge)
    Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (0..6).forEach { i ->
            val d = monday.plusDays(i.toLong()); val here = week.filter { it.epochDay == d.toEpochDay() }; val can = !d.isAfter(today)
            Column(
                Modifier.weight(1f).pressable({ onDay(d) }, can).semantics(mergeDescendants = true) { contentDescription = "${d.format(DateTimeFormatter.ofPattern("EEEE", esFood))}: ${here.size} ${if (here.size == 1) "comida" else "comidas"}" }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                (0..3).forEach { slot ->
                    val level = here.filter { it.slot == slot }.maxOfOrNull { it.level } ?: 0
                    Box(Modifier.fillMaxWidth(0.85f).height(20.dp).clip(Rx.Round).background(levelColor.getOrElse(level - 1) { Fx.Surface2 }))
                }
                Text("LMXJVSD"[i].toString(), style = MaterialTheme.typography.labelMedium, color = if (d == today) Fx.Text else Fx.Sub)
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) { MealRules.levels.forEachIndexed { i, t -> Text("$t ${week.count { it.level == i + 1 }}", style = MaterialTheme.typography.labelMedium, color = levelColor[i]) } }
}

@Composable
private fun AverageCard(week: List<MealEntry>, kcal: Boolean) {
    val days = week.map { it.epochDay }.distinct().size
    ForjaCard {
        Text("Promedio por día", style = MaterialTheme.typography.titleLarge)
        if (days == 0) { Text("Aún no anotas comidas esta semana.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub, modifier = Modifier.padding(top = 6.dp)); return@ForjaCard }
        Text(if (days == 1) "Con 1 día anotado" else "Con $days días anotados", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        val t = MealRules.totalOf(week)
        listOfNotNull(if (kcal) "Calorías" to "${MealRules.kcal(t.kcal / days)} kcal" else null, "Proteína" to "${MealRules.num(t.protein / days)} g", "Carbohidratos" to "${MealRules.num(t.carbs / days)} g", "Grasas" to "${MealRules.num(t.fat / days)} g", "Verduras y frutas" to "${MealRules.one(t.veg / days)} porciones").forEach { (n, v) ->
            Row(Modifier.padding(top = 12.dp)) { Text(n, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f)); Text(v, style = MaterialTheme.typography.bodyLarge, color = Fx.Sub) }
        }
    }
}

@Composable
private fun Way(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().pressable(onClick).clip(Rx.Control).background(Fx.Surface2).heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, null, Modifier.size(26.dp)); Spacer(Modifier.width(14.dp))
    Column { Text(title, style = MaterialTheme.typography.titleSmall); Text(sub, style = MaterialTheme.typography.bodySmall, color = Fx.Sub) }
}

@Composable
internal fun SoftField(value: String, hint: String, label: String, lines: Int = 1, onChange: (String) -> Unit) = BasicTextField(
    value, onChange, Modifier.fillMaxWidth().semantics { contentDescription = label }, singleLine = lines == 1, maxLines = lines, textStyle = MaterialTheme.typography.bodyLarge.copy(color = Fx.Text), cursorBrush = SolidColor(Fx.Ember),
    decorationBox = { inner -> Box(Modifier.fillMaxWidth().clip(Rx.Control).background(Fx.Surface2).heightIn(min = if (lines == 1) 54.dp else 96.dp).padding(16.dp)) { if (value.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = Fx.Sub); inner() } },
)

@Composable
private fun Scanning(photo: String) = Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val img = rememberPhoto(photo)
    val y by rememberInfiniteTransition(label = "leer").animateFloat(0.06f, 0.92f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Reverse), label = "linea")
    BoxWithConstraints(Modifier.size(260.dp).clip(Rx.Card).background(Fx.Surface2), contentAlignment = Alignment.TopCenter) {
        if (img != null) Image(img, "Tu foto", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon(Icons.Rounded.Restaurant, null, tint = Fx.Sub, modifier = Modifier.align(Alignment.Center).size(64.dp))
        Box(Modifier.offset(y = maxHeight * y).fillMaxWidth().height(5.dp).background(if (img != null) Color.White else Fx.Ring))
    }
    Text("Identificando tu comida…", style = MaterialTheme.typography.headlineSmall)
    Text("Suele tomar unos segundos", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
}

@Composable
internal fun MealEditor(d: Draft, kcal: Boolean, onChange: (Draft) -> Unit, onAdd: () -> Unit, onDelete: () -> Unit, onSave: (Draft) -> Unit) {
    val t = MealRules.total(d.items)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Thumb(d.photo, d.slot, 84.dp); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            BasicTextField(d.name, { onChange(d.copy(name = it.replace("\n", " ").take(60))) }, Modifier.fillMaxWidth().semantics { contentDescription = "Nombre de la comida" }, textStyle = MaterialTheme.typography.headlineSmall.copy(color = Fx.Text), cursorBrush = SolidColor(Fx.Ember), maxLines = 2,
                decorationBox = { inner -> Box { if (d.name.isEmpty()) Text("Ponle nombre (opcional)", style = MaterialTheme.typography.titleMedium, color = Fx.Sub); inner() } })
            if (kcal && t.kcal > 0) Text("Unas ${MealRules.kcal(t.kcal)} kcal", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { MealRules.slots.forEachIndexed { i, n -> SoftPill(n, d.slot == i) { onChange(d.copy(slot = i)) } } }
    if (d.items.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Proteína" to t.protein, "Carbohidratos" to t.carbs, "Grasas" to t.fat).forEach { (n, v) ->
            Column(Modifier.weight(1f).clip(Rx.Small).background(Fx.Surface2).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text("${MealRules.num(v)} g", style = MaterialTheme.typography.titleMedium); Text(n, style = MaterialTheme.typography.bodySmall, color = Fx.Sub, maxLines = 1) }
        }
    }
    Text("Lo que hay en el plato", style = MaterialTheme.typography.titleSmall)
    Column {
        d.items.forEachIndexed { i, item ->
            if (i > 0) Hair()
            fun set(c: Float) = onChange(d.with(d.items.mapIndexed { k, x -> if (k == i) x.copy(count = c.coerceIn(0f, 20f)) else x }))
            Row(Modifier.heightIn(min = 58.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(item.name, style = MaterialTheme.typography.titleSmall); Text(if (item.count > 0f) item.amount else "No lleva", style = MaterialTheme.typography.bodySmall, color = Fx.Sub) }
                if (kcal && item.kcal > 0) Text("${MealRules.num(item.kcal * item.count)} kcal", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
                IconButton({ set(item.count - 0.5f) }, enabled = item.count > 0f) { Icon(Icons.Rounded.Remove, "Menos ${item.name}") }
                IconButton({ set(item.count + 0.5f) }) { Icon(Icons.Rounded.Add, "Más ${item.name}") }
            }
        }
        if (d.items.isNotEmpty()) Hair()
        Row(Modifier.fillMaxWidth().pressable(onAdd).heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Add, null, tint = Fx.Ember); Spacer(Modifier.width(10.dp)); Text("Agregar alimento", style = MaterialTheme.typography.titleSmall, color = Fx.Ember) }
    }
    Column { Text(if (d.level == 0) "¿Cómo la marcas?" else "Marcada como", style = MaterialTheme.typography.titleSmall); if (d.level > 0) Text(if (d.auto) "Según lo que hay en el plato. Puedes cambiarla." else "La elegiste tú", style = MaterialTheme.typography.bodySmall, color = Fx.Sub) }
    LevelRow(d.level) { onChange(d.copy(level = it, auto = false)) }
    PrimaryButton(if (d.level == 0) "Marca cómo fue para guardar" else "Guardar ${MealRules.slots[d.slot].lowercase()}", Modifier.fillMaxWidth(), enabled = d.level > 0) { onSave(d) }
    if (d.read && d.items.isNotEmpty()) {
        var report by remember { mutableStateOf(false) }
        Box(Modifier.fillMaxWidth().pressable({ report = true }).heightIn(min = 48.dp), contentAlignment = Alignment.Center) { Text("¿La lectura salió mal? Reportar", style = MaterialTheme.typography.labelLarge, color = Fx.Sub) }
        if (report) ReportSheet("comida", "Reportar esta lectura", "Se envía lo que dice la lista, sin tu foto.", listOf("Identificó otra cosa", "Cantidad equivocada", "Texto ofensivo"), extra = d.items.joinToString { "${it.name} (${it.amount})" }) { report = false }
    }
    if (d.id > 0) Box(Modifier.fillMaxWidth().pressable(onDelete).heightIn(min = 48.dp), contentAlignment = Alignment.Center) { Text("Borrar esta comida", style = MaterialTheme.typography.labelLarge, color = Fx.Danger) }
}

@Composable
internal fun LevelRow(level: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MealRules.levels.forEachIndexed { i, n ->
            val on = level == i + 1; val c = levelColor[i]
            Box(Modifier.weight(if (i == 1) 1.35f else 1f).pressable({ onPick(i + 1) }).semantics { selected = on }.clip(Rx.Round).background(if (on) c.copy(alpha = 0.16f) else Fx.Surface2).border(2.dp, if (on) c else Color.Transparent, Rx.Round).heightIn(min = 50.dp), contentAlignment = Alignment.Center) { Text(n, style = MaterialTheme.typography.labelMedium, color = if (on) c else Fx.Text, maxLines = 1) }
        }
    }
}

@Composable
private fun Picker(kcal: Boolean, onPick: (FoodItem) -> Unit) {
    var q by remember { mutableStateOf("") }
    Text("Agregar alimento", style = MaterialTheme.typography.headlineSmall)
    SoftField(q, "Busca: papas duquesa, salsa cheddar…", "Buscar alimento") { q = it.take(40) }
    val found = remember(q) { FoodTable.search(q) }
    Column {
        found.take(if (q.isBlank()) 24 else 40).forEachIndexed { i, x ->
            if (i > 0) Hair()
            Row(Modifier.fillMaxWidth().pressable({ onPick(x) }).heightIn(min = 58.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(x.name, style = MaterialTheme.typography.titleSmall); Text(x.amount, style = MaterialTheme.typography.bodySmall, color = Fx.Sub) }
                if (kcal) Text("${MealRules.num(x.kcal * x.count)} kcal", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
            }
        }
        if (q.isNotBlank() && found.none { it.name.equals(q.trim(), true) }) {
            if (found.isNotEmpty()) Hair()
            Row(Modifier.fillMaxWidth().pressable({ onPick(FoodItem(q.trim().replaceFirstChar { it.uppercase() })) }).heightIn(min = 58.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Add, null, tint = Fx.Ember); Spacer(Modifier.width(10.dp)); Column { Text("Agregar «${q.trim()}»", style = MaterialTheme.typography.titleSmall); Text("Sin calorías: no está en la lista", style = MaterialTheme.typography.bodySmall, color = Fx.Sub) } }
        }
    }
}

@Composable
private fun Options(p: Profile, f: FoodPrefs, onChange: (FoodPrefs) -> Unit, onDone: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) { Text("Qué quieres ver", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f)); SoftPill("Listo", true, onDone) }
    val kcal = f.showKcal(p)
    @Composable fun line(t: String, s: String, on: Boolean, set: (Boolean) -> Unit) = Row(Modifier.heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(t, style = MaterialTheme.typography.titleSmall); Text(s, style = MaterialTheme.typography.bodySmall, color = Fx.Sub) }
        Switch(on, set, Modifier.semantics { contentDescription = t }, colors = SwitchDefaults.colors(checkedThumbColor = Fx.OnAction, checkedTrackColor = Fx.Action))
    }
    line("Calorías", "Aproximadas", kcal) { onChange(f.copy(kcal = it)) }; Hair()
    line("Proteína", "En gramos", f.protein) { onChange(f.copy(protein = it)) }; Hair()
    line("Verduras y frutas", "En porciones", f.veg) { onChange(f.copy(veg = it)) }
    if (kcal && p.currentAge() >= 18) {
        val auto = MealRules.kcalGoal(p); val goal = f.kcalGoal.takeIf { it > 0 } ?: auto
        Text("Calorías de referencia", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth().clip(Rx.Round).background(Fx.Surface2).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.Rounded.Remove, "Bajar las calorías") { onChange(f.copy(kcalGoal = ((goal ?: 2100) - 100).coerceAtLeast(1500))) }
            Text(goal?.let { "${MealRules.kcal(it.toFloat())} kcal" } ?: "Sin meta", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            RoundButton(Icons.Rounded.Add, "Subir las calorías") { onChange(f.copy(kcalGoal = ((goal ?: 1900) + 100).coerceAtMost(5000))) }
        }
        if (f.kcalGoal > 0) Text(if (auto != null) "Volver a la aproximada: ${MealRules.kcal(auto.toFloat())} kcal" else "Quitar la meta", style = MaterialTheme.typography.labelLarge, color = Fx.Ember, modifier = Modifier.pressable({ onChange(f.copy(kcalGoal = 0)) }).padding(vertical = 10.dp))
        else if (auto == null && !p.gentleOnly) Text("Anota tu peso y estatura en Mis datos para calcularla.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
    }
}

/** Comida en Inicio: lo de hoy, la foto rápida y la marca del día. */
@Composable
internal fun FoodHomeCard(meals: List<MealEntry>, level: Int, kcal: Boolean, onOpen: () -> Unit, onShoot: () -> Unit, onDetail: () -> Unit, onLevel: (Int) -> Unit) = ForjaCard {
    Row(Modifier.fillMaxWidth().pressable(onOpen).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Comida", style = MaterialTheme.typography.titleLarge)
            Text(if (meals.isEmpty()) "Aún no anotas comidas hoy" else "${meals.size} ${if (meals.size == 1) "comida" else "comidas"}" + if (kcal) ", ${MealRules.kcal(MealRules.totalOf(meals).kcal)} kcal" else "", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
        }
        if (meals.isEmpty()) com.forja.app.ui.components.Pudo(com.forja.app.domain.PudoMood.FOOD, Modifier.size(92.dp)) else Icon(Icons.Rounded.ChevronRight, null, tint = Fx.Sub)
    }
    Row(Modifier.padding(top = if (meals.isEmpty()) 4.dp else 12.dp).fillMaxWidth().pressable(onShoot).clip(Rx.Round).background(Fx.Ink).heightIn(min = 50.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.PhotoCamera, null, tint = Fx.OnInk, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(9.dp)); Text("Sacar foto", style = MaterialTheme.typography.titleSmall, color = Fx.OnInk) }
    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Tu día en general", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
        if (level >= 2) Text("Agregar detalle", style = MaterialTheme.typography.labelMedium, color = Fx.Ember, modifier = Modifier.pressable(onDetail).padding(vertical = 8.dp))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MealRules.levels.forEachIndexed { i, t ->
            val on = level == i + 1
            Box(Modifier.weight(if (i == 1) 1.35f else 1f).pressable({ onLevel(if (on) 0 else i + 1) }).semantics { selected = on }.clip(Rx.Round).background(if (on) Fx.Ink else Fx.Surface2).heightIn(min = 48.dp), contentAlignment = Alignment.Center) { Text(t, style = MaterialTheme.typography.labelMedium, color = if (on) Fx.OnInk else Fx.Text, maxLines = 1) }
        }
    }
}
