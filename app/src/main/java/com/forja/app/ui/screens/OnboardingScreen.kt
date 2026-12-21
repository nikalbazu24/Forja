package com.forja.app.ui.screens

import androidx.compose.animation.AnimatedContent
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
import kotlinx.coroutines.launch

private const val STEPS = 7   // pasos del formulario; el 8 es el plan en vivo

private data class Slide(val title: String, val text: String)

private val slides = listOf(
    Slide("Forja tu ritmo", "Una app para moverte todos los días: gimnasio, deporte o una caminata. Todo suma."),
    Slide("Rachas que te sostienen", "Marca cada día que entrenas y que comes sin chatarra. Los escudos te salvan si fallas uno."),
    Slide("Un plan que te entiende", "Tus objetivos, tus deportes y tu salud arman la rutina. Te explicamos el porqué de cada día."),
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
                        step == STEPS -> "Forjar mi plan"
                        else -> "Siguiente"
                    },
                    Modifier.weight(1f),
                    enabled = (step != 1 || p.name.isNotBlank()) && (step != 2 || p.goals.isNotEmpty()),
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
        Text(if (plan != null && shown > plan!!.days.size) "Tu plan está listo" else "Forjando tu plan…", style = MaterialTheme.typography.headlineLarge)
        Text("${p.allGoals.joinToString(" + ") { it.label }} · ${p.minutesPerSession} min por sesión", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
        Spacer(Modifier.height(4.dp))
        plan?.days?.take(shown)?.forEach { d -> PlanLine(d) }
        val pl = plan
        AnimatedVisibility(pl != null && shown > pl.days.size, enter = fadeIn() + expandVertically()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (pl != null) InfoBox(pl.summary, color = Fx.Lime, title = "Cómo funciona tu plan")
                val advice = remember(p) { com.forja.app.domain.Coaching.advise(p) }
                if (advice.isNotEmpty()) Text("Consejos de tu coach", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 6.dp))
                advice.forEach { a -> com.forja.app.ui.components.AdviceCard(a) { day -> shown = 0; onProfileChange(com.forja.app.domain.Coaching.withExtraDay(p, day)) } }
                InfoBox("Forja te orienta, pero no reemplaza a un profesional de salud. Ante dolor en el pecho, mareo o dolor agudo, detente y consulta.", color = Fx.Danger)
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
        d.sport != null -> Fx.Ember
        d.title.startsWith("Cardio") || d.title.startsWith("Fondo") -> Fx.Lime
        d.title.startsWith("Core") -> Fx.Blue
        else -> Fx.Gold
    }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    AnimatedVisibility(visible, enter = fadeIn(tween(350)) + slideInHorizontally(tween(350)) { -it / 6 }) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Fx.Surface).padding(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Text(dayShort[(d.weekday - 1).coerceIn(0, 6)], style = MaterialTheme.typography.labelMedium, color = color)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (d.sport != null) d.title else "${d.title} · ${d.estimatedMinutes} min", style = MaterialTheme.typography.titleSmall)
                Text(d.why, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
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
            Title("Sobre ti", "Con esto ajusto la intensidad y la seguridad de tus rutinas.")
            OutlinedTextField(p.name, { onChange(p.copy(name = it.take(30))) }, label = { Text("¿Cómo te llamo?") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors)
            NumberField("Edad", p.age.toString(), fieldColors) { v -> v.toIntOrNull()?.let { onChange(p.copy(age = it.coerceIn(10, 100))) } }
            NumberField("Peso en kg (opcional)", p.weightKg?.let { "%.0f".format(it) } ?: "", fieldColors) { v -> onChange(p.copy(weightKg = v.replace(',', '.').toFloatOrNull()?.coerceIn(25f, 300f))) }
            NumberField("Estatura en cm (opcional)", p.heightCm?.toString() ?: "", fieldColors) { v -> onChange(p.copy(heightCm = v.toIntOrNull()?.coerceIn(100, 230))) }
            Text("Tu peso y estatura solo se guardan en tu teléfono.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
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
                            badge = when (idx) { -1 -> null; 0 -> "PRINCIPAL"; else -> "+ EXTRA" },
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
                LevelRow(l, icon, color, p.level == l) { onChange(p.copy(level = l)) }
            }
        }
        4 -> {
            Title("Tus días de rutina", "Gimnasio o entrenamiento en casa. Tus deportes los agregas en el último paso.")
            Text("Días de rutina", style = MaterialTheme.typography.titleSmall)
            val names = listOf("L", "M", "M", "J", "V", "S", "D")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..7).forEach { d ->
                    Pill(names[d - 1], d in p.trainingDays, Modifier.weight(1f)) {
                        val days = if (d in p.trainingDays) p.trainingDays - d else (p.trainingDays + d).sorted()
                        if (days.size in 1..6) onChange(p.copy(trainingDays = days, daysPerWeek = days.size.coerceIn(2, 6)))
                    }
                }
            }
            Text("${p.trainingDays.size} días por semana" + if (p.trainingDays.size < 2) " (mínimo recomendado: 2)" else "", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            Text("Minutos por sesión: ${p.minutesPerSession}", style = MaterialTheme.typography.titleSmall)
            Slider(p.minutesPerSession.toFloat(), { onChange(p.copy(minutesPerSession = (it / 5).toInt() * 5)) }, valueRange = 15f..90f, colors = sliderColors())
        }
        5 -> {
            Title("¿Con qué entrenas?", "Marca todo lo que tengas a mano.")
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
            Title("Tu salud", "Todo lo que marques cambia los ejercicios para cuidarte. Nada sale de tu teléfono.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Condition.entries.forEach { c ->
                    Pill(c.label, c in p.conditions) {
                        onChange(p.copy(conditions = if (c in p.conditions) p.conditions - c else p.conditions + c))
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("¿Un médico te ha indicado límites para hacer ejercicio?", style = MaterialTheme.typography.titleSmall)
                }
                Switch(p.medicalRestriction, { onChange(p.copy(medicalRestriction = it)) }, colors = SwitchDefaults.colors(checkedTrackColor = Fx.Ember))
            }
            Text("¿Cuántas horas duermes normalmente? ${"%.1f".format(p.sleepHours)} h", style = MaterialTheme.typography.titleSmall)
            Slider(p.sleepHours, { onChange(p.copy(sleepHours = (it * 2).toInt() / 2f)) }, valueRange = 3f..11f, colors = sliderColors())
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
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Fx.Surface)
                        .border(1.dp, if (sp.days.isEmpty()) Fx.Gold else Fx.Line, RoundedCornerShape(20.dp)).padding(14.dp),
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

private fun sportLook(s: Sport): Pair<ImageVector, Color> = when (s) {
    Sport.BASKETBALL -> Icons.Rounded.SportsBasketball to Fx.Ember
    Sport.FOOTBALL -> Icons.Rounded.SportsSoccer to Fx.Lime
    Sport.VOLLEYBALL -> Icons.Rounded.SportsVolleyball to Fx.Gold
    Sport.RUNNING -> Icons.AutoMirrored.Rounded.DirectionsRun to Color(0xFF5DA9FF)
    Sport.SWIMMING -> Icons.Rounded.Pool to Color(0xFF5DA9FF)
    Sport.CYCLING -> Icons.AutoMirrored.Rounded.DirectionsBike to Color(0xFFFF4F9A)
    Sport.TENNIS -> Icons.Rounded.SportsTennis to Fx.Lime
    Sport.MARTIAL -> Icons.Rounded.SportsMartialArts to Fx.Magenta
    Sport.DANCE -> Icons.Rounded.MusicNote to Color(0xFFB78CFF)
    Sport.YOGA -> Icons.Rounded.SelfImprovement to Fx.Lime
    Sport.CLIMBING -> Icons.Rounded.Landscape to Fx.Gold
    Sport.HIKING -> Icons.Rounded.Hiking to Fx.Lime
}

@Composable
private fun SportTile(title: String, icon: ImageVector, color: Color, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val (bd, tint) = optionColors(color, selected)
    val shape = RoundedCornerShape(18.dp)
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
            (1..7).forEach { ProfileStep(it, p) { np -> p = np } }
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

// ─────────────────────────── Opciones con personalidad ───────────────────────────

private fun goalLook(g: Goal): Pair<ImageVector, Color> = when (g) {
    Goal.LOSE_WEIGHT -> Icons.Rounded.LocalFireDepartment to Fx.Ember
    Goal.TONE -> Icons.Rounded.Bolt to Color(0xFFFF4F9A)
    Goal.MUSCLE -> Icons.Rounded.FitnessCenter to Fx.Gold
    Goal.ENDURANCE -> Icons.Rounded.MonitorHeart to Color(0xFF5DA9FF)
    Goal.HEALTH -> Icons.Rounded.FavoriteBorder to Fx.Lime
}

private fun levelLook(l: Level): Pair<ImageVector, Color> = when (l) {
    Level.BEGINNER -> Icons.Rounded.Spa to Fx.Lime
    Level.INTERMEDIATE -> Icons.AutoMirrored.Rounded.TrendingUp to Fx.Gold
    Level.ADVANCED -> Icons.Rounded.EmojiEvents to Fx.Ember
}

private fun gearLook(e: Equipment): Pair<ImageVector, Color> = when (e) {
    Equipment.NONE -> Icons.Rounded.Home to Fx.Lime
    Equipment.DUMBBELLS -> Icons.Rounded.FitnessCenter to Fx.Gold
    Equipment.BANDS -> Icons.Rounded.Cable to Color(0xFFFF4F9A)
    Equipment.GYM -> Icons.Rounded.Domain to Color(0xFF5DA9FF)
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
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier.heightIn(min = 150.dp).pressable(onClick).clip(shape)
            .background(Fx.Surface).background(Brush.linearGradient(listOf(tint, Color.Transparent)))
            .border(1.5.dp, bd, shape).padding(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BouncyIcon(icon, color, selected, 46.dp, 26.dp, RoundedCornerShape(14.dp))
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = Fx.Soft)
        }
        AnimatedVisibility(badge != null, Modifier.align(Alignment.TopEnd), enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
            Text(
                badge ?: "", style = MaterialTheme.typography.labelSmall, color = Fx.Bg,
                modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(color).padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun LevelRow(l: Level, icon: ImageVector, color: Color, selected: Boolean, onClick: () -> Unit) {
    val (bd, tint) = optionColors(color, selected)
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 86.dp).pressable(onClick).clip(shape)
            .background(Fx.Surface).background(Brush.horizontalGradient(listOf(tint, Color.Transparent)))
            .border(1.5.dp, bd, shape).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BouncyIcon(icon, color, selected, 50.dp, 28.dp, RoundedCornerShape(16.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(l.label, style = MaterialTheme.typography.titleLarge)
            Text(l.sub, style = MaterialTheme.typography.bodySmall, color = Fx.Soft)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
            (1..3).forEach { k ->
                Box(Modifier.width(6.dp).height((8 + k * 6).dp).clip(RoundedCornerShape(3.dp)).background(if (k <= l.rank) color else Fx.Line))
            }
        }
    }
}

@Composable
private fun GearTile(title: String, icon: ImageVector, color: Color, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val (bd, tint) = optionColors(color, selected)
    val shape = RoundedCornerShape(22.dp)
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
