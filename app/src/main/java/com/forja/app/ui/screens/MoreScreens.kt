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
    val profile by repo.profile.collectAsState(initial = com.forja.app.data.Profile())
    var title by remember { mutableStateOf("") }
    var effort by remember { mutableFloatStateOf(6f) }
    var notes by remember { mutableStateOf("") }
    var daysAgo by remember { mutableStateOf(0) }
    val pick = remember(profile, daysAgo) { ActivityPick(profile, repo.today().minusDays(daysAgo.toLong())) }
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
                Text("¿Cuándo?", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Hoy", daysAgo == 0) { daysAgo = 0 }
                    Pill("Ayer", daysAgo == 1) { daysAgo = 1 }
                    Pill("Anteayer", daysAgo == 2) { daysAgo = 2 }
                }
                Spacer(Modifier.height(10.dp))
                Text("¿Qué hiciste?", style = MaterialTheme.typography.titleSmall)
                ActivityPicker(pick)
                Spacer(Modifier.height(10.dp))
                // Con una sola actividad se le puede poner nombre propio.
                if (pick.list.size == 1) {
                    OutlinedTextField(title, { title = it.take(40) }, modifier = Modifier.fillMaxWidth(), singleLine = true, colors = colors, label = { Text("Nombre (opcional)") })
                    Spacer(Modifier.height(10.dp))
                }
                // Lo de hoy se pregunta en la ventana de después; para días pasados, aquí.
                if (daysAgo > 0) {
                    Text("Esfuerzo: ${effort.toInt()}/10", style = MaterialTheme.typography.titleSmall)
                    Slider(effort, { effort = it }, valueRange = 1f..10f, steps = 8, colors = sliderColors())
                }
                OutlinedTextField(notes, { notes = it }, label = { Text("Notas (opcional)") }, modifier = Modifier.fillMaxWidth(), colors = colors)
                Spacer(Modifier.height(10.dp))
                PrimaryButton("Guardar", Modifier.fillMaxWidth(), enabled = pick.valid) {
                    val name = title.trim().replaceFirstChar { it.uppercase() }
                    val list = if (pick.list.size == 1 && name.isNotBlank()) listOf(pick.list[0].copy(title = name)) else pick.list
                    scope.launch {
                        repo.logActivities(list, effort.toInt(), notes, repo.today().minusDays(daysAgo.toLong()))
                        title = ""; notes = ""; pick.clear()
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
    val mood by androidx.compose.runtime.produceState(com.forja.app.domain.PudoMood.READY) { value = repo.pudoNow() }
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
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(if (style.theme == 0) Fx.Coach else listOf(Color(theme.gradient.first()).copy(alpha = 0.45f), Color(0xFF1B1442))))
                    .padding(18.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    WidgetPreviewSmall(style, streak, mood, Modifier.width(130.dp))
                    WidgetPreviewDual(style, mood, com.forja.app.domain.PudoRules.line(mood, repo.today().toEpochDay()), Modifier.weight(1f))
                }
            }
            SectionTitle("Color")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                com.forja.app.data.WidgetThemes.forEachIndexed { i, t ->
                    val ring by animateColorAsState(if (style.theme == i) Fx.Text else Color.Transparent, tween(200), label = "ring")
                    Box(
                        Modifier.size(46.dp).pressable({ save(style.copy(theme = i)) }).clip(CircleShape)
                            .border(3.dp, ring, CircleShape).padding(5.dp).clip(CircleShape)
                            .background(androidx.compose.ui.graphics.Brush.linearGradient(if (i == 0) listOf(Fx.Action, Fx.Action, Fx.Fire) else t.gradient.map { Color(it) }.let { if (it.size == 1) it + it else it })),
                    )
                }
            }
            Text(theme.name, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            SectionTitle("Fondo")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(4, 1, 0, 2, 3).forEach { i -> Pill(com.forja.app.data.WidgetBackgrounds[i], style.background == i) { save(style.copy(background = i)) } }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Pudo cambia con tu día", style = MaterialTheme.typography.titleSmall)
                    Text("Celebra cuando entrenas, mira la hora si se hace tarde y se le apagan los cachitos si desapareces varios días.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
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
            InfoBox("Android no permite animaciones fluidas en los widgets, así que ahí Pudo se ve quieto. Dentro de la app sí se mueve.", title = "Bueno saber")
        }
    }
}

private fun light(style: WidgetStyle) = style.background == 1 || (style.background == 4 && !Fx.dark)

/** Los colores del fondo elegido, para la muestra de arriba. */
@Composable
private fun widgetColors(style: WidgetStyle): Triple<Color, Color, Color> {
    val light = light(style)
    val s = if (light) Fx.look.day else Fx.look.night
    if (style.theme == 0) return Triple(if (style.background == 2) Color(0xB3131315) else Color(s.surface), Color(s.text), Color(s.sub))
    return Triple(
        if (style.background == 2) Color(0xB3131315) else if (light) Color.White else Color(0xFF212125),
        if (light) Color(0xFF18181B) else Color(0xFFF6F5F5), if (light) Color(0xFF62626B) else Color(0xFFADADB6),
    )
}

@Composable
private fun WidgetPreviewSmall(style: WidgetStyle, s: StreakState, mood: com.forja.app.domain.PudoMood, modifier: Modifier) {
    val t = com.forja.app.data.WidgetThemes[style.theme.coerceIn(0, com.forja.app.data.WidgetThemes.lastIndex)].gradient
    val warm = if (mood == com.forja.app.domain.PudoMood.MISS) listOf(Color(0xFFCDD3DE), Color(0xFF9EA7B8)) else if (style.theme == 0) Fx.Party
        else listOf(androidx.compose.ui.graphics.lerp(Color(t[0]), Color.White, 0.55f), androidx.compose.ui.graphics.lerp(Color(t[1]), Color.White, 0.2f))
    Box(modifier.height(130.dp).clip(Rx.Card).background(androidx.compose.ui.graphics.Brush.linearGradient(warm))) {
        Column(Modifier.padding(start = 12.dp, top = 8.dp)) {
            Text("${s.train}", style = MaterialTheme.typography.headlineLarge, color = Color(0xFF18181B))
            Text(if (s.train == 1) "día de racha" else "días de racha", style = MaterialTheme.typography.labelSmall, color = Color(0xFF18181B))
        }
        com.forja.app.ui.components.Pudo(mood, Modifier.size(86.dp).align(Alignment.BottomEnd))
    }
}

@Composable
private fun WidgetPreviewDual(style: WidgetStyle, mood: com.forja.app.domain.PudoMood, line: String, modifier: Modifier) {
    val (bg, fg, sub) = widgetColors(style)
    val act = if (style.theme == 0) Color((if (light(style)) Fx.look.day else Fx.look.night).action) else Color(com.forja.app.data.WidgetThemes[style.theme.coerceIn(0, com.forja.app.data.WidgetThemes.lastIndex)].accent)
    Box(modifier.height(130.dp).clip(Rx.Card).background(bg)) {
        com.forja.app.ui.components.Pudo(mood, Modifier.size(92.dp).align(Alignment.TopEnd))
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.padding(end = 78.dp)) {
                Text("Hoy", style = MaterialTheme.typography.titleMedium, color = fg)
                Text(line, style = MaterialTheme.typography.labelSmall, color = sub, maxLines = 3)
            }
            Box(Modifier.fillMaxWidth().clip(Rx.Round).background(act).padding(vertical = 9.dp), contentAlignment = Alignment.Center) { Text("Empezar", style = MaterialTheme.typography.labelMedium, color = if (style.theme == 0) Color((if (light(style)) Fx.look.day else Fx.look.night).onAction) else Color(0xFF18181B)) }
        }
    }
}
