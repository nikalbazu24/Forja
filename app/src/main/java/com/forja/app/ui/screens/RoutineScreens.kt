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

@Composable
fun RoutineScreen(nav: NavController) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val plan by repo.activeRoutine.collectAsState(initial = null)
    val profile by repo.profile.collectAsState(initial = Profile())
    var busy by remember { mutableStateOf(false) }
    var reasons by remember { mutableStateOf<List<String>?>(null) }
    var confirmNew by remember { mutableStateOf(false) }
    var expanded by remember { mutableIntStateOf(-1) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        SecondaryButton("Biblioteca de ejercicios (${ExerciseLibrary.all.size})", Modifier.fillMaxWidth(), icon = Icons.Rounded.AutoGraph) { nav.navigate("exercises") }
        val p = plan
        if (p == null) {
            Text("Tu plan a medida", style = MaterialTheme.typography.headlineLarge)
            ForjaCard {
                Text("Con lo que me contaste:", style = MaterialTheme.typography.titleSmall, color = Fx.Gold)
                Spacer(Modifier.height(6.dp))
                Text("• Objetivos: ${profile.allGoals.joinToString { it.label }}\n• Nivel: ${profile.level.label}\n• ${profile.daysPerWeek} días por semana, ~${profile.minutesPerSession} min\n• Equipamiento: ${profile.equipment.joinToString { it.label }}" +
                    if (profile.conditions.isNotEmpty()) "\n• Cuidados: ${profile.conditions.joinToString { it.label }}" else "",
                    style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
            }
            PrimaryButton(if (busy) "Forjando tu rutina…" else "Generar mi rutina", Modifier.fillMaxWidth(), enabled = !busy) {
                busy = true; scope.launch { repo.generateRoutine(); busy = false }
            }
            SecondaryButton("Cambiar mis datos u objetivo", Modifier.fillMaxWidth()) { nav.navigate("profile") }
            InfoBox("Por ahora las rutinas se arman con reglas de entrenamiento probadas. Cuando conectemos la IA, podrás pedir cambios conversando con tu coach.", title = "¿Cómo se crean?")
        } else {
            Text(p.name, style = MaterialTheme.typography.headlineLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tag("Semana ${p.week}", Fx.Gold)
                Tag("${p.days.size} días", Fx.Ember)
            }
            if (p.summary.isNotBlank()) InfoBox(p.summary, color = Fx.Lime, title = "Cómo funciona tu plan")
            p.days.forEachIndexed { i, d ->
                DayCard(d, expanded == i, onToggle = { expanded = if (expanded == i) -1 else i }, onStart = { nav.navigate("workout/$i") }, onExercise = { nav.navigate("exercise/$it") })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Evolucionar", Modifier.weight(1f), icon = Icons.Rounded.AutoGraph) {
                    scope.launch { reasons = repo.evolveRoutine() }
                }
                SecondaryButton("Nueva rutina", Modifier.weight(1f), icon = Icons.Rounded.Refresh) { confirmNew = true }
            }
            val checkin by repo.dayFlow().collectAsState(initial = null)
            val advice = remember(profile, checkin) { com.forja.app.domain.Coaching.advise(profile, checkin) }
            if (advice.isNotEmpty()) SectionTitle("Consejos de tu coach")
            advice.forEach { a ->
                com.forja.app.ui.components.AdviceCard(a) { day ->
                    scope.launch {
                        reasons = repo.applyExtraDay(day)
                    }
                }
            }
            SectionTitle("Para que funcione")
            p.notes.forEach { n -> InfoBox(n, color = if (n.startsWith("Siempre")) Fx.Danger else Fx.Blue) }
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
private fun DayCard(d: RoutineDay, open: Boolean, onToggle: () -> Unit, onStart: () -> Unit, onExercise: (String) -> Unit) {
    val dayName = DayOfWeek.of(d.weekday.coerceIn(1, 7)).getDisplayName(TextStyle.FULL, esL).replaceFirstChar { it.uppercase() }
    ForjaCard(Modifier.animateContentSize(), border = if (open) Fx.Ember else Fx.Line, onClick = onToggle) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(dayName, style = MaterialTheme.typography.labelMedium, color = Fx.Gold)
                Text(d.title, style = MaterialTheme.typography.titleLarge)
                Text(if (d.sport != null) "Tu deporte · ~${d.estimatedMinutes} min" else "${d.focus} · ~${d.estimatedMinutes} min", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                if (d.why.isNotBlank()) Text(d.why, style = MaterialTheme.typography.bodySmall, color = if (d.sport != null) Fx.Ember else Fx.Soft)
            }
        }
        AnimatedVisibility(open && d.sport == null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BlockList("Calentamiento", d.warmup, onExercise)
                BlockList("Principal", d.main, onExercise)
                BlockList("Vuelta a la calma", d.cooldown, onExercise)
                Spacer(Modifier.height(4.dp))
                PrimaryButton("Empezar", Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow, onClick = onStart)
            }
        }
    }
}

@Composable
private fun BlockList(title: String, list: List<PlannedExercise>, onExercise: (String) -> Unit) {
    if (list.isEmpty()) return
    Text(title, style = MaterialTheme.typography.labelMedium, color = Fx.Sub)
    list.forEach { pe ->
        val ex = ExerciseLibrary.get(pe.exerciseId) ?: return@forEach
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Fx.Surface2)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(ex.name, style = MaterialTheme.typography.titleSmall)
                if (pe.note.isNotBlank()) Text(pe.note, style = MaterialTheme.typography.bodySmall, color = Fx.Gold)
                if (pe.reason.isNotBlank()) Text(pe.reason, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
            Text(dose(pe), style = MaterialTheme.typography.labelMedium, color = Fx.Gold)
            TextButton({ onExercise(ex.id) }) { Text("Ver", color = Fx.Ember) }
        }
    }
}

// ─────────────────────────── Entrenamiento guiado ───────────────────────────

private data class Step(val pe: PlannedExercise, val ex: Exercise, val block: String)

private enum class Phase { WORK, REST, DONE }

@Composable
fun WorkoutScreen(dayIndex: Int, adaptation: com.forja.app.domain.Adaptation = com.forja.app.domain.Adaptation.NORMAL, onExit: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val plan by repo.activeRoutine.collectAsState(initial = null)
    val checkin by repo.dayFlow().collectAsState(initial = null)
    val profile by repo.profile.collectAsState(initial = Profile())
    val resolved = com.forja.app.domain.MoodRules.resolve(adaptation, checkin)
    val day = plan?.days?.getOrNull(dayIndex)?.let { com.forja.app.domain.MoodRules.apply(it, resolved) }
    if (day == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Cargando…", color = Fx.Sub) }
        return
    }
    var safetyChecked by remember(plan, profile, checkin, resolved) { mutableStateOf(false) }
    var safetyReason by remember(plan, profile, checkin, resolved) { mutableStateOf<String?>(null) }
    LaunchedEffect(plan, profile, checkin, resolved) {
        val current = plan ?: return@LaunchedEffect
        safetyReason = repo.trainingBlockReason(current, dayIndex, resolved)
        safetyChecked = true
    }
    if (!safetyChecked || safetyReason != null || day.main.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
            Text(safetyReason ?: if (safetyChecked) "No hay ejercicios guiados para este día." else "Revisando tu perfil y rutina…", color = Fx.Text)
            if (safetyChecked) SecondaryButton("Volver", Modifier.fillMaxWidth()) { onExit() }
        }
        return
    }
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
                Phase.DONE -> FinishView(day, startedAt) { minutes, effort, notes ->
                    scope.launch { repo.logSession(SessionType.ROUTINE, day.title, minutes, effort, notes); onExit() }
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
private fun FinishView(day: RoutineDay, startedAt: Long, onSave: (minutes: Int, effort: Int, notes: String) -> Unit) {
    val minutes = ((System.currentTimeMillis() - startedAt) / 60000L).toInt().coerceAtLeast(1)
    var effort by remember { mutableFloatStateOf(7f) }
    var notes by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(10.dp))
        Flame(120.dp)
        Text("¡Forjado!", style = MaterialTheme.typography.displayMedium)
        Text("${day.title} · $minutes min", style = MaterialTheme.typography.titleMedium, color = Fx.Sub)
        ForjaCard(Modifier.fillMaxWidth()) {
            Text("¿Qué tan duro se sintió? ${effort.toInt()}/10", style = MaterialTheme.typography.titleSmall)
            Text(effortLabel(effort.toInt()), style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            Slider(effort, { effort = it }, valueRange = 1f..10f, steps = 8, colors = sliderColors())
            Text("Esto ayuda a que tu rutina evolucione: si todo se siente fácil, subimos; si fue durísimo, ajustamos.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        }
        OutlinedTextField(notes, { notes = it }, label = { Text("Notas (molestias, pesos usados…)") }, modifier = Modifier.fillMaxWidth())
        PrimaryButton("Guardar y sumar a mi racha", Modifier.fillMaxWidth()) { onSave(minutes, effort.toInt(), notes) }
    }
}

private fun effortLabel(e: Int) = when (e) {
    in 1..3 -> "Muy fácil: podrías haber hecho mucho más."
    in 4..6 -> "Moderado: cómodo, con algo de esfuerzo."
    in 7..8 -> "Duro: las últimas repeticiones costaron. ¡Ideal!"
    else -> "Al límite: casi no pudiste terminar."
}
