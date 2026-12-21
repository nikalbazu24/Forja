package com.forja.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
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
import kotlinx.coroutines.launch
import java.time.format.TextStyle
import java.util.Locale

private val es = Locale("es", "CL")

/** Recuerda cosas solo mientras la app está abierta. */
object SessionFlags { var askedNotifications = false }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(nav: NavController, goToTab: (Int) -> Unit) {
    val repo = LocalRepo.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profile by repo.profile.collectAsState(initial = Profile())
    val streak by repo.streaks.collectAsState(initial = StreakState())
    val today by repo.dayFlow().collectAsState(initial = null)
    val plan by repo.activeRoutine.collectAsState(initial = null)
    val personality by repo.settings.personality.collectAsState(initial = com.forja.app.data.Personality.MOTIVATOR)

    var showLog by remember { mutableStateOf(false) }
    var showCheckin by remember { mutableStateOf(false) }
    var crash by remember { mutableStateOf(CrashReporter.pending(context)) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && !SessionFlags.askedNotifications) {
            SessionFlags.askedNotifications = true
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val date = repo.today()
    val todayPlanIndex = plan?.days?.indexOfFirst { it.weekday == date.dayOfWeek.value } ?: -1
    val restDay = StreakRules.isRestDay(date, profile.trainingDays)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Encabezado
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            LogoMark(36.dp)
            Spacer(Modifier.width(10.dp))
            Wordmark(30)
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.clip(RoundedCornerShape(999.dp)).background(Fx.Surface).padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Shield, contentDescription = "Escudos", tint = Fx.Blue, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("${streak.shields}", style = MaterialTheme.typography.labelMedium)
            }
        }
        val dayName = date.dayOfWeek.getDisplayName(TextStyle.FULL, es).replaceFirstChar { it.uppercase() }
        Text(
            "$dayName ${date.dayOfMonth} · ${greeting()}${if (profile.name.isNotBlank()) ", ${profile.name}" else ""}",
            style = MaterialTheme.typography.bodyMedium, color = Fx.Sub,
        )

        StreakHero(streak)
        WeekStrip(streak)

        SectionTitle("Hoy")
        // Entrenamiento del día
        when {
            today?.trained == true -> DoneCard()
            plan != null && todayPlanIndex >= 0 -> {
                val d = plan!!.days[todayPlanIndex]
                ForjaCard(border = Fx.Line) {
                    Text(d.title, style = MaterialTheme.typography.titleLarge)
                    Text("${d.focus} · ~${d.estimatedMinutes} min", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton("Empezar entrenamiento", Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow) {
                        nav.navigate("workout/$todayPlanIndex")
                    }
                }
            }
            plan == null -> ForjaCard(border = Fx.Line, onClick = { goToTab(1) }) {
                Text("Crea tu rutina", style = MaterialTheme.typography.titleLarge)
                Text("Te armo un plan según tu objetivo, tu nivel y tu salud.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
            restDay -> ForjaCard {
                Text("Día de descanso planificado", style = MaterialTheme.typography.titleLarge)
                Text("Tu racha está a salvo. Una caminata suave o estirar 10 minutos ayuda a recuperar.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
        }

        HabitToggle(
            title = "Entrené",
            subtitle = if (today?.trained == true) "¡Listo! Toca para registrar otra actividad" else "Gimnasio, deporte, caminata… cualquier actividad cuenta",
            checked = today?.trained == true,
            color = Fx.Ember, deep = Fx.EmberDeep,
            onClick = { showLog = true },
        )
        HabitToggle(
            title = "Comí bien, sin chatarra",
            subtitle = "Racha de alimentación: ${streak.food} ${if (streak.food == 1) "día" else "días"}",
            checked = today?.ateWell == true,
            color = Fx.Lime, deep = Fx.LimeDeep,
            onClick = { scope.launch { repo.setAteWell(today?.ateWell != true) } },
        )

        WaterCard(today, profile) { delta -> scope.launch { repo.addWater(delta) } }
        CheckinCard(today) { showCheckin = true }

        // Coach
        ForjaCard {
            Row(verticalAlignment = Alignment.Top) {
                LogoMark(40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Tu coach · ${personality.label}", style = MaterialTheme.typography.labelMedium, color = Fx.Gold)
                    Text(repo.coach.dailyTip(personality, profile, streak.train, date.dayOfYear), style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
                }
            }
        }
    }

    if (showLog) QuickLogSheet(onDismiss = { showLog = false }, onOpenFull = { showLog = false; nav.navigate("log") })
    if (showCheckin) CheckinSheet(today, onDismiss = { showCheckin = false })

    crash?.let { report ->
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { CrashReporter.clear(context); crash = null },
            title = { Text("Forja se cerró la última vez") },
            text = {
                Column {
                    Text("¿Enviamos el reporte para arreglarlo? Se abrirá GitHub con el error ya escrito.")
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(note, { note = it }, label = { Text("¿Qué estabas haciendo? (opcional)") })
                }
            },
            confirmButton = { TextButton({ CrashReporter.send(context, report, note); crash = null }) { Text("Enviar reporte") } },
            dismissButton = { TextButton({ CrashReporter.clear(context); crash = null }) { Text("Ahora no") } },
        )
    }
}

private fun greeting(): String {
    val h = java.time.LocalTime.now().hour
    return when (h) { in 5..11 -> "Buen día"; in 12..19 -> "Buenas tardes"; else -> "Buenas noches" }
}

@Composable
private fun StreakHero(s: StreakState) {
    ForjaCard(background = Fx.heroBg, border = Color(0xFF3A2216), padding = androidx.compose.foundation.layout.PaddingValues(22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Flame(size = 88.dp, lit = s.train > 0)
            Spacer(Modifier.width(18.dp))
            Column {
                AnimatedContent(
                    targetState = s.train,
                    transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) },
                    label = "streak",
                ) { n -> Text("$n", style = MaterialTheme.typography.displayLarge) }
                Text(if (s.train == 1) "día seguido entrenando" else "días seguidos entrenando", style = MaterialTheme.typography.bodyLarge, color = Color(0xFFF4D9C8))
                Spacer(Modifier.height(6.dp))
                Text("Récord: ${s.bestTrain} · Escudos: ${s.shields}/2", style = MaterialTheme.typography.bodySmall, color = Fx.Blue)
            }
        }
    }
}

@Composable
private fun WeekStrip(s: StreakState) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        s.week.forEach { d ->
            val bg by animateColorAsState(
                when {
                    d.trained -> Fx.Ember
                    d.shield -> Fx.Blue
                    d.rest && !d.future -> Fx.Surface2
                    else -> Fx.Surface
                }, tween(300), label = "dot",
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(d.label, style = MaterialTheme.typography.labelSmall, color = if (d.isToday) Fx.Text else Fx.Sub)
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(bg)
                        .then(if (d.isToday) Modifier.border(2.dp, Fx.Ember, RoundedCornerShape(12.dp)) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        d.trained -> Icon(Icons.Rounded.Check, null, tint = Fx.Bg, modifier = Modifier.size(18.dp))
                        d.shield -> Icon(Icons.Rounded.Shield, null, tint = Fx.Bg, modifier = Modifier.size(16.dp))
                        d.rest -> Text("·", color = Fx.Sub)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Box(Modifier.size(5.dp).clip(CircleShape).background(if (d.ateWell) Fx.Lime else Color.Transparent))
            }
        }
    }
}

@Composable
private fun DoneCard() {
    ForjaCard(color = Fx.EmberDeep, border = Fx.Ember) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Flame(40.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("¡Entrenamiento listo!", style = MaterialTheme.typography.titleLarge)
                Text("Tu racha está a salvo hoy. Hidrátate y descansa bien.", style = MaterialTheme.typography.bodySmall, color = Fx.Soft)
            }
        }
    }
}

@Composable
private fun HabitToggle(title: String, subtitle: String, checked: Boolean, color: Color, deep: Color, onClick: () -> Unit) {
    val bg by animateColorAsState(if (checked) deep else Fx.Surface, tween(250), label = "hbg")
    val bd by animateColorAsState(if (checked) color else Fx.Line, tween(250), label = "hbd")
    val dot by animateColorAsState(if (checked) color else Fx.Surface2, tween(250), label = "hdot")
    val pop by animateFloatAsState(if (checked) 1f else 0.6f, spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = 400f), label = "pop")
    Row(
        Modifier.fillMaxWidth().pressable(onClick).clip(RoundedCornerShape(22.dp)).background(bg)
            .border(1.dp, bd, RoundedCornerShape(22.dp)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).scale(if (checked) pop else 1f).clip(CircleShape).background(dot), contentAlignment = Alignment.Center) {
            if (checked) Icon(Icons.Rounded.Check, null, tint = Fx.Bg, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        }
    }
}

@Composable
private fun WaterCard(day: DayEntry?, profile: Profile, onChange: (Int) -> Unit) {
    val goal = WellbeingRules.waterGoal(profile)
    val glasses = day?.waterGlasses ?: 0
    ForjaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.LocalDrink, null, tint = Fx.Blue)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Agua: $glasses de $goal vasos", style = MaterialTheme.typography.titleSmall)
                Text("Hidratarte mejora energía, recuperación y controla el hambre.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
            IconButton({ onChange(-1) }) { Icon(Icons.Rounded.Remove, "Quitar vaso", tint = Fx.Sub) }
            IconButton({ onChange(1) }) { Icon(Icons.Rounded.Add, "Agregar vaso", tint = Fx.Blue) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(goal) { i ->
                val c by animateColorAsState(if (i < glasses) Fx.Blue else Fx.Surface2, tween(250), label = "w")
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(c))
            }
        }
    }
}

@Composable
private fun CheckinCard(day: DayEntry?, onOpen: () -> Unit) {
    val r = WellbeingRules.readiness(day)
    if (r == null) {
        ForjaCard(border = Fx.Line, onClick = onOpen) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Spa, null, tint = Fx.Gold)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("¿Cómo llegas hoy?", style = MaterialTheme.typography.titleMedium)
                    Text("Sueño, energía, dolor y estrés cambian lo que te conviene entrenar. 20 segundos.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                }
            }
        }
    } else {
        val color = when (r) { Readiness.GO -> Fx.Lime; Readiness.EASY -> Fx.Gold; Readiness.REST -> Fx.Blue; Readiness.STOP -> Fx.Danger }
        ForjaCard(border = color.copy(alpha = 0.5f), onClick = onOpen) {
            Text(r.label, style = MaterialTheme.typography.titleLarge, color = color)
            Text(r.advice, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
            Text("Toca para actualizar tu chequeo", style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CheckinSheet(day: DayEntry?, onDismiss: () -> Unit) {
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
                OutlinedTextField(painNote, { painNote = it }, label = { Text("¿Dónde te duele?") }, modifier = Modifier.fillMaxWidth())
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
private fun QuickLogSheet(onDismiss: () -> Unit, onOpenFull: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    var type by remember { mutableStateOf(SessionType.GYM) }
    var minutes by remember { mutableFloatStateOf(45f) }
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
                scope.launch { repo.logSession(type, type.label, minutes.toInt(), effort.toInt(), ""); onDismiss() }
            }
            SecondaryButton("Registro completo (deporte, notas, historial)", Modifier.fillMaxWidth(), onClick = onOpenFull)
        }
    }
}

