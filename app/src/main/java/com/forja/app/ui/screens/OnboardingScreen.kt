@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forja.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.AirlineSeatReclineExtra
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.Height
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.PregnantWoman
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Hiking
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pool
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material.icons.rounded.SportsMartialArts
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.SportsTennis
import androidx.compose.material.icons.rounded.SportsVolleyball
import androidx.compose.runtime.LaunchedEffect
import com.forja.app.data.Sport
import com.forja.app.data.SportPlan
import kotlinx.coroutines.delay
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Domain
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.SportsGymnastics
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import com.forja.app.ui.components.pressable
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
import com.forja.app.data.Profile
import com.forja.app.ui.components.InfoBox
import com.forja.app.ui.components.LogoMark
import com.forja.app.ui.components.Pill
import com.forja.app.ui.components.PrimaryButton
import com.forja.app.ui.components.SecondaryButton
import com.forja.app.ui.components.TopBar
import com.forja.app.ui.components.Wordmark
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.launch

private const val STEPS = 7   // pasos del formulario; el 8 es el plan en vivo

private data class Slide(val title: String, val text: String)

private val slides = listOf(
    Slide("Tu entrenamiento, paso a paso", "Gimnasio, casa, deporte o una caminata. Te digo qué toca hoy y cómo se hace."),
    Slide("Mira cómo creces", "Cada día que te mueves llena un tramo de tu anillo, y ves qué músculos trabajaste."),
    Slide("Un coach que mira tus datos", "Funciona sin internet y todo queda en tu teléfono. Si un día no puedes, te ayuda a retomar."),
)

@Composable
fun OnboardingScreen() {
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableIntStateOf(0) }
    var p by remember { mutableStateOf(Profile()) }
    val pager = rememberPagerState { slides.size }

    Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        if (step in 1..STEPS) {
            val progress by animateFloatAsState(step / (STEPS + 1f), tween(350), label = "ob")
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
            when (s) {
                0 -> Intro(pager)
                STEPS + 1 -> PlanPreview(p, onAdjust = { step = 2 }, onProfileChange = { p = it })
                else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    ProfileStep(s, p) { p = it }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        if (step <= STEPS) {
            Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (step > 0) SecondaryButton("Atrás") { step-- }
                PrimaryButton(
                    when {
                        step == 0 && pager.currentPage < slides.lastIndex -> "Siguiente"
                        step == 0 -> "Crear mi perfil"
                        step == STEPS -> "Armar mi plan"
                        step == 6 && p.conditions.isEmpty() && !p.medicalRestriction -> "Nada que declarar"
                        else -> "Siguiente"
                    },
                    Modifier.weight(1f),
                    enabled = (step != 1 || (p.name.isNotBlank() && p.birthDate != null && p.currentAge() >= com.forja.app.Store.MIN_AGE)) && (step != 2 || p.goals.isNotEmpty()),
                ) {
                    if (step == 0 && pager.currentPage < slides.lastIndex) scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                    else step++
                }
            }
        }
    }
}

@Composable
private fun Intro(pager: PagerState) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(48.dp))
        LogoMark(120.dp, beating = true)
        Spacer(Modifier.height(18.dp))
        Wordmark(56)
        HorizontalPager(pager, Modifier.fillMaxWidth().weight(1f)) { page ->
            Column(
                Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(slides[page].title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Text(slides[page].text, style = MaterialTheme.typography.bodyLarge, color = Fx.Soft, textAlign = TextAlign.Center)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
            repeat(slides.size) { i ->
                val w by animateDpAsState(if (pager.currentPage == i) 24.dp else 8.dp, tween(250), label = "dot")
                Box(Modifier.width(w).height(8.dp).clip(RoundedCornerShape(4.dp)).background(if (pager.currentPage == i) Fx.Ember else Fx.Line))
            }
        }
        RestoreFromGoogleButton()
    }
}

/** La rutina se arma en vivo, día por día, explicando el porqué; el usuario la aprueba. */
@Composable
private fun PlanPreview(p: Profile, onAdjust: () -> Unit, onProfileChange: (Profile) -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    var plan by remember { mutableStateOf<com.forja.app.data.RoutinePlan?>(null) }
    var shown by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    LaunchedEffect(p) {
        shown = 0
        val generated = repo.previewRoutine(p)
        plan = generated
        for (i in 1..generated.days.size) { delay(550); shown = i }
        delay(300); shown = generated.days.size + 1
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(top = 28.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(if (plan != null && shown > plan!!.days.size) "Tu plan está listo" else "Armando tu plan…", style = MaterialTheme.typography.headlineLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf(p.allGoals.joinToString(" + ") { it.label }, "${p.gymDays.size} días" + if (p.sportPlans.isNotEmpty()) " + deporte" else "", "~${p.minutesPerSession} min") +
                listOfNotNull(p.split.takeIf { it != com.forja.app.data.Split.AUTO && p.level != Level.BEGINNER && p.style != com.forja.app.data.Style.CALISTHENICS }?.label, p.style.takeIf { it != com.forja.app.data.Style.CLASSIC }?.let { if (it == com.forja.app.data.Style.MIXED) "Pesas y calistenia" else it.label })).forEach {
                Text(it, style = MaterialTheme.typography.labelMedium, color = Fx.Soft, modifier = Modifier.clip(Rx.Control).background(Fx.Surface).padding(horizontal = 11.dp, vertical = 6.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        plan?.days?.take(shown)?.forEach { d -> PlanLine(d) }
        val pl = plan
        AnimatedVisibility(pl != null && shown > pl.days.size, enter = fadeIn() + expandVertically()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Toca un día para ver por qué está ahí.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                val advice = remember(p) { com.forja.app.domain.Coaching.advise(p) }
                val tip = advice.firstOrNull { it.important }   // los demás consejos están en Coach
                tip?.let { a -> com.forja.app.ui.components.AdviceCard(a) { day -> shown = 0; onProfileChange(com.forja.app.domain.Coaching.withExtraDay(p, day)) } }
                val coachStyle by repo.settings.personality.collectAsState(initial = com.forja.app.data.Personality.MOTIVATOR)
                Text("¿Cómo quieres que te hable tu coach?", style = MaterialTheme.typography.titleMedium)
                com.forja.app.ui.components.Chips(com.forja.app.data.Personality.entries.map { it.label }, listOf(coachStyle.label)) { l -> scope.launch { repo.settings.setPersonality(com.forja.app.data.Personality.entries.first { it.label == l }) } }
                Text("Forja te orienta, pero no reemplaza a un profesional de salud.", style = MaterialTheme.typography.labelSmall, color = Fx.Sub, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("Ajustar", onClick = onAdjust)
                    PrimaryButton(if (saving) "Guardando…" else "¡Me gusta, vamos!", Modifier.weight(1f), enabled = !saving) {
                        val ready = pl ?: return@PrimaryButton
                        saving = true
                        scope.launch { repo.approvePlan(ready, p) }
                    }
                }
            }
        }
    }
}

private val dayShort = listOf("LUN", "MAR", "MIÉ", "JUE", "VIE", "SÁB", "DOM")

@Composable
private fun PlanLine(d: com.forja.app.data.RoutineDay) {
    val color = when {
        d.sport != null -> Fx.Blue
        d.title.startsWith("Cardio") || d.title.startsWith("Fondo") -> Fx.Lime
        else -> Fx.Ember
    }
    var visible by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    AnimatedVisibility(visible, enter = fadeIn(tween(350)) + slideInHorizontally(tween(350)) { -it / 6 }) {
        Column(
            Modifier.fillMaxWidth().clip(Rx.Control).background(Fx.Surface)
                .border(1.5.dp, if (open) color else Fx.Line, Rx.Control)
                .pressable({ open = !open }).padding(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(Rx.Small).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Text(dayShort[(d.weekday - 1).coerceIn(0, 6)], style = MaterialTheme.typography.labelMedium, color = color)
                }
                Spacer(Modifier.width(12.dp))
                Text(d.sport?.label ?: d.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text("${d.estimatedMinutes} min", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
            AnimatedVisibility(open && d.why.isNotBlank()) {
                Text(d.why, style = MaterialTheme.typography.bodySmall, color = Fx.Soft, modifier = Modifier.padding(start = 54.dp, top = 8.dp))
            }
        }
    }
}

/** Selector del tipo de rutina con vista previa de la semana. */
@Composable
fun SplitPicker(p: Profile, onPick: (com.forja.app.data.Split) -> Unit) {
    com.forja.app.data.Split.entries.forEach { sp ->
        val on = p.split == sp
        val (icon, c) = splitLook(sp)
        Row(
            Modifier.fillMaxWidth().clip(Rx.Control).background(if (on) c.copy(alpha = 0.08f) else Fx.Surface)
                .border(1.5.dp, if (on) c else Fx.Line, Rx.Control).pressable({ onPick(sp) }).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(46.dp).clip(Rx.Small).background(c.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = c, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(sp.label, style = MaterialTheme.typography.titleSmall)
                    if (sp == com.forja.app.data.Split.AUTO) Text("Recomendado", style = MaterialTheme.typography.labelSmall, color = Fx.Bg,
                        modifier = Modifier.padding(start = 6.dp).clip(Rx.Control).background(Fx.Lime).padding(horizontal = 6.dp, vertical = 1.dp))
                }
                Text(sp.sub, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
        }
    }
    val n = p.gymDays.size.coerceIn(2, 6)
    val names = splitWeek(p.split, n)
    if (names.isNotEmpty()) Column(
        Modifier.fillMaxWidth().clip(Rx.Control).background(Fx.Surface).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Así quedaría tu semana ($n días)", style = MaterialTheme.typography.labelSmall, color = Fx.Gold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            names.forEachIndexed { i, t ->
                Text("${i + 1}. $t", style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.clip(Rx.Small).background(Fx.Bg).padding(horizontal = 10.dp, vertical = 7.dp))
            }
        }
    }
}

internal fun splitLook(sp: com.forja.app.data.Split): Pair<ImageVector, Color> = when (sp) {
    com.forja.app.data.Split.AUTO -> Icons.Rounded.AutoAwesome to Fx.Gold
    com.forja.app.data.Split.FULL_BODY -> Icons.Rounded.Accessibility to Fx.Ember
    com.forja.app.data.Split.UPPER_LOWER -> Icons.Rounded.SwapVert to Fx.Sky
    com.forja.app.data.Split.PPL -> Icons.Rounded.Sync to Fx.Violet
    com.forja.app.data.Split.GROUPS -> Icons.Rounded.FitnessCenter to Fx.Lime
}

internal fun splitWeek(sp: com.forja.app.data.Split, n: Int): List<String> {
    fun cyc(vararg x: String) = (0 until n).map { x[it % x.size] }
    return when (sp) {
        com.forja.app.data.Split.AUTO -> emptyList()
        com.forja.app.data.Split.FULL_BODY -> cyc("Completo A", "Completo B", "Completo C")
        com.forja.app.data.Split.UPPER_LOWER -> cyc("Superior", "Inferior")
        com.forja.app.data.Split.PPL -> if (n <= 2) cyc("Superior", "Inferior") else cyc("Empuje", "Tirón", "Piernas")
        com.forja.app.data.Split.GROUPS -> when (n) {
            2 -> cyc("Superior", "Inferior")
            3 -> cyc("Pecho + tríceps", "Espalda + bíceps", "Piernas")
            4 -> cyc("Pecho + tríceps", "Espalda + bíceps", "Piernas", "Hombros + core")
            else -> cyc("Pecho + tríceps", "Espalda + bíceps", "Piernas", "Hombros + core", "Glúteos + piernas")
        }
    }
}

/** Formulario por pasos; se reutiliza para editar el perfil. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileStep(step: Int, p: Profile, onChange: (Profile) -> Unit) {
    val fieldColors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Fx.Ember, unfocusedBorderColor = Fx.Line)
    when (step) {
        1 -> {
            Title("¿Cómo te llamamos?", "La edad ayuda a cuidar la intensidad de tus ejercicios.")
            NameCard(p.name) { onChange(p.copy(name = it.take(30))) }
            BirthCard(p) { onChange(p.withBirthDate(it)) }
            var bodyData by rememberSaveable { mutableStateOf(p.weightKg != null || p.heightCm != null) }
            if (!bodyData) SecondaryButton("Agregar peso y estatura (opcional)", Modifier.fillMaxWidth()) { bodyData = true }
            else {
            StepperCard(Icons.Rounded.MonitorWeight, Fx.Pink, "Peso (opcional)", p.weightKg?.let { "%.0f".format(it) }, "kg",
                onDec = { onChange(p.copy(weightKg = ((p.weightKg ?: 71f) - 1f).coerceIn(30f, 250f))) },
                onInc = { onChange(p.copy(weightKg = ((p.weightKg ?: 69f) + 1f).coerceIn(30f, 250f))) })
            StepperCard(Icons.Rounded.Height, Fx.Lime, "Estatura (opcional)", p.heightCm?.toString(), "cm",
                onDec = { onChange(p.copy(heightCm = ((p.heightCm ?: 171) - 1).coerceIn(100, 230))) },
                onInc = { onChange(p.copy(heightCm = ((p.heightCm ?: 169) + 1).coerceIn(100, 230))) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, null, tint = Fx.Sub, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Tus datos solo quedan en tu teléfono.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
        }
        2 -> {
            Title("¿Qué quieres lograr?", "Elige uno o varios. El primero será tu objetivo principal.")
            val chosen = if (p.goals.isEmpty()) emptyList() else p.allGoals
            Goal.entries.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { g ->
                        val idx = chosen.indexOf(g)
                        val (icon, color) = goalLook(g)
                        OptionTile(
                            title = g.label, sub = g.sub, icon = icon, color = color, selected = idx >= 0,
                            badge = when (idx) { -1 -> null; 0 -> "Principal"; else -> "Extra" },
                            modifier = Modifier.weight(1f),
                        ) { onChange(p.toggleGoal(g)) }
                    }
                }
            }
        }
        3 -> {
            Title("Tu nivel actual", "Empezar suave es la forma más rápida de avanzar sin lesiones.")
            Level.entries.forEach { l ->
                val (icon, color) = levelLook(l)
                LevelRow(l.label, l.sub, icon, color, p.level == l, l.rank) { onChange(p.copy(level = l, split = if (l == Level.BEGINNER) com.forja.app.data.Split.AUTO else p.split)) }
            }
            AnimatedVisibility(p.level != Level.BEGINNER, enter = fadeIn() + expandVertically()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
                    Text("¿Cómo te gusta entrenar?", style = MaterialTheme.typography.titleLarge)
                    Text("Elige cómo repartir los músculos en la semana. Lo puedes cambiar después en Entrenar.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
                    SplitPicker(p) { onChange(p.copy(split = it)) }
                }
            }
        }
        4 -> {
            Title("Tus días de rutina", "Gimnasio o casa. Tus deportes se agregan al final.")
            val names = listOf("L", "M", "M", "J", "V", "S", "D")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..7).forEach { d ->
                    DayTile(names[d - 1], d in p.trainingDays, Modifier.weight(1f)) {
                        val days = if (d in p.trainingDays) p.trainingDays - d else (p.trainingDays + d).sorted()
                        if (days.size in 1..6) onChange(p.copy(trainingDays = days, daysPerWeek = days.size.coerceIn(2, 6)))
                    }
                }
            }
            Text("¿Cuánto tiempo por sesión?", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 45, 60, 90).forEach { m ->
                    MinutesTile(m, p.minutesPerSession == m, Modifier.weight(1f)) { onChange(p.copy(minutesPerSession = m)) }
                }
            }
            WeeklyMeter(p)
        }
        5 -> {
            Title("¿Cómo quieres entrenar?", "Lo cambias cuando quieras en Mis datos.")
            com.forja.app.data.Style.entries.forEach { st -> val (icon, color) = styleLook(st); LevelRow(st.label, st.sub, icon, color, p.style == st) { onChange(p.copy(style = st)) } }
            Text("¿Con qué entrenas?", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 6.dp))
            Text("Marca todo lo que tengas a mano.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
            Equipment.entries.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { e ->
                        val (icon, color) = gearLook(e)
                        GearTile(e.label, icon, color, e in p.equipment, Modifier.weight(1f)) {
                            val set = if (e in p.equipment) p.equipment - e else p.equipment + e
                            onChange(p.copy(equipment = set.ifEmpty { setOf(Equipment.NONE) }))
                        }
                    }
                }
            }
        }
        6 -> {
            Title("¿Algo que debamos cuidar?", "Es voluntario. Lo que marques cambia los ejercicios y queda solo en tu teléfono.")
            Condition.entries.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { c ->
                        val (icon, color) = conditionLook(c)
                        ConditionTile(c.label, icon, color, c in p.conditions, Modifier.weight(1f)) {
                            onChange(p.copy(conditions = if (c in p.conditions) p.conditions - c else p.conditions + c))
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            MedicalCard(p.medicalRestriction) { onChange(p.copy(medicalRestriction = it)) }
            StepperCard(Icons.Rounded.Bedtime, Fx.Sky, "Horas de sueño", "%.1f".format(p.sleepHours), "h",
                hint = if (p.sleepHours < 7f) "menos de lo ideal" else "muy bien", hintColor = if (p.sleepHours < 7f) Fx.Gold else Fx.Lime,
                onDec = { onChange(p.copy(sleepHours = (p.sleepHours - 0.5f).coerceIn(3f, 11f))) },
                onInc = { onChange(p.copy(sleepHours = (p.sleepHours + 0.5f).coerceIn(3f, 11f))) })
            if (p.gentleOnly) InfoBox("Tu rutina será suave. Muéstrala a tu médico antes de empezar.", color = Fx.Gold, title = "Importante")
        }
        else -> {
            Title("¿Practicas algún deporte?", "Se suma a tu plan: esos días tu deporte es el entrenamiento y cuenta para tu racha. Si no practicas, sigue.")
            Sport.entries.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { sp ->
                        val on = p.sportPlans.any { it.sport == sp }
                        val (icon, color) = sportLook(sp)
                        SportTile(sp.label, icon, color, on, Modifier.weight(1f)) {
                            onChange(p.copy(sportPlans = if (on) p.sportPlans.filter { it.sport != sp } else p.sportPlans + SportPlan(sp, emptyList())))
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            val names = listOf("L", "M", "M", "J", "V", "S", "D")
            p.sportPlans.forEach { sp ->
                val color = sportLook(sp.sport).second
                Column(
                    Modifier.fillMaxWidth().clip(Rx.Control).background(Fx.Surface)
                        .border(1.dp, if (sp.days.isEmpty()) Fx.Gold else Fx.Line, Rx.Control).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("${sp.sport.label} · ¿qué días?", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..7).forEach { d ->
                            Pill(names[d - 1], d in sp.days, Modifier.weight(1f)) {
                                val days = if (d in sp.days) sp.days - d else (sp.days + d).sorted()
                                onChange(p.copy(sportPlans = p.sportPlans.map { if (it.sport == sp.sport) it.copy(days = days) else it }))
                            }
                        }
                    }
                    Text("Duración", style = MaterialTheme.typography.labelMedium, color = Fx.Sub)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(45, 60, 90, 120).forEach { m ->
                            Pill("$m min", sp.minutes == m, Modifier.weight(1f)) {
                                onChange(p.copy(sportPlans = p.sportPlans.map { if (it.sport == sp.sport) it.copy(minutes = m) else it }))
                            }
                        }
                    }
                    val overlap = sp.days.filter { it in p.trainingDays }
                    if (overlap.isNotEmpty()) Text("Esos días no te ponemos gimnasio: tu deporte es el entrenamiento.", style = MaterialTheme.typography.bodySmall, color = color)
                    if (sp.days.isEmpty()) Text("Elige al menos un día para sumarlo al plan.", style = MaterialTheme.typography.bodySmall, color = Fx.Gold)
                }
            }
        }
    }
}

internal fun sportLook(s: Sport): Pair<ImageVector, Color> = when (s) {
    Sport.BASKETBALL -> Icons.Rounded.SportsBasketball to Fx.Ember
    Sport.FOOTBALL -> Icons.Rounded.SportsSoccer to Fx.Lime
    Sport.VOLLEYBALL -> Icons.Rounded.SportsVolleyball to Fx.Gold
    Sport.RUNNING -> Icons.AutoMirrored.Rounded.DirectionsRun to Fx.Sky
    Sport.SWIMMING -> Icons.Rounded.Pool to Fx.Sky
    Sport.CYCLING -> Icons.AutoMirrored.Rounded.DirectionsBike to Fx.Pink
    Sport.TENNIS -> Icons.Rounded.SportsTennis to Fx.Lime
    Sport.MARTIAL -> Icons.Rounded.SportsMartialArts to Fx.Magenta
    Sport.DANCE -> Icons.Rounded.MusicNote to Fx.Violet
    Sport.YOGA -> Icons.Rounded.SelfImprovement to Fx.Lime
    Sport.CLIMBING -> Icons.Rounded.Landscape to Fx.Gold
    Sport.HIKING -> Icons.Rounded.Hiking to Fx.Lime
}

@Composable
private fun SportTile(title: String, icon: ImageVector, color: Color, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val (bd, tint) = optionColors(color, selected)
    val shape = Rx.Control
    Column(
        modifier.heightIn(min = 92.dp).pressable(onClick).clip(shape).background(Fx.Surface).background(tint)
            .border(1.5.dp, bd, shape).padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BouncyIcon(icon, color, selected, 40.dp, 24.dp, CircleShape)
        Text(title, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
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

// ─────────────────────────── Opciones con personalidad ───────────────────────────

internal fun goalLook(g: Goal): Pair<ImageVector, Color> = when (g) {
    Goal.LOSE_WEIGHT -> Icons.Rounded.LocalFireDepartment to Fx.Ember
    Goal.TONE -> Icons.Rounded.Bolt to Fx.Pink
    Goal.MUSCLE -> Icons.Rounded.FitnessCenter to Fx.Gold
    Goal.ENDURANCE -> Icons.Rounded.MonitorHeart to Fx.Sky
    Goal.HEALTH -> Icons.Rounded.FavoriteBorder to Fx.Lime
}

internal fun levelLook(l: Level): Pair<ImageVector, Color> = when (l) {
    Level.BEGINNER -> Icons.Rounded.Spa to Fx.Lime
    Level.INTERMEDIATE -> Icons.AutoMirrored.Rounded.TrendingUp to Fx.Gold
    Level.ADVANCED -> Icons.Rounded.EmojiEvents to Fx.Ember
}

internal fun styleLook(s: com.forja.app.data.Style): Pair<ImageVector, Color> = when (s) {
    com.forja.app.data.Style.CLASSIC -> Icons.Rounded.FitnessCenter to Fx.Ember
    com.forja.app.data.Style.CALISTHENICS -> Icons.Rounded.SportsGymnastics to Fx.Violet
    com.forja.app.data.Style.MIXED -> Icons.Rounded.SwapVert to Fx.Sky
}

internal fun gearLook(e: Equipment): Pair<ImageVector, Color> = when (e) {
    Equipment.NONE -> Icons.Rounded.Home to Fx.Lime
    Equipment.DUMBBELLS -> Icons.Rounded.FitnessCenter to Fx.Gold
    Equipment.BANDS -> Icons.Rounded.Cable to Fx.Pink
    Equipment.BAR -> Icons.Rounded.SportsGymnastics to Fx.Violet
    Equipment.GYM -> Icons.Rounded.Domain to Fx.Sky
}

/** El ícono salta y se inclina al elegir la opción. */
@Composable
private fun BouncyIcon(icon: ImageVector, color: Color, selected: Boolean, box: Dp, iconSize: Dp, shape: Shape) {
    val sc by animateFloatAsState(if (selected) 1.12f else 1f, spring(dampingRatio = 0.35f, stiffness = 380f), label = "is")
    val rot by animateFloatAsState(if (selected) -6f else 0f, spring(dampingRatio = 0.35f, stiffness = 380f), label = "ir")
    val bg by animateColorAsState(if (selected) color.copy(alpha = 0.22f) else Fx.Surface2, tween(250), label = "ib")
    Box(
        Modifier.size(box).graphicsLayer { scaleX = sc; scaleY = sc; rotationZ = rot }.clip(shape).background(bg),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = color, modifier = Modifier.size(iconSize)) }
}

@Composable
private fun optionColors(color: Color, selected: Boolean): Pair<Color, Color> {
    val bd by animateColorAsState(if (selected) color else Fx.Line, tween(250), label = "obd")
    val tint by animateColorAsState(if (selected) color.copy(alpha = 0.20f) else Color.Transparent, tween(250), label = "otint")
    return bd to tint
}

@Composable
private fun OptionTile(title: String, sub: String, icon: ImageVector, color: Color, selected: Boolean, badge: String?, modifier: Modifier, onClick: () -> Unit) {
    val (bd, tint) = optionColors(color, selected)
    val shape = Rx.Control
    Box(
        modifier.heightIn(min = 150.dp).pressable(onClick).clip(shape)
            .background(Fx.Surface).background(tint)
            .border(1.5.dp, bd, shape).padding(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BouncyIcon(icon, color, selected, 46.dp, 26.dp, Rx.Small)
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = Fx.Soft)
        }
        AnimatedVisibility(badge != null, Modifier.align(Alignment.TopEnd), enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
            Text(
                badge ?: "", style = MaterialTheme.typography.labelSmall, color = Fx.Bg,
                modifier = Modifier.clip(Rx.Control).background(color).padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun LevelRow(label: String, sub: String, icon: ImageVector, color: Color, selected: Boolean, rank: Int = 0, onClick: () -> Unit) {
    val (bd, tint) = optionColors(color, selected)
    val shape = Rx.Control
    Row(
        Modifier.fillMaxWidth().heightIn(min = 86.dp).pressable(onClick).clip(shape)
            .background(Fx.Surface).background(tint)
            .border(1.5.dp, bd, shape).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BouncyIcon(icon, color, selected, 50.dp, 28.dp, Rx.Control)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleLarge)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = Fx.Soft)
        }
        if (rank > 0) Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
            (1..3).forEach { k ->
                Box(Modifier.width(6.dp).height((8 + k * 6).dp).clip(RoundedCornerShape(3.dp)).background(if (k <= rank) color else Fx.Line))
            }
        }
    }
}

@Composable
private fun GearTile(title: String, icon: ImageVector, color: Color, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val (bd, tint) = optionColors(color, selected)
    val shape = Rx.Control
    Box(
        modifier.heightIn(min = 132.dp).pressable(onClick).clip(shape).background(Fx.Surface).background(tint)
            .border(1.5.dp, bd, shape).padding(12.dp),
    ) {
        Column(Modifier.fillMaxWidth().align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BouncyIcon(icon, color, selected, 56.dp, 30.dp, CircleShape)
            Text(title, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        }
        AnimatedVisibility(selected, Modifier.align(Alignment.TopEnd), enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
            Box(Modifier.size(22.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, null, tint = Fx.Bg, modifier = Modifier.size(15.dp))
            }
        }
    }
}

// ─────────────────────────── Registro: tarjetas con el mismo estilo ───────────────────────────

private val cardShape = Rx.Control

@Composable
private fun NameCard(name: String, onChange: (String) -> Unit) {
    val bd by animateColorAsState(if (name.isNotBlank()) Fx.Ember else Fx.Line, tween(250), label = "nbd")
    Row(
        Modifier.fillMaxWidth().clip(cardShape).background(Fx.Surface).border(1.5.dp, bd, cardShape).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(Fx.EmberDeep), contentAlignment = Alignment.Center) {
            AnimatedContent(name.trim().firstOrNull()?.uppercase() ?: "?", label = "ini") { Text(it, style = MaterialTheme.typography.headlineMedium, color = Fx.Ember) }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Tu nombre o apodo", style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
            BasicTextField(
                value = name, onValueChange = onChange, singleLine = true,
                textStyle = MaterialTheme.typography.headlineMedium.copy(color = Fx.Text, fontFamily = com.forja.app.ui.theme.Body, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Fx.Ember),
                decorationBox = { inner ->
                    if (name.isEmpty()) Text("Ej: Nico", style = MaterialTheme.typography.headlineMedium.copy(fontFamily = com.forja.app.ui.theme.Body), color = Fx.Line)
                    inner()
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BirthCard(p: Profile, onPick: (java.time.LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val date = p.birthDate?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
    val fmt = remember { java.time.format.DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", java.util.Locale("es", "CL")) }
    val color = Fx.Gold
    Row(
        Modifier.fillMaxWidth().pressable({ open = true }).clip(cardShape).background(Fx.Surface)
            .border(1.5.dp, if (date != null) color else Fx.Line, cardShape).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BouncyIcon(Icons.Rounded.Cake, color, date != null, 48.dp, 26.dp, Rx.Small)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Fecha de nacimiento", style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
            if (date != null) {
                Text(date.format(fmt), style = MaterialTheme.typography.titleMedium)
                Text("${p.currentAge()} años", style = MaterialTheme.typography.titleLarge, color = color)
                if (p.currentAge() < com.forja.app.Store.MIN_AGE) Text("Forja es para mayores de ${com.forja.app.Store.MIN_AGE} años.", style = MaterialTheme.typography.bodyMedium, color = Fx.Danger)
            } else Text("Toca para elegirla", style = MaterialTheme.typography.titleMedium, color = Fx.Sub)
        }
        Icon(Icons.Rounded.EditCalendar, null, tint = color)
    }
    if (open) BirthDialog(date, { open = false }, onPick)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BirthDialog(date: java.time.LocalDate?, onClose: () -> Unit, onPick: (java.time.LocalDate) -> Unit) {
    val initial = (date ?: java.time.LocalDate.now().minusYears(30)).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial,
        yearRange = 1920..java.time.LocalDate.now().year - 8,
        initialDisplayMode = DisplayMode.Input,
    )
    DatePickerDialog(
        onDismissRequest = { onClose() },
        confirmButton = {
            TextButton({
                state.selectedDateMillis?.let { ms -> onPick(java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate()) }
                onClose()
            }) { Text("Listo", color = Fx.Ember) }
        },
        dismissButton = { TextButton({ onClose() }) { Text("Cancelar", color = Fx.Sub) } },
        colors = DatePickerDefaults.colors(containerColor = Fx.Surface),
    ) {
        DatePicker(
            state = state,
            title = { Text("Tu fecha de nacimiento", modifier = Modifier.padding(start = 24.dp, top = 20.dp), style = MaterialTheme.typography.titleLarge) },
            colors = DatePickerDefaults.colors(containerColor = Fx.Surface, selectedDayContainerColor = Fx.Ember, todayDateBorderColor = Fx.Ember),
        )
    }
}

@Composable
private fun StepperCard(
    icon: ImageVector, color: Color, label: String, value: String?, unit: String,
    hint: String? = null, hintColor: Color = Fx.Sub, onDec: () -> Unit, onInc: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(cardShape).background(Fx.Surface).border(1.5.dp, if (value != null) color.copy(alpha = 0.5f) else Fx.Line, cardShape).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BouncyIcon(icon, color, value != null, 48.dp, 26.dp, Rx.Small)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
            Row(verticalAlignment = Alignment.Bottom) {
                AnimatedContent(value ?: "—", transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) }, label = "sv") {
                    Text(it, style = MaterialTheme.typography.headlineLarge)
                }
                Spacer(Modifier.width(4.dp))
                Text(if (value == null) "sin indicar" else unit, style = MaterialTheme.typography.bodySmall, color = Fx.Sub, modifier = Modifier.padding(bottom = 5.dp))
            }
            if (hint != null) Text(hint, style = MaterialTheme.typography.labelSmall, color = hintColor)
        }
        RoundButton("−", Fx.Surface2, Fx.Text, "Menos", onDec)
        Spacer(Modifier.width(8.dp))
        RoundButton("+", color, Fx.Bg, "Más", onInc)
    }
}

@Composable
private fun RoundButton(text: String, bg: Color, fg: Color, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(46.dp).pressable(onClick).clip(CircleShape).background(bg)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.titleLarge, color = fg) }
}

@Composable
private fun DayTile(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val (bd, tint) = optionColors(Fx.Ember, selected)
    val shape = Rx.Control
    val sc by animateFloatAsState(if (selected) 1.06f else 1f, spring(dampingRatio = 0.4f, stiffness = 400f), label = "dt")
    Column(
        modifier.heightIn(min = 88.dp).pressable(onClick).clip(shape).background(Fx.Surface)
            .background(tint).border(1.5.dp, bd, shape).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(label, style = MaterialTheme.typography.headlineMedium, color = if (selected) Fx.Text else Fx.Sub, modifier = Modifier.graphicsLayer { scaleX = sc; scaleY = sc })
        Spacer(Modifier.height(6.dp))
        Text(if (selected) "RUTINA" else "libre", style = MaterialTheme.typography.labelSmall, color = if (selected) Fx.Ember else Fx.Sub)
    }
}

@Composable
private fun MinutesTile(minutes: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val (bd, tint) = optionColors(Fx.Ember, selected)
    val shape = Rx.Control
    Column(
        modifier.heightIn(min = 104.dp).pressable(onClick).clip(shape).background(Fx.Surface).background(tint).border(1.5.dp, bd, shape).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        val sweep by animateFloatAsState(if (selected) minutes / 90f else minutes / 180f, tween(400), label = "mt")
        androidx.compose.foundation.Canvas(Modifier.size(34.dp)) {
            val sw = 4.dp.toPx()
            drawArc(Fx.Line, 0f, 360f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
            drawArc(if (selected) Fx.Ember else Fx.Sub, -90f, 360f * sweep, false, style = androidx.compose.ui.graphics.drawscope.Stroke(sw, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
        Spacer(Modifier.height(6.dp))
        Text("$minutes", style = MaterialTheme.typography.headlineMedium)
        Text("min", style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
    }
}

@Composable
private fun WeeklyMeter(p: Profile) {
    val weekly = p.gymDays.size * p.minutesPerSession + p.sportPlans.sumOf { it.minutes * it.days.size }
    val progress by animateFloatAsState((weekly / 150f).coerceIn(0f, 1f), tween(450), label = "wm")
    Column(Modifier.fillMaxWidth().clip(Rx.Control).background(Fx.Surface).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row {
            Text("$weekly min a la semana", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(if (weekly >= 150) "Buena semana" else "Suma un poco si puedes", style = MaterialTheme.typography.labelMedium, color = if (weekly >= 150) Fx.Lime else Fx.Gold)
        }
        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Fx.Surface2)) {
            Box(Modifier.fillMaxWidth(progress).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Brush.horizontalGradient(listOf(Fx.Gold, Fx.Ember, Fx.Lime))))
        }
        Text("Para la salud, la OMS recomienda 150 minutos de cardio moderado, como caminar rápido, además de 2 días de fuerza.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
    }
}

internal fun conditionLook(c: Condition): Pair<ImageVector, Color> = when (c) {
    Condition.KNEE -> Icons.AutoMirrored.Rounded.DirectionsWalk to Fx.Ember
    Condition.LOWER_BACK -> Icons.Rounded.AirlineSeatReclineExtra to Fx.Gold
    Condition.SHOULDER -> Icons.Rounded.AccessibilityNew to Fx.Pink
    Condition.WRIST -> Icons.Rounded.PanTool to Fx.Violet
    Condition.ANKLE -> Icons.AutoMirrored.Rounded.DirectionsRun to Fx.Sky
    Condition.HYPERTENSION -> Icons.Rounded.Speed to Fx.Danger
    Condition.HEART -> Icons.Rounded.MonitorHeart to Fx.Danger
    Condition.ASTHMA -> Icons.Rounded.Air to Fx.Sky
    Condition.DIABETES -> Icons.Rounded.WaterDrop to Fx.Gold
    Condition.PREGNANCY -> Icons.Rounded.PregnantWoman to Fx.Lime
}

@Composable
private fun ConditionTile(title: String, icon: ImageVector, color: Color, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val (bd, tint) = optionColors(color, selected)
    val shape = Rx.Control
    Row(
        modifier.heightIn(min = 62.dp).pressable(onClick).clip(shape).background(Fx.Surface).background(tint).border(1.5.dp, bd, shape).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BouncyIcon(icon, color, selected, 38.dp, 21.dp, Rx.Small)
        Spacer(Modifier.width(10.dp))
        Text(title, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun MedicalCard(on: Boolean, onChange: (Boolean) -> Unit) {
    val (bd, tint) = optionColors(Fx.Danger, on)
    Row(
        Modifier.fillMaxWidth().pressable({ onChange(!on) }).clip(cardShape).background(Fx.Surface).background(tint).border(1.5.dp, bd, cardShape).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BouncyIcon(Icons.Rounded.MedicalServices, Fx.Danger, on, 44.dp, 24.dp, Rx.Small)
        Spacer(Modifier.width(12.dp))
        Text("Un médico me indicó límites para hacer ejercicio", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Switch(on, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Fx.Danger))
    }
}
