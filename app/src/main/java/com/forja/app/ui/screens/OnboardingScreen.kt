package com.forja.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.forja.app.LocalRepo
import com.forja.app.data.Condition
import com.forja.app.data.Equipment
import com.forja.app.data.Goal
import com.forja.app.data.Level
import com.forja.app.data.MedicationStatus
import com.forja.app.data.Profile
import com.forja.app.ui.components.ChoiceCard
import com.forja.app.ui.components.InfoBox
import com.forja.app.ui.components.LogoMark
import com.forja.app.ui.components.Pill
import com.forja.app.ui.components.PrimaryButton
import com.forja.app.ui.components.SecondaryButton
import com.forja.app.ui.components.TopBar
import com.forja.app.ui.components.Wordmark
import com.forja.app.ui.theme.Fx
import kotlinx.coroutines.launch

private const val STEPS = 7

@Composable
fun OnboardingScreen() {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableIntStateOf(0) }
    var p by remember { mutableStateOf(Profile()) }

    Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        if (step > 0) {
            val progress by animateFloatAsState(step / STEPS.toFloat(), tween(350), label = "ob")
            Box(Modifier.fillMaxWidth().padding(20.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Fx.Surface2)) {
                Box(Modifier.fillMaxWidth(progress).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Fx.brandH))
            }
        }
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(320)) { dir * it / 3 } + fadeIn(tween(320))) togetherWith (slideOutHorizontally(tween(260)) { -dir * it / 4 } + fadeOut(tween(200)))
            },
            label = "onboarding", modifier = Modifier.weight(1f),
        ) { s ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (s == 0) Welcome() else ProfileStep(s, p) { p = it }
            }
        }
        Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (step > 0) SecondaryButton("Atrás") { step-- }
            PrimaryButton(
                when (step) { 0 -> "Empezar"; STEPS -> "Crear mi plan"; else -> "Siguiente" },
                Modifier.weight(1f),
                enabled = (step != 1 || p.name.isNotBlank()) && (step != 2 || p.goals.isNotEmpty()),
            ) {
                if (step < STEPS) step++ else scope.launch {
                    // Primero la rutina: al guardar el perfil esta pantalla se cierra.
                    repo.generateRoutine(p)
                    repo.settings.saveProfile(p)
                }
            }
        }
    }
}

@Composable
private fun Welcome() {
    Spacer(Modifier.height(60.dp))
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        LogoMark(132.dp, beating = true)
        Wordmark(64)
        Text("Forja tu ritmo.", style = MaterialTheme.typography.headlineMedium, color = Fx.Soft)
        Text(
            "Rutinas a tu medida, ejercicios explicados desde cero y rachas que te mantienen constante. Primero, conozcámonos: toma 2 minutos.",
            style = MaterialTheme.typography.bodyLarge, color = Fx.Sub, textAlign = TextAlign.Center,
        )
    }
}

/** Formulario por pasos; se reutiliza para editar el perfil. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileStep(step: Int, p: Profile, onChange: (Profile) -> Unit) {
    val fieldColors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Fx.Ember, unfocusedBorderColor = Fx.Line)
    when (step) {
        1 -> {
            Title("Sobre ti", "Con esto ajusto la intensidad y la seguridad de tus rutinas.")
            OutlinedTextField(p.name, { onChange(p.copy(name = it.take(30))) }, label = { Text("¿Cómo te llamo?") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors)
            NumberField("Edad", p.age.toString(), fieldColors) { v -> v.toIntOrNull()?.let { onChange(p.copy(age = it.coerceIn(10, 100), healthScreeningConfirmed = false)) } }
            NumberField("Peso en kg (opcional)", p.weightKg?.let { "%.0f".format(it) } ?: "", fieldColors) { v -> onChange(p.copy(weightKg = v.replace(',', '.').toFloatOrNull()?.coerceIn(25f, 300f))) }
            NumberField("Estatura en cm (opcional)", p.heightCm?.toString() ?: "", fieldColors) { v -> onChange(p.copy(heightCm = v.toIntOrNull()?.coerceIn(100, 230))) }
            Text("Tu peso y estatura solo se guardan en tu teléfono.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        }
        2 -> {
            Title("¿Qué quieres lograr?", "Puedes elegir varios. El primero que marques será el principal.")
            val chosen = if (p.goals.isEmpty()) emptyList() else p.allGoals
            Goal.entries.forEach { g ->
                val tag = when (chosen.indexOf(g)) { -1 -> null; 0 -> "Principal"; else -> "También" }
                ChoiceCard(if (tag != null) "${g.label} · $tag" else g.label, g.sub, g in chosen, Modifier.fillMaxWidth()) { onChange(p.toggleGoal(g)) }
            }
        }
        3 -> {
            Title("Tu nivel actual", "Sé honesto: empezar suave es la forma más rápida de avanzar sin lesiones.")
            Level.entries.forEach { l -> ChoiceCard(l.label, l.sub, p.level == l, Modifier.fillMaxWidth()) { onChange(p.copy(level = l)) } }
        }
        4 -> {
            Title("Tu tiempo", "Elige días realistas. Los demás serán descanso y no romperán tu racha.")
            Text("Días que vas a entrenar", style = MaterialTheme.typography.titleSmall)
            val names = listOf("L", "M", "M", "J", "V", "S", "D")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..7).forEach { d ->
                    Pill(names[d - 1], d in p.trainingDays, Modifier.weight(1f)) {
                        val days = if (d in p.trainingDays) p.trainingDays - d else (p.trainingDays + d).sorted()
                        if (days.size in 1..6) onChange(p.copy(trainingDays = days, daysPerWeek = days.size))
                    }
                }
            }
            Text("${p.trainingDays.size} días por semana" + if (p.trainingDays.size < 2) " (mínimo recomendado: 2)" else "", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            Text("Minutos por sesión: ${p.minutesPerSession}", style = MaterialTheme.typography.titleSmall)
            Slider(p.minutesPerSession.toFloat(), { onChange(p.copy(minutesPerSession = (it / 5).toInt() * 5)) }, valueRange = 15f..90f, colors = sliderColors())
        }
        5 -> {
            Title("¿Con qué entrenas?", "Elige todo lo que tengas a mano.")
            Equipment.entries.forEach { e ->
                ChoiceCard(e.label, null, e in p.equipment, Modifier.fillMaxWidth()) {
                    val set = if (e in p.equipment) p.equipment - e else p.equipment + e
                    onChange(p.copy(equipment = set.ifEmpty { setOf(Equipment.NONE) }))
                }
            }
        }
        6 -> {
            Title("Tu salud", "Revisa tus condiciones y antecedentes. Si hay dudas de seguridad, Forja pedirá una revisión profesional antes de crear un plan.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Condition.entries.forEach { c ->
                    Pill(c.label, c in p.conditions) {
                        onChange(p.copy(conditions = if (c in p.conditions) p.conditions - c else p.conditions + c, healthScreeningConfirmed = false))
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("¿Un médico te ha indicado límites para hacer ejercicio?", style = MaterialTheme.typography.titleSmall)
                }
                Switch(p.medicalRestriction, { onChange(p.copy(medicalRestriction = it, healthScreeningConfirmed = false)) }, colors = SwitchDefaults.colors(checkedTrackColor = Fx.Ember))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("¿Otra lesión, condición o situación de salud relevante no incluida arriba?", modifier = Modifier.weight(1f))
                Switch(p.otherHealthConcern, { onChange(p.copy(otherHealthConcern = it, healthScreeningConfirmed = false)) })
            }
            Text("¿Tomas medicamentos relevantes para el ejercicio?", style = MaterialTheme.typography.titleSmall)
            ChoiceCard("No", "No tengo medicación relevante", p.medicationStatus == MedicationStatus.NONE, Modifier.fillMaxWidth()) {
                onChange(p.copy(medicationStatus = MedicationStatus.NONE, healthScreeningConfirmed = false))
            }
            ChoiceCard("Sí / no estoy seguro", "Revisaré la actividad con un profesional", p.medicationStatus == MedicationStatus.RELEVANT_OR_UNSURE, Modifier.fillMaxWidth()) {
                onChange(p.copy(medicationStatus = MedicationStatus.RELEVANT_OR_UNSURE, healthScreeningConfirmed = false))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Confirmo que revisé mi edad y los antecedentes de salud anteriores.", modifier = Modifier.weight(1f))
                Switch(p.healthScreeningConfirmed, { onChange(p.copy(healthScreeningConfirmed = it)) },
                    enabled = p.medicationStatus != MedicationStatus.UNKNOWN)
            }
            Text("¿Cuántas horas duermes normalmente? ${"%.1f".format(p.sleepHours)} h", style = MaterialTheme.typography.titleSmall)
            Slider(p.sleepHours, { onChange(p.copy(sleepHours = (it * 2).toInt() / 2f)) }, valueRange = 3f..11f, colors = sliderColors())
            if (p.gentleOnly) InfoBox("Tu rutina será suave. Muéstrala a tu médico antes de empezar.", color = Fx.Gold, title = "Importante")
        }
        else -> {
            Title("Todo listo", "Revisa que esté bien.")
            InfoBox(
                "${p.name}, ${p.age} años\nObjetivos: ${p.allGoals.joinToString { it.label }} · Nivel: ${p.level.label}\n${p.trainingDays.size} días por semana, ${p.minutesPerSession} min\n" +
                    "Equipamiento: ${p.equipment.joinToString { it.label }}" +
                    (if (p.conditions.isNotEmpty()) "\nCuidados: ${p.conditions.joinToString { it.label }}" else ""),
                color = Fx.Gold, title = "Tu perfil",
            )
            InfoBox(
                "Forja te orienta, pero no reemplaza a un profesional de salud. Si sientes dolor en el pecho, mareo, falta de aire anormal o dolor agudo, detente y consulta.",
                color = Fx.Danger, title = "Seguridad primero",
            )
        }
    }
}

@Composable
private fun Title(title: String, sub: String) {
    Spacer(Modifier.height(8.dp))
    Text(title, style = MaterialTheme.typography.headlineLarge)
    Text(sub, style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
}

@Composable
private fun NumberField(label: String, value: String, colors: androidx.compose.material3.TextFieldColors, onChange: (String) -> Unit) {
    var text by remember(label) { mutableStateOf(value) }
    OutlinedTextField(
        text, { text = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5); onChange(text) },
        label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = colors,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

@Composable
fun ProfileScreen(onBack: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val saved by repo.profile.collectAsState(initial = null)
    var p by remember(saved) { mutableStateOf(saved ?: Profile()) }
    var regenerate by remember { mutableStateOf(true) }
    Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        TopBar("Mi perfil", onBack)
        if (saved == null) return@Column
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            (1..6).forEach { ProfileStep(it, p) { np -> p = np } }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Crear una rutina nueva con estos datos", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Switch(regenerate, { regenerate = it }, colors = SwitchDefaults.colors(checkedTrackColor = Fx.Ember))
            }
        }
        PrimaryButton("Guardar", Modifier.fillMaxWidth().padding(20.dp), enabled = p.name.isNotBlank()) {
            scope.launch {
                if (regenerate) repo.generateRoutine(p)
                repo.settings.saveProfile(p)
                onBack()
            }
        }
    }
}
