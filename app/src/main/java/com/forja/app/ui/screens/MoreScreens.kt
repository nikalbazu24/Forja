package com.forja.app.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.forja.app.BuildConfig
import com.forja.app.LocalRepo
import com.forja.app.data.SessionEntry
import com.forja.app.data.SessionType
import com.forja.app.data.WidgetStyle
import com.forja.app.domain.StreakState
import com.forja.app.ui.components.Flame
import com.forja.app.ui.components.ForjaCard
import com.forja.app.ui.components.InfoBox
import com.forja.app.ui.components.LogoMark
import com.forja.app.ui.components.Pill
import com.forja.app.ui.components.PrimaryButton
import com.forja.app.ui.components.SecondaryButton
import com.forja.app.ui.components.SectionTitle
import com.forja.app.ui.components.TopBar
import com.forja.app.ui.components.Wordmark
import com.forja.app.ui.components.pressable
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.components.Group
import com.forja.app.ui.components.Hair
import com.forja.app.ui.components.LineRow
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Perfil: tus datos, cómo se ve y se comporta la app, y ayuda. */
@Composable
fun MeScreen(nav: NavController, onBack: (() -> Unit)?) {
    val repo = LocalRepo.current
    val context = LocalContext.current
    val app = context.applicationContext as com.forja.app.ForjaApp
    val scope = rememberCoroutineScope()
    val reminders by repo.settings.reminders.collectAsState(initial = true)
    val streak by repo.streaks.collectAsState(initial = StreakState())
    val profile by repo.profile.collectAsState(initial = com.forja.app.data.Profile())
    val photo by repo.settings.photo.collectAsState(initial = "")
    val theme by repo.settings.theme.collectAsState(initial = "SYSTEM")
    val google by app.backup.state.collectAsState(initial = com.forja.app.backup.BackupState(null, 0))
    var photoSheet by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<com.forja.app.update.UpdateInfo?>(null) }
    var checking by remember { mutableStateOf(false) }
    var upToDate by remember { mutableStateOf(false) }
    com.forja.app.ui.components.ScreenScaffold("Perfil", onBack) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.forja.app.ui.components.MyPhotoButton(profile.name, photo, 76.dp) { photoSheet = true }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(profile.name.ifBlank { "Tu nombre" }, style = MaterialTheme.typography.headlineSmall)
                Text(profile.allGoals.joinToString(" y ") { it.label.lowercase() }.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
            }
        }
        if (photoSheet) com.forja.app.ui.components.PhotoSheet(photo.isNotBlank(), onDismiss = { photoSheet = false }) { ph -> scope.launch { app.social.setPhoto(ph) } }
        Text("Mejor racha: ${streak.bestTrain} días entrenando y ${streak.bestFood} sin chatarra. Tienes ${streak.shields} de 2 escudos.", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)

        Text("Lo tuyo", style = MaterialTheme.typography.titleLarge)
        Group {
            LineRow(Icons.Rounded.Person, "Datos, objetivo y días", "Nivel, equipamiento, deportes y salud", Fx.Ember, onClick = { nav.navigate("profile") }); Hair()
            LineRow(Icons.Rounded.CloudUpload, if (google.email == null) "Iniciar sesión con Google" else "Respaldo con Google", google.email ?: "Para no perder nada si cambias de teléfono", Fx.Sky, onClick = { nav.navigate("backup") }); Hair()
            LineRow(Icons.Rounded.Groups, "Equipo", "Tus amigos, sus rachas y ánimos", Fx.Blue, onClick = { nav.navigate("team") }); Hair()
            LineRow(Icons.Rounded.Straighten, "Medidas", "Peso, contornos y fotos", Fx.Violet, onClick = { nav.navigate("measures") }); Hair()
            LineRow(Icons.Rounded.Healing, "Dolor o lesión", "Marca la zona y ajusto tu rutina", Fx.Danger, onClick = { nav.navigate("injury") }); Hair()
            LineRow(androidx.compose.material.icons.Icons.Rounded.Groups, "Clases del gimnasio", "Horario y clases de tu semana", Fx.Pink, onClick = { nav.navigate("classes") })
        }
        Text("La app", style = MaterialTheme.typography.titleLarge)
        com.forja.app.ui.components.Segmented(com.forja.app.ui.theme.ThemeMode.entries.map { it.label }, com.forja.app.ui.theme.ThemeMode.entries.indexOfFirst { it.name == theme }.coerceAtLeast(0)) { i -> scope.launch { repo.settings.setTheme(com.forja.app.ui.theme.ThemeMode.entries[i].name) } }
        Group {
            LineRow(Icons.Rounded.Notifications, "Avisos", if (reminders) "Tono, horas y qué recordar" else "Están apagados", Fx.Gold, onClick = { nav.navigate("alerts") }); Hair()
            LineRow(Icons.Rounded.Widgets, "Widgets", "Tu racha en la pantalla de inicio", Fx.Blue, onClick = { nav.navigate("widgets") }); Hair()
            LineRow(Icons.Rounded.SystemUpdate, if (checking) "Buscando…" else if (upToDate) "Tienes la última versión" else "Buscar actualizaciones", "Versión ${BuildConfig.VERSION_NAME}", Fx.Lime, onClick = {
                if (!checking) { checking = true; scope.launch { update = com.forja.app.update.Updater.check(); upToDate = update == null; checking = false } }
            }); Hair()
            LineRow(Icons.Rounded.BugReport, "Reportar un problema", "Se abre GitHub con los datos de tu teléfono", Fx.Sub, onClick = {
                val body = "Versión ${BuildConfig.VERSION_NAME} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE}\n\nDescribe el problema:"
                val url = "https://github.com/${BuildConfig.REPO}/issues/new?title=" + Uri.encode("Problema en Forja") + "&body=" + Uri.encode(body)
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            })
        }
        update?.let { UpdateDialog(it) { update = null } }
    }
}

@Composable
private fun Stat(label: String, value: String, color: Color, modifier: Modifier) {
    ForjaCard(modifier, padding = PaddingValues(14.dp)) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
    }
}

// ─────────────────────────── Registro de actividad ───────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogScreen(onBack: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val sessions by repo.sessions.collectAsState(initial = emptyList())
    var type by remember { mutableStateOf(SessionType.SPORT_TEAM) }
    var title by remember { mutableStateOf("") }
    var minutes by remember { mutableFloatStateOf(60f) }
    var effort by remember { mutableFloatStateOf(6f) }
    var notes by remember { mutableStateOf("") }
    var daysAgo by remember { mutableStateOf(0) }
    val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Fx.Ember, unfocusedBorderColor = Fx.Line)

    Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        TopBar("Historial", onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ForjaCard {
                Text("Nueva actividad", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SessionType.entries.filter { it != SessionType.ROUTINE }.forEach { t -> Pill(t.label, type == t) { type = t } }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    title, { title = it.take(40) }, modifier = Modifier.fillMaxWidth(), singleLine = true, colors = colors,
                    label = { Text(if (type == SessionType.SPORT_TEAM || type == SessionType.SPORT_SOLO) "¿Qué deporte? (ej: fútbol, tenis)" else if (type == SessionType.CLASS) "¿Qué clase? (ej: Zumba)" else "Nombre (opcional)") },
                )
                Spacer(Modifier.height(10.dp))
                Text("¿Cuándo?", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Hoy", daysAgo == 0) { daysAgo = 0 }
                    Pill("Ayer", daysAgo == 1) { daysAgo = 1 }
                    Pill("Anteayer", daysAgo == 2) { daysAgo = 2 }
                }
                Spacer(Modifier.height(10.dp))
                Text("Duración: ${minutes.toInt()} min", style = MaterialTheme.typography.titleSmall)
                Slider(minutes, { minutes = it }, valueRange = 5f..240f, steps = 46, colors = sliderColors())
                Text("Esfuerzo: ${effort.toInt()}/10", style = MaterialTheme.typography.titleSmall)
                Slider(effort, { effort = it }, valueRange = 1f..10f, steps = 8, colors = sliderColors())
                OutlinedTextField(notes, { notes = it }, label = { Text("Notas (opcional)") }, modifier = Modifier.fillMaxWidth(), colors = colors)
                Spacer(Modifier.height(10.dp))
                PrimaryButton("Guardar", Modifier.fillMaxWidth()) {
                    val name = title.trim().ifBlank { type.label }.replaceFirstChar { it.uppercase() }
                    scope.launch {
                        repo.logSession(type, name, minutes.toInt(), effort.toInt(), notes, repo.today().minusDays(daysAgo.toLong()))
                        title = ""; notes = ""
                    }
                }
            }

            // Resumen del mes y asistencia por deporte
            val monthStart = LocalDate.now().withDayOfMonth(1).toEpochDay()
            val month = sessions.filter { it.epochDay >= monthStart }
            SectionTitle("Este mes")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("Sesiones", "${month.size}", Fx.Ember, Modifier.weight(1f))
                Stat("Minutos", "${month.sumOf { it.minutes }}", Fx.Gold, Modifier.weight(1f))
                Stat("Días activos", "${month.map { it.epochDay }.distinct().size}", Fx.Lime, Modifier.weight(1f))
            }
            val bySport = month.filter { it.type == SessionType.SPORT_TEAM.name || it.type == SessionType.SPORT_SOLO.name }
                .groupBy { it.title }.mapValues { it.value.size }
            if (bySport.isNotEmpty()) {
                ForjaCard {
                    Text("Asistencia por deporte", style = MaterialTheme.typography.titleSmall, color = Fx.Gold)
                    bySport.forEach { (sport, n) -> Text("$sport: $n ${if (n == 1) "vez" else "veces"}", style = MaterialTheme.typography.bodyMedium) }
                }
            }
            SectionTitle("Historial")
            if (sessions.isEmpty()) InfoBox("Aún no registras actividades. ¡La primera es la más importante!")
            sessions.take(60).forEach { s -> SessionRow(s) { scope.launch { repo.deleteSession(s) } } }
        }
    }
}

private val dateFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale("es", "CL"))

@Composable
private fun SessionRow(s: SessionEntry, onDelete: () -> Unit) {
    val type = runCatching { SessionType.valueOf(s.type) }.getOrDefault(SessionType.OTHER)
    ForjaCard(padding = PaddingValues(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (type == SessionType.ROUTINE) Fx.Ember else Fx.Gold))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(s.title, style = MaterialTheme.typography.titleSmall)
                Text("${LocalDate.ofEpochDay(s.epochDay).format(dateFmt)} · ${s.minutes} min · esfuerzo ${s.effort}/10", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                if (s.notes.isNotBlank()) Text(s.notes, style = MaterialTheme.typography.bodySmall, color = Fx.Soft)
            }
            IconButton(onDelete) { Icon(Icons.Rounded.DeleteOutline, "Borrar", tint = Fx.Sub) }
        }
    }
}

// ─────────────────────────── Widgets ───────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WidgetsScreen(onBack: () -> Unit) {
    val repo = LocalRepo.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val style by repo.settings.widgetStyle.collectAsState(initial = WidgetStyle())
    val streak by repo.streaks.collectAsState(initial = StreakState())
    val theme = com.forja.app.data.WidgetThemes[style.theme.coerceIn(0, com.forja.app.data.WidgetThemes.lastIndex)]
    fun save(w: WidgetStyle) = scope.launch {
        repo.settings.setWidgetStyle(w)
        com.forja.app.widget.WidgetUpdater.updateAll(context)
    }
    Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding().navigationBarsPadding()) {
        TopBar("Widgets", onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.fillMaxWidth().clip(Rx.Card)
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(theme.gradient.first()).copy(alpha = 0.45f), Color(0xFF1B1442))))
                    .padding(18.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    WidgetPreviewSmall(style, streak, Modifier.width(120.dp))
                    WidgetPreviewDual(style, streak, Modifier.weight(1f))
                }
            }
            SectionTitle("Color")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                com.forja.app.data.WidgetThemes.forEachIndexed { i, t ->
                    val ring by animateColorAsState(if (style.theme == i) Fx.Text else Color.Transparent, tween(200), label = "ring")
                    Box(
                        Modifier.size(46.dp).pressable({ save(style.copy(theme = i)) }).clip(CircleShape)
                            .border(3.dp, ring, CircleShape).padding(5.dp).clip(CircleShape)
                            .background(androidx.compose.ui.graphics.Brush.linearGradient(t.gradient.map { Color(it) }.let { if (it.size == 1) it + it else it })),
                    )
                }
            }
            Text(theme.name, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            SectionTitle("Fondo")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                com.forja.app.data.WidgetBackgrounds.forEachIndexed { i, name -> Pill(name, style.background == i) { save(style.copy(background = i)) } }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("La llama evoluciona", style = MaterialTheme.typography.titleSmall)
                    Text("Chispa (1–6 días), Fuego (7–29) y Fuego legendario (30+). Con \"Día perfecto\" el widget lo celebra.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                }
            }
            SectionTitle("Agrégalos a tu pantalla")
            val manager = remember { AppWidgetManager.getInstance(context) }
            com.forja.app.widget.WidgetCatalog.forEach { w ->
                Row(
                    Modifier.fillMaxWidth().clip(Rx.Control).background(Fx.Surface).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(w.name, style = MaterialTheme.typography.titleSmall)
                        Text("Tamaño ${w.size}", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                    }
                    if (manager.isRequestPinAppWidgetSupported) {
                        TextButton({ manager.requestPinAppWidget(ComponentName(context, w.receiver), null, null) }) { Text("Agregar", color = Fx.Ember) }
                    }
                }
            }
            InfoBox("También puedes mantener presionado un espacio vacío de tu pantalla de inicio → Widgets → Forja. Android no anima los widgets: la llama se ve quieta, pero cambia de color y nivel.", title = "Bueno saber")
        }
    }
}

@Composable
private fun widgetColors(style: WidgetStyle): Triple<Color, Color, Color> {
    val light = style.background == 1
    return Triple(
        when (style.background) { 1 -> Color(0xFFF4F1EC); 2 -> Color(0x99121317); else -> Color(0xFF121317) },
        if (light) Color(0xFF0E0F12) else Fx.Text,
        if (light) Color(0xFF5A5650) else Fx.Sub,
    )
}

@Composable
private fun WidgetPreviewSmall(style: WidgetStyle, s: StreakState, modifier: Modifier) {
    val (bg, fg, sub) = widgetColors(style)
    Column(
        modifier.height(120.dp).clip(Rx.Card).background(bg).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Flame(30.dp, lit = s.train > 0)
        Text("${s.train}", style = MaterialTheme.typography.headlineLarge, color = fg)
        Text(com.forja.app.data.FlameLevel.of(s.train).label, style = MaterialTheme.typography.labelSmall, color = sub)
    }
}

@Composable
private fun WidgetPreviewDual(style: WidgetStyle, s: StreakState, modifier: Modifier) {
    val (bg, fg, sub) = widgetColors(style)
    val accent = Color(com.forja.app.data.WidgetThemes[style.theme.coerceIn(0, 4)].accent)
    val off = if (style.background == 1) Color(0xFFD9D4CC) else Fx.Surface2
    Column(modifier.height(120.dp).clip(Rx.Card).background(bg).padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Row {
            Column(Modifier.weight(1f)) {
                Text("Entreno", style = MaterialTheme.typography.labelSmall, color = sub)
                Text("${s.train}", style = MaterialTheme.typography.headlineMedium, color = fg)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Sin chatarra", style = MaterialTheme.typography.labelSmall, color = sub)
                Text("${s.food}", style = MaterialTheme.typography.headlineMedium, color = fg)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            s.week.forEach { d -> Box(Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(if (d.trained || d.shield) accent else off)) }
        }
    }
}
