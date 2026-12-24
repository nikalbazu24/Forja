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
import kotlinx.coroutines.launch
import java.time.format.TextStyle
import java.util.Locale

private val es = Locale("es", "CL")

/** Recuerda cosas solo mientras la app está abierta. */
object SessionFlags {
    var askedNotifications = false
    /** Lo que una notificación pidió abrir en Inicio: "comida" o "cambiar". */
    var openOnHome by mutableStateOf<String?>(null)
}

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
    val tourDone by repo.settings.tourDone.collectAsState(initial = true)

    val injuries by repo.activeInjuries.collectAsState(initial = emptyList())
    val sessions by repo.sessions.collectAsState(initial = emptyList())
    var showFood by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    var showCheckin by remember { mutableStateOf(false) }
    var crash by remember { mutableStateOf(CrashReporter.pending(context)) }
    var tourStep by remember { mutableIntStateOf(0) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && !SessionFlags.askedNotifications) {
            SessionFlags.askedNotifications = true
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val date = repo.today()
    val weekday = date.dayOfWeek.value
    val sportToday = profile.sportOn(weekday)
    val resolved = com.forja.app.domain.DayResolver.resolve(plan, profile, today, date, injuries)
    val todayPlanIndex = if (resolved.day != null && resolved.day.sport == null) resolved.index else -1
    val restDay = StreakRules.isRestDay(date, profile.activeDays, today)
    var showChange by remember { mutableStateOf(false) }
    LaunchedEffect(SessionFlags.openOnHome) {
        when (SessionFlags.openOnHome) { "comida" -> showFood = true; "cambiar" -> showChange = true }
        SessionFlags.openOnHome = null
    }
    val trained = today?.trained == true
    val ate = today?.ateWell == true

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Encabezado
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                LogoMark(34.dp)
                Spacer(Modifier.width(10.dp))
                Wordmark(26)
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
            val myPhoto by repo.settings.photo.collectAsState(initial = "")
            var photoSheet by remember { mutableStateOf(false) }
            val socialRepo = (androidx.compose.ui.platform.LocalContext.current.applicationContext as com.forja.app.ForjaApp).social
            Row(verticalAlignment = Alignment.CenterVertically) {
                com.forja.app.ui.components.MyPhotoButton(profile.name, myPhoto, 60.dp) { photoSheet = true }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("$dayName ${date.dayOfMonth}", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                    Text("${greeting()}${if (profile.name.isNotBlank()) ", ${profile.name}" else ""}", style = MaterialTheme.typography.headlineMedium)
                }
            }
            if (photoSheet) com.forja.app.ui.components.PhotoSheet(myPhoto.isNotBlank(), onDismiss = { photoSheet = false }) { ph ->
                scope.launch { socialRepo.setPhoto(ph) }
            }

            MoodSection(
                day = today, personality = personality, name = profile.name,
                hasRoutineToday = plan != null && todayPlanIndex >= 0 && !trained,
                onMood = { m -> scope.launch { repo.setMood(m) } },
                onAdapt = { a -> scope.launch { repo.setAdaptation(a) } },
            )

            Text("LO MÁS IMPORTANTE DE HOY", style = MaterialTheme.typography.labelMedium, color = Fx.Sub)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeroHabit(
                    modifier = Modifier.weight(1f), done = trained, count = streak.train,
                    caption = if (streak.train == 1) "día entrenando" else "días entrenando",
                    cta = if (trained) "Entrené hoy" else "Marcar: entrené",
                    color = Fx.Ember, deep = Color(0xFF5A2410), idle = Color(0xFF3A2216), pulse = !trained && !restDay,
                    icon = { Flame(46.dp, lit = trained || streak.train > 0) },
                    onClick = { showLog = true },
                )
                HeroHabit(
                    modifier = Modifier.weight(1f), done = ate, count = streak.food,
                    caption = if (streak.food == 1) "día sin chatarra" else "días sin chatarra",
                    cta = when (today?.foodLevel) { 2 -> "Más o menos"; 3 -> "Hubo chatarra"; else -> if (ate) "Comí sano" else "¿Cómo comí hoy?" },
                    color = Fx.Lime, deep = Color(0xFF2C4416), idle = Color(0xFF22301A), pulse = false,
                    icon = { Icon(Icons.Rounded.Eco, null, tint = if (ate) Fx.Lime else Fx.Sub, modifier = Modifier.size(44.dp)) },
                    onClick = { showFood = true },
                )
            }
            AnimatedVisibility(trained && ate, enter = scaleIn(spring(dampingRatio = 0.5f)) + fadeIn(), exit = fadeOut()) {
                Text(
                    "Día perfecto: entrenaste y comiste sano. ¡Eso es forjar!",
                    style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(Brush.horizontalGradient(listOf(Fx.Gold.copy(alpha = 0.16f), Fx.Magenta.copy(alpha = 0.16f))))
                        .border(1.dp, Fx.Ember.copy(alpha = 0.4f), RoundedCornerShape(18.dp)).padding(14.dp),
                )
            }

            PendingCard(today, injuries, nav)

            // Lo que toca hoy
            resolved.classes.forEach { c ->
                val done = sessions.any { it.epochDay == date.toEpochDay() && it.type == SessionType.CLASS.name && it.title == c.name }
                TodayCard(
                    "CLASE · ${c.time}", c.name, if (done) "¡Hecha! Ya cuenta para tu racha." else com.forja.app.data.GymClasses.get(c.name).focus,
                    Icons.Rounded.Groups, com.forja.app.ui.components.JunkPink, action = if (done) null else "Ya fui, marcar hecha",
                    secondary = "Ver mis clases", onSecondary = { nav.navigate("classes") },
                ) { scope.launch { repo.logSession(SessionType.CLASS, c.name, com.forja.app.data.GymClasses.get(c.name).minutes, 7, "") } }
            }
            when {
                com.forja.app.domain.InjuryRules.stopsAll(injuries) -> TodayCard(
                    "EN PAUSA", "Hoy no se entrena", "Marcaste presión en el pecho o falta de aire. Primero que te vea un médico. Tu racha queda en pausa.",
                    Icons.Rounded.Spa, Color(0xFFFF7A66), action = null, secondary = "Ver mi informe", onSecondary = { nav.navigate("injury") },
                ) {}
                resolved.replaced || (resolved.classes.isNotEmpty() && resolved.day == null && today?.swappedRest != true) -> Unit
                today?.swappedRest == true -> TodayCard(
                    "HOY", "Cambiaste hoy por descanso", "Tu rutina quedó para otro día de esta semana. Tu racha está a salvo.",
                    Icons.Rounded.SwapHoriz, Fx.Blue, action = null, secondary = "Deshacer el cambio",
                ) { scope.launch { repo.undoSwapToday() } }
                sportToday != null && todayPlanIndex < 0 -> TodayCard(
                    "HOY TOCA", sportToday.sport.label,
                    if (trained) "¡Bien! Tu deporte ya cuenta para la racha." else "Tu deporte es tu entrenamiento de hoy. Márcalo cuando vuelvas.",
                    Icons.Rounded.SportsScore, Fx.Ember,
                    action = if (trained) null else "Fui a ${sportToday.sport.label.lowercase()}",
                    secondary = if (trained) null else "Hice otra cosa hoy", onSecondary = { showChange = true },
                ) {
                    val type = if (sportToday.sport.team) SessionType.SPORT_TEAM else SessionType.SPORT_SOLO
                    scope.launch { repo.logSession(type, sportToday.sport.label, sportToday.minutes, 6, "") }
                }
                plan != null && todayPlanIndex >= 0 -> {
                    val adaptation = today?.adaptation?.let { runCatching { com.forja.app.domain.Adaptation.valueOf(it) }.getOrNull() } ?: com.forja.app.domain.Adaptation.NORMAL
                    val d = com.forja.app.domain.MoodRules.apply(resolved.day!!, adaptation)
                    TodayCard("HOY TOCA", d.title, "${d.focus} · ~${d.estimatedMinutes} min" + if ((today?.routineOverride ?: -1) >= 0) " · movida a hoy" else "",
                        Icons.Rounded.FitnessCenter, Fx.Gold,
                        action = if (trained) null else "Empezar entrenamiento",
                        secondary = if (trained) null else "Cambiar lo de hoy", onSecondary = { showChange = true },
                    ) { nav.navigate("workout/$todayPlanIndex?adapt=${adaptation.name}") }
                }
                plan == null -> TodayCard("TU PLAN", "Crea tu rutina", "Según tus objetivos, tu nivel, tus deportes y tu salud.", Icons.Rounded.AutoAwesome, Fx.Gold, action = "Crear") { goToTab(1) }
                restDay -> TodayCard("HOY", "Descanso planificado", "Tu racha está a salvo. Caminar 20 minutos o estirar ayuda a recuperar.", Icons.Rounded.Spa, Fx.Blue, action = null) {}
                else -> TodayCard("HOY", "Día libre de rutina", "Cualquier actividad cuenta: márcala en \"Entrené\".", Icons.AutoMirrored.Rounded.DirectionsWalk, Fx.Blue, action = null) {}
            }

            WeekStrip(streak, profile)
            SecondaryButton("Ver mi calendario y días pasados", Modifier.fillMaxWidth(), icon = Icons.Rounded.CalendarMonth) { nav.navigate("diary") }
            WaterCard(today, profile) { delta -> scope.launch { repo.addWater(delta) } }
            CheckinCard(today) { showCheckin = true }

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

        if (!tourDone) {
            TourOverlay(tourStep, onNext = { if (tourStep >= tour.lastIndex) scope.launch { repo.settings.setTourDone() } else tourStep++ },
                onSkip = { scope.launch { repo.settings.setTourDone() } })
        }
    }

    if (showLog) {
        val sportType = sportToday?.let { if (it.sport.team) SessionType.SPORT_TEAM else SessionType.SPORT_SOLO }
        QuickLogSheet(
            initialType = sportType ?: SessionType.GYM, initialTitle = sportToday?.sport?.label,
            initialMinutes = sportToday?.minutes ?: profile.minutesPerSession,
            onDismiss = { showLog = false }, onOpenFull = { showLog = false; nav.navigate("log") },
        )
    }
    if (showFood) FoodSheet(today) { showFood = false }
    if (showCheckin) CheckinSheet(today, onDismiss = { showCheckin = false })
    if (showChange) ChangeTodaySheet(
        profile = profile, routineIndex = todayPlanIndex,
        onDismiss = { showChange = false },
        onOtherActivity = { showChange = false; showLog = true },
    )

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

/** Un solo pendiente a la vez: seguimiento de lesión, días sin marcar o medidas. */
@Composable
private fun PendingCard(today: DayEntry?, injuries: List<com.forja.app.domain.Injury>, nav: NavController) {
    val repo = LocalRepo.current
    var missing by remember { mutableStateOf<List<java.time.LocalDate>>(emptyList()) }
    LaunchedEffect(today) { missing = repo.missingDays() }
    val measures by repo.measures.collectAsState(initial = emptyList())
    val weeks by repo.settings.measureWeeks.collectAsState(initial = 4)
    val now = repo.today().toEpochDay()
    val due = injuries.firstOrNull { now >= it.nextCheck }
    val last = measures.lastOrNull()
    when {
        due != null -> TodayCard("SEGUIMIENTO", "¿Cómo sigue ${com.forja.app.domain.InjuryRules.label(due)}?", "Con tu respuesta ajusto la rutina.", Icons.Rounded.Healing, Fx.Danger, action = null, secondary = "Responder", onSecondary = { nav.navigate("injury") }) {}
        missing.isNotEmpty() -> TodayCard("POR MARCAR", if (missing.size == 1) "Te falta marcar un día" else "Te faltan ${missing.size} días por marcar", "Si entrenaste o comiste sano, aún puedes recuperar tu racha.", Icons.Rounded.CalendarMonth, Fx.Gold, action = null, secondary = "Ponerme al día", onSecondary = { nav.navigate("diary") }) {}
        last != null && now - last.epochDay >= weeks * 7 -> TodayCard("MEDIDAS", "Toca medirte de nuevo", "Pasaron ${(now - last.epochDay) / 7} semanas desde tu última evaluación.", Icons.Rounded.Straighten, com.forja.app.ui.components.SkyBlue, action = null, secondary = "Agregar evaluación", onSecondary = { nav.navigate("measures?add=true") }) {}
    }
}

private fun greeting(): String {
    val h = java.time.LocalTime.now().hour
    return when (h) { in 5..11 -> "Buen día"; in 12..19 -> "Buenas tardes"; else -> "Buenas noches" }
}

/** Tarjeta protagonista: entrenar o comer sano. Late suave mientras falta marcarla. */
@Composable
private fun HeroHabit(
    modifier: Modifier, done: Boolean, count: Int, caption: String, cta: String,
    color: Color, deep: Color, idle: Color, pulse: Boolean,
    icon: @Composable () -> Unit, onClick: () -> Unit,
) {
    val t = rememberInfiniteTransition(label = "hero")
    val glow by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "glow")
    val bd by animateColorAsState(if (done) color else if (pulse) color.copy(alpha = 0.25f + 0.45f * glow) else idle, tween(250), label = "hbd")
    val pop by animateFloatAsState(if (done) 1f else 0.96f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 300f), label = "pop")
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier.heightIn(min = 214.dp).scale(pop).pressable(onClick).clip(shape)
            .background(if (done) Brush.linearGradient(listOf(deep, Fx.Surface)) else Brush.linearGradient(listOf(Fx.Surface, Fx.Surface)))
            .border(2.dp, bd, shape).padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        icon()
        Column {
            AnimatedContent(count, transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) }, label = "count") { n ->
                Text("$n", style = MaterialTheme.typography.displayLarge)
            }
            Text(caption, style = MaterialTheme.typography.bodySmall, color = Fx.Soft, modifier = Modifier.padding(bottom = 10.dp))
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(RoundedCornerShape(999.dp)).background(if (done) color else color.copy(alpha = 0.14f)),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            if (done) { Icon(Icons.Rounded.Check, null, tint = Fx.Bg, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)) }
            Text(cta, style = MaterialTheme.typography.labelMedium, color = if (done) Fx.Bg else color)
        }
    }
}

@Composable
private fun TodayCard(
    label: String, title: String, sub: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, action: String?,
    secondary: String? = null, onSecondary: (() -> Unit)? = null, onAction: () -> Unit,
) {
    ForjaCard(border = Fx.Line) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = color, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = color)
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
        }
        if (action != null) {
            Spacer(Modifier.height(12.dp))
            PrimaryButton(action, Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow, onClick = onAction)
        }
        if (secondary != null) {
            Spacer(Modifier.height(8.dp))
            SecondaryButton(secondary, Modifier.fillMaxWidth(), icon = Icons.Rounded.SwapHoriz, onClick = onSecondary ?: onAction)
        }
    }
}

private data class TourStep(val title: String, val text: String, val top: Boolean)

private val tour = listOf(
    TourStep("Tus dos rachas", "Lo más importante del día: tocar \"Entrené\" y \"Comí sano\". Así crecen tus rachas.", false),
    TourStep("Lo que toca hoy", "Aquí ves tu rutina o tu deporte del día. Los días de descanso no rompen la racha.", true),
    TourStep("Tu semana y tus escudos", "Cada 7 días seguidos ganas un escudo (máximo 2). Si fallas un día, te protege solo.", true),
)

@Composable
private fun TourOverlay(step: Int, onNext: () -> Unit, onSkip: () -> Unit) {
    val st = tour[step.coerceIn(0, tour.lastIndex)]
    Box(
        Modifier.fillMaxSize().background(Color(0xB8080809)).clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {}
            .padding(20.dp),
        contentAlignment = if (st.top) Alignment.TopCenter else Alignment.BottomCenter,
    ) {
        AnimatedContent(step, transitionSpec = { (scaleIn(initialScale = 0.9f) + fadeIn()) togetherWith fadeOut() }, label = "tour") { _ ->
            Column(
                Modifier.fillMaxWidth().padding(vertical = 40.dp).clip(RoundedCornerShape(24.dp)).background(Fx.Surface2)
                    .border(1.dp, Fx.Ember, RoundedCornerShape(24.dp)).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LogoMark(34.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(st.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    Text("${step + 1}/${tour.size}", style = MaterialTheme.typography.labelMedium, color = Fx.Sub)
                }
                Text(st.text, style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onSkip) { Text("Saltar", color = Fx.Sub) }
                    Spacer(Modifier.weight(1f))
                    PrimaryButton(if (step >= tour.lastIndex) "¡Entendido!" else "Siguiente", onClick = onNext)
                }
            }
        }
    }
}

@Composable
private fun WeekStrip(s: StreakState, profile: Profile) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        s.week.forEach { d ->
            val sport = profile.sportOn(d.date.dayOfWeek.value)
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
                        sport != null -> Text(sport.sport.label.take(3).uppercase(), style = MaterialTheme.typography.labelSmall, color = Fx.Ember)
                        d.rest -> Text("·", color = Fx.Sub)
                        else -> Text("GYM", style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Box(Modifier.size(5.dp).clip(CircleShape).background(if (d.ateWell) Fx.Lime else Color.Transparent))
            }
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
private fun QuickLogSheet(initialType: SessionType, initialTitle: String?, initialMinutes: Int, onDismiss: () -> Unit, onOpenFull: () -> Unit) {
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
private fun ChangeTodaySheet(profile: Profile, routineIndex: Int, onDismiss: () -> Unit, onOtherActivity: () -> Unit) {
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

private val moodColors = listOf(Color(0xFF5DA9FF), Color(0xFFB78CFF), Fx.Gold, Fx.Lime, Fx.Ember)
private val moodIcons = listOf(
    Icons.Rounded.SentimentVeryDissatisfied, Icons.Rounded.SentimentDissatisfied, Icons.Rounded.SentimentNeutral,
    Icons.Rounded.SentimentSatisfied, Icons.Rounded.SentimentVerySatisfied,
)

private fun adaptLook(a: com.forja.app.domain.Adaptation): Pair<androidx.compose.ui.graphics.vector.ImageVector, Color> = when (a) {
    com.forja.app.domain.Adaptation.NORMAL -> Icons.Rounded.FitnessCenter to Fx.Gold
    com.forja.app.domain.Adaptation.PLUS -> Icons.Rounded.LocalFireDepartment to Fx.Ember
    com.forja.app.domain.Adaptation.EXPRESS -> Icons.Rounded.Timer to Color(0xFF5DA9FF)
    com.forja.app.domain.Adaptation.SOFT -> Icons.Rounded.Spa to Color(0xFFB78CFF)
    com.forja.app.domain.Adaptation.REST -> Icons.AutoMirrored.Rounded.DirectionsWalk to Fx.Lime
}

@Composable
private fun MoodSection(
    day: DayEntry?, personality: com.forja.app.data.Personality, name: String, hasRoutineToday: Boolean,
    onMood: (Int) -> Unit, onAdapt: (com.forja.app.domain.Adaptation) -> Unit,
) {
    val mood = day?.mood ?: 0
    var expanded by remember(mood) { mutableStateOf(mood == 0) }
    val accent = if (mood > 0) moodColors[mood - 1] else Fx.Line
    val bd by animateColorAsState(accent.copy(alpha = if (mood > 0) 0.6f else 1f), tween(300), label = "mbd")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Fx.Surface).border(1.5.dp, bd, RoundedCornerShape(24.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (mood == 0 || expanded) {
            Text("¿Cómo te sientes hoy?", style = MaterialTheme.typography.titleLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                (1..5).forEach { m ->
                    val on = m == mood
                    val c = moodColors[m - 1]
                    val sc by animateFloatAsState(if (on) 1.18f else 1f, spring(dampingRatio = 0.35f, stiffness = 380f), label = "mf")
                    Column(Modifier.pressable({ onMood(m); expanded = false }).padding(2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(52.dp).graphicsLayer { scaleX = sc; scaleY = sc }.clip(CircleShape).background(if (on) c.copy(alpha = 0.2f) else Fx.Surface2),
                            contentAlignment = Alignment.Center,
                        ) { Icon(moodIcons[m - 1], contentDescription = com.forja.app.domain.MoodRules.labels[m - 1], tint = if (on) c else Fx.Sub, modifier = Modifier.size(32.dp)) }
                        Spacer(Modifier.height(4.dp))
                        Text(com.forja.app.domain.MoodRules.labels[m - 1], style = MaterialTheme.typography.labelSmall, color = if (on) c else Fx.Sub)
                    }
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(moodIcons[mood - 1], null, tint = accent, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(10.dp))
                Text("Hoy te sientes: ${com.forja.app.domain.MoodRules.labels[mood - 1].lowercase()}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton({ expanded = true }) { Text("Cambiar", color = Fx.Ember) }
            }
        }
        AnimatedVisibility(mood > 0, enter = fadeIn() + expandVertically()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    LogoMark(36.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        com.forja.app.domain.MoodRules.message(mood.coerceAtLeast(1), personality, name),
                        style = MaterialTheme.typography.bodyMedium, color = Fx.Bg,
                        modifier = Modifier.clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 4.dp))
                            .background(Fx.Ember).padding(horizontal = 14.dp, vertical = 11.dp),
                    )
                }
                if (hasRoutineToday && mood > 0) {
                    val rec = com.forja.app.domain.MoodRules.recommend(mood, day)
                    val chosen = day?.adaptation?.let { runCatching { com.forja.app.domain.Adaptation.valueOf(it) }.getOrNull() } ?: rec
                    Text("¿Cómo entrenamos hoy?", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 4.dp))
                    com.forja.app.domain.MoodRules.options(rec).forEach { a ->
                        AdaptOption(a, selected = chosen == a, recommended = a == rec) { onAdapt(a) }
                    }
                    Text("Cualquier opción cuenta para tu racha. Puedes cambiarla durante el día.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                }
            }
        }
    }
}

@Composable
private fun AdaptOption(a: com.forja.app.domain.Adaptation, selected: Boolean, recommended: Boolean, onClick: () -> Unit) {
    val (icon, color) = adaptLook(a)
    val bd by animateColorAsState(if (selected) color else Fx.Line, tween(250), label = "abd")
    val bg by animateColorAsState(if (selected) color.copy(alpha = 0.12f) else Fx.Bg, tween(250), label = "abg")
    Box {
        Row(
            Modifier.fillMaxWidth().padding(top = if (recommended) 8.dp else 0.dp).pressable(onClick).clip(RoundedCornerShape(20.dp)).background(bg)
                .border(1.5.dp, bd, RoundedCornerShape(20.dp)).heightIn(min = 68.dp).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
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
                "RECOMENDADA", style = MaterialTheme.typography.labelSmall, color = Fx.Bg,
                modifier = Modifier.align(Alignment.TopEnd).padding(end = 14.dp).clip(RoundedCornerShape(999.dp)).background(color).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}
