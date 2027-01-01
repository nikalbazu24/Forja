@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.forja.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.navigation.NavController
import com.forja.app.LocalRepo
import com.forja.app.data.HealthDay
import com.forja.app.data.HealthHub
import com.forja.app.data.HealthStatus
import com.forja.app.data.MealEntry
import com.forja.app.domain.*
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val esH = Locale("es", "CL")
private val hour = DateTimeFormatter.ofPattern("HH:mm", esH)
private val dayName = DateTimeFormatter.ofPattern("EEEE d", esH)
private fun at(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(hour)
private fun big(n: Int) = WaterPrefs.thousands(n)
private const val NONE = "Sin registro"

internal fun kindIcon(k: HealthKind): ImageVector = when (k) {
    HealthKind.WALK -> Icons.AutoMirrored.Rounded.DirectionsWalk; HealthKind.RUN -> Icons.Rounded.DirectionsRun; HealthKind.BIKE -> Icons.Rounded.DirectionsBike; HealthKind.SWIM -> Icons.Rounded.Pool
    HealthKind.BASKET -> Icons.Rounded.SportsBasketball; HealthKind.FOOTBALL -> Icons.Rounded.SportsSoccer; HealthKind.VOLLEY -> Icons.Rounded.SportsVolleyball; HealthKind.TENNIS -> Icons.Rounded.SportsTennis
    HealthKind.MARTIAL -> Icons.Rounded.SportsMartialArts; HealthKind.DANCE -> Icons.Rounded.MusicNote; HealthKind.YOGA -> Icons.Rounded.SelfImprovement; HealthKind.CLIMB, HealthKind.HIKE -> Icons.Rounded.Terrain
    else -> Icons.Rounded.FitnessCenter
}

/** Salud y reloj: conectar una vez y ver, día por día, dónde quedó cada dato. */
@Composable
fun HealthScreen(nav: NavController, onBack: () -> Unit) {
    val repo = LocalRepo.current
    val snap by repo.snapshot.collectAsState(initial = null)
    val s = snap ?: return
    if (s.healthPrefs.on) BodyScreen(s, nav, onBack) else ConnectScreen(s.healthPrefs, onBack)
}

// ─────────────────────────── Conectar ───────────────────────────

private val watchApps = listOf("Samsung Health" to "Galaxy Watch y Galaxy Fit", "Garmin Connect" to "Relojes Garmin", "Google Health" to "Fitbit y Pixel Watch", "Mi Fitness" to "Xiaomi y Redmi", "Zepp" to "Amazfit", "Otra app" to "Si es compatible con Health Connect")
private fun appName(p: HealthPrefs) = p.sources.joinToString(" y ").ifBlank { if (p.app == 5) "tu reloj" else watchApps[p.app].first }

/** Pide los permisos en Android y avisa si quedó conectado. */
@Composable
private fun rememberConnect(onResult: (Boolean) -> Unit): (Set<HealthPart>) -> Unit {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { scope.launch { onResult(repo.health.connect()) } }
    return { parts -> runCatching { ask.launch(repo.health.source.permissions(parts)) }.onFailure { onResult(false) } }
}

@Composable
private fun ConnectScreen(prefs: HealthPrefs, onBack: () -> Unit) {
    val repo = LocalRepo.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status = remember { repo.health.source.status() }
    var pick by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    val connect = rememberConnect { ok -> denied = !ok }
    Box(Modifier.fillMaxSize()) {
        ScreenScaffold("Salud y reloj", onBack) {
            ForjaCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Step("Tu reloj") { Box(Modifier.size(60.dp).clip(CircleShape).background(Fx.Ink), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Watch, null, tint = Fx.OnInk, modifier = Modifier.size(32.dp)) } }
                    Dots(); Step("Su app") { Box(Modifier.size(60.dp).clip(CircleShape).background(Fx.Pink.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Favorite, null, tint = Fx.Pink, modifier = Modifier.size(30.dp)) } }
                    Dots(); Step("Forja") { LogoMark(60.dp) }
                }
            }
            if (status == HealthStatus.MISSING) Text("Este teléfono no es compatible con Health Connect. Necesita Android 9 o superior.", style = MaterialTheme.typography.bodyLarge)
            else {
                Text("¿Qué app usas?", style = MaterialTheme.typography.titleLarge)
                Group {
                    watchApps.forEachIndexed { i, (n, d) ->
                        if (i > 0) Hair()
                        val on = prefs.app == i
                        Row(Modifier.fillMaxWidth().pressable({ scope.launch { repo.settings.setHealth { it.copy(app = i) } } }).semantics { selected = on }.heightIn(min = 60.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text(n, style = MaterialTheme.typography.titleSmall); Text(d, style = MaterialTheme.typography.bodySmall, color = Fx.Sub) }
                            Box(Modifier.size(26.dp).border(if (on) 8.dp else 2.dp, if (on) Fx.Action else Fx.Sub, CircleShape))
                        }
                    }
                }
                if (denied) ForjaCard { Text("No quedó conectado", style = MaterialTheme.typography.titleMedium); Text("Android no me dio permiso para leer. Prueba de nuevo o actívalo en Health Connect.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub); Spacer(Modifier.height(10.dp)); SecondaryButton("Abrir Health Connect", Modifier.fillMaxWidth()) { openHealthConnect(context) } }
                Text("Forja lee los datos desde Health Connect, el puente de salud de Android. Quedan en tu teléfono y, si lo usas, en tu respaldo de Google. Tus amigos no los ven.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub, modifier = Modifier.padding(horizontal = 4.dp))
                Spacer(Modifier.height(64.dp))
            }
        }
        if (status != HealthStatus.MISSING) Row(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(18.dp).widthIn(max = 460.dp).fillMaxWidth().pressable({ if (status == HealthStatus.UPDATE) installHealthConnect(context) else pick = true })
                .shadow(12.dp, Rx.Round).clip(Rx.Round).background(Fx.Action).heightIn(min = 60.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) { Text(if (status == HealthStatus.UPDATE) "Instalar Health Connect" else "Conectar ${if (prefs.app == 5) "mi app" else watchApps[prefs.app].first}", style = MaterialTheme.typography.titleMedium, color = Fx.OnAction) }
    }
    if (pick) PartsSheet(prefs, { pick = false }) { parts -> pick = false; connect(parts) }
}

@Composable
private fun Step(name: String, icon: @Composable () -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) { icon(); Text(name, style = MaterialTheme.typography.labelMedium) }

@Composable
private fun RowScope.Dots() { val c = Fx.Ring; Canvas(Modifier.weight(1f).height(8.dp).padding(horizontal = 8.dp).offset(y = (-12).dp)) { drawLine(c, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 4.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(1f, 10.dp.toPx()))) } }

private fun openHealthConnect(c: android.content.Context) { runCatching { c.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
private fun installHealthConnect(c: android.content.Context) {
    val go = { u: String -> c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    runCatching { go("market://details?id=com.google.android.apps.healthdata&url=healthconnect%3A%2F%2Fonboarding") }.onFailure { runCatching { go("https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata") } }
}

@Composable
private fun PartsSheet(prefs: HealthPrefs, onDismiss: () -> Unit, onGo: (Set<HealthPart>) -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    var parts by remember { mutableStateOf(prefs.parts) }
    Sheet(onDismiss) {
        Text("¿Qué quieres traer?", style = MaterialTheme.typography.headlineSmall)
        Column { HealthPart.entries.forEachIndexed { i, p -> if (i > 0) Hair(); Toggle(p.label, p.sub, p in parts) { parts = if (it) parts + p else parts - p } } }
        PrimaryButton("Continuar", Modifier.fillMaxWidth(), enabled = parts.isNotEmpty()) { scope.launch { repo.settings.setHealth { it.copy(parts = parts) }; onGo(parts) } }
        Text("Android te pedirá confirmar estos permisos.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Sheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
private fun Toggle(title: String, sub: String?, on: Boolean, modifier: Modifier = Modifier, set: (Boolean) -> Unit) = Row(modifier.fillMaxWidth().heightIn(min = 62.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleSmall); if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Fx.Sub) }
    Switch(on, set, Modifier.padding(start = 8.dp).semantics { contentDescription = title }, colors = SwitchDefaults.colors(checkedThumbColor = Fx.OnAction, checkedTrackColor = Fx.Action))
}

// ─────────────────────────── Tu cuerpo ───────────────────────────

/** Una sección de la app y lo que el reloj le aportó ese día. */
private class Axis(val name: String, val icon: ImageVector, val color: Color, val value: String, val sub: String, val label: String, val lines: List<Pair<String, String>>, val ask: String, val on: Boolean, val set: (HealthPrefs, Boolean) -> HealthPrefs)

@Composable
private fun BodyScreen(s: Snapshot, nav: NavController, onBack: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val prefs = s.healthPrefs
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var date by remember { mutableStateOf(s.today) }
    var axis by remember { mutableIntStateOf(-1) }
    var setup by remember { mutableStateOf(false) }
    var state by remember { mutableStateOf<HealthHub.Sync?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun refresh() { if (!busy) { busy = true; scope.launch { state = repo.health.sync(force = true); busy = false } } }
    LaunchedEffect(Unit) { repo.health.sync().let { if (it != HealthHub.Sync.RECENT) state = it } }
    val monday = date.minusDays((date.dayOfWeek.value - 1).toLong())

    Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding().navigationBarsPadding()) {
        TopBar("Tu cuerpo", onBack) { RoundButton(Icons.Rounded.Tune, "Ajustes de la conexión") { setup = true } }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Segmented(listOf("Mi día", "Sueño", "Pasos", "Pulso", "Peso"), tab) { tab = it }
            if (state == HealthHub.Sync.NO_PERMISSION) ForjaCard { Text("Falta el permiso", style = MaterialTheme.typography.titleMedium); Text("Android ya no me deja leer tus datos. Vuelve a darlo para seguir actualizando.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub); Spacer(Modifier.height(10.dp)); PrimaryButton("Revisar la conexión", Modifier.fillMaxWidth(), ink = true) { setup = true } }
            else if (s.health.none { it != HealthDay(it.epochDay) }) ForjaCard { Text("Aún no llega nada", style = MaterialTheme.typography.titleMedium); Text("La app de tu reloj tiene que compartir sus datos con Health Connect.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub); Spacer(Modifier.height(10.dp)); PrimaryButton("Ver cómo hacerlo", Modifier.fillMaxWidth(), ink = true) { setup = true } }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (tab == 0) when (date) { s.today -> "Hoy"; s.today.minusDays(1) -> "Ayer"; else -> date.format(dayName).replaceFirstChar { it.uppercase() } } else if (s.today in monday..monday.plusDays(6)) "Esta semana" else "Semana del ${monday.format(DateTimeFormatter.ofPattern("d 'de' MMMM", esH))}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(start = 4.dp))
                val step = if (tab == 0) 1L else 7L
                RoundButton(Icons.Rounded.ChevronLeft, if (tab == 0) "Día anterior" else "Semana anterior") { date = date.minusDays(step) }; Spacer(Modifier.width(8.dp))
                RoundButton(Icons.Rounded.ChevronRight, if (tab == 0) "Día siguiente" else "Semana siguiente", enabled = if (tab == 0) date < s.today else monday.plusDays(7) <= s.today) { date = minOf(date.plusDays(step), s.today) }
            }
            if (tab == 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (0..6L).forEach { i ->
                        val d = monday.plusDays(i); val on = d == date; val can = d <= s.today
                        Column(Modifier.weight(1f).pressable({ date = d }, can).semantics(mergeDescendants = true) { selected = on }.clip(Rx.Control).background(if (on) Fx.Ink else if (can) Fx.Surface else Color.Transparent).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            val c = if (on) Fx.OnInk else if (can) Fx.Text else Fx.Sub
                            Text("LMXJVSD"[i.toInt()].toString(), style = MaterialTheme.typography.bodySmall, color = c); Text("${d.dayOfMonth}", style = MaterialTheme.typography.titleMedium, color = c)
                        }
                    }
                }
                val h = s.health.firstOrNull { it.epochDay == date.toEpochDay() }
                val axes = axes(s, date, h)
                axes.forEachIndexed { i, a -> AxisCard(a) { axis = i } }
                val seen = HealthRules.workouts(h)
                if (seen.isNotEmpty()) {
                    Text("Lo que registró tu reloj", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp))
                    seen.forEach { WorkoutCard(date.toEpochDay(), it, h, s) }
                }
                axes.getOrNull(axis)?.let { a -> AxisSheet(a, { axis = -1 }) { v -> scope.launch { repo.health.use { a.set(it, v) } } } }
            } else History(tab, s, monday)
        }
    }
    if (setup) ConnectionSheet(prefs, busy, state, ::refresh) { setup = false }
}

@Composable
private fun axes(s: Snapshot, date: LocalDate, h: HealthDay?): List<Axis> {
    val repo = LocalRepo.current
    val p = s.healthPrefs; val today = date == s.today; val who = s.profile; val day = date.toEpochDay()
    val meals: List<MealEntry> by remember(date) { repo.meals(date, date) }.collectAsState(initial = emptyList())
    val food by repo.settings.foodPrefs.collectAsState(initial = FoodPrefs())
    val water by repo.settings.water.collectAsState(initial = WaterPrefs())
    val entry = s.days.firstOrNull { it.epochDay == day }
    val sessions = s.sessions.filter { it.epochDay == day }
    val done = HealthRules.counted(h, s.sessions); val wait = HealthRules.pending(h, s.sessions).size
    // Una caminata que sumó el reloj no reemplaza la rutina de hoy.
    val open = today && s.todayRoutine != null && s.onlyWatch
    val stored = entry?.adaptation?.let { runCatching { Adaptation.valueOf(it) }.getOrNull() }
    val less = today && stored == null && HealthRules.version(entry, h, p) != null || stored == Adaptation.LIGHT
    val kcal = h?.activeKcal ?: 0; val moved = HealthRules.food(h, p, food); val showKcal = food.showKcal(who)
    val eaten = MealRules.totalOf(meals).kcal; val goal = food.kcalGoal.takeIf { it > 0 } ?: MealRules.kcalGoal(who, moved)
    val extra = HealthRules.water(h, p, water, who); val base = water.goal(who)
    fun kc(n: Int) = "${big(n)} kcal"
    return listOf(
        Axis("Sueño", Icons.Rounded.Bedtime, Fx.Violet, h?.sleepMin?.takeIf { it > 0 }?.let { HealthRules.time(it) } ?: NONE, if ((h?.sleepMin ?: 0) == 0) "Esa noche no llegó desde tu reloj" else if (p.sleep) "Anotado en tu chequeo del día" else "No se usa en tu chequeo", "Dormiste",
            listOf("Te dormiste" to (h?.sleepStart?.takeIf { it > 0 }?.let { at(it) } ?: "—"), "Despertaste" to (h?.sleepEnd?.takeIf { it > 0 }?.let { at(it) } ?: "—"), "En tu chequeo" to (entry?.sleepHours?.takeIf { it > 0 }?.let { HealthRules.time(Math.round(it * 60)) } ?: "Sin anotar")),
            "Llenar el sueño de mi chequeo", p.sleep) { x, v -> x.copy(sleep = v) },
        Axis("Rutina", Icons.Rounded.FitnessCenter, Fx.Ember, (if (open) "" else sessions.joinToString(" y ") { it.title }).ifBlank { if (today) s.todayRoutine?.title ?: "Nada anotado" else "Nada anotado" },
            if (less) "Una serie menos, por tu sueño" else if (wait > 0) "$wait por confirmar, más abajo" else if (open) "También sumaste ${sessions.joinToString(" y ") { it.title.lowercase() }}" else if (sessions.isNotEmpty()) "Hecho" else if (today && s.todayRoutine != null) "Sesión completa" else "Día sin entreno", if (today && (open || sessions.isEmpty())) "Hoy toca" else "Entrenaste",
            (if (today && (open || sessions.isEmpty()) && s.todayRoutine != null) listOf("Tu sesión" to if (less) "Una serie menos" else "Completa") else emptyList()) +
            listOf("Duración" to (sessions.sumOf { it.minutes }.takeIf { it > 0 }?.let { "$it min" } ?: "Al terminar"),
                "Pulso medio" to (done.filter { it.avgHr > 0 }.let { l -> if (l.isEmpty()) NONE else "${l.sumOf { it.avgHr * it.minutes } / l.sumOf { it.minutes }.coerceAtLeast(1)}" }), "Pulso máximo" to (done.maxOfOrNull { it.maxHr }?.takeIf { it > 0 }?.toString() ?: NONE)),
            "Ajustar mi rutina con mi descanso", p.routine) { x, v -> x.copy(routine = v) },
        Axis("Comida", Icons.Rounded.Restaurant, Fx.Lime, if (showKcal) "${MealRules.kcal(eaten)} kcal" else "${meals.size} ${if (meals.size == 1) "comida" else "comidas"}",
            if (!showKcal) "Tienes las calorías apagadas" else if (goal == null) "Lo que anotaste ese día" else if (food.kcalGoal > 0) "Usas tu propia meta" else if (moved > 0 && goal != null) "Tu referencia cuenta $moved kcal de movimiento" else "Tu referencia de siempre", if (today) "Llevas" else "Comiste",
            if (!showKcal || goal == null) listOf("Comidas anotadas" to "${meals.size}") + (if (showKcal) listOf("Movimiento del día" to if (kcal > 0) kc(kcal) else NONE) else emptyList()) else if (moved > 0) listOf("Tu referencia base" to kc(goal - moved), "Movimiento del día" to "+ ${kc(moved)}", "Referencia del día" to kc(goal)) else listOf("Movimiento del día" to if (kcal > 0) kc(kcal) else NONE, "Referencia del día" to kc(goal)),
            "Contar mi movimiento en Comida", p.food) { x, v -> x.copy(food = v) },
        Axis("Agua", Icons.Rounded.WaterDrop, Fx.Sky, water.amount(base + extra), if (extra > 0) "Subió por lo que te moviste" else if (water.goalMl > 0) "Usas tu propia meta" else "Tu meta de siempre", "Meta del día",
            listOf("Tomaste" to water.amount(entry?.waterMl ?: 0), "Tu meta base" to water.amount(base), "Por tu movimiento" to "+ $extra ml"), "Ajustar mi meta de agua", p.water) { x, v -> x.copy(water = v) },
        Axis("Movimiento", Icons.AutoMirrored.Rounded.DirectionsWalk, Fx.Lime, h?.steps?.takeIf { it > 0 }?.let { "${big(it)} pasos" } ?: NONE, if (p.move) "Suma a tu semana en Progreso" else "No se muestra en Progreso", "Caminaste",
            listOf("Distancia" to (h?.meters?.takeIf { it > 0 }?.let { HealthRules.km(it) } ?: NONE), "Calorías en movimiento" to if (kcal > 0) kc(kcal) else NONE), "Mostrar mis pasos en Progreso", p.move) { x, v -> x.copy(move = v) },
        Axis("Medidas", Icons.Rounded.MonitorHeart, Fx.Pink, h?.weight?.takeIf { it > 0 }?.let { "${MeasureRules.fmt(it)} kg" } ?: "Peso: ${NONE.lowercase()}", "Pulso en reposo: ${h?.restHr?.takeIf { it > 0 } ?: NONE.lowercase()}", "Peso",
            listOf("Pulso en reposo" to (h?.restHr?.takeIf { it > 0 }?.let { "$it por minuto" } ?: NONE), "Dónde queda" to "Progreso, Medidas"), "Usar mi peso en mis medidas", p.weight) { x, v -> x.copy(weight = v) },
    )
}

@Composable
private fun AxisCard(a: Axis, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().pressable(onClick).clip(Rx.Card).background(Fx.Surface).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
    Badge(a.icon, a.color, 48.dp); Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) { Text(a.name, style = MaterialTheme.typography.bodySmall, color = Fx.Sub); Text(a.value, style = MaterialTheme.typography.titleMedium); Text(a.sub, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft) }
    Icon(Icons.Rounded.ChevronRight, null, tint = Fx.Sub)
}

@Composable
private fun AxisSheet(a: Axis, onDismiss: () -> Unit, onSet: (Boolean) -> Unit) = Sheet(onDismiss) {
    Row(verticalAlignment = Alignment.CenterVertically) { Text(a.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f)); SoftPill("Listo", true, onDismiss) }
    Column(Modifier.fillMaxWidth().clip(Rx.Card).background(Fx.Surface2).padding(horizontal = 18.dp, vertical = 16.dp)) { Text(a.label, style = MaterialTheme.typography.bodySmall, color = Fx.Sub); Text(a.value, style = MaterialTheme.typography.headlineMedium) }
    Lines(a.lines)
    Toggle(a.ask, null, a.on, Modifier.clip(Rx.Control).background(Fx.Surface2).padding(horizontal = 16.dp), onSet)
}

@Composable
private fun Lines(l: List<Pair<String, String>>) = Column { l.forEachIndexed { i, (n, v) -> if (i > 0) Hair(); Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) { Text(n, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f)); Text(v, style = MaterialTheme.typography.bodyLarge, color = Fx.Sub, textAlign = TextAlign.End) } } }

/** Un entreno que vio el reloj: por confirmar, sumado o ya anotado por ti. */
@Composable
internal fun WorkoutCard(day: Long, w: HealthWorkout, h: HealthDay?, s: Snapshot, when0: String = "") {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val link = HealthRules.linked(h, s.sessions)[w.id]
    val detail = listOfNotNull("${w.minutes} min", w.meters.takeIf { it > 0 }?.let { HealthRules.km(it) }, w.avgHr.takeIf { it > 0 }?.let { "pulso $it" }, "${when0}a las ${at(w.start)}").joinToString(", ")
    ForjaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Badge(kindIcon(w.kind), Fx.Lime, 48.dp); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) { Text(w.kind.title, style = MaterialTheme.typography.titleMedium); Text(detail, style = MaterialTheme.typography.bodyMedium, color = Fx.Sub) }
        }
        val state = when { link != null -> "Es tu ${link.title}: ya está contado"; w.choice == 1 -> "Sumado a tu semana"; w.choice == 2 -> "No se cuenta"; else -> null }
        if (state == null) Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice("Sumar a mi semana", true, Modifier.weight(1.55f)) { scope.launch { repo.addWorkout(day, w) } }
            Choice("No contar", false, Modifier.weight(1f)) { scope.launch { repo.health.answer(day, w.id, 2) } }
        } else Row(Modifier.padding(top = 6.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(state, style = MaterialTheme.typography.titleSmall, color = if (w.choice == 2 && link == null) Fx.Sub else Fx.Lime, modifier = Modifier.weight(1f))
            if (link == null) Text("Deshacer", style = MaterialTheme.typography.labelLarge, color = Fx.Ember, modifier = Modifier.pressable({ scope.launch { repo.undoWorkout(day, w) } }).padding(vertical = 12.dp))
        }
    }
}

@Composable
private fun Choice(text: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) = Box(modifier.pressable(onClick).semantics { selected = on }.clip(Rx.Round).background(if (on) Fx.Ink else Fx.Surface2).heightIn(min = 50.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) { Text(text, style = MaterialTheme.typography.labelMedium.copy(fontSize = 15.sp), color = if (on) Fx.OnInk else Fx.Text, maxLines = 1) }

@Composable
private fun History(tab: Int, s: Snapshot, monday: LocalDate) {
    val week = (0..6L).map { i -> s.health.firstOrNull { it.epochDay == monday.plusDays(i).toEpochDay() } }
    fun values(f: (HealthDay) -> Float) = week.map { d -> d?.let(f) ?: 0f }
    val all = s.health.filter { it.epochDay <= s.today.toEpochDay() }
    fun mean(f: (HealthDay) -> Float) = values(f).filter { it > 0 }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
    val color = listOf(Fx.Violet, Fx.Lime, Fx.Pink, Fx.Ember)[tab - 1]
    val v: List<Float>; val show: (Float) -> String; val label: String; val last: String; val facts: List<Pair<String, String>>; val use: String
    when (tab) {
        1 -> { v = values { it.sleepMin.toFloat() }; show = { MeasureRules.fmt(Math.round(it / 6f) / 10f) + " h" }; val l = all.lastOrNull { it.sleepMin > 0 }
            label = if (l?.epochDay == s.today.toEpochDay()) "Anoche dormiste" else "Última noche medida"; last = l?.let { HealthRules.time(it.sleepMin) } ?: NONE
            facts = listOf("Promedio de la semana" to (mean { it.sleepMin.toFloat() }?.let { HealthRules.time(Math.round(it)) } ?: NONE), "Te dormiste" to (l?.let { at(it.sleepStart) } ?: "—"), "Despertaste" to (l?.let { at(it.sleepEnd) } ?: "—"))
            use = "Llena tu chequeo del día y decide si tu rutina empieza con una serie menos. Con cinco noches o más, también cuenta al armar tu plan." }
        2 -> { v = values { it.steps.toFloat() }; show = { big(it.toInt()) }; val l = all.lastOrNull { it.epochDay == s.today.toEpochDay() }
            label = "Hoy llevas"; last = l?.steps?.takeIf { it > 0 }?.let { "${big(it)} pasos" } ?: NONE
            facts = listOf("Promedio de la semana" to (mean { it.steps.toFloat() }?.let { big(it.toInt()) } ?: NONE), "Distancia de hoy" to (l?.meters?.takeIf { it > 0 }?.let { HealthRules.km(it) } ?: NONE), "Calorías en movimiento" to (l?.activeKcal?.takeIf { it > 0 }?.let { "$it kcal" } ?: NONE))
            use = "Muestra cuánto te mueves fuera del gimnasio. Con eso se ajustan tu agua y tu referencia de comida." }
        3 -> { v = values { it.restHr.toFloat() }; show = { "${it.toInt()}" }; val l = all.lastOrNull { it.restHr > 0 }
            label = "En reposo"; last = l?.let { "${it.restHr} por minuto" } ?: NONE
            val d = s.watch; val w = HealthRules.counted(d, s.sessions)
            facts = listOf("Promedio de la semana" to (mean { it.restHr.toFloat() }?.let { "${Math.round(it)}" } ?: NONE), "Máximo en el entreno de hoy" to (w.maxOfOrNull { it.maxHr }?.takeIf { it > 0 }?.toString() ?: NONE))
            use = "Queda junto a cada entreno. Si un día amanece más alto que tu promedio, Coach te propone ir suave. No es un diagnóstico." }
        else -> { v = values { it.weight }; show = { MeasureRules.fmt(it) }; val l = all.lastOrNull { it.weight > 0 }; val old = all.firstOrNull { it.weight > 0 && l != null && it.epochDay < l.epochDay && it.epochDay >= l.epochDay - 31 }
            label = "Último registro"; last = l?.let { "${MeasureRules.fmt(it.weight)} kg" } ?: NONE
            facts = listOf("Promedio de la semana" to (mean { it.weight }?.let { "${MeasureRules.fmt(Math.round(it * 10) / 10f)} kg" } ?: NONE)) + if (old != null) listOf("El ${LocalDate.ofEpochDay(old.epochDay).format(DateTimeFormatter.ofPattern("d 'de' MMMM", esH))}" to "${MeasureRules.fmt(old.weight)} kg") else emptyList()
            use = "Aparece en Medidas y actualiza tu meta de agua, sin que lo escribas dos veces." }
    }
    ForjaCard {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Fx.Sub); Text(last, style = MaterialTheme.typography.displayMedium, color = if (last == NONE) Fx.Sub else color)
        DayBars(v, color, show, monday, s.today)
    }
    Group { Lines(facts) }
    ForjaCard { Text("Dónde te sirve", style = MaterialTheme.typography.titleLarge); Text(use, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 6.dp)) }
}

/** Siete días en barras. Un día sin dato queda como una marca baja, sin número. */
@Composable
private fun DayBars(v: List<Float>, color: Color, show: (Float) -> String, monday: LocalDate, today: LocalDate) {
    val top = v.max().takeIf { it > 0 } ?: 1f
    Row(Modifier.padding(top = 18.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.Bottom) {
        v.forEachIndexed { i, x ->
            val now = monday.plusDays(i.toLong()) == today
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (x > 0) Text(show(x), style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp), maxLines = 1, softWrap = false)
                Box(Modifier.fillMaxWidth().height(if (x > 0) (110 * x / top).dp.coerceAtLeast(12.dp) else 8.dp).clip(Rx.Small).background(if (x <= 0) Fx.Surface2 else if (now) color else color.copy(alpha = 0.3f)))
                Text("LMXJVSD"[i].toString(), style = MaterialTheme.typography.labelMedium, color = if (now) Fx.Text else Fx.Sub)
            }
        }
    }
}

@Composable
private fun ConnectionSheet(prefs: HealthPrefs, busy: Boolean, state: HealthHub.Sync?, onSync: () -> Unit, onDismiss: () -> Unit) {
    val repo = LocalRepo.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var parts by remember { mutableStateOf(false) }
    var leave by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    val connect = rememberConnect { ok -> denied = !ok }
    Sheet(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) { Text("Tu conexión", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f)); SoftPill("Listo", true, onDismiss) }
        Row(Modifier.fillMaxWidth().clip(Rx.Control).background(Fx.Surface2).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(appName(prefs).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleSmall)
                Text(when { busy -> "Actualizando…"; state == HealthHub.Sync.NO_PERMISSION || denied -> "Falta dar permiso"; state == HealthHub.Sync.FAILED -> "No se pudo leer. Prueba de nuevo"; prefs.lastSync > 0 -> "Últimos datos: ${lastTime(prefs.lastSync)}"; else -> "Aún sin datos" }, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
            SoftPill("Actualizar", true, onSync)
        }
        Text("¿Falta algo?", style = MaterialTheme.typography.titleSmall)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("Abre la app de tu reloj y espera que sincronice.", if (prefs.app == 0) "En Samsung Health, entra a Ajustes, Health Connect, y permite compartir todo." else "En sus ajustes, busca Health Connect y permite compartir.", "Vuelve a Forja: se actualiza sola al abrirla.").forEachIndexed { i, t ->
                Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(30.dp).clip(CircleShape).background(Fx.Surface2), contentAlignment = Alignment.Center) { Text("${i + 1}", style = MaterialTheme.typography.labelLarge) }; Spacer(Modifier.width(12.dp)); Text(t, style = MaterialTheme.typography.bodyLarge) }
            }
        }
        SecondaryButton("Abrir Health Connect", Modifier.fillMaxWidth()) { openHealthConnect(context) }
        SecondaryButton("Cambiar qué datos traer", Modifier.fillMaxWidth()) { parts = true }
        Box(Modifier.fillMaxWidth().pressable({ leave = true }).heightIn(min = 48.dp), contentAlignment = Alignment.Center) { Text("Desconectar", style = MaterialTheme.typography.labelLarge, color = Fx.Danger) }
    }
    if (parts) PartsSheet(prefs, { parts = false }) { p -> parts = false; connect(p) }
    if (leave) AlertDialog(
        onDismissRequest = { leave = false }, containerColor = Fx.Surface, title = { Text("¿Desconectar tu reloj?") },
        text = { Text("Forja deja de leer tus datos. Los entrenos que ya sumaste se quedan. ¿Borro también el resto de lo importado?") },
        confirmButton = { TextButton({ leave = false; scope.launch { repo.health.disconnect(true) } }) { Text("Desconectar y borrar", color = Fx.Danger) } },
        dismissButton = { TextButton({ leave = false; scope.launch { repo.health.disconnect(false) } }) { Text("Solo desconectar", color = Fx.Text) } },
    )
}
private fun lastTime(ms: Long): String { val t = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()); return if (t.toLocalDate() == LocalDate.now()) "hoy, ${t.format(hour)}" else t.format(DateTimeFormatter.ofPattern("d 'de' MMMM, HH:mm", esH)) }

// ─────────────────────────── En el resto de la app ───────────────────────────

/** El reloj en Inicio: conectar, lo de hoy, la rutina ajustada y los entrenos por confirmar. */
@Composable
internal fun HealthHome(s: Snapshot, hasRoutine: Boolean, version: Adaptation, nav: NavController) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val p = s.healthPrefs; val h = s.watch
    if (!p.on) {
        val can = remember { repo.health.source.status() != HealthStatus.MISSING }
        if (can && !p.hidden) ForjaCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Badge(Icons.Rounded.Watch, Fx.Ember, 52.dp); Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) { Text("Conecta tu reloj", style = MaterialTheme.typography.titleLarge); Text("Tu sueño, pasos, pulso y entrenos llegan solos a Forja.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub) }
            }
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice("Conectar", true, Modifier.weight(1.55f)) { nav.navigate("health") }
                Choice("Ahora no", false, Modifier.weight(1f)) { scope.launch { repo.settings.setHealth { it.copy(hidden = true) } } }
            }
        }
        return
    }
    ForjaCard {
        Row(Modifier.fillMaxWidth().pressable({ nav.navigate("health") }).heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Tu cuerpo hoy", style = MaterialTheme.typography.titleLarge); Text(if (p.lastSync > 0) "Desde ${appName(p)}, ${lastTime(p.lastSync).removePrefix("hoy, ")}" else "Esperando los primeros datos", style = MaterialTheme.typography.bodySmall, color = Fx.Sub) }
            Icon(Icons.Rounded.ChevronRight, null, tint = Fx.Sub)
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                Triple(Icons.Rounded.Bedtime, h?.sleepMin?.takeIf { it > 0 }?.let { "${it / 60} h ${"%02d".format(it % 60)}" }, "Sueño" to Fx.Violet),
                Triple(Icons.AutoMirrored.Rounded.DirectionsWalk, h?.steps?.takeIf { it > 0 }?.let { big(it) }, "Pasos" to Fx.Lime),
                Triple(Icons.Rounded.Favorite, h?.restHr?.takeIf { it > 0 }?.toString(), "En reposo" to Fx.Pink),
            ).forEach { (ic, v, n) ->
                val c = if (v == null) Fx.Sub else n.second
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }.clip(Rx.Control).background(if (v == null) Fx.Surface2 else c.copy(alpha = 0.15f)).padding(vertical = 13.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(ic, null, tint = c, modifier = Modifier.size(24.dp)); Text(v ?: "—", style = MaterialTheme.typography.titleMedium, color = c, maxLines = 1); Text(n.first, style = MaterialTheme.typography.bodySmall, color = c, maxLines = 1)
                }
            }
        }
    }
    val auto = HealthRules.version(s.entry, h, p)
    if (hasRoutine && s.entry?.mood ?: 0 == 0 && h != null && auto != null && version in setOf(Adaptation.LIGHT, Adaptation.NORMAL)) ForjaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Badge(Icons.Rounded.Bedtime, Fx.Violet, 48.dp); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) { Text("Dormiste ${HealthRules.time(h.sleepMin)}", style = MaterialTheme.typography.titleMedium); Text(if (version == Adaptation.LIGHT) "Tu sesión baja una serie por ejercicio." else "Tu sesión queda completa.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub) }
        }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice("Una serie menos", version == Adaptation.LIGHT, Modifier.weight(1f)) { scope.launch { repo.setAdaptation(Adaptation.LIGHT) } }
            Choice("Sesión completa", version == Adaptation.NORMAL, Modifier.weight(1f)) { scope.launch { repo.setAdaptation(Adaptation.NORMAL) } }
        }
    }
    // Solo hoy y ayer, y de a uno: lo más antiguo se revisa en Tu cuerpo.
    val y = s.health.lastOrNull { it.epochDay == s.today.toEpochDay() - 1 }
    val next = HealthRules.pending(h, s.sessions).firstOrNull()?.let { h to it } ?: HealthRules.pending(y, s.sessions).firstOrNull()?.let { y to it }
    if (next != null) WorkoutCard(next.first!!.epochDay, next.second, next.first, s, if (next.first === h) "hoy " else "ayer ")
}

/** Pasos de los últimos 7 días, en Progreso. */
@Composable
internal fun StepsCard(days: List<HealthDay>, today: LocalDate, onOpen: () -> Unit) {
    val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
    val v = (0..6L).map { i -> days.firstOrNull { it.epochDay == monday.plusDays(i).toEpochDay() }?.steps?.toFloat() ?: 0f }
    val with = v.filter { it > 0 }
    if (with.isEmpty()) return
    ForjaCard(onClick = onOpen) {
        Text("Tus pasos", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.Bottom) { Text(big(with.average().toInt()), style = MaterialTheme.typography.displayMedium); Text(" por día, esta semana", style = MaterialTheme.typography.titleSmall, color = Fx.Soft, modifier = Modifier.padding(bottom = 6.dp)) }
        DayBars(v, Fx.Lime, { big(it.toInt()) }, monday, today)
    }
}

/** Peso y pulso del reloj, dentro de Medidas. */
@Composable
internal fun WatchBody() {
    val repo = LocalRepo.current
    val days by repo.healthDays.collectAsState(initial = emptyList())
    val p by repo.settings.health.collectAsState(initial = HealthPrefs())
    if (!p.on || !p.weight) return
    val kg = days.filter { it.weight > 0 }; val hr = days.lastOrNull { it.restHr > 0 }
    if (kg.isEmpty() && hr == null) return
    ForjaCard {
        Text("Desde tu reloj", style = MaterialTheme.typography.titleMedium)
        kg.lastOrNull()?.let { Text("${MeasureRules.fmt(it.weight)} kg", style = MaterialTheme.typography.headlineMedium) }
        if (kg.size >= 2) LineChart(kg.takeLast(6).map { it.epochDay to it.weight })
        if (hr != null) Text("Pulso en reposo: ${hr.restHr} por minuto", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub, modifier = Modifier.padding(top = 8.dp))
    }
}
