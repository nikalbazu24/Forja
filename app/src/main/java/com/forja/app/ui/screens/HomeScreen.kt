@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.forja.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.forja.app.ForjaApp
import com.forja.app.LocalRepo
import com.forja.app.crash.CrashReporter
import com.forja.app.data.GymClasses
import com.forja.app.data.Personality
import com.forja.app.data.SessionType
import com.forja.app.domain.*
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Recuerda cosas solo mientras la app está abierta. */
object SessionFlags {
    var askedNotifications = false
    /** Lo que una notificación pidió abrir en Inicio: "comida" o "cambiar". */
    var openOnHome by mutableStateOf<String?>(null)
}

private val Snow = Color(0xFFFFFFFF)
private val SnowSoft = Color(0xFFDDEBF0)

/** Lo único que hay que decidir hoy: un título, una explicación y una acción. */
private class Today(
    val title: String, val sub: String, val action: String? = null, val run: () -> Unit = {},
    val other: String? = null, val runOther: () -> Unit = {}, val version: Boolean = false,
)

/** Inicio responde una pregunta: ¿qué puedo hacer hoy para seguir avanzando? */
@Composable
fun HomeScreen(nav: NavController, goToTab: (Int) -> Unit) {
    val repo = LocalRepo.current
    val context = LocalContext.current
    val app = context.applicationContext as ForjaApp
    val scope = rememberCoroutineScope()
    val snap by repo.snapshot.collectAsState(initial = null)
    val streak by repo.streaks.collectAsState(initial = StreakState())
    val plan by repo.activeRoutine.collectAsState(initial = null)
    val workout by repo.workout.collectAsState(initial = null)
    val personality by repo.settings.personality.collectAsState(initial = Personality.MOTIVATOR)
    val tourDone by repo.settings.tourDone.collectAsState(initial = true)
    val photo by repo.settings.photo.collectAsState(initial = "")
    var showFood by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    var showCheckin by remember { mutableStateOf(false) }
    var showChange by remember { mutableStateOf(false) }
    var showAdapt by remember { mutableStateOf(false) }
    var crash by remember { mutableStateOf(CrashReporter.pending(context)) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(tourDone) {
        if (tourDone && Build.VERSION.SDK_INT >= 33 && !SessionFlags.askedNotifications) {
            SessionFlags.askedNotifications = true
            runCatching { permission.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
    LaunchedEffect(SessionFlags.openOnHome) {
        when (SessionFlags.openOnHome) { "comida" -> showFood = true; "cambiar" -> showChange = true }
        SessionFlags.openOnHome = null
    }

    val s = snap
    if (s == null) { Box(Modifier.fillMaxSize().background(Fx.Bg), contentAlignment = Alignment.Center) { LogoMark(72.dp, beating = true) }; return }
    val profile = s.profile; val today = s.entry; val date = s.today; val epoch = date.toEpochDay()
    val resolved = DayResolver.resolve(plan, profile, today, date, s.injuries)
    val routineIndex = if (resolved.day != null && resolved.day.sport == null) resolved.index else -1
    val restDay = StreakRules.isRestDay(date, profile.activeDays, today)
    val trained = today?.trained == true
    val stored = today?.adaptation?.let { runCatching { Adaptation.valueOf(it) }.getOrNull() }
    val mood = today?.mood ?: 0
    // Sin elección tuya, solo propongo lo mismo o algo más suave. Subir la exigencia siempre lo decides tú.
    val version = stored ?: (if (mood > 0) MoodRules.recommend(mood, today).takeIf { it != Adaptation.PLUS } else if (s.comingBack) Adaptation.SOFT else null) ?: Adaptation.NORMAL
    val nextClass = resolved.classes.firstOrNull { c -> s.sessions.none { it.epochDay == epoch && it.type == SessionType.CLASS.name && it.title == c.name } }

    fun startRoutine() = nav.navigate("workout/$routineIndex?adapt=${version.name}")
    val w = workout
    val now: Today = when {
        InjuryRules.stopsAll(s.injuries) -> Today("Hoy no se entrena", "Marcaste presión en el pecho o falta de aire. Primero que te vea un médico. Tu racha queda en pausa.", "Ver mi informe", { nav.navigate("injury") })
        w != null && !trained -> Today("Tienes una sesión abierta", "${w.title}. Todo lo que marcaste está guardado.", "Continuar donde quedé", { nav.navigate("workout/${w.index}?adapt=${w.adapt}") }, "Descartar esta sesión", { scope.launch { repo.settings.setWorkout(null) } })
        plan == null && profile.gymDays.isNotEmpty() -> Today("Armemos tu rutina", "Con tus objetivos, tus días y lo que tengas para entrenar. Toma un minuto.", "Crear mi rutina", { goToTab(1) }, "Registrar otra actividad", { showLog = true })
        trained && nextClass == null -> Today("Día cumplido", s.sessions.filter { it.epochDay == epoch }.let { l -> if (l.isEmpty()) "Ya marcaste tu entrenamiento de hoy." else l.joinToString(" y ") { it.title } + ", ${l.sumOf { it.minutes }} minutos." }, "Ver cómo voy", { goToTab(2) }, "Registrar otra actividad", { showLog = true })
        nextClass != null -> Today(nextClass.name, "Tu clase es a las ${nextClass.time}. ${GymClasses.get(nextClass.name).focus}." + if (routineIndex >= 0 && !trained) " También te toca ${resolved.day!!.title.lowercase()}." else "",
            "Ya fui a la clase", { scope.launch { repo.logSession(SessionType.CLASS, nextClass.name, GymClasses.get(nextClass.name).minutes, 7, "") } },
            if (routineIndex >= 0 && !trained) "Empezar mi rutina" else "Ver mis clases", { if (routineIndex >= 0 && !trained) startRoutine() else nav.navigate("classes") })
        today?.swappedRest == true -> Today("Hoy descansas", "Moviste tu entrenamiento a otro día de esta semana.", null, {}, "Deshacer el cambio", { scope.launch { repo.undoSwapToday() } })
        resolved.day?.sport != null || (profile.sportOn(date.dayOfWeek.value) != null && routineIndex < 0) -> {
            val sp = profile.sportOn(date.dayOfWeek.value); val label = resolved.day?.sport?.label ?: sp!!.sport.label
            Today(label, "Tu deporte es el entrenamiento de hoy. Márcalo cuando vuelvas.", "Ya fui", {
                scope.launch { repo.logSession(if ((resolved.day?.sport ?: sp!!.sport).team) SessionType.SPORT_TEAM else SessionType.SPORT_SOLO, label, sp?.minutes ?: resolved.day!!.estimatedMinutes, 6, "") }
            }, "Hice otra cosa", { showLog = true })
        }
        routineIndex >= 0 -> MoodRules.apply(resolved.day!!, version).let { d ->
            Today(resolved.day.title, "${d.main.size} ejercicios, unos ${d.estimatedMinutes} minutos." + if (today?.swappedTraining == true) " La moviste a hoy." else "", if (s.sessions.isEmpty()) "Empezar mi primera sesión" else "Empezar", { startRoutine() }, "Cambiar lo de hoy", { showChange = true }, version = true)
        }
        restDay -> Today("Hoy toca descansar", "El descanso es parte del plan y no corta tu racha. Si quieres moverte, una caminata suave basta.", null, {}, "Registrar otra actividad", { showLog = true })
        else -> Today("Día libre", "Cualquier movimiento cuenta: una caminata, un partido o una clase.", "Registrar actividad", { showLog = true })
    }

    val weeks = remember(s.sessions, date) { Stats.weeks(s.sessions, emptyList(), date, 4) }
    val marks = (0..6).map { i ->
        val d = date.minusDays((date.dayOfWeek.value - 1 - i).toLong())
        when {
            weeks.last().minutes[i] > 0 || s.days.any { it.epochDay == d.toEpochDay() && it.trained } -> DayMark.DONE
            d == date -> DayMark.TODAY
            (i + 1) in profile.activeDays && d.isAfter(date) -> DayMark.PLANNED
            else -> DayMark.FREE
        }
    }
    val front = Fx.Ridges.last()

    Box(Modifier.fillMaxSize().background(Fx.Bg)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // Cielo y cordillera: tus últimas cuatro semanas reales.
            Box(Modifier.fillMaxWidth()) {
                RidgeScene(weeks, marks, date.dayOfWeek.value - 1, Modifier.matchParentSize())
                Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp).padding(top = 10.dp).height(330.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LogoMark(38.dp); Spacer(Modifier.width(10.dp)); Wordmark(26); Spacer(Modifier.weight(1f))
                        Box(Modifier.size(48.dp).pressable({ nav.navigate("me") }), contentAlignment = Alignment.Center) {
                            Avatar(profile.name.ifBlank { "Tú" }, photo, "#C03B1B", 46.dp, lit = false)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(greeting() + if (profile.name.isNotBlank()) ", ${profile.name}" else "", style = MaterialTheme.typography.headlineSmall)
                    Text(statusLine(s, streak), style = MaterialTheme.typography.bodyMedium, color = Fx.Text)
                }
            }
            // Hoy: continúa la ladera de esta semana.
            Column(Modifier.fillMaxWidth().background(front).padding(horizontal = 20.dp).padding(top = 6.dp, bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(now.title, style = MaterialTheme.typography.headlineMedium, color = Snow)
                Text(now.sub, style = MaterialTheme.typography.bodyLarge, color = SnowSoft)
                if (now.version) Row(Modifier.pressable({ showAdapt = true }).clip(Rx.Small).background(Color(0x26FFFFFF)).heightIn(min = 44.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (version == Adaptation.NORMAL) "Versión completa" else version.label, style = MaterialTheme.typography.labelLarge, color = Snow)
                    Icon(Icons.Rounded.ExpandMore, "Cambiar versión", tint = Snow, modifier = Modifier.padding(start = 4.dp))
                }
                now.action?.let { PrimaryButton(it, Modifier.fillMaxWidth(), onClick = now.run) }
                now.other?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = Snow, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().pressable(now.runOther).heightIn(min = 44.dp).wrapContentHeight()) }
            }

            Column(Modifier.padding(horizontal = 20.dp).padding(top = 18.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                val insight = remember(s) { Insights.all(s).first() }
                CoachNote(insight.title, insight.text, insight.action) { insight.route?.let { if (it == "progress/strength") nav.navigate(it) else nav.navigate(it) } }

                Text("Tus hábitos de hoy", style = MaterialTheme.typography.titleLarge)
                Group {
                    val level = today?.foodLevel?.takeIf { it > 0 } ?: if (today?.ateWell == true) 1 else 0
                    Column(Modifier.padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Restaurant, null, tint = Fx.Lime, modifier = Modifier.size(24.dp)); Spacer(Modifier.width(12.dp))
                            Text(if (level == 0) "¿Cómo comiste?" else "Comida anotada", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            if (level >= 2) Text("Agregar detalle", style = MaterialTheme.typography.labelMedium, color = Fx.Ember, modifier = Modifier.pressable({ showFood = true }).padding(vertical = 8.dp))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Sano" to Fx.Lime, "Más o menos" to Fx.Gold, "Chatarra" to Fx.Pink).forEachIndexed { i, (t, c) ->
                                val on = level == i + 1
                                Box(Modifier.weight(if (i == 1) 1.35f else 1f).heightIn(min = 48.dp).pressable({ scope.launch { repo.setFood(if (on) 0 else i + 1) } }).clip(Rx.Small).background(if (on) c else Fx.Surface2), contentAlignment = Alignment.Center) {
                                    Text(t, style = MaterialTheme.typography.labelMedium, color = if (on) Fx.Bg else Fx.Text, maxLines = 1)
                                }
                            }
                        }
                    }
                    Hair()
                    Column(Modifier.padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (mood == 0) "¿Cómo te sientes?" else "Te sientes: ${MoodRules.labels[mood - 1].lowercase()}", style = MaterialTheme.typography.titleSmall)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            (1..5).forEach { m ->
                                val on = m == mood
                                Box(Modifier.size(50.dp).pressable({ scope.launch { repo.setMood(m) }; if (now.version) showAdapt = true }).clip(Rx.Control).background(if (on) moodDayColors[m - 1].copy(alpha = 0.22f) else Color.Transparent), contentAlignment = Alignment.Center) {
                                    Icon(moodIcons[m - 1], MoodRules.labels[m - 1], tint = if (on || mood == 0) moodDayColors[m - 1] else Fx.Sub, modifier = Modifier.size(34.dp))
                                }
                            }
                        }
                    }
                    Hair()
                    val goal = WellbeingRules.waterGoal(profile); val glasses = today?.waterGlasses ?: 0
                    LineRow(Icons.Rounded.LocalDrink, "Agua", "$glasses de $goal vasos", Fx.Sky) {
                        Row { IconButton({ scope.launch { repo.addWater(-1) } }, enabled = glasses > 0) { Icon(Icons.Rounded.Remove, "Quitar un vaso", tint = Fx.Sub) }; IconButton({ scope.launch { repo.addWater(1) } }) { Icon(Icons.Rounded.Add, "Agregar un vaso", tint = Fx.Sky) } }
                    }
                    Hair()
                    val r = WellbeingRules.readiness(today)
                    LineRow(Icons.Rounded.Spa, r?.label ?: "¿Cómo llegas hoy?", if (r == null) "Sueño, energía y molestias, en 20 segundos" else "Toca para actualizar tu chequeo",
                        when (r) { Readiness.STOP -> Fx.Danger; Readiness.GO -> Fx.Lime; null -> Fx.Blue; else -> Fx.Gold }, onClick = { showCheckin = true })
                }

                Pending(s, nav)
                Goals.next(s, remember(s) { Achievements.all(s) })?.let { g ->
                    ForjaCard(onClick = { when (g.route) { "train" -> goToTab(1); null -> Unit; else -> nav.navigate(g.route) } }) {
                        Row { Text("Lo próximo: ${g.title.replaceFirstChar { it.lowercase() }}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f)); Text("${g.done} de ${g.total}", style = MaterialTheme.typography.titleSmall, color = Fx.Lime) }
                        Text(g.detail, style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
                        StepBar(g.done, g.total, Modifier.padding(top = 10.dp))
                    }
                }

                Text("Ir a", style = MaterialTheme.typography.titleLarge)
                listOf(
                    listOf(Triple("Clases", Icons.Rounded.Groups, "classes") to Fx.Pink, Triple("Ejercicios", Icons.Rounded.MenuBook, "exercises") to Fx.Sky, Triple("Dolor", Icons.Rounded.Healing, "injury") to Fx.Danger),
                    listOf(Triple("Mi registro", Icons.Rounded.CalendarMonth, "diary") to Fx.Lime, Triple("Medidas", Icons.Rounded.Straighten, "measures") to Fx.Blue, Triple("Comida", Icons.Rounded.Restaurant, "diary?tab=1") to Fx.Gold),
                    listOf(Triple("Logros", Icons.Rounded.EmojiEvents, "achievements") to Fx.Gold, Triple("Avisos", Icons.Rounded.Notifications, "alerts") to Fx.Violet, Triple("Google", Icons.Rounded.CloudUpload, "backup") to Fx.Sky),
                ).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { (t, c) -> ShortcutTile(t.first, t.second, c, Modifier.weight(1f)) { nav.navigate(t.third) } } } }
            }
        }
        if (!tourDone) Tour { scope.launch { repo.settings.setTourDone() } }
    }
    NewAchievement(s)

    if (showLog) {
        val sp = profile.sportOn(date.dayOfWeek.value)
        QuickLogSheet(sp?.let { if (it.sport.team) SessionType.SPORT_TEAM else SessionType.SPORT_SOLO } ?: SessionType.GYM, sp?.sport?.label, sp?.minutes ?: profile.minutesPerSession, { showLog = false }) { showLog = false; nav.navigate("log") }
    }
    if (showFood) FoodSheet(today) { showFood = false }
    if (showCheckin) CheckinSheet(today) { showCheckin = false }
    if (showChange) ChangeTodaySheet(profile, routineIndex, { showChange = false }) { showChange = false; showLog = true }
    if (showAdapt) AdaptSheet(today, personality, profile.name, version, { showAdapt = false }) { a -> scope.launch { repo.setAdaptation(a) } }

    crash?.let { report ->
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { CrashReporter.clear(context); crash = null },
            title = { Text("Forja se cerró la última vez") },
            text = { Column { Text("¿Enviamos el reporte para arreglarlo? Se abrirá GitHub con el error ya escrito."); Spacer(Modifier.height(8.dp)); OutlinedTextField(note, { note = it }, label = { Text("¿Qué estabas haciendo? (opcional)") }) } },
            confirmButton = { TextButton({ CrashReporter.send(context, report, note); crash = null }) { Text("Enviar reporte") } },
            dismissButton = { TextButton({ CrashReporter.clear(context); crash = null }) { Text("Ahora no") } },
        )
    }
}

private fun greeting(): String = when (java.time.LocalTime.now().hour) { in 5..11 -> "Buen día"; in 12..19 -> "Buenas tardes"; else -> "Buenas noches" }

/** Una frase de estado: reconoce lo hecho o invita a volver, sin reproches. */
private fun statusLine(s: Snapshot, st: StreakState): String = when {
    s.sessions.isEmpty() -> "Tu cordillera empieza hoy"
    s.comingBack -> "Qué bueno verte de nuevo"
    st.train > 0 -> "Racha de ${st.train} ${if (st.train == 1) "día" else "días"}" + if (st.shields > 0) " y ${st.shields} ${if (st.shields == 1) "escudo" else "escudos"}" else ""
    else -> "Cada cumbre es un día que te moviste"
}

/** Un solo pendiente a la vez. */
@Composable
private fun Pending(s: Snapshot, nav: NavController) {
    val repo = LocalRepo.current
    var missing by remember { mutableStateOf(0) }
    LaunchedEffect(s.entry, s.days.size) { missing = repo.missingDays().size }
    val measures by repo.measures.collectAsState(initial = emptyList())
    val weeks by repo.settings.measureWeeks.collectAsState(initial = 4)
    val now = s.today.toEpochDay()
    val due = s.injuries.firstOrNull { now >= it.nextCheck }; val last = measures.lastOrNull()
    when {
        due != null -> Group { LineRow(Icons.Rounded.Healing, "¿Cómo sigue ${InjuryRules.label(due)}?", "Con tu respuesta ajusto la rutina", Fx.Danger, onClick = { nav.navigate("injury") }) }
        missing > 0 -> Group { LineRow(Icons.Rounded.EditCalendar, if (missing == 1) "Un día sin anotar" else "$missing días sin anotar", "Si entrenaste o comiste sano, márcalo aquí", Fx.Gold, onClick = { nav.navigate("diary") }) }
        last != null && now - last.epochDay >= weeks * 7 -> Group { LineRow(Icons.Rounded.Straighten, "Toca medirte de nuevo", "Pasaron ${(now - last.epochDay) / 7} semanas desde tu última evaluación", Fx.Blue, onClick = { nav.navigate("measures?add=true") }) }
    }
}

/** Celebra un logro nuevo una sola vez. Los que ya tenías al actualizar no aparecen todos juntos. */
@Composable
private fun NewAchievement(s: Snapshot) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    var show by remember { mutableStateOf<Achievement?>(null) }
    LaunchedEffect(s) {
        val earned = Achievements.all(s).filter { it.earned }
        val seen = repo.settings.seenAchievements.first()
        if (seen == null) repo.settings.setSeenAchievements(if (s.sessions.size <= 1) emptySet() else earned.map { it.id }.toSet())
        else show = earned.firstOrNull { it.id !in seen }
    }
    val a = show ?: return
    val close = { scope.launch { repo.settings.setSeenAchievements(Achievements.all(s).filter { it.earned }.map { it.id }.toSet()) }; show = null }
    ModalBottomSheet(onDismissRequest = { close() }, containerColor = Fx.Surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Peak(true, 96.dp)
            Text(a.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Text("Lo lograste: ${a.how.replaceFirstChar { it.lowercase() }}.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft, textAlign = TextAlign.Center)
            PrimaryButton("Seguir", Modifier.fillMaxWidth()) { close() }
        }
    }
}

@Composable
private fun Tour(onDone: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0x99081A20)).clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {}, contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.padding(20.dp).fillMaxWidth().clip(Rx.Card).background(Fx.Surface).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Así funciona tu Inicio", style = MaterialTheme.typography.headlineSmall)
            Text("Cada cumbre es un día que te moviste; mientras más minutos, más alta. Las montañas de atrás son tus semanas anteriores.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
            Text("El botón naranjo siempre es lo que toca hoy. Los días de descanso no cortan tu racha, y cada 7 días ganas un escudo por si un día no puedes.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
            PrimaryButton("Entendido", Modifier.fillMaxWidth(), onClick = onDone)
        }
    }
}
