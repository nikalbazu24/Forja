package com.forja.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.SentimentDissatisfied
import androidx.compose.material.icons.rounded.SentimentNeutral
import androidx.compose.material.icons.rounded.SentimentSatisfied
import androidx.compose.material.icons.rounded.SentimentVeryDissatisfied
import androidx.compose.material.icons.rounded.SentimentVerySatisfied
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.SportsScore
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocalDrink
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.forja.app.LocalRepo
import com.forja.app.crash.CrashReporter
import com.forja.app.data.DayEntry
import com.forja.app.data.Profile
import com.forja.app.data.SessionType
import com.forja.app.domain.Readiness
import com.forja.app.domain.StreakRules
import com.forja.app.domain.StreakState
import com.forja.app.domain.WellbeingRules
import com.forja.app.ui.components.Flame
import com.forja.app.ui.components.ForjaCard
import com.forja.app.ui.components.InfoBox
import com.forja.app.ui.components.LogoMark
import com.forja.app.ui.components.Pill
import com.forja.app.ui.components.PrimaryButton
import com.forja.app.ui.components.SecondaryButton
import com.forja.app.ui.components.SectionTitle
import com.forja.app.ui.components.Wordmark
import com.forja.app.ui.components.pressable
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.launch
import java.time.format.TextStyle
import java.util.Locale

private val es = Locale("es", "CL")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CheckinSheet(day: DayEntry?, onDismiss: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    var sleep by remember { mutableFloatStateOf(day?.sleepHours?.takeIf { it > 0 } ?: 7f) }
    var energy by remember { mutableIntStateOf(day?.energy ?: 3) }
    var soreness by remember { mutableIntStateOf(day?.soreness ?: 1) }
    var stress by remember { mutableIntStateOf(day?.stress ?: 2) }
    var pain by remember { mutableStateOf(day?.pain ?: false) }
    var painNote by remember { mutableStateOf(day?.painNote ?: "") }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
        Column(Modifier.padding(horizontal = 22.dp).padding(bottom = 32.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Chequeo del día", style = MaterialTheme.typography.headlineMedium)
            Text("Horas de sueño anoche: ${"%.1f".format(sleep)} h", style = MaterialTheme.typography.titleSmall)
            Slider(sleep, { sleep = (it * 2).toInt() / 2f }, valueRange = 0f..12f, colors = sliderColors())
            ScaleRow("Energía", energy, listOf("Muy baja", "Baja", "Normal", "Buena", "Muy buena")) { energy = it }
            ScaleRow("Dolor muscular (agujetas)", soreness, listOf("Nada", "Poco", "Algo", "Bastante", "Mucho")) { soreness = it }
            ScaleRow("Estrés", stress, listOf("Nada", "Poco", "Normal", "Alto", "Muy alto")) { stress = it }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("¿Dolor en una articulación o dolor agudo?", style = MaterialTheme.typography.titleSmall)
                    Text("Distinto al cansancio muscular normal.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                }
                Switch(pain, { pain = it }, colors = SwitchDefaults.colors(checkedTrackColor = Fx.Danger))
            }
            AnimatedVisibility(pain, enter = expandVertically() + fadeIn()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(painNote, { painNote = it }, label = { Text("¿Dónde te duele?") }, modifier = Modifier.fillMaxWidth())
                    SecondaryButton("Marcarlo en el cuerpo y ajustar mi rutina", Modifier.fillMaxWidth(), icon = Icons.Rounded.Healing) {
                        scope.launch { repo.saveCheckin(sleep, energy, soreness, stress, pain, painNote); onDismiss(); com.forja.app.work.DeepLink.route = "injury" }
                    }
                }
            }
            PrimaryButton("Guardar chequeo", Modifier.fillMaxWidth()) {
                scope.launch { repo.saveCheckin(sleep, energy, soreness, stress, pain, painNote); onDismiss() }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScaleRow(title: String, value: Int, labels: List<String>, onChange: (Int) -> Unit) {
    Column {
        Text("$title: ${labels[value - 1]}", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..5).forEach { i -> Pill("$i", selected = value == i, modifier = Modifier.weight(1f)) { onChange(i) } }
        }
    }
}

@Composable
fun sliderColors() = SliderDefaults.colors(thumbColor = Fx.Ember, activeTrackColor = Fx.Ember, inactiveTrackColor = Fx.Surface2)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun QuickLogSheet(initialType: SessionType, initialTitle: String?, initialMinutes: Int, onDismiss: () -> Unit, onOpenFull: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    var type by remember { mutableStateOf(initialType) }
    var minutes by remember { mutableFloatStateOf(initialMinutes.toFloat().coerceIn(5f, 180f)) }
    var effort by remember { mutableFloatStateOf(6f) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
        Column(Modifier.padding(horizontal = 22.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("¿Qué hiciste hoy?", style = MaterialTheme.typography.headlineMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SessionType.entries.filter { it != SessionType.ROUTINE }.forEach { t ->
                    Pill(t.label, type == t) { type = t }
                }
            }
            Text("Duración: ${minutes.toInt()} min", style = MaterialTheme.typography.titleSmall)
            Slider(minutes, { minutes = it }, valueRange = 5f..180f, steps = 34, colors = sliderColors())
            Text("¿Qué tan duro fue? ${effort.toInt()}/10", style = MaterialTheme.typography.titleSmall)
            Slider(effort, { effort = it }, valueRange = 1f..10f, steps = 8, colors = sliderColors())
            PrimaryButton("Guardar y sumar a mi racha", Modifier.fillMaxWidth()) {
                val title = if (initialTitle != null && (type == SessionType.SPORT_TEAM || type == SessionType.SPORT_SOLO)) initialTitle else type.label
                scope.launch { repo.logSession(type, title, minutes.toInt(), effort.toInt(), ""); onDismiss() }
            }
            SecondaryButton("Registro completo (deporte, notas, historial)", Modifier.fillMaxWidth(), onClick = onOpenFull)
        }
    }
}


/** Cambiar lo de hoy sin perder la racha: registrar otra actividad o mover la rutina a un día libre de esta semana. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChangeTodaySheet(profile: Profile, routineIndex: Int, onDismiss: () -> Unit, onOtherActivity: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    var targets by remember { mutableStateOf<List<java.time.LocalDate>>(emptyList()) }
    LaunchedEffect(Unit) { targets = repo.swapTargets(profile) }
    val fmt = remember { java.time.format.DateTimeFormatter.ofPattern("EEEE d", es) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
        Column(Modifier.padding(horizontal = 22.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Cambiar lo de hoy", style = MaterialTheme.typography.headlineMedium)
            Text("Tu racha no se rompe: lo importante es moverte.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
            ForjaCard(color = Fx.EmberDeep, border = Fx.Ember, onClick = onOtherActivity) {
                Text("Hice otra actividad", style = MaterialTheme.typography.titleMedium)
                Text("Básquetbol, fútbol, una caminata larga… Regístrala y cuenta como entrenamiento de hoy.", style = MaterialTheme.typography.bodySmall, color = Fx.Soft)
            }
            if (routineIndex >= 0) {
                Text("Mover la rutina de hoy a…", style = MaterialTheme.typography.titleMedium)
                if (targets.isEmpty()) {
                    InfoBox("No quedan días libres esta semana. Puedes hacer una versión corta hoy o registrar otra actividad.", color = Fx.Gold)
                } else {
                    targets.forEach { d ->
                        SecondaryButton(d.format(fmt).replaceFirstChar { it.uppercase() }, Modifier.fillMaxWidth(), icon = Icons.Rounded.SwapHoriz) {
                            scope.launch { repo.moveToday(d, routineIndex); onDismiss() }
                        }
                    }
                    Text("Hoy pasa a ser descanso y ese día recibe tu rutina.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                }
            }
        }
    }
}

// ─────────────────────────── Ánimo del día ───────────────────────────

internal val moodDayColors get() = listOf(Fx.Sky, Fx.Violet, Fx.Gold, Fx.Lime, Fx.Ember)
internal val moodIcons = listOf(
    Icons.Rounded.SentimentVeryDissatisfied, Icons.Rounded.SentimentDissatisfied, Icons.Rounded.SentimentNeutral,
    Icons.Rounded.SentimentSatisfied, Icons.Rounded.SentimentVerySatisfied,
)

internal fun adaptLook(a: com.forja.app.domain.Adaptation): Pair<androidx.compose.ui.graphics.vector.ImageVector, Color> = when (a) {
    com.forja.app.domain.Adaptation.NORMAL -> Icons.Rounded.FitnessCenter to Fx.Gold
    com.forja.app.domain.Adaptation.PLUS -> Icons.Rounded.LocalFireDepartment to Fx.Ember
    com.forja.app.domain.Adaptation.EXPRESS -> Icons.Rounded.Timer to Fx.Sky
    com.forja.app.domain.Adaptation.SOFT -> Icons.Rounded.Spa to Fx.Violet
    com.forja.app.domain.Adaptation.REST -> Icons.AutoMirrored.Rounded.DirectionsWalk to Fx.Lime
}

@Composable
internal fun AdaptOption(a: com.forja.app.domain.Adaptation, selected: Boolean, recommended: Boolean, onClick: () -> Unit) {
    val (icon, color) = adaptLook(a)
    val bd by animateColorAsState(if (selected) color else Fx.Line, tween(250), label = "abd")
    val bg by animateColorAsState(if (selected) color.copy(alpha = 0.12f) else Fx.Bg, tween(250), label = "abg")
    Box {
        Row(
            Modifier.fillMaxWidth().padding(top = if (recommended) 8.dp else 0.dp).pressable(onClick).clip(Rx.Control).background(bg)
                .border(1.5.dp, bd, Rx.Control).heightIn(min = 68.dp).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(42.dp).clip(Rx.Small).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = color, modifier = Modifier.size(23.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(a.label, style = MaterialTheme.typography.titleSmall)
                Text(a.sub, style = MaterialTheme.typography.bodySmall, color = Fx.Soft)
            }
            if (selected) Icon(Icons.Rounded.Check, null, tint = color)
        }
        if (recommended) {
            Text(
                "Recomendada", style = MaterialTheme.typography.labelSmall, color = Fx.Bg,
                modifier = Modifier.align(Alignment.TopEnd).padding(end = 14.dp).clip(Rx.Control).background(color).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

/** Cómo adaptar la rutina de hoy. La recomendada va primero. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AdaptSheet(day: DayEntry?, personality: com.forja.app.data.Personality, name: String, chosen: com.forja.app.domain.Adaptation, onDismiss: () -> Unit, onPick: (com.forja.app.domain.Adaptation) -> Unit) {
    val mood = day?.mood ?: 0
    val rec = com.forja.app.domain.MoodRules.recommend(mood, day)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("¿Cómo entrenamos hoy?", style = MaterialTheme.typography.headlineMedium)
            Text(if (mood > 0) com.forja.app.domain.MoodRules.message(mood, personality, name) else "Elige la versión que te acomode. Todas cuentan.", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
            com.forja.app.domain.MoodRules.options(rec).forEach { a -> AdaptOption(a, selected = chosen == a, recommended = mood > 0 && a == rec) { onPick(a); onDismiss() } }
        }
    }
}
