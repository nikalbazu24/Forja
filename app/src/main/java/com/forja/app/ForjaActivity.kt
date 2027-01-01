package com.forja.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.forja.app.data.ForjaRepository
import kotlinx.coroutines.launch
import com.forja.app.ui.screens.ExerciseDetailScreen
import com.forja.app.ui.screens.LogScreen
import com.forja.app.ui.screens.MainTabs
import com.forja.app.ui.screens.OnboardingScreen
import com.forja.app.ui.screens.ProfileScreen
import com.forja.app.ui.screens.WidgetsScreen
import com.forja.app.ui.screens.WorkoutScreen
import com.forja.app.ui.theme.ForjaTheme
import com.forja.app.ui.theme.Fx

val LocalRepo = staticCompositionLocalOf<ForjaRepository> { error("Repositorio no disponible") }

class ForjaActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = (application as ForjaApp).repo
        Invite.parseGroup(intent?.data)?.let { Invite.group = it } ?: Invite.parse(intent?.data)?.let { Invite.code = it }
        if (savedInstanceState == null) intent?.getStringExtra(com.forja.app.work.DeepLink.EXTRA)?.let { com.forja.app.work.DeepLink.route = it }
        // La entrada se ve al abrir la app desde cero, no al llegar por un aviso o una invitación.
        if (firstOpen && savedInstanceState == null && com.forja.app.work.DeepLink.route == null && Invite.code == null && Invite.group == null) com.forja.app.ui.screens.IntroState.pending = true
        firstOpen = false
        setContent {
            val theme by repo.settings.theme.collectAsState(initial = null)
            ForjaTheme(runCatching { com.forja.app.ui.theme.ThemeMode.valueOf(theme ?: "SYSTEM") }.getOrDefault(com.forja.app.ui.theme.ThemeMode.SYSTEM)) {
                CompositionLocalProvider(LocalRepo provides repo) {
                    Box(Modifier.fillMaxSize().background(Fx.Bg)) { ForjaRoot() }
                }
            }
        }
    }

    private companion object { var firstOpen = true }

    override fun onStop() { super.onStop(); AppIcon.leaving(this) }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        Invite.parseGroup(intent.data)?.let { Invite.group = it } ?: Invite.parse(intent.data)?.let { Invite.code = it }
        intent.getStringExtra(com.forja.app.work.DeepLink.EXTRA)?.let { com.forja.app.work.DeepLink.route = it }
    }
}

@Composable
private fun ForjaRoot() {
    val repo = LocalRepo.current
    val onboarded: Boolean? by repo.settings.onboarded.collectAsState(initial = null)
    val introOn: Boolean? by repo.settings.intro.collectAsState(initial = null)
    val flags = com.forja.app.ui.screens.IntroState
    LaunchedEffect(Unit) { repo.refreshAge(); repo.settleStreaks() }
    // Cada vez que vuelves a la app se traen los datos nuevos del reloj.
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { val job = scope.launch { runCatching { repo.health.sync() } }; onPauseOrDispose { job.cancel() } }
    LaunchedEffect(introOn) { if (introOn == false) flags.pending = false }

    AnimatedContent(
        targetState = if (introOn == null) Stage.WAIT else if (flags.pending && introOn == true) Stage.INTRO else when (onboarded) { null -> Stage.WAIT; false -> Stage.SETUP; true -> Stage.APP },
        transitionSpec = { fadeIn(tween(400)) togetherWith fadeOut(tween(250)) },
        label = "root",
    ) { state ->
        when (state) {
            Stage.WAIT -> Box(Modifier.fillMaxSize())
            Stage.INTRO -> com.forja.app.ui.screens.IntroScreen { flags.pending = false }
            Stage.SETUP -> OnboardingScreen()
            Stage.APP -> com.forja.app.ui.screens.SurveyHost { com.forja.app.ui.screens.MoodHost { AppNav() } }
        }
    }
    if (flags.replay) com.forja.app.ui.screens.IntroScreen { flags.replay = false }
}

private enum class Stage { WAIT, INTRO, SETUP, APP }

@Composable
private fun AppNav() {
    val nav = rememberNavController()
    val repo = LocalRepo.current
    // Una notificación abre directo lo que hay que hacer.
    LaunchedEffect(com.forja.app.work.DeepLink.route) {
        val asked = com.forja.app.work.DeepLink.route ?: return@LaunchedEffect
        val target = when (asked) {
            "hoy" -> repo.todayRoute()
            "corta" -> repo.todayRoute(express = true)
            "inicio" -> { com.forja.app.work.DeepLink.tab = 0; null }
            "grupo" -> { com.forja.app.ui.screens.SessionFlags.social = 0; com.forja.app.work.DeepLink.tab = 5; null }
            "comida", "cambiar" -> { com.forja.app.ui.screens.SessionFlags.openOnHome = asked; null }
            else -> asked
        }
        nav.popBackStack("tabs", inclusive = false)
        if (target != null) nav.navigate(target)
        com.forja.app.work.DeepLink.route = null
    }
    Store.OnOpen()
    // El ícono del teléfono solo cambia si sales desde una de estas pantallas, nunca a mitad de un entrenamiento.
    androidx.compose.runtime.DisposableEffect(nav) {
        val l = androidx.navigation.NavController.OnDestinationChangedListener { _, d, _ -> AppIcon.calm = d.route in setOf("tabs", "settings", "colors", "me") }
        nav.addOnDestinationChangedListener(l)
        onDispose { nav.removeOnDestinationChangedListener(l); AppIcon.calm = false }
    }
    val enter = slideInHorizontally(tween(320)) { it / 3 } + fadeIn(tween(320))
    val exit = slideOutHorizontally(tween(320)) { -it / 5 } + fadeOut(tween(200))
    val popEnter = slideInHorizontally(tween(320)) { -it / 5 } + fadeIn(tween(320))
    val popExit = slideOutHorizontally(tween(320)) { it / 3 } + fadeOut(tween(200))
    NavHost(
        navController = nav, startDestination = "tabs",
        enterTransition = { enter }, exitTransition = { exit },
        popEnterTransition = { popEnter }, popExitTransition = { popExit },
    ) {
        composable("tabs") { MainTabs(nav) }
        composable(
            "workout/{day}?adapt={adapt}",
            arguments = listOf(
                navArgument("day") { type = NavType.IntType },
                navArgument("adapt") { type = NavType.StringType; defaultValue = "NORMAL" },
            ),
        ) {
            val adapt = runCatching { com.forja.app.domain.Adaptation.valueOf(it.arguments?.getString("adapt") ?: "NORMAL") }
                .getOrDefault(com.forja.app.domain.Adaptation.NORMAL)
            WorkoutScreen(dayIndex = it.arguments?.getInt("day") ?: 0, adaptation = adapt, onExercise = { e -> nav.navigate("exercise/$e") }, onNoMachines = { nav.popBackStack(); nav.navigate("planb/casa") }, onExit = { nav.popBackStack() })
        }
        // Plan B del día: reagendar, entrenar en casa (con foto a tus implementos) o salir.
        composable("planb/mover") { com.forja.app.ui.screens.MoveScreen(onDone = { nav.popBackStack("tabs", inclusive = false) }) { nav.popBackStack() } }
        composable("planb/casa") { com.forja.app.ui.screens.HomeTrainScreen(onDone = { nav.popBackStack("tabs", inclusive = false) }, onPhoto = { nav.navigate("planb/foto") }) { nav.popBackStack() } }
        composable("planb/foto") { com.forja.app.ui.screens.GearCameraScreen { nav.popBackStack() } }
        composable("planb/salir") { com.forja.app.ui.screens.OutingScreen(onDone = { nav.popBackStack("tabs", inclusive = false) }) { nav.popBackStack() } }
        composable("exercise/{id}") {
            ExerciseDetailScreen(id = it.arguments?.getString("id").orEmpty(), onBack = { nav.popBackStack() }, onOther = { o -> nav.navigate("exercise/$o") })
        }
        composable("backup") { com.forja.app.ui.screens.BackupScreen(onBack = { nav.popBackStack() }) }
        composable("classes") { com.forja.app.ui.screens.ClassesScreen { nav.popBackStack() } }
        composable("injury?id={id}", arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L })) { com.forja.app.ui.screens.InjuryScreen(it.arguments?.getLong("id") ?: 0L) { nav.popBackStack() } }
        composable("food_camera/{day}/{slot}", arguments = listOf(navArgument("day") { type = NavType.LongType }, navArgument("slot") { type = NavType.IntType })) {
            com.forja.app.ui.screens.FoodCameraScreen(it.arguments!!.getLong("day"), it.arguments!!.getInt("slot")) { nav.popBackStack("tabs", inclusive = false) }
        }
        composable("health") { com.forja.app.ui.screens.HealthScreen(nav) { nav.popBackStack() } }
        composable("settings") { com.forja.app.ui.screens.SettingsScreen(nav) { nav.popBackStack() } }
        composable("colors") { com.forja.app.ui.screens.ColorsScreen { nav.popBackStack() } }
        composable("privacy") { com.forja.app.ui.screens.PrivacyScreen(nav) { nav.popBackStack() } }
        composable("reports") { com.forja.app.ui.screens.ReportsScreen { nav.popBackStack() } }
        composable("alerts") { com.forja.app.ui.screens.AlertsScreen { nav.popBackStack() } }
        composable("records") { com.forja.app.ui.screens.StrengthScreen({ nav.popBackStack() }) { nav.navigate("exercise/$it") } }
        composable("progress/strength") { com.forja.app.ui.screens.StrengthScreen({ nav.popBackStack() }) { nav.navigate("exercise/$it") } }
        composable("progress/muscles") { com.forja.app.ui.screens.MusclesScreen { nav.popBackStack() } }
        composable("achievements") { com.forja.app.ui.screens.AchievementsScreen { nav.popBackStack() } }
        composable("routine_edit?day={day}", arguments = listOf(navArgument("day") { type = NavType.IntType; defaultValue = -1 })) {
            com.forja.app.ui.screens.RoutineEditScreen(it.arguments?.getInt("day") ?: -1, nav) { nav.popBackStack() }
        }
        composable("team") { com.forja.app.ui.screens.TeamScreen(nav) { nav.popBackStack() } }
        composable("group_new") { com.forja.app.ui.screens.GroupNewScreen { nav.popBackStack() } }
        composable("compartida/{id}") { com.forja.app.ui.screens.SharedScreen(it.arguments?.getString("id")?.toLongOrNull() ?: 0L, nav) { nav.popBackStack() } }
        composable("calistenia") { com.forja.app.ui.screens.CalisthenicsScreen(nav) { nav.popBackStack() } }
        composable("escalera/{id}") { com.forja.app.ui.screens.LadderScreen(it.arguments?.getString("id").orEmpty(), nav) { nav.popBackStack() } }
        composable("cali_rutina/{id}") { com.forja.app.ui.screens.CaliRoutineScreen(it.arguments?.getString("id").orEmpty(), nav) { nav.popBackStack() } }
        composable("cali_meta/{id}") { com.forja.app.ui.screens.SkillScreen(it.arguments?.getString("id").orEmpty(), nav) { nav.popBackStack() } }
        composable("me") { com.forja.app.ui.screens.MeScreen(nav) { nav.popBackStack() } }
        composable("measures?add={add}", arguments = listOf(navArgument("add") { type = NavType.BoolType; defaultValue = false })) {
            com.forja.app.ui.screens.MeasuresScreen(it.arguments?.getBoolean("add") == true) { nav.popBackStack() }
        }
        composable(
            "diary?tab={tab}&back={back}",
            arguments = listOf(navArgument("tab") { type = NavType.IntType; defaultValue = 0 }, navArgument("back") { type = NavType.IntType; defaultValue = 0 }),
        ) { com.forja.app.ui.screens.DiaryScreen(it.arguments?.getInt("tab") ?: 0, it.arguments?.getInt("back") ?: 0) { nav.popBackStack() } }
        composable("log") { LogScreen(onBack = { nav.popBackStack() }) }
        composable("exercises") {
            Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding()) {
                com.forja.app.ui.screens.ExercisesScreen(nav) { nav.popBackStack() }
            }
        }
        composable("friend/{id}") {
            com.forja.app.ui.screens.FriendProfileScreen(id = it.arguments?.getString("id").orEmpty(), onBack = { nav.popBackStack() })
        }
        composable("profile_social") { com.forja.app.ui.screens.SocialProfileEditScreen(onBack = { nav.popBackStack() }) }
        composable("widgets") { WidgetsScreen(onBack = { nav.popBackStack() }) }
        composable("profile") { ProfileScreen(onBack = { nav.popBackStack() }) }
    }
}
