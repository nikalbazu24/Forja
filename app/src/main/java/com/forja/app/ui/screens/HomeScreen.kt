@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.forja.app.ui.screens

import androidx.compose.ui.semantics.onClick
import androidx.compose.runtime.saveable.rememberSaveable
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.forja.app.ForjaApp
import com.forja.app.LocalRepo
import com.forja.app.crash.CrashReporter
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.GymClasses
import com.forja.app.data.Muscle
import com.forja.app.data.Personality
import com.forja.app.data.SessionType
import com.forja.app.domain.*
import com.forja.app.ui.components.*
import com.forja.app.domain.Looks
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.LocalBarSpace
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Recuerda cosas solo mientras la app está abierta. */
object SessionFlags {
    var askedNotifications = false
    var invite: String? = null
    /** Qué se ve en la pestaña Amigos: 0 el grupo, 1 tus amigos, 2 tu perfil. */
    var social by mutableStateOf(0)
    /** Lo que una notificación pidió abrir en Inicio: "comida" o "cambiar". */
    var openOnHome by mutableStateOf<String?>(null)
    /** Inicio pidió sacar una foto de la comida. */
    var shootFood by mutableStateOf(false)
}

/** Lo único que hay que decidir hoy: un título, una explicación y una acción. */
private class Today(
    val title: String, val sub: String, val action: String? = null, val run: () -> Unit = {},
    val other: String? = null, val runOther: () -> Unit = {}, val version: Boolean = false,
    /** Dato corto que acompaña al botón, por ejemplo los minutos. */
    val note: String = "",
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
    val planB by repo.planBToday.collectAsState(initial = null)
    val allSeconds by repo.seconds.collectAsState(initial = emptyList())
    val week by remember { repo.weekFlow() }.collectAsState(initial = emptyList())
    var showFood by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    var showCheckin by remember { mutableStateOf(false) }
    var showChange by remember { mutableStateOf(false) }
    var showAdapt by remember { mutableStateOf(false) }
    var peek by rememberSaveable { mutableStateOf(false) }
    val daySwaps by repo.daySwaps.collectAsState(initial = null)
    var cancel by remember { mutableStateOf(false) }
    var sendMine by remember { mutableStateOf<com.forja.app.data.SessionEntry?>(null) }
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
    val trained = today?.trained == true && !(s.onlyWatch && routineIndex >= 0)
    val stored = today?.adaptation?.let { runCatching { Adaptation.valueOf(it) }.getOrNull() }
    val mood = today?.mood ?: 0
    // Sin elección tuya, solo propongo lo mismo o algo más suave. Subir la exigencia siempre lo decides tú.
    val version = stored ?: (if (mood > 0) MoodRules.recommend(mood, today).takeIf { it != Adaptation.PLUS } else if (s.comingBack) Adaptation.SOFT else null) ?: HealthRules.version(today, s.watch, s.healthPrefs) ?: Adaptation.NORMAL
    val nextClass = resolved.classes.firstOrNull { c -> s.sessions.none { it.epochDay == epoch && it.type == SessionType.CLASS.name && it.title == c.name } }

    fun startRoutine() = nav.navigate("workout/$routineIndex?adapt=${version.name}")
    val w = workout
    val b = planB
    val homeDay = b?.takeIf { it.kind == PlanB.HOME && it.index == routineIndex && routineIndex >= 0 }?.home
    val undo = { scope.launch { repo.undoPlanB() }; Unit }
    // Tus otras rutinas para el día de tu plan que toca hoy.
    val seconds = if (routineIndex >= 0) allSeconds.filter { it.weekday == resolved.day!!.weekday } else emptyList()
    val now: Today = when {
        InjuryRules.stopsAll(s.injuries) -> Today("Hoy no se entrena", "Marcaste presión en el pecho o falta de aire. Primero que te vea un médico. Tu racha queda en pausa.", "Ver mi registro", { nav.navigate("injury") })
        w != null && !trained -> Today("Tienes una sesión abierta", "${w.title}. Todo lo que marcaste está guardado.", "Continuar donde quedé", { nav.navigate("workout/${w.index}?adapt=${w.adapt}") }, "Cancelar la rutina", { cancel = true })
        plan == null && profile.gymDays.isNotEmpty() -> Today("Armemos tu rutina", "Con tus objetivos, tus días y lo que tengas para entrenar. Toma un minuto.", "Crear mi rutina", { goToTab(1) }, "Registrar otra actividad", { showLog = true })
        trained && nextClass == null -> Today("Día cumplido", s.sessions.filter { it.epochDay == epoch }.let { l -> if (l.isEmpty()) "Ya marcaste tu entrenamiento de hoy." else l.joinToString(" y ") { it.title } + ", ${l.sumOf { it.minutes }} minutos." }, "Ver cómo voy", { goToTab(3) }, "Registrar otra actividad", { showLog = true })
        nextClass != null -> Today(nextClass.name, "Tu clase es a las ${nextClass.time}. ${GymClasses.get(nextClass.name).focus}." + if (routineIndex >= 0 && !trained) " También te toca ${resolved.day!!.title.lowercase()}." else "",
            "Ya fui a la clase", { scope.launch { repo.logSession(SessionType.CLASS, nextClass.name, GymClasses.get(nextClass.name).minutes, 7, "") } },
            if (routineIndex >= 0 && !trained) "Empezar mi rutina" else "Ver mis clases", { if (routineIndex >= 0 && !trained) startRoutine() else nav.navigate("classes") })
        b != null && b.kind == PlanB.MOVE && today?.swappedRest == true -> Today("Hoy descansas",
            (plan?.days?.getOrNull(b.index)?.title?.let { "$it queda para el ${dayLabel(java.time.LocalDate.ofEpochDay(b.target))}. " } ?: "Moviste tu entrenamiento a otro día. ") + "Tu racha sigue.",
            null, {}, "Deshacer el cambio", undo)
        homeDay != null -> MoodRules.apply(homeDay, version).let { d ->
            Today("Hoy toca ${homeDay.title.replaceFirstChar { it.lowercase() }}", (if (b?.second != null) "Tu segunda opción" else if (b?.withGear == true) "Con tus implementos" else "Sin implementos") + ". ${d.main.size} ejercicios", "Empezar", { startRoutine() }, if (b?.second != null) "Cambiar lo de hoy" else "Deshacer el cambio", if (b?.second != null) ({ showChange = true }) else undo, version = true, note = "${d.estimatedMinutes} min")
        }
        b != null && b.kind == PlanB.OUT && b.outing != null -> Today("Hoy sales a moverte", "${b.outing.kind.label}. Cuenta como tu entrenamiento de hoy.", "Ya fui", {
            scope.launch { repo.logSession(SessionType.CARDIO, b.outing.kind.label, b.outing.minutes, 6, "") }
        }, "Deshacer el cambio", undo, note = "${b.outing.minutes} min")
        today?.swappedRest == true -> Today("Hoy descansas", "Moviste tu entrenamiento a otro día de esta semana.", null, {}, "Deshacer el cambio", undo)
        resolved.day?.sport != null || (profile.sportOn(date.dayOfWeek.value) != null && routineIndex < 0) -> {
            val sp = profile.sportOn(date.dayOfWeek.value); val label = resolved.day?.sport?.label ?: sp!!.sport.label
            Today(label, "Tu deporte es el entrenamiento de hoy. Márcalo cuando vuelvas.", "Ya fui", {
                scope.launch { repo.logSession(if ((resolved.day?.sport ?: sp!!.sport).team) SessionType.SPORT_TEAM else SessionType.SPORT_SOLO, label, sp?.minutes ?: resolved.day!!.estimatedMinutes, 6, "") }
            }, "Hice otra cosa", { showLog = true })
        }
        routineIndex >= 0 -> MoodRules.apply(resolved.day!!, version).let { d ->
            Today("Hoy toca ${resolved.day.title.replaceFirstChar { it.lowercase() }}", "${d.main.size} ejercicios" + if (today?.swappedTraining == true) ". La moviste a hoy." else if (s.sessions.isEmpty()) ". Tu primera sesión." else "", "Empezar", { startRoutine() }, "Cambiar lo de hoy", { showChange = true }, version = true, note = "${d.estimatedMinutes} min")
        }
        restDay -> Today("Hoy toca descansar", "El descanso es parte del plan y no corta tu racha. Si quieres moverte, una caminata suave basta.", null, {}, "Registrar otra actividad", { showLog = true })
        else -> Today("Día libre", "Cualquier movimiento cuenta: una caminata, un partido o una clase.", "Registrar actividad", { showLog = true })
    }

    val marks = (0..6).map { i ->
        val d = date.minusDays((date.dayOfWeek.value - 1 - i).toLong())
        when {
            s.sessions.any { it.epochDay == d.toEpochDay() } || s.days.any { it.epochDay == d.toEpochDay() && it.trained } -> DayMark.DONE
            d == date -> DayMark.TODAY
            d.isAfter(date) && week.firstOrNull { it.epochDay == d.toEpochDay() }.let { e -> e?.swappedTraining == true || ((i + 1) in profile.activeDays && e?.swappedRest != true) } -> DayMark.PLANNED
            else -> DayMark.FREE
        }
    }
    val goal = profile.activeDays.size.coerceIn(1, 7); val active = marks.count { it == DayMark.DONE }

    // Lo que se enciende en el cuerpo: los músculos de la rutina de hoy, o los que más usa tu deporte.
    val stop = InjuryRules.stopsAll(s.injuries)
    val sport = resolved.day?.sport ?: profile.sportOn(date.dayOfWeek.value)?.sport?.takeIf { routineIndex < 0 }
    val muscles: List<Muscle> = remember(resolved, stop, sport, today, homeDay, b) {
        when {
            stop || today?.swappedRest == true -> emptyList()
            b?.kind == PlanB.OUT -> listOf(Muscle.QUADS, Muscle.GLUTES, Muscle.CALVES)
            routineIndex >= 0 -> (homeDay ?: resolved.day!!).main.mapNotNull { pe -> ExerciseLibrary.get(pe.exerciseId)?.let { it.primary to pe.sets } }
                .flatMap { (m, n) -> m.map { it to n } }.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }.entries.sortedByDescending { it.value }.map { it.key }.filter { it != Muscle.HEART }.take(4)
            sport != null -> buildList { if (sport.legHeavy) { add(Muscle.QUADS); add(Muscle.GLUTES); add(Muscle.CALVES) }; if (sport.upperHeavy) { add(Muscle.SHOULDERS); add(Muscle.BACK) } }.take(4)
            else -> emptyList()
        }
    }
    val help: List<Muscle> = remember(resolved, muscles, homeDay) { if (routineIndex >= 0 && muscles.isNotEmpty()) (homeDay ?: resolved.day!!).main.flatMap { ExerciseLibrary.get(it.exerciseId)?.secondary.orEmpty() }.distinct() - muscles.toSet() else emptyList() }
    var picked by remember(muscles) { mutableStateOf<Muscle?>(null) }
    var back by remember(muscles) { mutableStateOf(seenFromBack(muscles)) }

    Box(Modifier.fillMaxSize().background(Fx.Bg)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Column(
                Modifier.fillMaxWidth().background(Brush.radialGradient(0f to Fx.Glow, 1f to Fx.Glow.copy(alpha = 0f), radius = with(LocalDensity.current) { 230.dp.toPx() }))
                    .statusBarsPadding().padding(horizontal = 18.dp).padding(top = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.fillMaxWidth().height(52.dp)) {
                    Wordmark(25, Modifier.align(Alignment.Center))
                    Box(Modifier.align(Alignment.CenterEnd).size(52.dp).pressable({ nav.navigate("me") }), contentAlignment = Alignment.Center) { Avatar(profile.name.ifBlank { "Tú" }, photo, Looks.css(Fx.look.shade(Fx.dark).action), 46.dp, lit = false, on = Fx.OnAction) }
                }
                DuoInviteCard({ nav.navigate("compartida/$it") }) { nav.navigate("workout/-1?adapt=NORMAL") }
                Text(greeting() + (if (profile.name.isNotBlank()) ", ${profile.name}" else "") + if (s.comingBack) ". Qué bueno verte" else "", style = MaterialTheme.typography.bodyLarge, color = Fx.Sub, textAlign = TextAlign.Center)
                Text(now.title, style = MaterialTheme.typography.displayMedium.copy(fontSize = if (now.title.length > 22) 27.sp else 32.sp, lineHeight = 35.sp, letterSpacing = (-0.8).sp), textAlign = TextAlign.Center)
                if (now.sub.isNotBlank()) Text(now.sub, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                GroupHome(date) { SessionFlags.social = 0; goToTab(5) }
                // Tu semana es el anillo; lo que toca hoy, el cuerpo; tu racha, la llama encima de los dos.
                val flame = when {
                    stop -> StreakMood.PAUSED
                    trained -> StreakMood.LIT
                    restDay || today?.swappedRest == true -> StreakMood.RESTING
                    else -> StreakMood.WAITING
                }
                Box(Modifier.fillMaxWidth().padding(top = 8.dp).height(352.dp)) {
                    SegRing(goal, active.coerceAtMost(goal), 303.dp, 11.dp, "$active de $goal días esta semana", Modifier.align(Alignment.TopCenter).offset(y = 44.dp), disc = Fx.Surface)
                    BodyRelief(if (picked == null) muscles else listOf(picked!!), if (picked == null) help else muscles - picked!!, back, close = picked == Muscle.CALVES, Modifier.fillMaxSize())
                }
                val turn = if (back) "Ver de frente" else "Ver de espalda"
                Row(Modifier.clearAndSetSemantics { contentDescription = turn; onClick { back = !back; picked = null; true } }.pressable({ back = !back; picked = null }).clip(Rx.Round).background(Fx.Surface).heightIn(min = 40.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.SwapHoriz, null, modifier = Modifier.size(18.dp)); Text(turn, style = MaterialTheme.typography.labelMedium)
                }
                // Pudo se asoma detrás de tus tres datos y te dice cómo va el día.
                val pudo = PudoRules.mood(trained, stop, w != null, restDay || today?.swappedRest == true, streak.train, s.daysSinceLast, java.time.LocalTime.now().hour)
                PudoSays(pudo, PudoRules.line(pudo, epoch), streakLine(streak, flame), Modifier.padding(top = 4.dp).offset(y = 10.dp), size = 132.dp) { goToTab(4) }
                StatsBar(streak.train, flame, active, goal, streak.food, Modifier, { goToTab(3) }, { goToTab(3) }) { goToTab(2) }
                if (muscles.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    muscles.forEach { m ->
                        val on = picked == m
                        Box(Modifier.weight(m.short.length.coerceAtLeast(6).toFloat()).pressable({ if (on) picked = null else { picked = m; back = seenFromBack(listOf(m)) } }).clip(Rx.Round).background(if (on) Fx.Ink else Fx.Surface).heightIn(min = 46.dp), contentAlignment = Alignment.Center) {
                            Text(m.short, style = MaterialTheme.typography.labelMedium, color = if (on) Fx.OnInk else Fx.Text, maxLines = 1, softWrap = false)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                // Lo de hoy, con los cambios que hiciste, para mirarlo antes de partir.
                val look = if (now.version && routineIndex >= 0) (homeDay ?: resolved.day)?.let { d ->
                    MoodRules.apply(d, version).let { x -> daySwaps?.takeIf { it.first == routineIndex }?.let { applySwaps(x, it.second) } ?: x }
                } else null
                if (seconds.isNotEmpty() && now.version) {
                    val names = listOf(if (com.forja.app.data.Equipment.GYM in profile.equipment) "Gimnasio" else "Tu plan") + seconds.map { it.way.brief }
                    Segmented(names, seconds.indexOfFirst { it.way == b?.second && homeDay != null } + 1, Modifier.padding(bottom = 10.dp)) { i ->
                        scope.launch { if (i == 0) { if (homeDay != null) repo.undoPlanB() } else repo.useSecond(seconds[i - 1]) }
                    }
                }
                now.action?.let { a ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.weight(1.35f).pressable(now.run).clip(Rx.Round).background(Fx.Action).heightIn(min = 68.dp).padding(start = 24.dp, end = 9.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(a, style = MaterialTheme.typography.titleLarge, color = Fx.OnAction, modifier = Modifier.weight(1f))
                            if (look == null && now.note.isNotBlank()) Text(now.note, style = MaterialTheme.typography.titleSmall, color = Fx.OnAction, modifier = Modifier.padding(end = 12.dp))
                            Box(Modifier.size(50.dp).clip(CircleShape).background(Fx.OnAction), contentAlignment = Alignment.Center) { Icon(if (now.version || w != null) Icons.Rounded.PlayArrow else Icons.AutoMirrored.Rounded.ArrowForward, null, tint = if (Fx.look.id == Looks.DEFAULT) Color(0xFF18181B) else Fx.Action) }
                        }
                        if (look != null) Box(Modifier.weight(1f).pressable({ peek = true }).clip(Rx.Round).background(Fx.Second).heightIn(min = 68.dp), contentAlignment = Alignment.Center) {
                            Text("Ver rutina", style = MaterialTheme.typography.titleMedium, color = Fx.OnSecond)
                        }
                    }
                }
                if (peek && look != null) RoutinePeek(look, { peek = false; nav.navigate("exercise/$it") }, { peek = false; startRoutine() }) { peek = false }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    if (now.version) Row(Modifier.pressable({ showAdapt = true }).heightIn(min = 50.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (version == Adaptation.NORMAL) "Versión completa" else version.label, style = MaterialTheme.typography.labelLarge); Icon(Icons.Rounded.ExpandMore, "Cambiar versión")
                    }
                    now.other?.let { Text(it, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, modifier = Modifier.pressable(now.runOther).heightIn(min = 50.dp).wrapContentHeight().padding(horizontal = 14.dp)) }
                }
            }

            // Terminaste solo: igual se la puedes mandar a un amigo.
            val mine = s.sessions.firstOrNull { it.epochDay == epoch && it.type == SessionType.ROUTINE.name && " · con " !in it.title }
            if (trained && mine != null) Text("Compartir mi rutina de hoy", style = MaterialTheme.typography.labelLarge, color = Fx.Ember, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().pressable({ sendMine = mine }).heightIn(min = 48.dp).wrapContentHeight())
            // La rutina de hoy usa máquinas: si no hay, se arma con lo propio.
            if (homeDay == null && seconds.isEmpty() && routineIndex >= 0 && !trained && now.version && resolved.day?.main.orEmpty().any { ExerciseLibrary.get(it.exerciseId)?.equipment == com.forja.app.data.Equipment.GYM })
                Text("¿No tienes máquinas?", style = MaterialTheme.typography.labelLarge, color = Fx.Ember, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().pressable({ nav.navigate("planb/casa") }).heightIn(min = 48.dp).wrapContentHeight())
            Column(Modifier.padding(horizontal = 18.dp).padding(top = if (now.other == null && !now.version) 16.dp else 4.dp, bottom = 28.dp + LocalBarSpace.current), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                PainHome(s.injuries, epoch) { nav.navigate("injury?id=$it") }
                ForjaCard(onClick = { nav.navigate("diary") }, padding = PaddingValues(horizontal = 14.dp, vertical = 16.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { marks.forEachIndexed { i, m -> WeekDot(date.plusDays((i + 1 - date.dayOfWeek.value).toLong()), m, i + 1 == date.dayOfWeek.value) } }
                    Text(statusLine(s, streak), style = MaterialTheme.typography.bodyMedium, color = Fx.Soft, modifier = Modifier.padding(top = 12.dp, start = 4.dp))
                }

                GroupInvite { SessionFlags.social = 0; goToTab(5) }
                HealthHome(s, now.version, version, nav)

                Text("Tus hábitos de hoy", style = MaterialTheme.typography.titleLarge)
                val meals by remember(date) { repo.meals(date, date) }.collectAsState(initial = emptyList())
                val foodPrefs by repo.settings.foodPrefs.collectAsState(initial = com.forja.app.domain.FoodPrefs())
                FoodHomeCard(meals, today?.foodLevel?.takeIf { it > 0 } ?: if (today?.ateWell == true) 1 else 0, foodPrefs.showKcal(profile), { goToTab(2) }, { SessionFlags.shootFood = true; goToTab(2) }, { showFood = true }) { l -> scope.launch { repo.setFood(l) } }
                WaterCard(today?.waterMl ?: 0, profile) { w -> HealthRules.water(s.watch, s.healthPrefs, w, profile) }
                Group {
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
                    val fromWatch = today?.checkinDone != true && (today?.sleepHours ?: 0f) > 0f
                    val r = if (fromWatch) null else WellbeingRules.readiness(today)
                    LineRow(Icons.Rounded.Spa, r?.label ?: "¿Cómo llegas hoy?", if (fromWatch) "Tu reloj ya anotó tu sueño. Falta tu energía" else if (r == null) "Sueño, energía y molestias, en 20 segundos" else "Toca para actualizar tu chequeo",
                        when (r) { Readiness.STOP -> Fx.Danger; Readiness.GO -> Fx.Lime; null -> Fx.Blue; else -> Fx.Gold }, onClick = { showCheckin = true })
                }

                Pending(s, nav)
                Text("Ir a", style = MaterialTheme.typography.titleLarge)
                ForjaCard(padding = PaddingValues(horizontal = 10.dp, vertical = 18.dp)) {
                    listOf(
                        listOf(Triple("Clases", Icons.Rounded.Event, "classes"), Triple("Registro", Icons.Rounded.EditCalendar, "diary"), Triple("Medidas", Icons.Rounded.Straighten, "measures"), Triple("Molestias", Icons.Rounded.Healing, "injury")),
                        listOf(Triple("Amigos", Icons.Rounded.Groups, "team"), Triple("Ejercicios", Icons.Rounded.FitnessCenter, "exercises"), Triple("Mi mes", Icons.Rounded.CalendarMonth, "diary?tab=1"), Triple("Logros", Icons.Rounded.EmojiEvents, "achievements")),
                        listOf(Triple("Fuerza", Icons.Rounded.TrendingUp, "progress/strength"), Triple("Avisos", Icons.Rounded.Notifications, "alerts"), Triple("Widgets", Icons.Rounded.Widgets, "widgets"), Triple("Respaldo", Icons.Rounded.CloudUpload, "backup")),
                    ).forEachIndexed { i, row -> if (i > 0) Spacer(Modifier.height(16.dp)); Row { row.forEach { t -> ShortcutTile(t.first, t.second, Modifier.weight(1f)) { if (t.third == "team") { SessionFlags.social = 1; goToTab(5) } else nav.navigate(t.third) } } } }
                }
                // Solo datos que registraste: lo que no existe, no aparece.
                val weight by repo.measures.collectAsState(initial = emptyList())
                val data = listOfNotNull(
                    today?.takeIf { it.checkinDone && it.sleepHours > 0 }?.let { Triple(Icons.Rounded.Bedtime, "${MeasureRules.fmt(it.sleepHours)} h", "Dormiste") },
                    weight.lastOrNull()?.let { MeasureRules.values(it)["peso"] }?.let { Triple(Icons.Rounded.Straighten, "${MeasureRules.fmt(it)} kg", "Peso") },
                )
                if (data.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    data.forEach { (ic, v, n) -> ForjaCard(Modifier.weight(1f), padding = PaddingValues(14.dp)) { Icon(ic, null, tint = Fx.Ring); Text(v, style = MaterialTheme.typography.titleLarge, maxLines = 1, modifier = Modifier.padding(top = 6.dp)); Text(n, style = MaterialTheme.typography.bodySmall, color = Fx.Sub) } }
                }
            }
        }
        if (!tourDone) Tour { scope.launch { repo.settings.setTourDone() } }
    }
    NewAchievement(s)

    if (showLog) {
        val sp = profile.sportOn(date.dayOfWeek.value)
        QuickLogSheet(profile, if (sp != null) listOf("Deporte") else emptyList(), { showLog = false }) { showLog = false; nav.navigate("log") }
    }
    if (showFood) FoodSheet(today) { showFood = false }
    if (showCheckin) CheckinSheet(today) { showCheckin = false }
    if (showChange) ChangeTodaySheet(routineIndex, { showChange = false }, { showChange = false; showLog = true }, seconds.filter { it.way != b?.second || homeDay == null }, back = homeDay != null, { s -> showChange = false; scope.launch { if (s == null) repo.undoPlanB() else repo.useSecond(s) } },
        { showChange = false; PudoAsk.open(resolved.day!!.weekday); goToTab(4) }) { showChange = false; nav.navigate("planb/$it") }
    if (showAdapt) AdaptSheet(today, personality, profile.name, version, { showAdapt = false }) { a -> scope.launch { repo.setAdaptation(a) } }

    sendMine?.let { x -> SendRoutineSheet(x) { sendMine = null } }
    if (cancel) AlertDialog(
        onDismissRequest = { cancel = false }, containerColor = Fx.Surface,
        title = { Text("¿Cancelar la rutina?") },
        text = { Text("Se borran las series que marcaste hoy y el día queda sin entrenar. No se puede deshacer.") },
        confirmButton = { TextButton({ cancel = false; scope.launch { repo.cancelWorkout() } }) { Text("Sí, cancelarla", color = Fx.Danger) } },
        dismissButton = { TextButton({ cancel = false }) { Text("No, volver", color = Fx.Sub) } },
    )

    crash?.let { report ->
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { CrashReporter.clear(context); crash = null },
            title = { Text("Forja se cerró la última vez") },
            text = { Column { Text("¿Envías el reporte para arreglarlo? Lleva el error, la versión de Forja y el modelo de tu teléfono."); Spacer(Modifier.height(8.dp)); OutlinedTextField(note, { note = it }, label = { Text("¿Qué estabas haciendo? (opcional)") }) } },
            confirmButton = { TextButton({ crash = null; scope.launch { runCatching { CrashReporter.send(context, report, note) } } }) { Text("Enviar reporte") } },
            dismissButton = { TextButton({ CrashReporter.clear(context); crash = null }) { Text("Ahora no") } },
        )
    }
}

private enum class DayMark { DONE, TODAY, PLANNED, FREE }

@Composable
private fun WeekDot(d: java.time.LocalDate, m: DayMark, today: Boolean) {
    val say = when (m) { DayMark.DONE -> "hecho"; DayMark.TODAY -> "hoy"; DayMark.PLANNED -> "planificado"; DayMark.FREE -> "libre" }
    Column(Modifier.clearAndSetSemantics { contentDescription = "${d.dayOfMonth}, $say" }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text("LMXJVSD"[d.dayOfWeek.value - 1].toString(), style = MaterialTheme.typography.labelMedium, color = if (today) Fx.Text else Fx.Sub)
        Box(Modifier.size(40.dp).clip(CircleShape).background(when (m) { DayMark.DONE -> Fx.Action; DayMark.TODAY -> Fx.Ink; else -> Fx.Surface2 }).then(if (m == DayMark.PLANNED) Modifier.border(2.dp, Fx.Sub, CircleShape) else Modifier), contentAlignment = Alignment.Center) {
            if (m == DayMark.DONE) Icon(Icons.Rounded.Check, null, tint = Fx.OnAction, modifier = Modifier.size(20.dp))
            else Text("${d.dayOfMonth}", style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp), color = if (m == DayMark.TODAY) Fx.OnInk else Fx.Text)
        }
    }
}

private fun greeting(): String = when (java.time.LocalTime.now().hour) { in 5..11 -> "Buen día"; in 12..19 -> "Buenas tardes"; else -> "Buenas noches" }

/** La frase bajo el anillo: celebra si ya entrenaste o invita a encender la racha hoy. */
private fun streakLine(st: StreakState, mood: StreakMood): String = when (mood) {
    StreakMood.LIT -> if (st.train > 1 && st.train >= st.bestTrain) "Encendida hoy: es tu mejor racha" else "Encendida hoy, sigue así"
    StreakMood.WAITING -> if (st.train == 0) "Entrena hoy y empieza tu racha" else "Entrena hoy y llegas a ${st.train + 1}"
    StreakMood.RESTING -> "Hoy descansas y tu racha sigue"
    StreakMood.PAUSED -> "Tu racha queda en pausa mientras te recuperas"
}

/** Una frase de estado: reconoce lo hecho o invita a volver, sin reproches. */
private fun statusLine(s: Snapshot, st: StreakState): String = when {
    s.sessions.isEmpty() -> "Tu primera semana empieza hoy"
    s.comingBack -> "Qué bueno verte de nuevo"
    // La racha ya va grande encima del anillo: aquí solo los escudos, para no repetirla.
    st.shields > 0 -> "Tienes ${st.shields} ${if (st.shields == 1) "escudo" else "escudos"} por si un día no puedes"
    else -> "Cada día que te mueves llena un tramo del anillo"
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
    val last = measures.lastOrNull()
    when {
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
            Medal(true, 96.dp)
            Text(a.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Text("Lo lograste: ${a.how.replaceFirstChar { it.lowercase() }}.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft, textAlign = TextAlign.Center)
            PrimaryButton("Seguir", Modifier.fillMaxWidth()) { close() }
        }
    }
}

@Composable
private fun Tour(onDone: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0x99101012)).clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {}, contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.padding(20.dp).fillMaxWidth().clip(Rx.Card).background(Fx.Surface).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Así funciona tu Inicio", style = MaterialTheme.typography.headlineSmall)
            Text("El cuerpo muestra los músculos que trabajas hoy: toca uno para verlo de cerca. El anillo es tu semana, y cada día que te mueves llena un tramo.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
            Text("El botón grande siempre es lo que toca hoy. Los días de descanso no cortan tu racha, y cada 7 días ganas un escudo por si un día no puedes.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
            PrimaryButton("Entendido", Modifier.fillMaxWidth(), onClick = onDone)
        }
    }
}
