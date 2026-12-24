@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.forja.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.forja.app.LocalRepo
import com.forja.app.data.Exercise
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.PlannedExercise
import com.forja.app.data.Profile
import com.forja.app.data.RoutineDay
import com.forja.app.data.SessionType
import com.forja.app.ui.components.BodyMap
import com.forja.app.ui.components.Flame
import com.forja.app.ui.components.ForjaCard
import com.forja.app.ui.components.InfoBox
import com.forja.app.ui.components.PrimaryButton
import com.forja.app.ui.components.ProgressRing
import com.forja.app.ui.components.SecondaryButton
import com.forja.app.ui.components.SectionTitle
import com.forja.app.ui.components.Tag
import com.forja.app.ui.theme.Fx
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import com.forja.app.data.DayEntry
import com.forja.app.data.SessionEntry
import com.forja.app.ui.components.pressable
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

private val esL = Locale("es", "CL")

fun dose(pe: PlannedExercise): String = when {
    pe.seconds >= 120 -> "${pe.seconds / 60} min"
    pe.seconds > 0 -> if (pe.sets > 1) "${pe.sets} × ${pe.seconds} s" else "${pe.seconds} s"
    else -> "${pe.sets} × ${pe.reps}"
}

// ─────────────────────────── Pantalla Rutina ───────────────────────────

private data class WeekSlot(
    val date: LocalDate,
    val index: Int,            // índice del día en el plan, -1 = descanso
    val day: RoutineDay?,
    val entry: DayEntry?,
    val moved: Boolean,
    val classes: List<com.forja.app.data.ClassPlan> = emptyList(),
) {
    // 0 descanso · 1 gym · 2 deporte · 3 clase
    val kind: Int get() = when { day == null -> if (classes.isNotEmpty()) 3 else 0; day.sport != null -> 2; else -> 1 }
    val done: Boolean get() = entry?.trained == true
}

private fun kindColor(k: Int) = when (k) { 1 -> Fx.Ember; 2 -> Fx.Blue; 3 -> com.forja.app.ui.components.JunkPink; else -> Fx.Lime }
private fun kindIcon(k: Int) = when (k) { 1 -> Icons.Rounded.FitnessCenter; 2 -> Icons.Rounded.SportsBasketball; 3 -> Icons.Rounded.Groups; else -> Icons.Rounded.Bedtime }

private val moodNames = listOf("", "Agotado", "Bajón", "Normal", "Bien", "A tope")
private val moodColors = listOf(Fx.Sub, Fx.Blue, Color(0xFFB78CFF), Fx.Gold, Fx.Lime, Fx.Ember)
val feelOptions = listOf("Con energía", "Normal", "Cansado", "Con molestias", "Me faltó tiempo", "Récord personal")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutineScreen(nav: NavController) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val plan by repo.activeRoutine.collectAsState(initial = null)
    val profile by repo.profile.collectAsState(initial = Profile())
    val weekEntries by repo.weekFlow().collectAsState(initial = emptyList())
    val sessions by repo.sessions.collectAsState(initial = emptyList())
    val injuries by repo.activeInjuries.collectAsState(initial = emptyList())
    var busy by remember { mutableStateOf(false) }
    var reasons by remember { mutableStateOf<List<String>?>(null) }
    var confirmNew by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    val today = remember { LocalDate.now() }
    var selected by rememberSaveable { mutableIntStateOf(today.dayOfWeek.value) }
    var sheet by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) } // día, bloque, posición
    var toast by remember { mutableStateOf<String?>(null) }

    val p = plan
    if (p == null) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Tu plan a medida", style = MaterialTheme.typography.headlineLarge)
            ForjaCard {
                Text("Con lo que me contaste:", style = MaterialTheme.typography.titleSmall, color = Fx.Gold)
                Spacer(Modifier.height(6.dp))
                Text("• Objetivos: ${profile.allGoals.joinToString { it.label }}\n• Nivel: ${profile.level.label}\n• ${profile.daysPerWeek} días por semana, ~${profile.minutesPerSession} min",
                    style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
            }
            PrimaryButton(if (busy) "Forjando tu rutina…" else "Generar mi rutina", Modifier.fillMaxWidth(), enabled = !busy) {
                busy = true; scope.launch { repo.generateRoutine(); busy = false }
            }
            SecondaryButton("Cambiar mis datos u objetivo", Modifier.fillMaxWidth()) { nav.navigate("profile") }
        }
        return
    }

    val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
    val slots = (1..7).map { wd ->
        val date = monday.plusDays((wd - 1).toLong())
        val e = weekEntries.firstOrNull { it.epochDay == date.toEpochDay() }
        val r = com.forja.app.domain.DayResolver.resolve(p, profile, e, date, injuries)
        WeekSlot(date, r.index, r.day, e, moved = e?.swappedRest == true || e?.swappedTraining == true, classes = r.classes)
    }
    val planned = slots.count { it.kind != 0 }
    val doneCount = slots.count { it.kind != 0 && it.done }
    val slot = slots[selected - 1]

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Encabezado
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Semana ${p.week} · ${profile.allGoals.joinToString(" + ") { it.label }}", style = MaterialTheme.typography.bodySmall, color = Fx.Sub, maxLines = 1)
                Text("Tu rutina", style = MaterialTheme.typography.headlineLarge)
            }
            ProgressRing(if (planned == 0) 0f else doneCount / planned.toFloat(), 60.dp, stroke = 6.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$doneCount/$planned", style = MaterialTheme.typography.titleSmall)
                    Text("semana", style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
                }
            }
        }

        // Semana
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            slots.forEachIndexed { i, s -> WeekChip(s, i + 1 == selected, s.date == today) { selected = i + 1 } }
        }

        AnimatedContent(selected, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(120)) }, label = "day") { sel ->
            val s = slots[sel - 1]
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                DayHero(s, isToday = s.date == today, isPast = s.date.isBefore(today),
                    summary = sessions.filter { it.epochDay == s.date.toEpochDay() },
                    allSessions = sessions, profile = profile,
                    onStart = {
                        val d = s.day ?: return@DayHero
                        if (d.sport != null) scope.launch {
                            repo.logSession(SessionType.SPORT_TEAM, d.sport.label, d.estimatedMinutes, 6, "")
                            toast = "¡${d.sport.label} registrado! Tu racha sigue viva."
                        } else {
                            val adapt = s.entry?.adaptation?.takeIf { it.isNotBlank() && s.date == today } ?: "NORMAL"
                            nav.navigate("workout/${s.index}?adapt=$adapt")
                        }
                    },
                    onEvolve = { scope.launch { reasons = repo.evolveRoutine() } },
                )
                s.classes.forEach { c -> ClassLine(c) { nav.navigate("classes") } }
                injuries.firstOrNull()?.takeIf { s.kind == 1 }?.let { i ->
                    InfoBox("Cambié los ejercicios que exigen ${com.forja.app.domain.InjuryRules.label(i)}.", color = Fx.Gold, title = "Rutina ajustada por tu lesión")
                }
                if (s.kind == 1 && s.day != null) ExerciseTabs(s.day) { block, pos -> sheet = Triple(s.index, block, pos) }
            }
        }

        // Un consejo del coach
        val advice = remember(profile) { com.forja.app.domain.Coaching.advise(profile) }
        val tip = advice.firstOrNull { it.addDay != null } ?: advice.firstOrNull { it.important }
        tip?.let { a ->
            com.forja.app.ui.components.AdviceCard(a) { day ->
                scope.launch {
                    val np = com.forja.app.domain.Coaching.withExtraDay(profile, day)
                    repo.settings.saveProfile(np); repo.generateRoutine(np)
                    toast = "Listo: sumé un día a tu semana."
                }
            }
        }

        // Herramientas
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ToolTile("Clases", Icons.Rounded.Groups, com.forja.app.ui.components.JunkPink, Modifier.weight(1f)) { nav.navigate("classes") }
            ToolTile("Mis marcas", Icons.Rounded.EmojiEvents, Fx.Gold, Modifier.weight(1f)) { nav.navigate("records") }
            ToolTile("Lesiones", Icons.Rounded.Healing, Fx.Danger, Modifier.weight(1f)) { nav.navigate("injury") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ToolTile("Ejercicios", Icons.Rounded.MenuBook, Fx.Blue, Modifier.weight(1f)) { nav.navigate("exercises") }
            ToolTile("Evolucionar", Icons.Rounded.AutoGraph, Fx.Lime, Modifier.weight(1f)) { scope.launch { reasons = repo.evolveRoutine() } }
            ToolTile("Ajustes", Icons.Rounded.Tune, Fx.Gold, Modifier.weight(1f)) { showSettings = true }
        }
        toast?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Fx.Lime, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }
    }

    // Detalle de un ejercicio
    sheet?.let { (di, b, pos) ->
        val d = slots.firstOrNull { it.index == di }?.day
        val pe = d?.let { listOf(it.warmup, it.main, it.cooldown).getOrNull(b)?.getOrNull(pos) }
        val ex = pe?.let { ExerciseLibrary.get(it.exerciseId) }
        if (pe == null || ex == null) { sheet = null; return@let }
        ModalBottomSheet(onDismissRequest = { sheet = null }, containerColor = Fx.Surface) {
            ExerciseSheet(pe, ex,
                onTechnique = { sheet = null; nav.navigate("exercise/${ex.id}") },
                onSwap = {
                    scope.launch {
                        // La posición real en el plan: lo que ves puede estar ajustado por una clase o una lesión.
                        val at = p.days.getOrNull(di)?.let { listOf(it.warmup, it.main, it.cooldown)[b].indexOfFirst { x -> x.exerciseId == ex.id } } ?: -1
                        val name = if (at >= 0) repo.swapExercise(di, b, at) else null
                        toast = when {
                            at < 0 -> "${ex.name} está ahí mientras te recuperas. Vuelve solo al original."
                            name != null -> "Cambié ${ex.name} por $name."
                            else -> "No encontré otro ejercicio parecido con tu equipamiento."
                        }
                        sheet = null
                    }
                })
        }
    }

    if (showSettings) {
        ModalBottomSheet(onDismissRequest = { showSettings = false }, containerColor = Fx.Surface) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Ajustes de tu rutina", style = MaterialTheme.typography.headlineSmall)
                SecondaryButton("Cambiar mis datos u objetivo", Modifier.fillMaxWidth(), icon = Icons.Rounded.Person) { showSettings = false; nav.navigate("profile") }
                SecondaryButton("Crear una rutina nueva", Modifier.fillMaxWidth(), icon = Icons.Rounded.Refresh) { showSettings = false; confirmNew = true }
                Text("Tipo de rutina", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 6.dp))
                if (profile.level == com.forja.app.data.Level.BEGINNER) {
                    InfoBox("Como vas partiendo, el coach arma cuerpo completo y lo va ajustando. Cuando cambies tu nivel a intermedio podrás elegir cómo repartir los músculos.", color = Fx.Gold)
                } else {
                    SplitPicker(profile) { sp ->
                        if (sp != profile.split) scope.launch {
                            val np = profile.copy(split = sp)
                            repo.settings.saveProfile(np); repo.generateRoutine(np)
                            toast = "Listo: tu rutina ahora es ${sp.label.lowercase()}."
                        }
                    }
                }
                if (p.summary.isNotBlank()) InfoBox(p.summary, color = Fx.Lime, title = "Cómo funciona tu plan")
                val others = com.forja.app.domain.Coaching.advise(profile)
                others.forEach { com.forja.app.ui.components.AdviceCard(it) }
                if (p.notes.isNotEmpty()) Text("Cuidados", style = MaterialTheme.typography.titleSmall, color = Fx.Sub)
                p.notes.forEach { n -> InfoBox(n, color = if (n.startsWith("Siempre")) Fx.Danger else Fx.Blue) }
            }
        }
    }

    reasons?.let { list ->
        AlertDialog(
            onDismissRequest = { reasons = null },
            title = { Text("Evolución de tu rutina") },
            text = { Text(list.joinToString("\n\n")) },
            confirmButton = { TextButton({ reasons = null }) { Text("Entendido") } },
        )
    }
    if (confirmNew) {
        AlertDialog(
            onDismissRequest = { confirmNew = false },
            title = { Text("¿Crear una rutina nueva?") },
            text = { Text("Se arma desde cero con tus datos actuales. La rutina actual y su progreso se reemplazan.") },
            confirmButton = { TextButton({ confirmNew = false; scope.launch { repo.generateRoutine() } }) { Text("Crear nueva") } },
            dismissButton = { TextButton({ confirmNew = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun WeekChip(s: WeekSlot, selected: Boolean, isToday: Boolean, onClick: () -> Unit) {
    val c = kindColor(s.kind)
    val letter = "LMXJVSD"[s.date.dayOfWeek.value - 1].toString()
    Column(
        Modifier.width(44.dp).heightIn(min = 72.dp).pressable(onClick).clip(RoundedCornerShape(16.dp))
            .background(if (selected) c.copy(alpha = 0.14f) else Fx.Surface)
            .border(1.5.dp, if (selected) c else Fx.Line, RoundedCornerShape(16.dp)).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(letter, style = MaterialTheme.typography.labelMedium, color = if (isToday) Fx.Ember else if (selected) Fx.Text else Fx.Sub)
        Box(Modifier.size(26.dp).clip(CircleShape).background(if (s.done) Fx.Lime else c.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(if (s.done) Icons.Rounded.Check else kindIcon(s.kind), null, tint = if (s.done) Fx.Bg else c, modifier = Modifier.size(16.dp))
        }
        Box(Modifier.size(5.dp).clip(CircleShape).background(if (isToday) Fx.Ember else Color.Transparent))
    }
}

@Composable
private fun DayHero(
    s: WeekSlot, isToday: Boolean, isPast: Boolean, summary: List<SessionEntry>, allSessions: List<SessionEntry>,
    profile: Profile, onStart: () -> Unit, onEvolve: () -> Unit,
) {
    val c = kindColor(s.kind)
    val d = s.day
    var why by remember { mutableStateOf(false) }
    val dayName = s.date.dayOfWeek.getDisplayName(TextStyle.FULL, esL).uppercase(esL)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
            .background(Brush.verticalGradient(listOf(c.copy(alpha = 0.18f), Fx.Surface)))
            .border(1.5.dp, c.copy(alpha = 0.35f), RoundedCornerShape(26.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(dayName, style = MaterialTheme.typography.labelMedium, color = c)
            if (isToday) Text("HOY", style = MaterialTheme.typography.labelSmall, color = Fx.Bg,
                modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(c).padding(horizontal = 8.dp, vertical = 2.dp))
            if (s.moved) Tag("Cambiado", Fx.Gold)
        }
        Text(when { d == null && s.classes.isNotEmpty() -> s.classes.joinToString(" + ") { it.name }; d == null -> "Descanso"; d.sport != null -> d.sport.label; else -> d.title }, style = MaterialTheme.typography.headlineMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                d == null && s.classes.isNotEmpty() -> { HeroChip(Icons.Rounded.Groups, "Clase", c); HeroChip(Icons.Rounded.Schedule, s.classes.joinToString(" y ") { it.time }, c) }
                d == null -> HeroChip(Icons.Rounded.DirectionsWalk, "Caminata o movilidad opcional", c)
                d.sport != null -> { HeroChip(Icons.Rounded.SportsBasketball, "Tu deporte", c); HeroChip(Icons.Rounded.Schedule, "~${d.estimatedMinutes} min", c) }
                else -> {
                    HeroChip(Icons.Rounded.GpsFixed, d.focus, c)
                    HeroChip(Icons.Rounded.Schedule, "~${d.estimatedMinutes} min", c)
                    HeroChip(Icons.Rounded.FormatListBulleted, "${d.warmup.size + d.main.size + d.cooldown.size} ejercicios", c)
                }
            }
        }
        val whyText = d?.why?.takeIf { it.isNotBlank() } ?: if (d == null && s.classes.isEmpty()) "El músculo crece mientras descansas. Una caminata suave de 20 minutos ayuda a recuperarte, y los días de descanso no rompen tu racha." else ""
        if (whyText.isNotBlank()) {
            Row(Modifier.pressable({ why = !why }).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Info, null, tint = c, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                Text(if (why) "Ocultar" else if (d == null) "¿Por qué descansar?" else "¿Por qué este día?", style = MaterialTheme.typography.titleSmall, color = c)
            }
            AnimatedVisibility(why, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Text(whyText, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
            }
        }
        if (s.done) DoneSummary(s, summary, allSessions, profile, onEvolve)
        else if (d != null && !isPast) PrimaryButton(
            when { d.sport != null -> if (isToday) "Marcar que jugué" else "Jugaré este día"; isToday -> "Empezar ahora"; else -> "Hacerlo hoy" },
            Modifier.fillMaxWidth(), enabled = d.sport == null || isToday,
            icon = if (d.sport != null) Icons.Rounded.Check else Icons.Rounded.PlayArrow, onClick = onStart,
        )
        else if (d != null && isPast) Text("Este día quedó sin registrar. Si lo hiciste, márcalo en Más → Tu registro.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
    }
}

@Composable
private fun ClassLine(c: com.forja.app.data.ClassPlan, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().pressable(onClick).clip(RoundedCornerShape(18.dp)).background(Fx.Surface)
            .border(1.5.dp, com.forja.app.ui.components.JunkPink.copy(alpha = 0.45f), RoundedCornerShape(18.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Groups, null, tint = com.forja.app.ui.components.JunkPink); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("${c.time} · ${c.name}", style = MaterialTheme.typography.titleSmall)
            Text(com.forja.app.data.GymClasses.get(c.name).focus, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = Fx.Sub)
    }
}

@Composable
private fun HeroChip(icon: ImageVector, text: String, c: Color) {
    Row(
        Modifier.clip(RoundedCornerShape(999.dp)).background(Fx.Bg.copy(alpha = 0.55f)).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = c, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(5.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = Fx.Soft)
    }
}

@Composable
private fun DoneSummary(s: WeekSlot, today: List<SessionEntry>, all: List<SessionEntry>, profile: Profile, onEvolve: () -> Unit) {
    var chart by remember { mutableStateOf(false) }
    val minutes = today.sumOf { it.minutes }
    val effort = if (today.isEmpty()) 0 else today.map { it.effort }.average().roundToInt()
    val mood = s.entry?.mood ?: 0
    val feel = today.flatMap { it.feel.split(",") }.map { it.trim() }.filter { it.isNotBlank() }.distinct()
    val note = today.map { it.notes.trim() }.firstOrNull { it.isNotBlank() }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Fx.Bg.copy(alpha = 0.55f)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(Fx.Lime), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, null, tint = Fx.Bg, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text("Forjado", style = MaterialTheme.typography.titleMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatBox(if (minutes > 0) "$minutes min" else "—", "duración", Fx.Gold, Modifier.weight(1f))
            StatBox(if (effort > 0) "$effort/10" else "—", "esfuerzo", Fx.Ember, Modifier.weight(1f))
            StatBox(if (mood in 1..5) moodNames[mood] else "—", "ánimo", moodColors[mood.coerceIn(0, 5)], Modifier.weight(1f))
        }
        if (feel.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            feel.forEach { f ->
                val fc = when (f) { "Con energía", "Récord personal" -> Fx.Lime; "Cansado", "Con molestias" -> Fx.Gold; else -> Fx.Blue }
                Text(f, style = MaterialTheme.typography.labelMedium, color = fc,
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(fc.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp))
            }
        }
        note?.let { Text("“$it”", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft, fontStyle = FontStyle.Italic) }
        Row(Modifier.pressable({ chart = !chart }).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.BarChart, null, tint = Fx.Gold, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
            Text(if (chart) "Ocultar avance" else "Ver mi avance hacia la meta", style = MaterialTheme.typography.titleSmall, color = Fx.Gold)
        }
        AnimatedVisibility(chart, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            ProgressChart(all, profile, onEvolve)
        }
    }
}

@Composable
private fun StatBox(value: String, label: String, c: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Fx.Surface).padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = c, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
    }
}

/** Minutos activos por semana (últimas 6) contra la meta, y una lectura corta de cómo vas. */
@Composable
private fun ProgressChart(sessions: List<SessionEntry>, profile: Profile, onEvolve: () -> Unit) {
    val today = LocalDate.now()
    val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
    val weeks = (5 downTo 0).map { k ->
        val from = monday.minusWeeks(k.toLong()).toEpochDay(); val to = from + 6
        sessions.filter { it.epochDay in from..to }
    }
    val mins = weeks.map { w -> w.sumOf { it.minutes } }
    val meta = maxOf(150, profile.activeDays.size.coerceAtLeast(profile.daysPerWeek) * profile.minutesPerSession * 3 / 4)
    val top = maxOf(meta * 1.3f, (mins.maxOrNull() ?: 0).toFloat())
    var overStreak = 0
    for (m in mins.dropLast(1).reversed()) { if (m >= meta) overStreak++ else break }
    val recent = weeks.takeLast(2).flatten().map { it.effort }
    val before = weeks.dropLast(2).takeLast(2).flatten().map { it.effort }
    val goal = profile.allGoals.firstOrNull()?.label?.lowercase(esL) ?: "tu meta"
    val reading = buildString {
        when {
            mins.last() >= meta -> append("¡Esta semana ya cumpliste la meta! ")
            else -> append("Esta semana te faltan ${meta - mins.last()} min para la meta. ")
        }
        if (overStreak >= 2) append("Llevas $overStreak semanas seguidas sobre la meta, así se avanza en $goal. ")
        if (recent.isNotEmpty() && before.isNotEmpty()) {
            val r = recent.average(); val b = before.average()
            when {
                b - r >= 1.5 -> append("Tu esfuerzo promedio bajó de ${b.roundToInt()} a ${r.roundToInt()}: tu cuerpo se adaptó, es buen momento para Evolucionar.")
                r >= 8.5 -> append("Vienes con esfuerzo muy alto (${r.roundToInt()}/10): si estás cansado, usa la versión suave un día.")
                else -> append("Tu esfuerzo está en un buen rango (${r.roundToInt()}/10).")
            }
        }
    }
    val evolveHint = recent.isNotEmpty() && before.isNotEmpty() && before.average() - recent.average() >= 1.5
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Minutos activos por semana · meta $meta min", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        Box(Modifier.fillMaxWidth().height(120.dp)) {
            Canvas(Modifier.fillMaxSize().padding(bottom = 18.dp, top = 14.dp)) {
                val n = mins.size; val gap = 10.dp.toPx(); val bw = (size.width - gap * (n - 1)) / n
                mins.forEachIndexed { i, m ->
                    val h = (m / top) * size.height
                    val col = when { i == n - 1 -> Fx.Ember; m >= meta -> Fx.Lime; else -> Fx.Line }
                    drawRoundRect(col, topLeft = Offset(i * (bw + gap), size.height - h), size = Size(bw, h.coerceAtLeast(3f)), cornerRadius = CornerRadius(8f, 8f))
                }
                val y = size.height - (meta / top) * size.height
                drawLine(Fx.Lime, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
            }
            Row(Modifier.fillMaxWidth().align(Alignment.BottomCenter), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                mins.forEachIndexed { i, m ->
                    Text(if (i == mins.lastIndex) "Esta" else "${m}", style = MaterialTheme.typography.labelSmall,
                        color = if (i == mins.lastIndex) Fx.Ember else Fx.Sub, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                }
            }
            Row(Modifier.fillMaxWidth().align(Alignment.TopCenter), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                mins.forEachIndexed { i, m -> if (i == mins.lastIndex) Text("$m", style = MaterialTheme.typography.labelSmall, color = Fx.Ember, modifier = Modifier.weight(1f), textAlign = TextAlign.Center) else Spacer(Modifier.weight(1f)) }
            }
        }
        Text(reading, style = MaterialTheme.typography.bodySmall, color = Fx.Soft)
        if (evolveHint) SecondaryButton("Evolucionar mi rutina", Modifier.fillMaxWidth(), icon = Icons.Rounded.AutoGraph, onClick = onEvolve)
    }
}

@Composable
private fun ExerciseTabs(d: RoutineDay, onOpen: (block: Int, pos: Int) -> Unit) {
    var tab by rememberSaveable(d.title) { mutableIntStateOf(1) }
    val blocks = listOf("Calentar" to d.warmup, "Principal" to d.main, "Calma" to d.cooldown)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(999.dp)).background(Fx.Surface).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            blocks.forEachIndexed { i, (name, list) ->
                val on = tab == i
                Box(
                    Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(999.dp)).background(if (on) Fx.Ember else Color.Transparent).pressable({ tab = i }),
                    contentAlignment = Alignment.Center,
                ) { Text("$name ${list.size}", style = MaterialTheme.typography.labelLarge, color = if (on) Fx.Bg else Fx.Sub) }
            }
        }
        blocks[tab].second.forEachIndexed { pos, pe ->
            val ex = ExerciseLibrary.get(pe.exerciseId) ?: return@forEachIndexed
            val c = when (tab) { 0 -> Fx.Blue; 2 -> Fx.Lime; else -> Fx.Ember }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 62.dp).pressable({ onOpen(tab, pos) }).clip(RoundedCornerShape(18.dp)).background(Fx.Surface)
                    .border(1.5.dp, Fx.Line, RoundedCornerShape(18.dp)).padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(c.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Icon(exIcon(ex), null, tint = c, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(ex.name, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                    Text(ex.primary.joinToString(" · ") { it.label }, style = MaterialTheme.typography.bodySmall, color = Fx.Sub, maxLines = 1)
                }
                Text(dose(pe), style = MaterialTheme.typography.labelLarge, color = Fx.Gold)
                Icon(Icons.Rounded.ChevronRight, null, tint = Fx.Sub, modifier = Modifier.size(20.dp))
            }
        }
    }
}

private fun exIcon(ex: Exercise): ImageVector = when (ex.kind) {
    com.forja.app.data.ExKind.CARDIO -> Icons.Rounded.DirectionsRun
    com.forja.app.data.ExKind.MOBILITY -> Icons.Rounded.SelfImprovement
    com.forja.app.data.ExKind.CORE -> Icons.Rounded.Accessibility
    else -> Icons.Rounded.FitnessCenter
}

@Composable
private fun ExerciseSheet(pe: PlannedExercise, ex: Exercise, onTechnique: () -> Unit, onSwap: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(ex.name, style = MaterialTheme.typography.headlineSmall)
        Text(ex.primary.joinToString(" · ") { it.label }, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatBox("${pe.sets}", if (pe.sets == 1) "serie" else "series", Fx.Gold, Modifier.weight(1f))
            if (pe.seconds > 0) StatBox(if (pe.seconds >= 120) "${pe.seconds / 60} min" else "${pe.seconds} s", "tiempo", Fx.Gold, Modifier.weight(1f))
            else StatBox("${pe.reps}", "reps", Fx.Gold, Modifier.weight(1f))
            StatBox(if (pe.restSeconds > 0) "${pe.restSeconds} s" else "—", "descanso", Fx.Gold, Modifier.weight(1f))
        }
        if (pe.note.isNotBlank()) Text(pe.note, style = MaterialTheme.typography.bodyMedium, color = Fx.Gold)
        val why = pe.reason.ifBlank { ex.description }
        Row { Text("Por qué  ", style = MaterialTheme.typography.titleSmall, color = Fx.Lime); Text(why, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Cambiar", Modifier.weight(1f), icon = Icons.Rounded.SwapHoriz, onClick = onSwap)
            PrimaryButton("Ver técnica", Modifier.weight(1f), icon = Icons.Rounded.PlayArrow, onClick = onTechnique)
        }
    }
}

@Composable
private fun ToolTile(name: String, icon: ImageVector, c: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.heightIn(min = 84.dp).pressable(onClick).clip(RoundedCornerShape(20.dp)).background(Fx.Surface)
            .border(1.5.dp, Fx.Line, RoundedCornerShape(20.dp)).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = c, modifier = Modifier.size(24.dp)); Spacer(Modifier.height(6.dp))
        Text(name, style = MaterialTheme.typography.labelLarge)
    }
}

// ─────────────────────────── Entrenamiento guiado ───────────────────────────

private data class Step(val pe: PlannedExercise, val ex: Exercise, val block: String)

private enum class Phase { WORK, REST, DONE }

@Composable
fun WorkoutScreen(dayIndex: Int, adaptation: com.forja.app.domain.Adaptation = com.forja.app.domain.Adaptation.NORMAL, onExit: () -> Unit) {
    val repo = LocalRepo.current
    val plan by repo.activeRoutine.collectAsState(initial = null)
    val profile by repo.profile.collectAsState(initial = null)
    val injuries by repo.activeInjuries.collectAsState(initial = null)
    var guided by rememberSaveable { mutableStateOf(false) }
    val raw = plan?.days?.getOrNull(dayIndex); val prof = profile; val hurt = injuries
    if (raw == null || prof == null || hurt == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Cargando…", color = Fx.Sub) }
        return
    }
    val day = remember(raw, prof.classPlans, hurt, adaptation) {
        val d = com.forja.app.domain.DayResolver.adjust(raw, prof.classesOn(repo.today()), hurt, prof)
        com.forja.app.domain.MoodRules.apply(d, adaptation)
    }
    if (guided && (day.warmup + day.main + day.cooldown).isNotEmpty()) GuidedWorkout(day, onExit)
    else ChecklistWorkout(day, onGuided = { guided = true }, onExit = onExit)
}

@Composable
private fun GuidedWorkout(day: RoutineDay, onExit: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val steps = remember(day) {
        (day.warmup.map { it to "Calentamiento" } + day.main.map { it to "Principal" } + day.cooldown.map { it to "Vuelta a la calma" })
            .mapNotNull { (pe, b) -> ExerciseLibrary.get(pe.exerciseId)?.let { Step(pe, it, b) } }
    }
    val startedAt = remember { System.currentTimeMillis() }
    var index by remember { mutableIntStateOf(0) }
    var set by remember { mutableIntStateOf(1) }
    var phase by remember { mutableStateOf(Phase.WORK) }
    var confirmExit by remember { mutableStateOf(false) }

    BackHandler { if (phase == Phase.DONE) onExit() else confirmExit = true }

    fun next() {
        val s = steps[index]
        if (set < s.pe.sets) {
            if (s.pe.restSeconds > 0) phase = Phase.REST else set++
        } else if (index < steps.lastIndex) {
            index++; set = 1; phase = Phase.WORK
        } else phase = Phase.DONE
    }

    Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ if (phase == Phase.DONE) onExit() else confirmExit = true }) { Icon(Icons.Rounded.Close, "Salir", tint = Fx.Text) }
            Text(day.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Text("${(index + 1).coerceAtMost(steps.size)}/${steps.size}", style = MaterialTheme.typography.labelMedium, color = Fx.Sub)
            Spacer(Modifier.width(12.dp))
        }
        val progress by animateFloatAsState(if (phase == Phase.DONE) 1f else index / steps.size.toFloat(), tween(400), label = "wp")
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Fx.Surface2)) {
            Box(Modifier.fillMaxWidth(progress).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Fx.brandH))
        }

        AnimatedContent(
            targetState = Triple(index, phase, if (phase == Phase.DONE) 0 else set),
            transitionSpec = { (slideInHorizontally(tween(320)) { it / 4 } + fadeIn(tween(320))) togetherWith (slideOutHorizontally(tween(220)) { -it / 6 } + fadeOut(tween(200))) },
            label = "workout",
            modifier = Modifier.weight(1f),
        ) { (i, ph, st) ->
            when (ph) {
                Phase.DONE -> FinishView(day, startedAt) { minutes, effort, notes, feel ->
                    scope.launch { repo.finishRoutine(day.title, minutes, effort, notes, feel); onExit() }
                }
                Phase.REST -> RestView(steps[i].pe.restSeconds, nextLabel = "${steps[i].ex.name} · serie ${st + 1} de ${steps[i].pe.sets}") {
                    set = st + 1; phase = Phase.WORK
                }
                Phase.WORK -> WorkView(steps[i], st, onDone = { next() })
            }
        }
    }

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("¿Salir del entrenamiento?") },
            text = { Text("No se guardará esta sesión. Si hiciste parte, puedes registrarla desde \"Entrené\" en Inicio.") },
            confirmButton = { TextButton({ confirmExit = false; onExit() }) { Text("Salir") } },
            dismissButton = { TextButton({ confirmExit = false }) { Text("Seguir entrenando") } },
        )
    }
}

@Composable
private fun WorkView(step: Step, set: Int, onDone: () -> Unit) {
    var showHow by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Tag(step.block, Fx.Gold)
        Text(step.ex.name, style = MaterialTheme.typography.displayMedium)
        Text(if (step.pe.sets > 1) "Serie $set de ${step.pe.sets}" else "Una sola vez", style = MaterialTheme.typography.titleMedium, color = Fx.Sub)
        if (step.pe.note.isNotBlank()) Text(step.pe.note, style = MaterialTheme.typography.bodyMedium, color = Fx.Gold)
        if (step.pe.reason.isNotBlank()) InfoBox(step.pe.reason, color = Fx.Lime, title = "Por qué está en tu rutina")

        if (step.pe.seconds > 0) {
            TimerBlock(step.pe.seconds, onDone)
        } else {
            ForjaCard(Modifier.fillMaxWidth(), color = Fx.Surface) {
                Text("${step.pe.reps}", style = MaterialTheme.typography.displayLarge, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                Text("repeticiones", style = MaterialTheme.typography.bodyLarge, color = Fx.Sub, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }
            PrimaryButton("Serie lista", Modifier.fillMaxWidth(), onClick = onDone)
        }

        BodyMap(step.ex.primary, step.ex.secondary, Modifier.fillMaxWidth().padding(horizontal = 40.dp), showLegend = false)
        SecondaryButton(if (showHow) "Ocultar instrucciones" else "¿Cómo se hace?", Modifier.fillMaxWidth()) { showHow = !showHow }
        AnimatedVisibility(showHow, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                step.ex.steps.forEachIndexed { n, s -> Text("${n + 1}. $s", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft) }
                InfoBox(step.ex.breathing, title = "Respiración")
                InfoBox(step.ex.safety, color = Fx.Gold, title = "Cuidado")
                InfoBox(step.ex.easier, color = Fx.Lime, title = "Si te cuesta")
            }
        }
    }
}

@Composable
private fun TimerBlock(total: Int, onDone: () -> Unit) {
    var left by remember(total) { mutableIntStateOf(total) }
    var running by remember(total) { mutableStateOf(false) }
    LaunchedEffect(running, left) {
        if (running && left > 0) { delay(1000); left-- }
        if (running && left == 0) { running = false; onDone() }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ProgressRing(progress = 1f - left / total.toFloat(), size = 210.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(formatTime(left), style = MaterialTheme.typography.displayMedium)
                Text(if (running) "¡Vamos!" else "Listo cuando tú", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(if (running) "Pausar" else if (left < total) "Seguir" else "Empezar", Modifier.width(180.dp),
                icon = if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow) { running = !running }
            SecondaryButton("Terminé", icon = Icons.Rounded.SkipNext) { running = false; onDone() }
        }
    }
}

fun formatTime(s: Int): String = "%d:%02d".format(s / 60, s % 60)

@Composable
private fun RestView(seconds: Int, nextLabel: String, onNext: () -> Unit) {
    var left by remember { mutableIntStateOf(seconds) }
    LaunchedEffect(left) {
        if (left > 0) { delay(1000); left-- } else onNext()
    }
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("Descanso", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(20.dp))
        ProgressRing(progress = left / seconds.toFloat(), size = 230.dp) {
            Text(formatTime(left), style = MaterialTheme.typography.displayLarge)
        }
        Spacer(Modifier.height(20.dp))
        Text("Respira profundo y toma agua.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
        Text("Sigue: $nextLabel", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("+15 s") { left += 15 }
            PrimaryButton("Saltar descanso", icon = Icons.Rounded.SkipNext, onClick = onNext)
        }
    }
}

@Composable
internal fun FinishView(day: RoutineDay, startedAt: Long, extra: @Composable () -> Unit = {}, onSave: (minutes: Int, effort: Int, notes: String, feel: List<String>) -> Unit) {
    val minutes = ((System.currentTimeMillis() - startedAt) / 60000L).toInt().coerceAtLeast(1)
    var effort by remember { mutableFloatStateOf(7f) }
    var notes by remember { mutableStateOf("") }
    var feel by remember { mutableStateOf(setOf<String>()) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(10.dp))
        Flame(120.dp)
        Text("¡Forjado!", style = MaterialTheme.typography.displayMedium)
        Text("${day.title} · $minutes min", style = MaterialTheme.typography.titleMedium, color = Fx.Sub)
        extra()
        ForjaCard(Modifier.fillMaxWidth()) {
            Text("¿Qué tan duro se sintió? ${effort.toInt()}/10", style = MaterialTheme.typography.titleSmall)
            Text(effortLabel(effort.toInt()), style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            Slider(effort, { effort = it }, valueRange = 1f..10f, steps = 8, colors = sliderColors())
            Text("Esto ayuda a que tu rutina evolucione: si todo se siente fácil, subimos; si fue durísimo, ajustamos.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        }
        ForjaCard(Modifier.fillMaxWidth()) {
            Text("¿Cómo te sentiste? (opcional)", style = MaterialTheme.typography.titleSmall)
            Text("Con esto armo tu resumen del día y tu gráfico de avance.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                feelOptions.forEach { f ->
                    val on = f in feel
                    Text(f, style = MaterialTheme.typography.labelLarge, color = if (on) Fx.Bg else Fx.Soft,
                        modifier = Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(999.dp)).background(if (on) Fx.Ember else Fx.Surface2)
                            .pressable({ feel = if (on) feel - f else feel + f }).padding(horizontal = 14.dp, vertical = 10.dp))
                }
            }
        }
        OutlinedTextField(notes, { notes = it }, label = { Text("Notas (molestias, pesos usados…)") }, modifier = Modifier.fillMaxWidth())
        PrimaryButton("Guardar y sumar a mi racha", Modifier.fillMaxWidth()) { onSave(minutes, effort.toInt(), notes, feel.toList()) }
    }
}

private fun effortLabel(e: Int) = when (e) {
    in 1..3 -> "Muy fácil: podrías haber hecho mucho más."
    in 4..6 -> "Moderado: cómodo, con algo de esfuerzo."
    in 7..8 -> "Duro: las últimas repeticiones costaron. ¡Ideal!"
    else -> "Al límite: casi no pudiste terminar."
}
