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
import androidx.compose.material.icons.rounded.*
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
import com.forja.app.ui.components.CoachNote
import com.forja.app.ui.components.Group
import com.forja.app.ui.components.Hair
import com.forja.app.ui.components.LineRow
import com.forja.app.ui.theme.Rx
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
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

private fun kindColor(k: Int) = when (k) { 1 -> Fx.Ember; 2 -> Fx.Blue; 3 -> com.forja.app.ui.components.JunkPink; else -> Fx.Violet }
private fun kindIcon(k: Int) = when (k) { 1 -> Icons.Rounded.FitnessCenter; 2 -> Icons.Rounded.SportsBasketball; 3 -> Icons.Rounded.Groups; else -> Icons.Rounded.Bedtime }

private val moodNames = listOf("", "Agotado", "Bajón", "Normal", "Bien", "A tope")
private val moodColors get() = listOf(Fx.Sub, Fx.Blue, Fx.Violet, Fx.Gold, Fx.Lime, Fx.Ember)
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
    var proposal by remember { mutableStateOf<Pair<com.forja.app.data.RoutinePlan?, List<String>>?>(null) }
    var confirmNew by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    val today = remember { LocalDate.now() }
    var selected by rememberSaveable { mutableIntStateOf(today.dayOfWeek.value) }
    val daySwaps by repo.daySwaps.collectAsState(initial = -1 to emptyMap<String, String>())
    val seconds by repo.seconds.collectAsState(initial = emptyList())
    val changed by repo.planBToday.collectAsState(initial = null)
    var sheet by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) } // día, bloque, posición
    var toast by remember { mutableStateOf<String?>(null) }

    val p = plan
    if (p == null) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(top = 12.dp, bottom = 24.dp + com.forja.app.ui.theme.LocalBarSpace.current),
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
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(top = 12.dp, bottom = 24.dp + com.forja.app.ui.theme.LocalBarSpace.current),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Encabezado
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Para ${profile.allGoals.joinToString(" y ") { it.label.lowercase() }}", style = MaterialTheme.typography.bodySmall, color = Fx.Sub, maxLines = 1)
                Text("Entrenar", style = MaterialTheme.typography.headlineLarge)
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
                    onEvolve = { scope.launch { proposal = repo.proposeEvolution() } },
                )
                s.classes.forEach { c -> ClassLine(c) { nav.navigate("classes") } }
                injuries.firstOrNull()?.takeIf { s.kind == 1 }?.let { i ->
                    InfoBox("Cambié los ejercicios que exigen ${com.forja.app.domain.InjuryRules.label(i)}.", color = Fx.Gold, title = "Rutina ajustada por tu molestia")
                }
                if (s.kind == 1 && s.day != null) ExerciseTabs(if (s.date == today && daySwaps.first == s.index) applySwaps(s.day, daySwaps.second) else s.day) { block, pos -> sheet = Triple(s.index, block, pos) }
                if (s.kind == 1 && s.day != null) SecondOptions(s.day.weekday, seconds.filter { it.weekday == s.day.weekday }, s.date == today, changed?.second, { nav.navigate("exercise/$it") }) { com.forja.app.work.DeepLink.tab = 4 }
            }
        }

        // Herramientas
        Group {
            LineRow(Icons.Rounded.SportsGymnastics, "Calistenia", "Escaleras, metas, rutinas listas y guías", Fx.Violet, onClick = { nav.navigate("calistenia") }); Hair()
            LineRow(Icons.Rounded.EditNote, "Editar mi rutina", "Ejercicios, orden, series y descansos", Fx.Ember, onClick = { nav.navigate("routine_edit?day=${slot.index}") }); Hair()
            LineRow(Icons.Rounded.AutoGraph, "Evolucionar", "Reviso tus series y te propongo cambios", Fx.Lime, onClick = { scope.launch { proposal = repo.proposeEvolution() } }); Hair()
            LineRow(Icons.Rounded.MenuBook, "Ejercicios", "Buscar, guardar favoritos y ver la técnica", Fx.Sky, onClick = { nav.navigate("exercises") }); Hair()
            LineRow(Icons.Rounded.Groups, "Clases", "Horario de tu gimnasio", Fx.Pink, onClick = { nav.navigate("classes") }); Hair()
            LineRow(Icons.Rounded.Healing, "Molestias", "Marca la zona y ajusto los ejercicios", Fx.Danger, onClick = { nav.navigate("injury") }); Hair()
            LineRow(Icons.Rounded.Tune, "Tipo de rutina", "Cómo se reparte tu semana", Fx.Blue, onClick = { showSettings = true })
        }
        toast?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Fx.Lime, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }
    }

    // Detalle de un ejercicio
    sheet?.let { (di, b, pos) ->
        val d = slots.firstOrNull { it.index == di }?.day
        val shown = d?.let { if (slots.firstOrNull { it.index == di }?.date == today && daySwaps.first == di) applySwaps(it, daySwaps.second) else it }
        val pe = shown?.let { listOf(it.warmup, it.main, it.cooldown).getOrNull(b)?.getOrNull(pos) }
        val ex = pe?.let { ExerciseLibrary.get(it.exerciseId) }
        if (pe == null || ex == null) { sheet = null; return@let }
        ModalBottomSheet(onDismissRequest = { sheet = null }, containerColor = Fx.Surface) {
            val isToday = slots.firstOrNull { it.index == di }?.date == today
            ExerciseSheet(pe, ex, used = shown.let { x -> (x.warmup + x.main + x.cooldown).map { it.exerciseId }.toSet() }, canToday = isToday,
                onTechnique = { sheet = null; nav.navigate("exercise/${ex.id}") },
                onSwap = { to, always ->
                    scope.launch {
                        toast = when {
                            always && repo.swapAlways(di, ex.id, to.id) -> "Cambié ${ex.name} por ${to.name} en tu rutina."
                            isToday -> { repo.swapForToday(di, ex.id, to.id); if (always) "${ex.name} está ahí mientras te recuperas, así que lo cambié solo por hoy." else "Hoy haces ${to.name}." }
                            else -> "No pude cambiar ${ex.name}: está ahí mientras te recuperas."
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
                    InfoBox("Como estás empezando, el coach arma cuerpo completo y lo va ajustando. Cuando cambies tu nivel a intermedio podrás elegir cómo repartir los músculos.", color = Fx.Gold)
                } else {
                    SplitPicker(profile) { sp ->
                        if (sp != profile.split) scope.launch {
                            val np = profile.copy(split = sp)
                            repo.settings.saveProfile(np); repo.generateRoutine(np)
                            toast = "Listo: tu rutina ahora es ${sp.label.lowercase()}."
                        }
                    }
                }
            }
        }
    }

    proposal?.let { (next, list) ->
        AlertDialog(
            onDismissRequest = { proposal = null }, containerColor = Fx.Surface,
            title = { Text(if (next == null) "Tu rutina sigue igual" else "Cambios que te propongo") },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) { list.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) } } },
            confirmButton = { TextButton({ if (next != null) scope.launch { repo.applyPlan(next); toast = "Listo: tu rutina quedó actualizada." }; proposal = null }) { Text(if (next == null) "Entendido" else "Aplicar cambios", color = Fx.Ember) } },
            dismissButton = if (next != null) ({ TextButton({ proposal = null }) { Text("Dejar como está", color = Fx.Sub) } }) else null,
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
    val name = s.date.dayOfWeek.getDisplayName(TextStyle.FULL, esL)
    Column(Modifier.width(46.dp).pressable(onClick).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("LMXJVSD"[s.date.dayOfWeek.value - 1].toString(), style = MaterialTheme.typography.labelMedium, color = if (isToday) Fx.Ember else if (selected) Fx.Text else Fx.Sub)
        Box(Modifier.size(44.dp).clip(CircleShape).background(if (selected) Fx.Ink else if (s.done) Fx.Action else Fx.Surface), contentAlignment = Alignment.Center) {
            Icon(if (s.done) Icons.Rounded.Check else kindIcon(s.kind), "$name${if (s.done) ", hecho" else ""}", tint = if (selected) Fx.OnInk else if (s.done) Fx.OnAction else if (s.kind == 0) Fx.Sub else Fx.Text, modifier = Modifier.size(21.dp))
        }
        Box(Modifier.size(5.dp).clip(CircleShape).background(if (isToday) Fx.Action else Color.Transparent))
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
    val dayName = s.date.dayOfWeek.getDisplayName(TextStyle.FULL, esL).replaceFirstChar { it.uppercase() }
    ForjaCard { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(dayName, style = MaterialTheme.typography.labelMedium, color = c)
            if (isToday) Text("Hoy", style = MaterialTheme.typography.labelSmall, color = Fx.Bg,
                modifier = Modifier.clip(Rx.Control).background(c).padding(horizontal = 8.dp, vertical = 2.dp))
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
        else if (d != null && isPast) Text("Este día quedó sin registrar. Si lo hiciste, márcalo en Progreso, Calendario.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
    } }
}

@Composable
private fun ClassLine(c: com.forja.app.data.ClassPlan, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().pressable(onClick).clip(Rx.Control).background(Fx.Surface)
            .border(1.5.dp, com.forja.app.ui.components.JunkPink.copy(alpha = 0.45f), Rx.Control).padding(14.dp),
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
        Modifier.clip(Rx.Control).background(Fx.Surface2).padding(horizontal = 10.dp, vertical = 6.dp),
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
        Modifier.fillMaxWidth().clip(Rx.Control).background(Fx.Bg.copy(alpha = 0.55f)).padding(14.dp),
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
                    modifier = Modifier.clip(Rx.Control).background(fc.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp))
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
    Column(modifier.clip(Rx.Small).background(Fx.Surface).padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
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
        Row(Modifier.fillMaxWidth().clip(Rx.Round).background(Fx.Surface).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            blocks.forEachIndexed { i, (name, list) ->
                val on = tab == i
                Box(
                    Modifier.weight(1f).heightIn(min = 46.dp).clip(Rx.Round).background(if (on) Fx.Ink else Color.Transparent).pressable({ tab = i }),
                    contentAlignment = Alignment.Center,
                ) { Text("$name ${list.size}", style = MaterialTheme.typography.labelLarge, color = if (on) Fx.OnInk else Fx.Sub) }
            }
        }
        if (blocks[tab].second.isEmpty()) Text("Hoy no hay ejercicios en esta parte.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub, modifier = Modifier.padding(vertical = 14.dp))
        blocks[tab].second.forEachIndexed { pos, pe ->
            val ex = ExerciseLibrary.get(pe.exerciseId) ?: return@forEachIndexed
            ForjaCard(onClick = { onOpen(tab, pos) }, padding = androidx.compose.foundation.layout.PaddingValues(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    com.forja.app.ui.components.ExerciseAnim(ex.id, ex.name, Modifier.size(72.dp).clip(Rx.Control)); Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(ex.name, style = MaterialTheme.typography.titleMedium)
                        Text(ex.primary.joinToString(" y ") { it.label.lowercase() }.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                    }
                    Text(dose(pe), style = MaterialTheme.typography.titleSmall, color = Fx.Soft, modifier = Modifier.padding(horizontal = 10.dp))
                }
            }
        }
    }
}

@Composable
private fun ExerciseSheet(pe: PlannedExercise, ex: Exercise, used: Set<String>, canToday: Boolean, onTechnique: () -> Unit, onSwap: (Exercise, Boolean) -> Unit) {
    var swapping by rememberSaveable(ex.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(if (swapping) "Cambiar ${ex.name}" else ex.name, style = MaterialTheme.typography.headlineSmall)
        if (swapping) {
            SwapPicker(ex, used, canKeep = true, canToday = canToday, onDone = onSwap)
            TextButton({ swapping = false }, Modifier.align(Alignment.CenterHorizontally)) { Text("Dejar el que está", color = Fx.Sub) }
            return@Column
        }
        Text(ex.primary.joinToString(" · ") { it.label }, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        com.forja.app.ui.components.ExerciseAnim(ex.id, ex.name, Modifier.fillMaxWidth().height(200.dp).clip(Rx.Card))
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
            SecondaryButton("Cambiar", Modifier.weight(1f), icon = Icons.Rounded.SwapHoriz) { swapping = true }
            PrimaryButton("Ver técnica", Modifier.weight(1f), icon = Icons.Rounded.PlayArrow, onClick = onTechnique)
        }
    }
}

// ─────────────────────────── Entrenamiento guiado ───────────────────────────

private data class Step(val pe: PlannedExercise, val ex: Exercise, val block: String, val key: String)

private enum class Phase { WORK, REST, DONE }

@Composable
fun WorkoutScreen(dayIndex: Int, adaptation: com.forja.app.domain.Adaptation = com.forja.app.domain.Adaptation.NORMAL, onExercise: (String) -> Unit = {}, onNoMachines: () -> Unit = {}, onExit: () -> Unit) {
    val repo = LocalRepo.current
    val plan by repo.activeRoutine.collectAsState(initial = null)
    val profile by repo.profile.collectAsState(initial = null)
    val injuries by repo.activeInjuries.collectAsState(initial = null)
    // Si hoy elegiste hacerla en casa, se usa esa versión (ya viene ajustada por lesiones y clases).
    val planB by remember { repo.planBToday.map { it ?: noPlanB } }.collectAsState(initial = null)
    var guided by rememberSaveable { mutableStateOf(false) }
    val daySwaps by repo.daySwaps.collectAsState(initial = null)
    val home = planB?.takeIf { it.kind == com.forja.app.domain.PlanB.HOME && it.index == dayIndex }?.home
    // -1: la rutina que te compartieron hoy. -2: una suelta que elegiste en Calistenia.
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.forja.app.ForjaApp
    val shared by app.social.duo.collectAsState(initial = null)
    val free by repo.freeDay.collectAsState(initial = null)
    val raw = home ?: if (dayIndex == com.forja.app.data.ForjaRepository.FREE) free else if (dayIndex < 0) shared?.plan else plan?.days?.getOrNull(dayIndex); val prof = profile; val hurt = injuries
    if (raw == null || prof == null || hurt == null || planB == null || daySwaps == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Cargando…", color = Fx.Sub) }
        return
    }
    val day = remember(raw, prof.classPlans, hurt, adaptation, home, daySwaps) {
        val d = if (home != null) home else com.forja.app.domain.DayResolver.adjust(raw, prof.classesOn(repo.today()), hurt, prof)
        com.forja.app.domain.MoodRules.apply(d, adaptation).let { x -> if (daySwaps!!.first == dayIndex) applySwaps(x, daySwaps!!.second) else x }
    }
    val state by repo.workout.collectAsState(initial = null)
    if (guided && (day.warmup + day.main + day.cooldown).isNotEmpty()) GuidedWorkout(sessionDay(day, state), onList = { guided = false }, onExit)
    else {
        // El plan en casa solo existe para el día de hoy.
        var todayIndex by remember { mutableIntStateOf(-1) }
        LaunchedEffect(Unit) { todayIndex = repo.resolvedToday().index }
        ChecklistWorkout(day, dayIndex, adaptation.name, onGuided = { guided = true }, onExercise = onExercise, onExit = onExit,
            onNoMachines = if (home == null && dayIndex >= 0 && todayIndex == dayIndex) onNoMachines else null)
    }
}

private val noPlanB = com.forja.app.domain.PlanB(day = -1, kind = "")

/** Un ejercicio a la vez, con sus pasos. Guarda las mismas series que la lista: se puede cambiar de vista sin perder nada. */
@Composable
private fun GuidedWorkout(day: RoutineDay, onList: () -> Unit, onExit: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val steps = remember(day) {
        (day.warmup.map { it to "Calentar" } + day.main.map { it to "Principal" } + day.cooldown.map { it to "Calma" })
            .mapNotNull { (pe, b) -> ExerciseLibrary.get(pe.exerciseId)?.let { Step(pe, it, b, (when (b) { "Calentar" -> "cal:"; "Calma" -> "cool:"; else -> "" }) + it.id) } }
    }
    val ws by repo.workout.collectAsState(initial = null)
    var index by remember { mutableIntStateOf(-1) }
    var set by remember { mutableIntStateOf(1) }
    var phase by remember { mutableStateOf(Phase.WORK) }
    var restUntil by remember { mutableStateOf(0L) }
    val weights = remember { androidx.compose.runtime.mutableStateMapOf<String, Float>() }
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    LaunchedEffect(steps) {
        if (index >= 0) return@LaunchedEffect
        val done = repo.setsToday().groupBy { it.exerciseId }
        steps.forEach { s -> (done[s.key]?.maxByOrNull { it.setIndex }?.weight ?: repo.lastSets(s.key).maxOfOrNull { it.weight })?.let { weights[s.key] = it } }
        val i = steps.indexOfFirst { (done[it.key]?.size ?: 0) < it.pe.sets }
        if (i < 0) { index = steps.lastIndex; phase = Phase.DONE } else { index = i; set = (done[steps[i].key]?.size ?: 0) + 1 }
    }
    val exit = { com.forja.app.work.RestNotice.cancel(context); onExit() }
    var leaving by remember { mutableStateOf(false) }
    val leave: () -> Unit = { scope.launch { if (repo.setsToday().isNotEmpty() && repo.workout.first() != null && repo.sessionsBetween(repo.today(), repo.today()).none { it.type == com.forja.app.data.SessionType.ROUTINE.name }) leaving = true else exit() } }
    BackHandler { leave() }
    if (leaving) LeaveSheet({ leaving = false }, { leaving = false; exit() }) {
        leaving = false; (context.applicationContext as com.forja.app.ForjaApp).appScope.launch { repo.cancelWorkout(steps.map { it.key }) }; exit()
    }
    if (index < 0) { Box(Modifier.fillMaxSize().background(Fx.Bg)); return }

    fun advance(skipRest: Boolean) {
        val s = steps[index]
        if (set < s.pe.sets) {
            if (s.pe.restSeconds >= 5 && !skipRest) { restUntil = System.currentTimeMillis() + s.pe.restSeconds * 1000L; phase = Phase.REST; com.forja.app.work.RestNotice.show(context, restUntil) } else set++
        } else if (index < steps.lastIndex) { index++; set = 1; phase = Phase.WORK } else phase = Phase.DONE
    }
    fun done() {
        val s = steps[index]; val n = set - 1
        scope.launch { repo.markSet(s.key, n, if (usesWeight(s.ex)) weights[s.key] ?: 0f else 0f, if (s.pe.seconds > 0) s.pe.seconds else s.pe.reps) }
        advance(false)
    }

    Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ leave() }) { Icon(Icons.Rounded.Close, "Salir y guardar", tint = Fx.Text) }
            Text(day.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), maxLines = 1)
            TextButton(onList) { Text("Ver lista", style = MaterialTheme.typography.labelLarge, color = Fx.Ember) }
        }
        val progress by animateFloatAsState(if (phase == Phase.DONE) 1f else index / steps.size.toFloat(), tween(400), label = "wp")
        Box(Modifier.fillMaxWidth().height(5.dp).background(Fx.Surface2)) { Box(Modifier.fillMaxWidth(progress).height(5.dp).background(Fx.Ring)) }
        AnimatedContent(
            targetState = Triple(index, phase, if (phase == Phase.DONE) 0 else set),
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "workout", modifier = Modifier.weight(1f),
        ) { (i, ph, st) ->
            when (ph) {
                Phase.DONE -> FinishView(day, ((ws?.elapsedMs() ?: 0L) / 60000L).toInt().coerceAtLeast(1), { e -> com.forja.app.domain.Insights.afterWorkout(steps.size, steps.size, 0, 0, e) }) { minutes, effort, notes, feel ->
                    scope.launch { repo.finishRoutine(day.title, minutes, effort, notes, feel); exit() }
                }
                Phase.REST -> RestView(restUntil, steps[i].pe.restSeconds, "${steps[i].ex.name}, serie ${st + 1} de ${steps[i].pe.sets}", { restUntil += 15_000; com.forja.app.work.RestNotice.show(context, restUntil) }) {
                    com.forja.app.work.RestNotice.cancel(context); set = st + 1; phase = Phase.WORK
                }
                Phase.WORK -> WorkView(steps[i], st, "${i + 1} de ${steps.size}", weights[steps[i].key] ?: 0f, { weights[steps[i].key] = it }, onSkip = { if (index < steps.lastIndex) { index++; set = 1 } else phase = Phase.DONE }, onDone = { done() })
            }
        }
    }
}

@Composable
private fun WorkView(step: Step, set: Int, place: String, weight: Float, onWeight: (Float) -> Unit, onSkip: () -> Unit, onDone: () -> Unit) {
    var showHow by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Ejercicio $place", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
            Text(step.ex.name, style = MaterialTheme.typography.displayMedium)
            Text(if (step.pe.sets > 1) "Serie $set de ${step.pe.sets}" else "Una sola vez", style = MaterialTheme.typography.titleLarge, color = Fx.Soft)
            if (step.pe.note.isNotBlank()) Text(step.pe.note, style = MaterialTheme.typography.bodyLarge, color = Fx.Gold)
            com.forja.app.ui.components.ExerciseAnim(step.ex.id, step.ex.name, Modifier.fillMaxWidth().height(240.dp).clip(Rx.Card))
            if (step.pe.seconds > 0) TimerBlock(step.pe.seconds, "${step.key}$set", onDone)
            else ForjaCard {
                Text("${step.pe.reps}", style = MaterialTheme.typography.displayLarge, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                Text("repeticiones", style = MaterialTheme.typography.bodyLarge, color = Fx.Sub, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                if (usesWeight(step.ex)) { Text("Peso (kg)", style = MaterialTheme.typography.labelMedium, color = Fx.Sub, modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp), textAlign = TextAlign.Center); WeightField(weight, com.forja.app.domain.Progression.step(step.ex), Modifier.fillMaxWidth(), onWeight) }
            }
            SecondaryButton(if (showHow) "Ocultar los pasos" else "¿Cómo se hace?", Modifier.fillMaxWidth()) { showHow = !showHow }
            AnimatedVisibility(showHow, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    step.ex.steps.forEachIndexed { n, s -> Text("${n + 1}. $s", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft) }
                    InfoBox(step.ex.safety, color = Fx.Gold, title = "Cuidado"); InfoBox(step.ex.easier, color = Fx.Lime, title = "Si te cuesta")
                    BodyMap(step.ex.primary, step.ex.secondary, Modifier.fillMaxWidth().padding(horizontal = 40.dp), showLegend = false)
                }
            }
        }
        Column(Modifier.fillMaxWidth().background(Fx.Surface).padding(horizontal = 16.dp, vertical = 10.dp)) {
            PrimaryButton(if (step.pe.seconds > 0) "Terminé" else "Serie lista", Modifier.fillMaxWidth(), icon = Icons.Rounded.Check, onClick = onDone)
            Text("Saltar este ejercicio", style = MaterialTheme.typography.labelLarge, color = Fx.Sub, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().pressable(onSkip).padding(vertical = 12.dp))
        }
    }
}

/** Cuenta desde una hora fija: si el teléfono se bloquea, el tiempo sigue siendo el real. */
@Composable
private fun TimerBlock(total: Int, id: String, onDone: () -> Unit) {
    var left by remember(id) { mutableIntStateOf(total) }
    var running by remember(id) { mutableStateOf(false) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(running, id) {
        if (!running) return@LaunchedEffect
        val end = System.currentTimeMillis() + left * 1000L
        while (left > 0) { delay(200); left = ((end - System.currentTimeMillis() + 999) / 1000).toInt().coerceAtLeast(0) }
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        running = false; onDone()
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ProgressRing(progress = 1f - left / total.toFloat(), size = 200.dp) { Text(formatTime(left), style = MaterialTheme.typography.displayMedium) }
        SecondaryButton(if (running) "Pausar" else if (left < total) "Seguir" else "Empezar el tiempo", Modifier.fillMaxWidth(), icon = if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow) { running = !running }
    }
}

fun formatTime(s: Int): String = if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)

@Composable
private fun RestView(until: Long, total: Int, nextLabel: String, onMore: () -> Unit, onNext: () -> Unit) {
    var left by remember(until) { mutableIntStateOf(((until - System.currentTimeMillis() + 999) / 1000).toInt()) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(until) {
        while (left > 0) { delay(200); left = ((until - System.currentTimeMillis() + 999) / 1000).toInt() }
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); onNext()
    }
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        com.forja.app.ui.components.Pudo(com.forja.app.domain.PudoMood.STRONG, Modifier.size(150.dp), moving = true)
        Text("Descansa", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(14.dp))
        ProgressRing(progress = left / total.coerceAtLeast(1).toFloat(), size = 230.dp) { Text(formatTime(left.coerceAtLeast(0)), style = MaterialTheme.typography.displayLarge) }
        Spacer(Modifier.height(20.dp))
        Text("Sigue: $nextLabel", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        PrimaryButton("Saltar descanso", Modifier.fillMaxWidth(), onClick = onNext)
        Spacer(Modifier.height(10.dp))
        SecondaryButton("15 segundos más", Modifier.fillMaxWidth(), onClick = onMore)
    }
}

@Composable
internal fun FinishView(day: RoutineDay, minutes: Int, reading: (Int) -> String, extra: @Composable () -> Unit = {}, onSave: (minutes: Int, effort: Int, notes: String, feel: List<String>) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(10.dp))
        com.forja.app.ui.components.Pudo(com.forja.app.domain.PudoMood.PROUD, Modifier.size(208.dp), moving = true)
        Text("Sesión terminada", style = MaterialTheme.typography.headlineMedium)
        Text("${day.title}, $minutes ${if (minutes == 1) "minuto" else "minutos"}", style = MaterialTheme.typography.titleMedium, color = Fx.Sub)
        CoachNote("Tu coach", reading(7))
        extra()
        // Cómo te fue se pregunta en la ventana que aparece al guardar.
        PrimaryButton("Guardar sesión", Modifier.fillMaxWidth()) { onSave(minutes, 7, "", emptyList()) }
    }
}
