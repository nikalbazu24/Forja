package com.forja.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import com.forja.app.data.*
import com.forja.app.domain.*
import com.forja.app.ui.screens.*
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.glance.appwidget.compose
import com.forja.app.ui.theme.ForjaTheme
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.ThemeMode
import com.forja.app.work.Alert
import com.forja.app.work.Reminders
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

class TestApp : ForjaApp() {
    override fun onCreate() {
        listOf("sDefaultInstance", "sDelegatedInstance").forEach { n ->
            androidx.work.impl.WorkManagerImpl::class.java.getDeclaredField(n).apply { isAccessible = true; set(null, null) }
        }
        androidx.work.WorkManager.initialize(this, androidx.work.Configuration.Builder().build())
        super.onCreate()
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, sdk = [34], qualifiers = "w390dp-h1500dp-xhdpi")
class AppTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<ForjaApp>()
    private val repo get() = app.repo
    private val today = LocalDate.now()
    init { com.forja.app.ui.components.PudoArt.moving = false }

    private val profile = Profile(name = "Nicolás", level = Level.INTERMEDIATE, goal = Goal.TONE, goals = listOf(Goal.TONE, Goal.MUSCLE), trainingDays = listOf(2, 4, 6, 7), daysPerWeek = 4,
        equipment = setOf(Equipment.GYM), sportPlans = listOf(SportPlan(Sport.BASKETBALL, listOf(1), 90)))

    private fun seed() = runBlocking {
        repo.settings.saveProfile(profile.copy(trainingDays = (listOf(today.dayOfWeek.value) + listOf(2, 4, 6)).distinct(), sportPlans = listOf(SportPlan(Sport.BASKETBALL, listOf(if (today.dayOfWeek.value == 1) 3 else 1), 90))))
        repo.settings.setHealth { HealthPrefs() }; repo.settings.setWorkout(null); repo.settings.setWater(WaterPrefs())
        repo.settings.setTourDone(); repo.settings.setGym(GymSchedule.pianura)
        repo.generateRoutine()
        val dao = repo.backupDao
        (1..23).forEach { n ->
            val d = today.minusDays(n.toLong()); if (n == 5 || n == 6) return@forEach
            val f = if (n % 6 == 0) 3 else if (n % 7 == 0) 2 else 1
            dao.upsertDay(DayEntry(d.toEpochDay(), trained = n % 2 == 0, ateWell = f == 1, foodLevel = f, foodWhy = if (f == 3) "Con amigos" else ""))
            if (n % 2 == 0) dao.insertSession(SessionEntry(epochDay = d.toEpochDay(), type = if (n % 4 == 0) "CLASS" else "ROUTINE", title = if (n % 4 == 0) "Body Pump" else "Tren superior", minutes = 50, effort = 7))
        }
        val m = listOf(mapOf("peso" to 83.6f, "grasa" to 24.1f, "musculo" to 36.1f, "cintura" to 92f), mapOf("peso" to 82.9f, "grasa" to 23.4f, "musculo" to 36.4f, "cintura" to 90.5f), mapOf("peso" to 82.1f, "grasa" to 22.6f, "musculo" to 36.8f, "cintura" to 89f))
        m.forEachIndexed { i, v -> repo.saveMeasure(MeasureEntry(epochDay = today.minusDays(28L * (3 - i)).toEpochDay(), valuesJson = MeasureRules.encode(v))) }
        val day = repo.resolvedToday().day!!
        day.main.forEach { pe -> dao.upsertSet(SetLog(today.minusDays(7).toEpochDay(), pe.exerciseId, 0, 10f, 10)) }
    }

    private fun show(name: String, dark: Boolean = false, act: () -> Unit = {}, c: @Composable () -> Unit) {
        rule.setContent { ForjaTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) { CompositionLocalProvider(LocalRepo provides repo) { Box(Modifier.fillMaxSize().background(Fx.Bg)) { c() } } } }
        rule.mainClock.autoAdvance = true
        repeat(15) { Thread.sleep(80); rule.waitForIdle() }
        captureScreenRoboImage("shots/$name.png")
        act()
    }
    private fun snap(name: String) { repeat(10) { Thread.sleep(80); rule.waitForIdle() }; captureScreenRoboImage("shots/$name.png") }

    /** Tras actualizar, las novedades aparecen una vez; a quien recién instala no le aparecen. */
    @Test fun newsOnce() {
        seed(); assertTrue(runBlocking { repo.settings.newsSeen.first() } >= 2); runBlocking { repo.settings.setNewsSeen(0) }
        show("novedades", act = { rule.waitUntil(15000) { rule.onAllNodesWithText("Entendido").fetchSemanticsNodes().isNotEmpty() }; snap("novedades"); rule.onNodeWithText("Entendido").performClick(); rule.waitUntil(15000) { runBlocking { repo.settings.newsSeen.first() } > 0 } }) { com.forja.app.ui.screens.NewsOnOpen() }
    }

    /** Elegir calistenia en Mis datos cambia la rutina. */
    @Test fun calisthenicsChoice() {
        seed(); show("datos_estilo") { com.forja.app.ui.screens.ProfileScreen {} }
        rule.onAllNodesWithText("Con qué entrenas").onFirst().performScrollTo(); rule.onAllNodesWithText("Calistenia").onFirst().performClick(); snap("datos_calistenia")
        rule.onAllNodesWithText("Para dominadas y fondos necesitas una barra", substring = true).assertCountEquals(0)   // con gimnasio ya la tienes
        assertTrue(rule.onAllNodesWithText("Sin cambios").fetchSemanticsNodes().isEmpty())
    }

    /** Las imágenes de Pudo están completas y sus animaciones de verdad son animaciones. */
    @Test fun pudoArt() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        PudoMood.entries.forEach { m ->
            val b = ctx.assets.open("pudo/${m.key}.webp").use { it.readBytes() }
            assertTrue(m.key, String(b, 0, 64, Charsets.ISO_8859_1).contains("ANIM"))
            assertNotNull(com.forja.app.ui.components.PudoArt.portrait(ctx, m)); assertTrue(ctx.resources.getDrawable(com.forja.app.ui.components.PudoArt.big(m), null).intrinsicWidth >= 1000)
        }
    }

    @Test fun pudoMoods() {
        fun m(trained: Boolean = false, hurt: Boolean = false, training: Boolean = false, rest: Boolean = false, streak: Int = 3, since: Int? = 1, hour: Int = 10) = PudoRules.mood(trained, hurt, training, rest, streak, since, hour)
        assertEquals(PudoMood.READY, m()); assertEquals(PudoMood.PROUD, m(trained = true, hour = 22)); assertEquals(PudoMood.WATCH, m(hour = 20))
        assertEquals(PudoMood.STRONG, m(training = true, hour = 20)); assertEquals(PudoMood.REST, m(rest = true, hour = 20)); assertEquals(PudoMood.CARE, m(hurt = true, trained = true))
        assertEquals(PudoMood.MISS, m(streak = 0, since = 4)); assertEquals("un descanso largo del plan no es ausencia", PudoMood.READY, m(streak = 5, since = 4)); assertEquals("recién llegado", PudoMood.READY, m(streak = 0, since = null))
        PudoMood.entries.forEach { x -> assertTrue((0L..9L).map { PudoRules.line(x, it) }.toSet().size > 1) }
    }

    @Test fun party() {
        seed(); runBlocking { repo.logSession(SessionType.ROUTINE, "Tren inferior", 43, 7, ""); repo.closeSurvey() }
        assertNotNull(repo.party.value)
        show("racha_celebra", c = { com.forja.app.ui.screens.SurveyHost { Box(Modifier.fillMaxSize()) } })
        rule.onNodeWithText("Seguir").performClick(); snap("x"); assertNull(repo.party.value)
        runBlocking { repo.logSession(SessionType.CARDIO, "Caminata", 20, 4, ""); repo.closeSurvey() }; assertNull("se celebra una vez al día", repo.party.value)
    }

    @OptIn(androidx.glance.ExperimentalGlanceApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    private fun widgetWall(name: String, style: WidgetStyle) {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        runBlocking { repo.settings.setWidgetStyle(style) }
        val list = listOf(
            Triple(com.forja.app.widget.StreakWidget(), 170, 170), Triple(com.forja.app.widget.DoubleWidget(), 170, 170), Triple(com.forja.app.widget.DualWidget(), 352, 170), Triple(com.forja.app.widget.WeekWidget(), 352, 78),
            Triple(com.forja.app.widget.WaterWidget(), 170, 78), Triple(com.forja.app.widget.MiniWidget(), 78, 78), Triple(com.forja.app.widget.MoodWidget(), 352, 78), Triple(com.forja.app.widget.CoachWidget(), 352, 170), Triple(com.forja.app.widget.PanelWidget(), 352, 372),
        ).map { (w, x, y) -> Triple(runBlocking { w.composeForTest(ctx, x, y) }, x, y) }
        show(name, c = {
            androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF8A6A76)).padding(16.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                list.forEach { (rv, x, y) -> androidx.compose.ui.viewinterop.AndroidView({ c -> android.widget.FrameLayout(c).also { f -> f.addView(rv.apply(c, f)) } }, Modifier.size(x.dp, y.dp)) }
            }
        })
    }
    @OptIn(androidx.glance.ExperimentalGlanceApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    private suspend fun androidx.glance.appwidget.GlanceAppWidget.composeForTest(ctx: Context, x: Int, y: Int): android.widget.RemoteViews =
        this.compose(ctx, size = androidx.compose.ui.unit.DpSize(x.dp, y.dp))
    @Test fun widgetsLight() { seed(); widgetWall("widgets_claro", WidgetStyle(background = 1)) }
    @Test fun widgetsDark() { seed(); runBlocking { repo.logSession(SessionType.ROUTINE, "Tren inferior", 43, 7, "") }; widgetWall("widgets_oscuro", WidgetStyle(background = 0)) }
    @Test fun widgetsAuto() { seed(); widgetWall("widgets_oceano", WidgetStyle(theme = 1, background = 4)) }

    @Test fun peekRoutine() {
        seed()
        show("inicio_boton", c = { HomeScreen(rememberNavController()) {} })
        rule.onNodeWithText("Ver rutina").performScrollTo().performClick(); snap("ver_rutina")
        rule.onNodeWithText("Solo para mirar", substring = true).assertExists()
        assert(runBlocking { repo.workout.first() } == null)
    }

    @Test fun moodPopup() {
        seed()
        show("animo_ventana", c = { com.forja.app.ui.screens.MoodHost { HomeScreen(rememberNavController()) {} } })
        rule.onNodeWithContentDescription("Me siento: Bajón").performClick(); snap("animo_propuesta")
        rule.onNodeWithText("Usar esta").performClick(); snap("animo_listo")
        assertEquals(2, runBlocking { repo.dayFlow(today).first() }!!.mood)
        assertEquals(today.toEpochDay(), runBlocking { repo.settings.moodAsked.first() })
    }

    @Test fun fixDoneSets() {
        seed()
        val index = runBlocking { repo.resolvedToday().index }
        show("corregir", c = { WorkoutScreen(index) {} })
        rule.onNodeWithText("Saltar calentamiento").performScrollTo().performClick(); snap("x")
        var n = 0
        while (rule.onAllNodesWithText("Serie lista").fetchSemanticsNodes().isNotEmpty() && n < 1) { rule.onNodeWithText("Serie lista").performClick(); snap("x"); n++ }
        val first = runBlocking { repo.setsToday().first() }
        snap("corregir_marcada")
        rule.onNodeWithText("1: ", substring = true).performClick(); snap("corregir_editando")
        rule.onNodeWithContentDescription("Más repeticiones").performClick(); snap("x")
        rule.onNodeWithText("Guardar").performClick(); snap("x")
        assertEquals(first.reps + 1, runBlocking { repo.setsToday().first { it.setIndex == first.setIndex }.reps })
    }

    @Test fun together() {
        seed()
        val calls = mutableListOf<Pair<String, String>>()
        var status = "active"
        com.forja.app.data.SocialApi.transport = { fn, body ->
            synchronized(calls) { calls.add(fn to body.toString()) }
            when (fn) {
                "forja_register" -> """{"id":"a","secret":"s","code":"FORJA-AAAA"}"""
                "forja_me" -> """{"id":"a","code":"FORJA-AAAA","name":"Nico"}"""
                "forja_friends" -> """[{"id":"b","code":"FORJA-BBBB","name":"Cami"}]"""
                "forja_feed", "forja_duels", "forja_inbox" -> "[]"
                "forja_duo_invite" -> "7"
                "forja_duo_inbox" -> """{"id":9,"from":"Cami","title":"Empuje","plan":{"main":[{"exerciseId":"${com.forja.app.data.ExerciseLibrary.all.first().id}","sets":3,"reps":10}]}}"""
                "forja_duo_sync" -> """{"status":"$status","partner":{"name":"Otro","n":1,"of":3,"done":1,"total":5}}"""
                else -> "null"
            }
        }
        try {
            val social = (ApplicationProvider.getApplicationContext<Context>() as ForjaApp).social
            runBlocking {
                social.register("Nico", "#FF6A2B")
                val day = repo.resolvedToday().day!!
                social.duoInvite(com.forja.app.data.FriendProfile(id = "b", code = "FORJA-BBBB", name = "Cami"), repo.resolvedToday().index, day)
            }
            val sent = calls.first { it.first == "forja_duo_invite" }.second
            assert(!sent.contains("weight") && !sent.contains("\"reason\":\"P")) { sent }
            val index = runBlocking { repo.resolvedToday().index }
            show("juntos_sesion", c = { WorkoutScreen(index) {} })
            assert(calls.any { it.first == "forja_duo_sync" })
            assert(runBlocking { social.duo.first()!!.joined })
            assert(calls.filter { it.first == "forja_duo_sync" }.none { it.second.contains("weight") || it.second.contains("kg") })
        } finally { com.forja.app.data.SocialApi.transport = null }
    }

    /** Privacidad: las condiciones se aceptan, se puede bloquear, reportar y borrar, y cada cosa llega al servidor. */
    @Test fun care() {
        seed()
        val calls = mutableListOf<Pair<String, String>>()
        com.forja.app.data.SocialApi.transport = { fn, body ->
            synchronized(calls) { calls.add(fn to body.toString()) }
            when (fn) {
                "forja_register" -> """{"id":"a","secret":"s","code":"FORJA-AAAA"}"""
                "forja_me" -> """{"id":"a","code":"FORJA-AAAA","name":"Nico"}"""
                "forja_friends" -> """[{"id":"b","code":"FORJA-BBBB","name":"Cami","motto":"Una más"}]"""
                "forja_blocked" -> """[{"id":"c","name":"Pipe","color":"#5DA9FF"}]"""
                "forja_feed", "forja_duels", "forja_inbox" -> "[]"
                "forja_reports" -> """[{"id":3,"kind":"perfil","body":"Foto inapropiada","extra":"Nombre: X","created_at":"2026-12-31T10:00:00","about":"z","about_name":"Alguien","hidden":true},{"id":2,"kind":"problema","body":"Se pega al abrir","contact":"a@b.cl","extra":"Forja 0.1.37","created_at":"2026-12-30T10:00:00"}]"""
                else -> "null"
            }
        }
        fun sent(fn: String) = synchronized(calls) { calls.lastOrNull { it.first == fn }?.second }
        try {
            val social = (ApplicationProvider.getApplicationContext<Context>() as ForjaApp).social
            runBlocking { if (social.account.first() != null) social.deleteAccount() }  // de otra prueba
            assertEquals(false, runBlocking { social.terms.first() })
            runBlocking { social.register("Nico", "#FF6A2B"); social.refreshAll() }
            var page by mutableStateOf(0)
            show("privacidad", c = {
                val nav = rememberNavController()
                when (page) {
                    0 -> com.forja.app.ui.screens.PrivacyScreen(nav) {}
                    1 -> com.forja.app.ui.screens.FriendProfileScreen("b") {}
                    2 -> com.forja.app.ui.screens.ReportsScreen {}
                    3 -> com.forja.app.ui.screens.SettingsScreen(nav) {}
                    else -> com.forja.app.ui.screens.TeamScreen(nav) {}
                }
            })
            rule.onNodeWithText("Desbloquear").performClick(); snap("x"); assert("\"p_on\":false" in sent("forja_block")!!)
            page = 1; snap("perfil_amigo_cuidado")
            rule.onNodeWithText("Reportar").performScrollTo().performClick(); snap("reportar")
            rule.onNodeWithText("Foto inapropiada").performClick(); rule.onNodeWithText("Enviar").performClick(); snap("reportar_listo")
            sent("forja_report")!!.let { assert("\"p_about\":\"b\"" in it && "Foto inapropiada" in it && "\"p_kind\":\"perfil\"" in it) { it } }
            rule.onNodeWithText("Cerrar").performClick()
            rule.onNodeWithText("Bloquear").performScrollTo().performClick(); snap("bloquear")
            rule.onAllNodesWithText("Bloquear").onLast().performClick(); snap("x"); assert("\"p_on\":true" in sent("forja_block")!!)
            page = 2; snap("reportes"); rule.onNodeWithText("Dejarlo oculto").performClick(); snap("x"); assert("\"p_hide\":true" in sent("forja_report_close")!!)
            page = 3; snap("ajustes_nuevos"); rule.onNodeWithText("Reportes recibidos").assertExists()
            page = 4; snap("reglas_equipo"); rule.onNodeWithText("Acepto").performClick(); snap("x"); assert(runBlocking { social.terms.first() })
            page = 0; snap("x"); rule.onNodeWithText("Borrar lo elegido").performScrollTo().performClick(); snap("borrar_cuenta")
            rule.onNodeWithText("Borrar").performClick(); snap("privacidad_borrada")
            assert(sent("forja_delete_account") != null); assertEquals(null, runBlocking { social.account.first() })
        } finally { com.forja.app.data.SocialApi.transport = null }
    }

    // ───────── Capturas para la ficha de Google Play (con datos inventados) ─────────

    private fun storeSeed() { seed(); runBlocking {
        repo.settings.saveProfile(repo.profile.first().copy(name = "Cami")); seedMeals()
        repo.meals(today, today).first().filter { it.photo.isNotBlank() }.forEach { repo.deleteMeal(it); repo.saveMeal(it.copy(id = 0, photo = "")) }
    } }
    @Config(qualifiers = "w384dp-h810dp-xxhdpi") @Test fun storeTabs() { storeSeed(); show("tienda_inicio", act = {
        listOf("Comida", "Progreso", "Coach").forEach { l -> rule.onNodeWithContentDescription(l).performClick(); snap("tienda_" + l.lowercase()) }
    }) { MainTabs(rememberNavController()) } }
    @Config(qualifiers = "w384dp-h884dp-xxhdpi") @Test fun storeWorkout() { storeSeed(); val idx = runBlocking { repo.resolvedToday().index }; show("tienda_x", act = {
        rule.onNodeWithText("Saltar calentamiento").performScrollTo().performClick(); snap("x"); rule.onNodeWithText("Parte principal").performScrollTo(); snap("tienda_sesion") }) { WorkoutScreen(idx) {} } }
    @Config(qualifiers = "w384dp-h810dp-xxhdpi") @Test fun storeTeam() {
        storeSeed()
        fun p(id: String, n: String, c: String, s: Int, on: Boolean, st: String, m: String) = """{"id":"$id","code":"FORJA-$n","name":"$n","motto":"$m","color":"$c","streak":$s,"best":${s + 9},"food":${s / 2},"active_total":${s * 3},"perfect_total":12,"week":[true,true,false,$on],"trained_today":$on,"station":"${if (on) st else ""}","sports":["Básquetbol"]}"""
        com.forja.app.data.SocialApi.transport = { fn, _ -> when (fn) {
            "forja_register" -> """{"id":"a","secret":"s","code":"FORJA-AAAA"}"""
            "forja_me" -> p("a", "Cami", "#FF6A2B", 23, true, "rack", "Una más")
            "forja_friends" -> "[" + listOf(p("b", "Pipe", "#5DA9FF", 14, true, "court", "Hoy se juega"), p("c", "Javi", "#9BE15D", 31, true, "cardio", "Paso a paso"), p("d", "Vale", "#E0307A", 8, false, "", "Mañana voy")).joinToString(",") + "]"
            "forja_feed" -> """[{"id":1,"profile_id":"c","kind":"train","text":"completó Trote suave · 35 min.","created_at":"2026-12-31T12:00:00Z","vamos":2,"punos":1,"fuego":3}]"""
            "forja_duels", "forja_inbox" -> "[]"
            else -> "null" } }
        try {
            val social = (ApplicationProvider.getApplicationContext<Context>() as ForjaApp).social
            runBlocking { if (social.account.first() == null) social.register("Cami", "#FF6A2B"); social.acceptTerms(); social.refreshAll() }
            show("tienda_equipo") { com.forja.app.ui.screens.TeamScreen(rememberNavController()) {} }
        } finally { com.forja.app.data.SocialApi.transport = null }
    }

    /** A medias: seguir después la guarda; cancelarla borra lo marcado y deja el día sin entrenar. */
    @Test fun cancelRoutine() {
        seed(); val idx = runBlocking { repo.resolvedToday().index }; var outs = 0
        show("x", c = { WorkoutScreen(idx) { outs++ } })
        rule.onNodeWithText("Saltar calentamiento").performScrollTo().performClick(); snap("x")
        rule.onNodeWithText("Serie lista").performClick(); snap("x")
        assertTrue(runBlocking { repo.setsToday() }.isNotEmpty())
        rule.onNodeWithContentDescription("Salir y guardar").performClick(); snap("cancelar_salir")
        rule.onNodeWithText("Seguir después").performClick(); snap("x")
        assertEquals(1, outs); assertNotNull(runBlocking { repo.workout.first() }); assertTrue(runBlocking { repo.setsToday() }.isNotEmpty())
        rule.onNodeWithContentDescription("Salir y guardar").performClick(); snap("x")
        rule.onNodeWithText("Cancelar la rutina").performClick(); snap("cancelar_seguro")
        rule.onNodeWithText("Sí, cancelarla").performClick(); snap("x")
        assertEquals(2, outs); assertNull(runBlocking { repo.workout.first() }); assertTrue(runBlocking { repo.setsToday() }.isEmpty())
        assertTrue(runBlocking { repo.dayFlow().first() }?.trained != true)
    }

    /** Un entreno marcado por error se elimina desde el registro, con sus series. */
    @Test fun deleteTraining() {
        seed(); val ex = runBlocking { repo.resolvedToday().day!!.main.first().exerciseId }
        runBlocking { repo.markSet(ex, 0, 20f, 10); repo.finishRoutine("Tren inferior", 40, 7, "", emptyList()) }
        show("registro_eliminar", c = { DiaryScreen {} })
        rule.onAllNodesWithText("${today.dayOfMonth}").onLast().performClick(); snap("registro_hoy")
        rule.onNodeWithContentDescription("Eliminar Tren inferior").performScrollTo().performClick(); snap("registro_confirmar")
        rule.onNodeWithText("Eliminar").performScrollTo().performClick(); snap("registro_eliminado")
        assertTrue(runBlocking { repo.dayFlow().first() }!!.trained.not()); assertTrue(runBlocking { repo.setsToday() }.isEmpty())
        assertTrue(runBlocking { repo.sessionsBetween(today, today) }.isEmpty())
    }

    /** La rutina ya hecha se manda a un amigo sin kilos, y quien la recibe la ve y la puede hacer sola. */
    @Test fun shareDoneRoutine() {
        seed(); val day = runBlocking { repo.resolvedToday().day!! }; val ex = day.main.first()
        val calls = mutableListOf<Pair<String, String>>()
        com.forja.app.data.SocialApi.transport = { fn, body ->
            synchronized(calls) { calls.add(fn to body.toString()) }
            when (fn) {
                "forja_register" -> """{"id":"a","secret":"s","code":"FORJA-AAAA"}"""
                "forja_me" -> """{"id":"a","code":"FORJA-AAAA","name":"Nico"}"""
                "forja_friends" -> """[{"id":"b","code":"FORJA-BBBB","name":"Cami"}]"""
                "forja_feed", "forja_duels", "forja_inbox" -> "[]"
                "forja_duo_invite" -> "7"
                "forja_duo_inbox" -> """{"id":9,"from":"Pipe","title":"Empuje","plan":{"done":true,"main":[{"exerciseId":"${ex.exerciseId}","sets":3,"reps":10}]}}"""
                else -> "null"
            }
        }
        try {
            val social = (ApplicationProvider.getApplicationContext<Context>() as ForjaApp).social
            runBlocking {
                if (social.account.first() == null) social.register("Nico", "#FF6A2B")
                (0..2).forEach { repo.markSet(ex.exerciseId, it, 35f, 11) }; repo.finishRoutine(day.title, 40, 7, "", emptyList())
                val done = repo.routineDone(repo.sessionsBetween(today, today).first())!!
                assertEquals(1, done.main.size); assertEquals(3, done.main[0].sets)
            }
            show("compartir_inicio", c = { HomeScreen(rememberNavController()) {} })
            rule.onNodeWithText("Compartir mi rutina de hoy").performScrollTo().performClick()
            repeat(20) { if (rule.onAllNodesWithText("Cami").fetchSemanticsNodes().isEmpty()) snap("x") }; snap("compartir_hoja")
            rule.onNodeWithText("Cami").performClick(); snap("compartir_enviada"); rule.onNodeWithText("Enviada a Cami").assertExists()
            val sent = synchronized(calls) { calls.last { it.first == "forja_duo_invite" }.second }
            assertTrue(sent, "\"done\":true" in sent && ex.exerciseId in sent && "35" !in sent && "weight" !in sent)
            assertTrue(com.forja.app.ui.screens.routineText(day).contains("• "))
            // Quien la recibe: la acepta y no queda esperando a nadie.
            runBlocking { val i = social.duoInbox()!!; assertTrue(i.plan.done); social.duoAnswer(i, true); val l = social.duo.first()!!; assertTrue(l.over && !l.joined && l.index == -1) }
        } finally { com.forja.app.data.SocialApi.transport = null }
    }
    @Test fun receiveDoneRoutine() {
        seed(); val ids = com.forja.app.data.ExerciseLibrary.all.filter { it.kind == ExKind.STRENGTH }.take(3)
        var seen = false; val gone = mutableSetOf<Int>(); var old = ",{\"id\":\"c\",\"name\":\"Cami\",\"away\":true}"
        com.forja.app.data.SocialApi.transport = { fn, body ->
            when (fn) {
                "forja_register" -> """{"id":"a","secret":"s","code":"FORJA-AAAA"}"""
                "forja_me" -> """{"id":"a","code":"FORJA-AAAA","name":"Nico"}"""
                "forja_duo_inbox" -> """{"id":9,"from":"Pipe","title":"Empuje","plan":{"done":true,"main":[${ids.joinToString(",") { "{\"exerciseId\":\"${it.id}\",\"sets\":3,\"reps\":10}" }}]}}"""
                "forja_shared" -> "[" + listOf(9 to "Empuje", 7 to "Tren inferior", 6 to "Espalda", 4 to "Cuerpo completo").filter { it.first !in gone }.joinToString(",") { (n, t) -> """{"id":$n,"from":"Cami","title":"$t","day":"2026-12-31","fresh":${n == 9 && !seen},"plan":{"done":true,"day":"${today.minusDays(3)}","main":[${ids.joinToString(",") { "{\"exerciseId\":\"${it.id}\",\"sets\":3,\"reps\":10}" }}]}}""" } + "]"
                "forja_remove_friend" -> { if ("\"p_friend\":\"c\"" in body.toString()) old = ""; "" }
                "forja_shared_mark" -> { if ("\"p_keep\":true" in body.toString()) seen = true else gone += 9; "" }
                "forja_friends" -> """[{"id":"b","name":"Cami","streak":4}$old]"""
                else -> "[]"
            }
        }
        try {
            val social = (ApplicationProvider.getApplicationContext<Context>() as ForjaApp).social
            runBlocking { if (social.account.first() == null) social.register("Nico", "#FF6A2B") }
            runBlocking { social.acceptTerms() }; var asked = 0L; var page by mutableStateOf(0)
            show("recibir_rutina", c = { val nav = rememberNavController(); key(page) { when (page) { 0 -> Column(Modifier.padding(16.dp)) { com.forja.app.ui.screens.DuoInviteCard({ asked = it }) {} }; 1 -> { com.forja.app.ui.screens.SessionFlags.social = 1; com.forja.app.ui.screens.SocialTab(nav) {} }; else -> com.forja.app.ui.screens.SharedScreen(9, nav) { page = 1 } } } })
            rule.onNodeWithText("Ver la rutina").performClick(); snap("x"); assertEquals(9L, asked)
            page = 1; rule.waitUntil(15000) { rule.onAllNodesWithText("Rutinas que te compartieron").fetchSemanticsNodes().isNotEmpty() }; snap("amigos_rutinas"); rule.onNodeWithText("Nueva").assertExists(); rule.onNodeWithText("Amigos (1)").assertExists()
            assertEquals(listOf("Cami", "Cami, perfil antiguo"), social.friends.value.map { com.forja.app.ui.screens.friendLabel(it, social.friends.value) })
            rule.onNodeWithContentDescription("Eliminar a Cami, perfil antiguo").performScrollTo().performClick(); snap("amigos_eliminar"); rule.onNodeWithText("Eliminar").performClick(); snap("x"); assertEquals(listOf("b"), social.friends.value.map { it.id })
            page = 2; snap("rutina_recibida"); assertTrue(seen); rule.onNodeWithText("Hacerla ahora").performScrollTo().assertExists()
            // Ya la hicimos juntos: queda el mismo día, con sus series y sin inventar kilos.
            val d = today.minusDays(3); runBlocking { repo.sessionsBetween(d, d).forEach { repo.deleteSession(it) }; repo.backupDao.upsertSet(SetLog(today.minusDays(9).toEpochDay(), ids[0].id, 0, 30f, 8)) }
            rule.onNodeWithText("Ya la hice").performScrollTo().performClick(); snap("rutina_ya_hecha"); rule.onNodeWithText("El día en que la hizo Cami").performClick(); snap("rutina_anotada"); rule.onNodeWithText("Anotada").assertExists()
            runBlocking { assertEquals(listOf("Empuje"), repo.sessionsBetween(d, d).map { it.title }); assertTrue(repo.dayFlow(d).first()!!.trained); assertEquals(3, repo.allSets.first().count { it.epochDay == d.toEpochDay() && it.exerciseId == ids[0].id && it.weight == 0f && it.reps == 10 }); assertEquals(30f, repo.lastSets(ids[0].id).first().weight) }
            rule.onNodeWithText("Quitar de mi lista").performScrollTo().performClick(); snap("x"); assertTrue(9 in gone); rule.onAllNodesWithText("Empuje").assertCountEquals(0)
        } finally { com.forja.app.data.SocialApi.transport = null }
    }

    /** Cuando te comparten una rutina llega un aviso, una sola vez, que abre esa rutina. */
    @Test fun sharedNotice() {
        val app = ApplicationProvider.getApplicationContext<Context>() as ForjaApp; var id = 41
        org.robolectric.Shadows.shadowOf(app as android.app.Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        com.forja.app.data.SocialApi.transport = { fn, _ -> when (fn) { "forja_register" -> """{"id":"a","secret":"s","code":"FORJA-AAAA"}"""; "forja_me" -> """{"id":"a","name":"Nico"}"""
            "forja_duo_inbox" -> """{"id":$id,"from":"Cami","title":"Piernas","plan":{"done":true,"main":[{"exerciseId":"squat","sets":3,"reps":10},{"exerciseId":"glute_bridge","sets":3,"reps":12}]}}"""; else -> "[]" } }
        try { runBlocking {
            if (app.social.account.first() != null) app.social.deleteAccount(); app.social.register("Nico", "#FF6A2B")
            val i = app.social.freshInvite(); assertNotNull(i); assertNull(app.social.freshInvite())
            SocialRepository.notifyInvite(app, i!!)
            val nm = app.getSystemService(android.app.NotificationManager::class.java)
            val n = org.robolectric.Shadows.shadowOf(nm).allNotifications.last { it.extras.getCharSequence("android.title").toString().startsWith("Cami") }
            assertEquals("Cami te compartió su rutina", n.extras.getCharSequence("android.title").toString()); assertEquals("Piernas, 2 ejercicios. Toca para verla.", n.extras.getCharSequence("android.text").toString())
            assertEquals("compartida/41", org.robolectric.Shadows.shadowOf(n.contentIntent).savedIntent.getStringExtra(com.forja.app.work.DeepLink.EXTRA))
            id = 42; assertEquals(42L, app.social.freshInvite()?.id); id = 41; assertNull(app.social.freshInvite())
            assertTrue(app.social.fullSyncDue(10_000_000_000_000)); assertFalse(app.social.fullSyncDue(10_000_000_600_000))
        } } finally { com.forja.app.data.SocialApi.transport = null }
    }

    /** La imagen de invitación lleva un QR que de verdad se lee y abre el enlace con el código. */
    @Test fun inviteCard() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val b = com.forja.app.ui.components.InviteCard.draw(ctx, "FORJA-7K2P", "Nico")
        java.io.File("shots").mkdirs(); java.io.File("shots/invitacion_qr.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        java.io.File("shots/invitacion_qr_largo.png").outputStream().use { com.forja.app.ui.components.InviteCard.draw(ctx, "FORJA-WWWW", "Maximiliano Alejandro del Carmen").compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        val read = com.google.zxing.qrcode.QRCodeReader().decode(com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(com.google.zxing.RGBLuminanceSource(b.width, b.height, px))))
        assertEquals("https://nikalbazu24.github.io/Forja/amigo/?c=FORJA-7K2P", read.text)
        assertEquals("FORJA-7K2P", com.forja.app.Invite.parse(android.net.Uri.parse(read.text + "&t=play")))
    }

    /** Un grupo de verdad: la pizarra, dar ánimo, reaccionar, invitar, ajustar y salir. Lo que se sube es solo el estado de cada día. */
    @Test fun groups() {
        seed(); val calls = mutableListOf<Pair<String, String>>(); val dx = today.dayOfWeek.value - 1
        fun week(on: Set<Int>, rest: Set<Int>, now: Char) = (0..6).joinToString("") { i -> if (i == dx) "$now" else if (i in rest) "r" else if (i > dx) "." else if (i in on) "y" else "m" }
        fun m(id: String, n: String, c: String, s: Int, w: String, x: String = "") = """{"id":"$id","name":"$n","color":"$c","streak":$s,"week":"$w"$x}"""
        fun group(mine: Boolean, me: Char, solo: Boolean = false) = """{"id":"g1","code":"GRUPO-7K2QXM","name":"Los de siempre","color":"#1B669F","rule":"half","goal":20,"goal_auto":true,"mine":$mine,"streak":18,"best":24,"saved_on":null,"status":"${if (me == 'y') "done" else "missed"}","trained":${if (me == 'y') 3 else 2},"need":3,"week_total":11,"last_total":17,"members":[${
            (listOf(m("a", "Nico", "#FF6A2B", 12, week(setOf(0, 1, 3), setOf(2, 6), me), ""","me":true,"owner":$mine""")) + if (solo) emptyList() else listOf(m("b", "Cami", "#5DA9FF", 21, week(setOf(0, 2, 3), setOf(1, 5), 'y')), m("c", "Pipe", "#9BE15D", 5, week(setOf(1, 2), setOf(0, 3), 'm')),
                m("d", "Valentina Andrea", "#B78CFF", 34, week(setOf(0, 1, 2), setOf(3), 'y')), m("e", "Diego", "#FF4F9A", 0, week(emptySet(), setOf(1, 6), 'm'), ""","paused":true"""))).joinToString(",")}],"feed":[{"id":5,"profile_id":"d","kind":"skill","text":"logró su primera dominada.","created_at":"2027-01-01T12:00:00Z","vamos":2,"fuego":1,"mine":["vamos"]},{"id":4,"profile_id":"b","kind":"train","text":"completó Tren superior · 52 min.","created_at":"2027-01-01T11:00:00Z"}]}"""
        var list = "[]"
        com.forja.app.data.SocialApi.transport = { fn, body ->
            synchronized(calls) { calls.add(fn to body.toString()) }
            when (fn) {
                "forja_register" -> """{"id":"a","secret":"s","code":"FORJA-AAAA"}"""
                "forja_me" -> """{"id":"a","code":"FORJA-AAAA","name":"Nico"}"""
                "forja_group_create" -> { list = "[${group(true, 'm', solo = true)}]"; "\"g1\"" }
                "forja_group_join" -> if ("ZZZZZZ" in body.toString()) throw com.forja.app.data.SocialException("No encontramos ese grupo.") else { list = "[${group(false, 'm')}]"; "\"g1\"" }
                "forja_group_leave" -> { list = "[]"; "" }
                "forja_groups" -> list
                "forja_friends", "forja_feed", "forja_duels", "forja_inbox" -> "[]"
                else -> "null"
            }
        }
        fun sent(fn: String) = synchronized(calls) { calls.lastOrNull { it.first == fn }?.second }
        try {
            val social = (ApplicationProvider.getApplicationContext<Context>() as ForjaApp).social
            runBlocking { if (social.account.first() != null) social.deleteAccount(); social.register("Nico", "#FF6A2B"); social.acceptTerms() }
            assertEquals(null, sent("forja_days"))   // sin grupos, tus días no salen del teléfono
            var page by mutableStateOf(0)
            show("grupo_vacio", c = { val nav = rememberNavController(); key(page) { when (page) { 0 -> com.forja.app.ui.screens.GroupScreen(nav) {}; 1 -> com.forja.app.ui.screens.GroupNewScreen {}; else -> HomeScreen(nav) {} } } })
            // Crear
            page = 1; snap("grupo_crear")
            rule.onNodeWithContentDescription("Nombre del grupo").performTextInput("Los de siempre"); rule.onNodeWithText("Crear grupo").performScrollTo().performClick(); snap("grupo_listo")
            rule.onNodeWithText("GRUPO-7K2QXM").assertExists()
            sent("forja_group_create")!!.let { assert("\"p_rule\":\"half\"" in it && "Los de siempre" in it) { it } }
            // Lo que sube: fechas y una letra. Nada más.
            val days = com.forja.app.data.ForjaJson.parseToJsonElement(sent("forja_days")!!).let { it as kotlinx.serialization.json.JsonObject }
            assertEquals(setOf("p_id", "p_secret", "p_plan", "p_days"), days.keys)
            (days["p_days"] as kotlinx.serialization.json.JsonObject).let { d -> assertEquals(14, d.size); assertTrue(d.toString(), d.values.all { it.toString() in setOf("\"y\"", "\"x\"", "\"r\"", "\"m\"") }) }
            page = 0; snap("grupo_solo")
            rule.onNodeWithContentDescription("Ajustes del grupo").performClick(); snap("grupo_ajustes")
            rule.onNodeWithContentDescription("Subir la meta").performScrollTo().performClick(); rule.onNodeWithText("Guardar cambios").performScrollTo().performClick(); snap("x")
            assert("\"p_goal\":21" in sent("forja_group_edit")!!)
            rule.onNodeWithContentDescription("Ajustes del grupo").performClick(); snap("x")
            rule.onNodeWithText("Salir del grupo").performScrollTo().performClick(); snap("x"); rule.onNodeWithText("Salir").performClick(); snap("x")
            rule.onNodeWithText("Arma tu grupo").assertExists()
            // Entrar con un código
            rule.onNodeWithText("Tengo un código").performScrollTo().performClick(); snap("x")
            rule.onNodeWithContentDescription("Código del grupo").performTextInput("zzzzzz"); rule.onNodeWithText("Entrar").performClick(); snap("grupo_codigo_malo"); rule.onNodeWithText("No encontramos ese grupo.").assertExists()
            rule.onNodeWithContentDescription("Código del grupo").performTextReplacement("grupo-7k2qxm"); rule.onNodeWithText("Entrar").performClick(); snap("grupo")
            assert("GRUPO-7K2QXM" in sent("forja_group_join")!!)
            rule.onNodeWithText("Falta una persona para que hoy cuente. Puedes ser tú.").assertExists()
            rule.onAllNodesWithText("Dar ánimo").onFirst().performScrollTo().performClick(); snap("x"); assert("\"p_to\":\"c\"" in sent("forja_nudge")!!); rule.onNodeWithText("Enviado").assertExists()
            rule.onAllNodesWithText("Otra más").onFirst().performScrollTo().performClick(); snap("grupo_actividad"); assert("\"p_event\":5" in sent("forja_react")!!)
            rule.onNodeWithContentDescription("Invitar al grupo").performScrollTo().performClick(); snap("grupo_invitar"); rule.onNodeWithText("Compartir la invitación").assertExists()
            page = 2; snap("grupo_inicio"); rule.onNodeWithText("18 días con Los de siempre").assertExists()
        } finally { com.forja.app.data.SocialApi.transport = null }
    }
    @Test fun groupDark() {
        seed(); val w = (0..6).joinToString("") { if (it < today.dayOfWeek.value) "y" else "." }
        com.forja.app.data.SocialApi.transport = { fn, _ -> when (fn) { "forja_register" -> """{"id":"a","secret":"s","code":"FORJA-AAAA"}"""; "forja_me" -> """{"id":"a","name":"Nico"}"""
            "forja_group_join" -> "\"g\""; "forja_groups" -> """[{"id":"g","code":"GRUPO-7K2QXM","name":"Familia","streak":31,"best":31,"saved_on":"${today.minusDays((today.dayOfWeek.value - 1).toLong())}","status":"done","trained":2,"need":1,"goal":8,"week_total":9,"members":[{"id":"a","name":"Nico","week":"$w","me":true},{"id":"b","name":"Mamá","color":"#9BE15D","week":"$w"}]}]"""; "forja_friends", "forja_feed", "forja_duels", "forja_inbox" -> "[]"; else -> "null" } }
        try {
            val social = (ApplicationProvider.getApplicationContext<Context>() as ForjaApp).social
            runBlocking { if (social.account.first() != null) social.deleteAccount(); social.register("Nico", "#FF6A2B"); social.acceptTerms(); social.joinGroup("GRUPO-7K2QXM") }
            show("grupo_noche", dark = true) { com.forja.app.ui.screens.GroupScreen(rememberNavController()) {} }
            rule.onNodeWithText("Hoy el grupo cumplió, y tú sumaste.").assertExists(); rule.onNodeWithText("El comodín salvó el lunes").performScrollTo().assertExists()
        } finally { com.forja.app.data.SocialApi.transport = null }
    }
    /** El enlace de un grupo no se confunde con el de un amigo. */
    @Test fun groupLink() {
        val inv = com.forja.app.Invite; fun u(s: String) = android.net.Uri.parse(s)
        assertEquals("GRUPO-7K2QXM", inv.parseGroup(u(inv.groupLink("GRUPO-7K2QXM")))); assertEquals("GRUPO-7K2QXM", inv.parseGroup(u("forja://grupo/GRUPO-7K2QXM"))); assertEquals("GRUPO-7K2QXM", inv.groupCode(" 7k2 qxm"))
        assertNull(inv.parseGroup(u("forja://amigo/FORJA-AAAA"))); assertNull(inv.parseGroup(u(inv.link("FORJA-AAAA")))); assertNull(inv.groupCode("FORJA-AAAA")); assertNull(inv.parse(u(inv.groupLink("GRUPO-7K2QXM"))))
    }

    /** Calistenia: ubicarse, subir de escalón, elegir una meta y hacer una rutina lista. */
    @Test fun calisthenicsPages() {
        seed(); runBlocking { repo.settings.saveProfile(repo.profile.first().copy(skills = emptyMap(), conditions = emptySet(), equipment = setOf(Equipment.NONE, Equipment.BAR), style = Style.CALISTHENICS, level = Level.INTERMEDIATE)); repo.generateRoutine() }
        var page by mutableStateOf("home")
        show("calistenia", c = { key(page) { val nav = rememberNavController(); val (k, id) = (page + "/").split("/"); androidx.navigation.compose.NavHost(nav, "t") { composable("workout/{d}?adapt={a}") {}; composable("t") { when (k) {
            "home" -> com.forja.app.ui.screens.CalisthenicsScreen(nav) {}; "escalera" -> com.forja.app.ui.screens.LadderScreen(id, nav) {}; "meta" -> com.forja.app.ui.screens.SkillScreen(id, nav) {}
            "sesion" -> WorkoutScreen(com.forja.app.data.ForjaRepository.FREE) {}; else -> com.forja.app.ui.screens.CaliRoutineScreen(id, nav) {} } } } } })
        rule.onNodeWithText("¿En qué escalón vas?").performClick(); snap("x")
        repeat(8) { rule.onNodeWithContentDescription("Más: Flexiones completas seguidas").performClick() }; repeat(3) { rule.onNodeWithContentDescription("Más: Dominadas seguidas").performScrollTo().performClick() }; snap("calistenia_prueba")
        rule.onNodeWithText("Ubicarme").performScrollTo().performClick(); snap("calistenia_ubicada")
        runBlocking { repo.profile.first() }.skills.let { assertEquals(it.toString(), 3, it["push"]); assertEquals(3, it["pull"]) }
        listOf("Metas", "Rutinas", "Guías").forEach { rule.onNodeWithText(it).performScrollTo().performClick(); snap("calistenia_" + it.lowercase().replace("í", "i")) }
        rule.onNodeWithText("Muñecas sin molestias").performScrollTo().performClick(); snap("calistenia_guia")
        page = "escalera/pull"; snap("escalera")
        rule.onNodeWithText("Meta cumplida").performScrollTo().performClick(); snap("escalera_sube"); assertEquals(4, runBlocking { repo.profile.first() }.skills["pull"])
        assertTrue(runBlocking { repo.activeRoutine.first() }!!.days.any { d -> d.main.any { it.exerciseId == "r-chin-ups" } })   // la rutina también sube
        rule.onNodeWithText("Practicar ahora").assertExists(); runBlocking { repo.startFree(CaliRoutines.get("parque")!!.day) }
        page = "sesion"; snap("escalera_sesion"); rule.onNodeWithText("Saltar calentamiento").assertExists()
        page = "meta/pullup"; snap("meta"); rule.onNodeWithText("Elegir como mi meta").performScrollTo().performClick(); snap("x"); assertEquals("pullup", runBlocking { repo.profile.first() }.skillGoal)
        rule.onNodeWithText("¡Ya me sale!").performScrollTo().performClick(); snap("meta_lograda"); runBlocking { repo.profile.first() }.let { assertEquals("", it.skillGoal); assertTrue("pullup" in it.skillsDone) }
        page = "rutina/parque"; snap("cali_rutina"); rule.onNodeWithText("Ponerla en mi semana").performScrollTo().performClick(); snap("cali_dia")
       
        rule.onAllNodesWithText("Ahora: ", substring = true).onFirst().performClick(); snap("x"); assertTrue(runBlocking { repo.activeRoutine.first() }!!.days.any { it.title == "Parque completo" })
    }

    /** Sin aceptar las condiciones no se puede crear el perfil. */
    @Test fun joinTerms() {
        seed(); val calls = mutableListOf<String>()
        com.forja.app.data.SocialApi.transport = { fn, _ -> synchronized(calls) { calls.add(fn) }; if (fn == "forja_register") """{"id":"a","secret":"s","code":"FORJA-AAAA"}""" else if (fn == "forja_me") """{"id":"a","code":"FORJA-AAAA","name":"Nico"}""" else "[]" }
        try {
            val social = (ApplicationProvider.getApplicationContext<Context>() as ForjaApp).social
            runBlocking { if (social.account.first() != null) social.deleteAccount() }
            show("equipo_crear", c = { com.forja.app.ui.screens.TeamScreen(rememberNavController()) {} })
            rule.onNodeWithText("Crear mi perfil").performScrollTo().performClick(); snap("x"); assert("forja_register" !in calls)
            rule.onNodeWithText("Acepto las condiciones", substring = true).performScrollTo().performClick()
            rule.onNodeWithText("Crear mi perfil").performScrollTo().performClick(); snap("x"); assert("forja_register" in calls)
        } finally { com.forja.app.data.SocialApi.transport = null }
    }

    @Test fun togetherGuest() {
        seed()
        com.forja.app.data.SocialApi.transport = { fn, _ ->
            when (fn) {
                "forja_register" -> """{"id":"a","secret":"s","code":"FORJA-AAAA"}"""
                "forja_me" -> """{"id":"a","code":"FORJA-AAAA","name":"Nico"}"""
                "forja_duo_inbox" -> """{"id":9,"from":"Cami","title":"Empuje","plan":{"main":[{"exerciseId":"${com.forja.app.data.ExerciseLibrary.all.first().id}","sets":3,"reps":10}]}}"""
                "forja_duo_sync" -> """{"status":"active","partner":{}}"""
                else -> "null"
            }
        }
        try {
            val social = (ApplicationProvider.getApplicationContext<Context>() as ForjaApp).social
            runBlocking { social.register("Nico", "#FF6A2B") }
            var started = false
            show("juntos_invitacion", c = { Column(Modifier.padding(16.dp)) { com.forja.app.ui.screens.DuoInviteCard { started = true } } })
            rule.onNodeWithText("Entrenar juntos").performClick(); snap("x")
            assert(started)
            val link = runBlocking { social.duo.first()!! }
            assertEquals(-1, link.index); assertEquals("Cami", link.partner)
        } finally { com.forja.app.data.SocialApi.transport = null }
    }

    @Test fun migration() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val f = ctx.getDatabasePath("vieja.db"); f.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(f, null).use { db ->
            db.execSQL("CREATE TABLE `days` (`epochDay` INTEGER NOT NULL, `trained` INTEGER NOT NULL, `ateWell` INTEGER NOT NULL, `shieldUsedTrain` INTEGER NOT NULL, `shieldUsedFood` INTEGER NOT NULL, `checkinDone` INTEGER NOT NULL, `sleepHours` REAL NOT NULL, `energy` INTEGER NOT NULL, `soreness` INTEGER NOT NULL, `stress` INTEGER NOT NULL, `waterGlasses` INTEGER NOT NULL, `pain` INTEGER NOT NULL, `painNote` TEXT NOT NULL, `swappedRest` INTEGER NOT NULL, `swappedTraining` INTEGER NOT NULL, `routineOverride` INTEGER NOT NULL, `mood` INTEGER NOT NULL, `adaptation` TEXT NOT NULL, PRIMARY KEY(`epochDay`))")
            db.execSQL("CREATE TABLE `sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `type` TEXT NOT NULL, `title` TEXT NOT NULL, `minutes` INTEGER NOT NULL, `effort` INTEGER NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `feel` TEXT NOT NULL)")
            db.execSQL("CREATE TABLE `routines` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `createdAt` INTEGER NOT NULL, `active` INTEGER NOT NULL, `planJson` TEXT NOT NULL)")
            db.execSQL("INSERT INTO days VALUES (20000,1,1,0,0,0,7,3,1,2,4,0,'',0,0,-1,4,'')")
            db.execSQL("INSERT INTO sessions VALUES (1,20000,'ROUTINE','Empuje',45,7,'',1,'')")
            db.version = 4
        }
        val room = androidx.room.Room.databaseBuilder(ctx, ForjaDatabase::class.java, "vieja.db").addMigrations(ForjaDatabase.MIGRATION_4_5, ForjaDatabase.MIGRATION_5_6, ForjaDatabase.MIGRATION_6_7, ForjaDatabase.MIGRATION_7_8).build()
        val d = room.dao().allDays().single()
        assertTrue(d.trained && d.ateWell); assertEquals(1, d.foodLevel); assertEquals(1000, d.waterMl); assertEquals(1, room.dao().allSessions().size)
        room.dao().upsertSet(SetLog(1, "x", 0, 2f, 3)); assertEquals(1, room.dao().allSets().size)
        room.dao().insertMeal(MealEntry(epochDay = 1, slot = 0, name = "x", level = 1, photo = "f")); assertEquals("", room.dao().allMealsNoPhoto().single().photo)
        room.dao().upsertHealth(HealthDay(1, sleepMin = 400)); assertEquals(400, room.dao().healthDay(1)!!.sleepMin)
        room.close()
    }

    @Test fun rules() = runBlocking {
        val e = LocalRoutineEngine(); val plan = e.generate(profile)
        val empty = StringBuilder()
        BodyAtlas.all.forEach { z ->
            (0..2).forEach { lv ->
                val i = Injury(groups = listOf(z.group), names = listOf(z.name), level = lv)
                plan.days.filter { it.sport == null }.forEach { d ->
                    val r = InjuryRules.apply(d, listOf(i), profile)
                    r.main.forEach { pe -> assertNull("${z.group} $lv ${pe.exerciseId}", InjuryRules.conflicts(ExerciseLibrary.get(pe.exerciseId)!!, listOf(i))) }
                    assertEquals(r.main.map { it.exerciseId }.distinct().size, r.main.size)
                    if (r.main.isEmpty()) empty.append("${z.group}/$lv/${d.title}; ")
                }
                assertTrue(InjuryRules.changes(i).none { it.second.length < 5 }); InjuryRules.report(i)
            }
        }
        println("RUTINAS VACIAS: $empty")
        GymClasses.all.forEach { c -> plan.days.filter { it.sport == null }.forEach { d ->
            val r = DayResolver.adjust(d, listOf(ClassPlan("a", c.name, d.weekday, "19:00")), emptyList(), profile)
            assertTrue(c.name, r.main.isNotEmpty() && r.estimatedMinutes <= d.estimatedMinutes)
        } }
        GymSchedule.pianura.classes.forEach { s -> assertTrue(s.name, GymClasses.all.any { it.name == s.name }) }
        assertEquals(35, GymSchedule.pianura.classes.size)
        val (fl, gr) = InjuryRules.readNote("Me tropecé, la rodilla está hinchada y no puedo apoyar el pie")
        assertEquals(2, fl.size); assertTrue("rodilla" in gr)
        // Reemplazar un día de rutina por una clase la reparte en los demás
        val p2 = profile.copy(classPlans = listOf(ClassPlan("a", "Body Pump", 2, "19:00", ClassMode.REPLACE)))
        assertEquals(listOf(4, 6, 7), p2.gymDays); assertTrue(2 in p2.activeDays)
        assertEquals(listOf(4, 6, 7), e.generate(p2).days.filter { it.sport == null }.map { it.weekday }.sorted())
        Muscle.entries.filter { it != Muscle.HEART }.forEach { assertTrue(it.name, BodyAtlas.zonesOf(it).isNotEmpty()) }
    }

    @Test fun pastDays() = runBlocking {
        repo.settings.saveProfile(profile.copy(trainingDays = (1..7).toList(), sportPlans = emptyList()))
        (3..8).forEach { repo.setTrained(true, today.minusDays(it.toLong())) }
        assertEquals(0, repo.currentStreaks().train)
        assertEquals(listOf(today.minusDays(2), today.minusDays(1)), repo.missingDays())
        repo.saveDay(today.minusDays(2), listOf(Activity(SessionType.CLASS, "Zumba", 50), Activity(SessionType.ROUTINE, "Rutina", 40)), true, 1, emptyList(), emptyList())
        repo.saveDay(today.minusDays(1), listOf(Activity(SessionType.GYM, "Gimnasio", 50)), true, 2, emptyList(), emptyList())
        assertEquals(8, repo.currentStreaks().train); assertEquals(2, repo.currentStreaks().food)
        assertTrue(repo.missingDays().isEmpty())
        val two = today.minusDays(2)
        assertEquals(2, repo.sessionsBetween(two, two).size)
        repo.saveDay(two, listOf(Activity(SessionType.CLASS, "Zumba", 50)), true, 1, emptyList(), emptyList())
        assertEquals("no repite lo ya anotado", 2, repo.sessionsBetween(two, two).size)
    }

    @Test fun reminders() = runBlocking {
        seed()
        Reminders.schedule(app)
        val nm = org.robolectric.Shadows.shadowOf(app.getSystemService(android.app.NotificationManager::class.java))
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        repo.saveInjury(Injury(day = today.toEpochDay() - 5, names = listOf("Rodilla derecha"), groups = listOf("rodilla"), nextCheck = today.toEpochDay()))
        listOf(Alert.PLAN, Alert.FOOD, Alert.INJURY).forEach { Reminders.fire(app, it) }
        nm.allNotifications.forEach { println("AVISO: ${it.extras.getCharSequence("android.title")} / ${it.extras.getCharSequence("android.text")} / ${it.actions?.map { a -> a.title }}") }
        assertEquals(3, nm.allNotifications.size)
        Reminders.act(app, "food:3"); assertEquals(3, repo.dayFlow().first()!!.foodLevel)
        assertTrue(repo.todayRoute()!!.startsWith("workout/"))
    }

    @Test fun chestPain() { seed()
        runBlocking {
            val (fl, _) = InjuryRules.readNote("me falta el aire y siento presión en el pecho")
            assertEquals(1, fl.size); assertEquals(2, InjuryRules.level(1, fl))
            repo.saveInjury(Injury(day = today.toEpochDay() - 4, names = listOf("Pecho"), groups = listOf("pecho"), flags = fl, level = 2, nextCheck = today.toEpochDay() + 9))
            assertNull(repo.resolvedToday().day); assertNull(repo.todayRoute())
            assertEquals("En pausa", repo.todayInfo().title)
            org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
            listOf(Alert.PLAN, Alert.STREAK).forEach { Reminders.fire(app, it) }
            assertEquals(0, org.robolectric.Shadows.shadowOf(app.getSystemService(android.app.NotificationManager::class.java)).allNotifications.size)
            repo.settings.setLastSettled(today.toEpochDay() - 4); repo.settleStreaks()
            assertTrue(repo.dayFlow(today.minusDays(1)).first()!!.swappedRest)
        }
        show("pausa", act = { assertEquals(listOf("stop"), runBlocking { repo.tips.first() }.map { it.id }) }) { HomeScreen(rememberNavController()) {} }
    }

    @Test fun home() { seed(); show("inicio") { HomeScreen(rememberNavController()) {} } }
    @Test fun routine() { seed(); show("rutina") { RoutineScreen(rememberNavController()) } }
    @Test fun me() { seed(); show("perfil", act = {
        rule.onNodeWithText("Personalizar").performClick(); snap("perfil_portada")
        rule.onNodeWithContentDescription("Violeta").performClick(); rule.onNodeWithText("Cerros").performClick(); snap("perfil_portada2")
        rule.onNodeWithText("Avatar").performClick(); snap("x"); rule.onNodeWithContentDescription("Fuego").performClick(); rule.onNodeWithText("Cuadrado suave").performClick(); snap("perfil_avatar")
        rule.onNodeWithText("Frase").performClick(); snap("x"); rule.onNodeWithText("Un día a la vez.").performClick(); snap("perfil_frase")
        rule.onNodeWithText("Datos").performClick(); snap("x"); rule.onNodeWithText("Minutos").performClick(); snap("perfil_datos_tarjeta")
        rule.onNodeWithText("Listo").performClick(); snap("perfil_listo")
        val l = runBlocking { repo.settings.look.first() }
        assertEquals(ProfileLook(color = "#6B4AA8", cover = "hills", avatar = "fire", soft = true, phrase = "Un día a la vez.", stats = listOf("sessions", "week", "minutes")), l)
    }) { MeScreen(rememberNavController()) {} } }
    @Test fun meDark() { seed(); show("perfil_noche", dark = true) { MeScreen(rememberNavController()) {} } }
    @Test fun settings() { seed(); show("ajustes") { SettingsScreen(rememberNavController()) {} } }
    @Config(qualifiers = "w390dp-h844dp-xhdpi") @Test fun intro() {
        var t by androidx.compose.runtime.mutableFloatStateOf(0f)
        show("intro_0") { IntroFrame({ t }) }
        listOf(400f, 850f, 1150f, 1500f, 1850f, 2900f).forEach { t = it; rule.waitForIdle(); captureScreenRoboImage("shots/intro_${it.toInt()}.png") }
    }
    private fun wear(id: String, pick: com.forja.app.domain.ColorPick = com.forja.app.domain.ColorPick(id)) { runBlocking { repo.settings.setColors(pick) }; AppColors.show(pick) }
    /** Cada prueba parte y termina con los colores de siempre. */
    @org.junit.Before @org.junit.After fun bare() { wear(com.forja.app.domain.Looks.DEFAULT) }

    /** Ninguna paleta, lista o propia, puede dejar un texto que cueste leer. */
    @Test fun palettesRead() {
        val all = com.forja.app.domain.Looks.all
        assertEquals(16, all.size); assertEquals(all.size, all.map { it.id }.toSet().size)
        val mine = (0 until 360 step 15).flatMap { h -> listOf(false, true).flatMap { soft -> listOf(-1, -2, (h + 150) % 360).flatMap { f -> listOf(false, true).map { b -> com.forja.app.domain.Looks.of(com.forja.app.domain.ColorPick("mia", h, soft, f, b)) } } } }
        val cr = com.forja.app.domain.Tone::contrast
        (all + mine).forEach { l -> listOf(l.day, l.night).forEach { s ->
            val n = "${l.id} ${com.forja.app.domain.Looks.css(s.action)}"
            assertTrue("$n texto", cr(s.text, s.bg) >= 7 && cr(s.text, s.surface) >= 7 && cr(s.text, s.bar) >= 7 && cr(s.text, s.accentDeep) >= 7 && s.coach.all { cr(s.text, it) >= 7 && cr(s.soft, it) >= 4.5 })
            assertTrue("$n secundario", cr(s.sub, s.surface) >= 4.5 && cr(s.sub, s.bg) >= 4.5 && cr(s.sub, s.surface2) >= 4.5)
            assertTrue("$n enlace", cr(s.accent, s.surface) >= 4.5 && cr(s.accent, s.bg) >= 4.5)
            assertTrue("$n botones", cr(s.onAction, s.action) >= 4.5 && cr(s.onSecond, s.second) >= 4.5)
            assertTrue("$n anillo", cr(s.ring, s.surface) >= 3)
        } }
        // La de siempre no se movió.
        assertEquals("#D2431B", com.forja.app.domain.Looks.css(all.first().day.action)); assertEquals("#131315", com.forja.app.domain.Looks.css(all.first().night.bg)); assertNull(all.first().flame)
    }

    /** El teñido cambia la llama y el cintillo, y deja intacto el resto de Pudo. */
    @Test fun pudoTint() {
        val ctx = ApplicationProvider.getApplicationContext<Context>(); val art = com.forja.app.ui.components.PudoArt
        val tone = com.forja.app.domain.Looks.all.first { it.id == "celeste" }.flame
        PudoMood.entries.forEach { m ->
            val a = art.picture(ctx, art.small(m), tone = null)!!; val b = art.picture(ctx, art.small(m), tone = tone)!!
            fun blue(x: android.graphics.Bitmap): Int { var n = 0; for (y in 0 until x.height / 3 step 2) for (i in 0 until x.width step 2) { val c = x.getPixel(i, y); if (c ushr 24 > 200 && (c and 255) > (c shr 16 and 255) + 40) n++ }; return n }
            assertTrue("$m", blue(b) > blue(a) + 60)
            for (y in b.height / 2 until b.height step 9) for (i in 0 until b.width step 9) assertEquals("$m $i,$y", a.getPixel(i, y), b.getPixel(i, y))
        }
    }

    @Test fun colors() {
        seed(); wear("forja"); show("colores") { com.forja.app.ui.screens.ColorsScreen {} }
        rule.onNodeWithText("Bosque").performScrollTo().performClick()
        rule.waitUntil(15000) { runBlocking { repo.settings.colors.first() }.id == "bosque" }
        assertEquals("bosque", Fx.look.id); snap("colores_bosque")
        rule.onNodeWithText("Hacer la mía").performScrollTo().performClick(); rule.waitUntil(15000) { Fx.look.id == "mia" }
        rule.onNodeWithText("Otro").performScrollTo().performClick(); rule.waitUntil(15000) { runBlocking { repo.settings.colors.first() }.fire >= 0 }; snap("colores_mia")
    }
    @Test fun colorsDark() { seed(); wear("mia", com.forja.app.domain.ColorPick("mia", hue = 190, soft = true, fire = 330)); show("colores_noche", dark = true) { com.forja.app.ui.screens.ColorsScreen {} } }
    @Test fun homeCeleste() { seed(); wear("celeste_fuego"); show("inicio_celeste", dark = true) { HomeScreen(rememberNavController()) {} } }
    @Test fun homeBosque() { seed(); wear("bosque"); show("inicio_bosque") { HomeScreen(rememberNavController()) {} } }
    @Test fun homeGrafito() { seed(); wear("grafito"); show("inicio_grafito", dark = true) { HomeScreen(rememberNavController()) {} } }
    @Test fun routineLima() { seed(); wear("lima"); show("rutina_lima") { RoutineScreen(rememberNavController()) } }
    @Test fun progressLavanda() { seed(); wear("lavanda"); show("progreso_lavanda", dark = true) { com.forja.app.ui.screens.ProgressScreen(rememberNavController()) } }
    @Test fun widgetsCobalto() { seed(); wear("cobalto"); widgetWall("widgets_cobalto", WidgetStyle(background = 4)) }

    /** Un solo ícono encendido, siempre; el de siempre es una entrada llamada MainActivity. */
    @Test fun appIcon() {
        val ctx = ApplicationProvider.getApplicationContext<Context>(); val ids = com.forja.app.domain.Looks.all.map { it.id }
        fun lit() = ids.filter { AppIcon.on(ctx, it) }
        assertEquals(listOf("forja"), lit())
        fun icons() = ctx.packageManager.queryIntentActivities(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER).setPackage(ctx.packageName), 0).map { it.activityInfo.name }
        assertEquals(listOf("com.forja.app.MainActivity"), icons())
        ids.forEach { AppIcon.set(ctx, it); assertEquals(listOf(it), lit()); assertEquals(1, icons().size) }
        AppIcon.set(ctx, "no_existe"); assertEquals(1, lit().size)
        AppIcon.set(ctx, "forja"); assertEquals(listOf("com.forja.app.MainActivity"), icons())
        ids.forEach { assertTrue(it == "forja" || ctx.resources.getIdentifier("ic_$it", "mipmap", ctx.packageName) != 0) }
        assertEquals("oro", com.forja.app.domain.Looks.icon(com.forja.app.domain.ColorPick("oro"))); assertEquals("forja", com.forja.app.domain.Looks.icon(com.forja.app.domain.ColorPick("oro", icon = false)))
    }

    @Test fun lookRules() {
        var l = ProfileLook(stats = listOf("a")); l = l.toggleStat("a"); assertEquals(listOf("a"), l.stats)
        "bcd".forEach { l = l.toggleStat("$it") }; assertEquals(listOf("b", "c", "d"), l.stats)
        assertFalse(changesRoutine(profile, profile.copy(name = "Otro", weightKg = 70f, sleepHours = 8f)))
        assertTrue(changesRoutine(profile, profile.copy(trainingDays = listOf(1, 3))))
    }
    @Test fun homeStreak() { seed(); show("inicio_racha", act = {
        rule.onAllNodesWithContentDescription("de racha", substring = true).onFirst().assertExists()
        rule.onAllNodesWithText("Entrena hoy", substring = true).onFirst().assertExists()
    }) { HomeScreen(rememberNavController()) {} } }
    @Test fun homeStreakLit() { seed(); runBlocking { repo.logSession(SessionType.ROUTINE, "Tren inferior", 45, 7, "") }; show("inicio_racha_encendida", act = {
        rule.onAllNodesWithContentDescription("encendida hoy", substring = true).onFirst().assertExists()
        rule.onAllNodesWithText("Encendida hoy", substring = true).onFirst().assertExists()
    }) { HomeScreen(rememberNavController()) {} } }
    @Test fun homeStreakDark() { seed(); runBlocking { repo.logSession(SessionType.ROUTINE, "Tren inferior", 45, 7, "") }; show("inicio_racha_noche", dark = true) { HomeScreen(rememberNavController()) {} } }
    @Test fun homeDark() { seed(); show("inicio_noche", dark = true) { HomeScreen(rememberNavController()) {} } }
    @Test fun homeMuscle() { seed(); runBlocking { repo.settings.setWorkout(null) }; show("inicio_musculo", act = {
        // Los músculos cambian según el día de la semana: se toca uno de espalda que esté hoy.
        val chip = listOf("Glúteos", "Espalda").first { rule.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(chip).performClick(); snap("inicio_gluteos"); rule.onNodeWithContentDescription("Ver de frente").performClick(); snap("x"); rule.onNodeWithContentDescription("Ver de espalda").assertExists()
    }) { HomeScreen(rememberNavController()) {} } }
    @Test fun bodyCalves() { show("inicio_gemelos") { com.forja.app.ui.components.BodyRelief(listOf(Muscle.CALVES), listOf(Muscle.QUADS), true, true, androidx.compose.ui.Modifier.fillMaxSize()) } }
    @Test fun homeNew() { runBlocking { repo.settings.saveProfile(profile); repo.settings.setTourDone(); repo.generateRoutine() }; show("inicio_nuevo") { HomeScreen(rememberNavController()) {} } }
    @Test fun homeBack() { runBlocking { repo.settings.saveProfile(profile.copy(trainingDays = listOf(today.dayOfWeek.value), sportPlans = emptyList())); repo.settings.setTourDone(); repo.generateRoutine()
        repo.backupDao.insertSession(SessionEntry(epochDay = today.toEpochDay() - 12, type = "ROUTINE", title = "Tren superior", minutes = 40, effort = 6)) }; show("inicio_vuelta") { HomeScreen(rememberNavController()) {} } }
    @Test fun progress() { seed(); show("progreso") { ProgressScreen(rememberNavController()) } }
    @Test fun progressDark() { seed(); show("progreso_noche", dark = true) { ProgressScreen(rememberNavController()) } }
    @Test fun strength() { seed(); show("fuerza", act = { rule.onAllNodesWithText("Es tu marca base", substring = true).onFirst().performClick(); snap("fuerza_abierta") }) { StrengthScreen({}) {} } }
    @Test fun muscles() { seed(); show("musculos") { MusclesScreen {} } }
    @Test fun achievements() { seed(); show("logros") { AchievementsScreen {} } }
    @Test fun library() { seed(); show("ejercicios", act = { rule.onNodeWithText("Espalda").performClick(); rule.onNodeWithText("Más filtros").performClick(); snap("ejercicios_filtros") }) { androidx.compose.foundation.layout.Column { ExercisesScreen(rememberNavController()) {} } } }
    @Test fun edit() { seed(); val i = runBlocking { repo.resolvedToday().index }; show("editar", act = {
        val before = runBlocking { repo.activeRoutine.first() }!!.days[i].main
        rule.onAllNodesWithContentDescription("Más").onFirst().performClick(); snap("x")
        val after = runBlocking { repo.activeRoutine.first() }!!.days[i].main
        assertEquals(before[0].sets + 1, after[0].sets)
        rule.onNodeWithText("Deshacer").performClick(); snap("x")
        assertEquals(before, runBlocking { repo.activeRoutine.first() }!!.days[i].main)
        rule.onNodeWithText("Agregar un ejercicio").performScrollTo().performClick(); snap("editar_agregar")
    }) { RoutineEditScreen(i, rememberNavController()) {} } }
    @Test fun coachScreen() { seed(); show("coach", act = {
        rule.onNodeWithText("Cómo va tu semana", substring = true).performScrollTo().performClick(); snap("coach_abierto")
        rule.onNodeWithText("Guardar").performScrollTo().performClick(); rule.onNodeWithText("Guardados").performScrollTo().performClick(); snap("coach_guardados")
        assertEquals(listOf("week"), runBlocking { repo.settings.tipsSaved.first() }.map { it.id })
        assertEquals(0, runBlocking { repo.newTips.first() })
        rule.onNodeWithText("Preguntar").performClick(); snap("coach_preguntar")
        rule.onNodeWithText("¿Cómo voy?").performClick(); snap("coach_respuesta")
        rule.onNodeWithContentDescription("Ajustes del coach").performClick(); snap("coach_ajustes")
    }) { CoachScreen(rememberNavController()) } }
    @Test fun water() {
        val w = WaterPrefs()
        assertEquals("1,25 L", w.amount(1250)); assertEquals("0,05 L", w.amount(50)); assertEquals("2 L", w.amount(2000)); assertEquals("1.250 ml", w.copy(unit = WaterUnit.ML).amount(1250))
        assertEquals("1 vaso", w.copy(unit = WaterUnit.GLASSES).amount(250)); assertEquals("2,5 botellas", w.copy(unit = WaterUnit.BOTTLES).amount(1250))
        assertEquals(50, w.withCup(0, 0).cups[0])
        seed(); show("agua", act = {
            val before = runBlocking { repo.dayFlow(today).first()?.waterMl ?: 0 }
            rule.onNodeWithText("Botella").performClick(); snap("agua_suma")
            assertEquals(before + 500, runBlocking { repo.dayFlow(today).first()!!.waterMl })
            rule.onNodeWithText("Ajustar").performClick(); snap("agua_ajustar")
            rule.onNodeWithContentDescription("Subir la meta").performClick(); rule.onNodeWithText("Botellas").performClick(); snap("agua_botellas")
            rule.onNodeWithText("Deshacer lo último", substring = true).performScrollTo().performClick(); snap("x")
            assertEquals(before, runBlocking { repo.dayFlow(today).first()!!.waterMl })
        }) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(androidx.compose.ui.unit.Dp(18f))) { WaterCard(runBlocking { repo.dayFlow(today).first() }?.waterMl ?: 0, profile) } }
    }
    private fun thumb() = java.io.ByteArrayOutputStream().also { o -> android.graphics.Bitmap.createBitmap(40, 40, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF6FA345.toInt()) }.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, o) }.toByteArray().let { android.util.Base64.encodeToString(it, android.util.Base64.NO_WRAP) }
    private suspend fun seedMeals() {
        val e = today.toEpochDay(); fun j(vararg n: String) = ForjaJson.encodeToString(kotlinx.serialization.builtins.ListSerializer(FoodItem.serializer()), n.map { FoodTable.search(it).first() })
        repo.saveMeal(MealEntry(epochDay = e, slot = 0, name = "Avena con plátano", level = 1, itemsJson = j("avena", "plátano", "leche descremada")))
        repo.saveMeal(MealEntry(epochDay = e, slot = 1, name = "Pollo con arroz y ensalada", level = 1, itemsJson = j("pollo a la", "arroz", "ensalada", "aceite"), photo = thumb()))
        (1L..3L).forEach { d -> repo.saveMeal(MealEntry(epochDay = e - d, slot = (d % 4).toInt(), name = "Completo", level = d.toInt(), itemsJson = j("completo"))) }
    }
    @Test fun food() { seed(); runBlocking { seedMeals() }; show("comida", act = {
        rule.onNodeWithText("Mi semana").performClick(); snap("comida_semana"); rule.onNodeWithText("Hoy").performClick(); snap("x")
        rule.onNodeWithContentDescription("Agregar merienda").performClick(); snap("comida_agregar")
        rule.onNodeWithText("Elegir de la lista").performClick(); snap("comida_lista")
        rule.onNodeWithContentDescription("Buscar alimento").performTextInput("platano"); snap("x"); rule.onNodeWithText("Plátano").performClick(); snap("x")
        rule.onNodeWithContentDescription("Más Plátano").performClick(); snap("x"); rule.onNodeWithText("Según lo que hay en el plato. Puedes cambiarla.").assertExists(); rule.onNodeWithText("Chatarra").performScrollTo().performClick(); snap("comida_editar")
        rule.onNodeWithText("Guardar merienda").performScrollTo().performClick(); snap("x")
        val m = runBlocking { repo.meals(today, today).first() }.single { it.slot == 2 }
        assertEquals("Plátano", m.name); assertEquals(1.5f, MealRules.items(m).single().count)
        assertEquals(3, runBlocking { repo.dayFlow(today).first() }!!.foodLevel)
        runBlocking { repo.deleteMeal(m) }; assertEquals(1, runBlocking { repo.dayFlow(today).first() }!!.foodLevel)
    }) { androidx.compose.foundation.layout.Box { FoodScreen(rememberNavController()) } } }
    @Test fun foodDark() { seed(); runBlocking { seedMeals() }; show("comida_noche", dark = true) { FoodScreen(rememberNavController()) } }
    @Test fun foodAi() { seed(); runBlocking { repo.settings.setFoodPrefs(FoodPrefs(consent = true)) }
        var sent = ""; val real = FoodAi.transport
        FoodAi.transport = { sent = it; if ("falla" in it) 429 to "{\"error\":\"person\"}" else 200 to "{\"is_food\":true,\"name\":\"Marraqueta con palta\",\"items\":[{\"name\":\"Marraqueta\",\"count\":2,\"unit\":\"pan\",\"units\":\"panes\",\"grams\":100,\"kcal\":270,\"protein\":9,\"carbs\":56,\"fat\":1,\"veg\":0}],\"left\":9}" }
        try { show("comida_ia", act = {
            rule.onNodeWithContentDescription("Agregar merienda").performClick(); snap("x"); rule.onNodeWithText("Escribir qué comí").performClick(); snap("comida_escribir")
            rule.onNodeWithContentDescription("Qué comiste").performTextInput("dos marraquetas"); rule.onNodeWithText("Identificar").performClick(); snap("comida_resultado")
            rule.onNodeWithText("2 panes, 200 g").assertExists(); rule.onNodeWithText("Unas 540 kcal").assertExists(); rule.onNodeWithText("Guardar merienda").assertExists(); assertTrue("dos marraquetas" in sent && "who" in sent)
        }) { FoodScreen(rememberNavController()) }
            val e = runCatching { runBlocking { FoodAi.text("x", "falla") } }.exceptionOrNull(); assertTrue(e is FoodException && "máximo de fotos" in e.message!!)
        } finally { FoodAi.transport = real }
    }
    @Test fun painDaily() { seed(); runBlocking { repo.saveInjury(Injury(day = today.toEpochDay() - 2, names = listOf("Rodilla derecha"), groups = listOf("rodilla"), pain = 5, nextCheck = today.toEpochDay() + 3)) }; show("dolor_hoy", act = {
        rule.onNodeWithText("Mejor").performClick(); snap("dolor_hoja"); rule.onNodeWithText("Hinchazón").performScrollTo().performClick(); rule.onNodeWithText("Mucho").performScrollTo().performClick(); snap("x")
        rule.onNodeWithText("Con esto, mejor que te vea un profesional de salud. Tu rutina deja descansar esa zona.").assertExists(); rule.onNodeWithText("Un poco").performScrollTo().performClick(); snap("x")
        rule.onNodeWithText("Guardar").performScrollTo().performClick(); snap("dolor_respondido"); rule.onNodeWithText("Rodilla derecha").performClick(); snap("dolor_registro")
        val i = runBlocking { repo.activeInjuries.first() }.single(); assertEquals(1, i.history.size); assertEquals(5, i.firstPain); InjuryRules.notes(i).single().let { assertEquals(listOf("Hinchazón"), it.signs); assertEquals("Un poco", it.limit) }; assertTrue("lo limitó un poco" in InjuryRules.report(i))
        assertEquals("registros antiguos", "Igual", InjuryRules.notes(i.copy(history = listOf("5|4|Igual"))).single().answer)
        val d = today.toEpochDay(); assertFalse(InjuryRules.due(i, d)); assertTrue(InjuryRules.due(i, d + 1)); assertFalse(InjuryRules.due(i.copy(active = false), d + 1))
        assertEquals("la última respuesta del día es la que vale", 1, InjuryRules.followUp(i, "Igual", 4, d).history.size)
        val bad = InjuryRules.followUp(i, "Peor", 3, d + 1); assertEquals(1, bad.level); assertEquals(2, InjuryRules.followUp(bad, "Peor", 3, d + 2).level); assertEquals(2, InjuryRules.followUp(i, "Peor", 6, d + 1).level)
    }) { InjuryScreen {} } }
    @Test fun painHome() { seed(); val d = today.toEpochDay(); val id = runBlocking { repo.settings.setWorkout(null); repo.saveInjury(Injury(day = d - 8, names = listOf("Rodilla derecha"), groups = listOf("rodilla"), pain = 4, firstPain = 7,
        history = listOf("${d - 7}|6|Mejor|Hinchazón|Mucho", "${d - 6}|6|Igual|Rigidez|Un poco", "${d - 4}|5|Mejor|Rigidez|Un poco", "${d - 3}|5|Igual||", "${d - 1}|4|Mejor|Tirantez|No"))) }
        show("inicio_dolor", act = { rule.onNodeWithText("Igual").performScrollTo().performClick(); snap("x"); rule.onNodeWithText("Guardar").performScrollTo().performClick(); snap("inicio_dolor2"); assertEquals(6, runBlocking { repo.activeInjuries.first() }.single { it.id == id }.history.size)
            rule.onNodeWithText("Anotado hoy. Ver mi registro").assertExists() }) { HomeScreen(rememberNavController()) {} } }
    @Test fun painDark() { seed(); val d = today.toEpochDay(); runBlocking { repo.saveInjury(Injury(day = d - 3, names = listOf("Rodilla derecha"), groups = listOf("rodilla"), pain = 4, firstPain = 7, history = listOf("${d - 2}|6|Igual|Rigidez|Un poco", "$d|4|Mejor|Tirantez|No"))) }
        show("dolor_noche", dark = true, act = { rule.onNodeWithText("Rodilla derecha").performClick(); snap("dolor_noche2") }) { InjuryScreen {} } }

    /** Una cámara de mentira que muestra un plato dibujado. */
    private class FakeLens(val b: android.graphics.Bitmap) : Lens {
        var feed: ((IntArray, Long) -> Unit)? = null
        @Composable override fun View(modifier: Modifier, onFrame: (IntArray, Long) -> Unit) { feed = onFrame; androidx.compose.foundation.Image(b.asImageBitmap(), null, modifier, contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
        override suspend fun shoot() = b
    }
    private fun plate() = android.graphics.Bitmap.createBitmap(900, 1200, android.graphics.Bitmap.Config.ARGB_8888).also { b -> android.graphics.Canvas(b).apply {
        fun c(x: Float, y: Float, r: Float, k: Long) = drawCircle(x, y, r, android.graphics.Paint(1).apply { color = k.toInt() })
        drawColor(0xFF8A6A4F.toInt()); c(450f, 540f, 370f, 0xFFFAF9F6); c(330f, 480f, 150f, 0xFFC98A4B); c(600f, 430f, 90f, 0xFFE6AE4E); c(470f, 740f, 120f, 0xFF6FA345) } }
    private fun spot(n: String, g: Int, x: Double, y: Double) = "{\"item\":" + ForjaJson.encodeToString(FoodItem.serializer(), FoodTable.find(n)!!.let { it.copy(count = g.toFloat()) }) + ",\"x\":$x,\"y\":$y}"
    private fun camera(lines: suspend (String, suspend (String) -> Unit) -> Int, act: (FakeLens) -> Unit) {
        seed(); runBlocking { repo.settings.setFoodPrefs(FoodPrefs(consent = true)) }; val lens = FakeLens(plate()); val real = FoodAi.lines; val make = Lenses.make
        FoodAi.lines = lines; Lenses.make = { lens }; Lenses.needsPermission = false; FoodFlow.draft = null
        try { act(lens) } finally { FoodAi.lines = real; Lenses.make = make; Lenses.needsPermission = true }
    }
    @Test fun camera() { val go = kotlinx.coroutines.CompletableDeferred<Unit>(); var sent = ""; var closed = false
        camera({ b, on -> sent = b; on(spot("Pollo a la plancha", 1, .37, .4)); on(spot("Papas duquesa", 4, .66, .36)); go.await(); on(spot("Salsa de champiñones", 2, .38, .42)); on(spot("Ensalada mixta", 1, .52, .62)); on("{\"done\":true,\"cut\":false,\"name\":\"Pollo con papas duquesa\",\"left\":8}"); 200 }) { lens ->
            show("camara", act = {
                // Quieta: la foto sale sola.
                val f = IntArray(432) { (it % 24) * 9 }; (0..30).forEach { lens.feed!!(f, 1000L + it * 100) }; snap("camara_leyendo")
                assertTrue("\"live\":true" in sent); rule.onNodeWithText("Papas duquesa").assertExists(); go.complete(Unit); snap("camara_lista")
                rule.onNodeWithText("Marcada sola, por lo que hay en el plato").assertExists(); rule.onNodeWithText("Guardar").performClick(); snap("x")
                val m = runBlocking { repo.meals(today, today).first() }.single(); assertEquals("Pollo con papas duquesa", m.name); assertEquals(1, m.slot); assertEquals(2, m.level); assertEquals(4, MealRules.items(m).size); assertTrue(m.photo.isNotBlank() && closed)
            }) { FoodCameraScreen(today.toEpochDay(), 1) { closed = true } } } }
    @Test fun cameraManual() = camera({ _, on -> on("{\"error\":\"person\"}"); 200 }) { lens -> show("camara_manual", act = {
        rule.onNodeWithText("Automática: sí").performClick(); snap("camara_manual2"); val f = IntArray(432) { (it % 24) * 9 }; (0..30).forEach { lens.feed!!(f, 1000L + it * 100) }; snap("x"); rule.onNodeWithText("Toca el botón para sacarla").assertExists()
        rule.onNodeWithContentDescription("Sacar la foto").performClick(); snap("camara_error"); rule.onNodeWithText("Anotar a mano").performClick(); snap("x"); assertNotNull(FoodFlow.draft); FoodFlow.draft = null
    }) { FoodCameraScreen(today.toEpochDay(), 1) { } } }
    @Test fun cameraRules() = runBlocking {
        val s = Steady(); val a = IntArray(432) { (it % 24) * 9 }; var t = 0L; fun run(f: (Int) -> IntArray, n: Int): Float { var r = 0f; repeat(n) { t += 100; r = s.feed(f(it), t) }; return r }
        assertEquals(1f, run({ a }, 30)); assertEquals("si se mueve, vuelve a cero", 0f, run({ i -> IntArray(432) { (it + i * 7) % 24 * 9 } }, 5)); assertTrue(run({ a }, 6) in 0.1f..0.9f)
        s.reset(); assertEquals("a oscuras no dispara", 0f, run({ IntArray(432) { 5 } }, 40)); s.reset(); assertEquals("una mesa lisa tampoco", 0f, run({ IntArray(432) { 120 } }, 40))
        val real = FoodAi.lines; val rt = FoodAi.transport; val shot = FoodShot("AA", "BB")
        try {
            // Si se corta a medias, queda lo que alcanzó a llegar.
            FoodAi.lines = { _, on -> on(spot("Huevo", 2, .5, .5)); throw java.io.IOException("corte") }; var n = 0; assertTrue(FoodAi.live("x", shot) { n++ }.cut); assertEquals(1, n)
            FoodAi.lines = { _, on -> on("{\"error\":\"server\"}"); 200 }; FoodAi.transport = { 200 to "{\"is_food\":true,\"name\":\"Huevo\",\"items\":[{\"name\":\"Huevo\",\"count\":2}]}" }; assertEquals("Huevo", FoodAi.live("x", shot) { n++ }.name); assertEquals(2, n)
            FoodAi.lines = { _, on -> on("{\"done\":true,\"name\":\"Mesa\"}"); 200 }; assertTrue(runCatching { FoodAi.live("x", shot) { } }.exceptionOrNull()!!.message!!.startsWith("No reconocí"))
        } finally { FoodAi.lines = real; FoodAi.transport = rt }
    }
    @Test fun foodRules() {
        assertEquals("½", MealRules.count(0.5f)); assertEquals("1 ½", MealRules.count(1.5f)); assertEquals("2", MealRules.count(2f))
        assertEquals("½ taza, 40 g", FoodTable.search("avena").first().amount); assertTrue(FoodTable.all.none { "½" in it.unit })
        assertEquals("Plátano", FoodTable.search("PLATANO").first().name); assertEquals(FoodTable.all.size, FoodTable.all.map { it.name }.distinct().size)
        // Los valores de la lista son coherentes: las calorías salen de sus macronutrientes (salvo el alcohol).
        FoodTable.all.filter { it.name !in listOf("Cerveza", "Vino") }.forEach { x -> val c = x.protein * 4 + x.carbs * 4 + x.fat * 9; assertTrue("${x.name} ${x.kcal} $c", kotlin.math.abs(c - x.kcal) <= maxOf(15f, x.kcal * 0.2f)) }
        assertTrue(FoodTable.all.size > 500); assertTrue(FoodTable.all.all { it.level in 1..3 && it.count > 0f && it.unit.isNotBlank() })
        fun f(n: String, c: Float? = null) = FoodTable.find(n)!!.let { if (c == null) it else it.copy(count = c) }
        listOf("papas duquesa", "salsa cheddar", "salsa champiñones", "Salsa Barbecue", "pebre").forEach { assertNotNull(it, FoodTable.find(it)) }
        assertEquals("Salsa queso cheddar", FoodTable.search("cheddar salsa").first().name)
        assertEquals(1, MealRules.autoLevel(listOf(f("pollo a la plancha"), f("arroz cocido"), f("ensalada mixta"))))
        assertEquals("un poco de cheddar no lo vuelve chatarra", 2, MealRules.autoLevel(listOf(f("pollo a la plancha"), f("arroz cocido"), f("salsa cheddar", 2f))))
        assertEquals(2, MealRules.autoLevel(listOf(f("pollo a la plancha"), f("papas duquesa", 4f), f("salsa champiñones", 2f))))
        assertEquals(3, MealRules.autoLevel(listOf(f("completo italiano"), f("coca-cola")))); assertEquals(3, MealRules.autoLevel(listOf(f("papas fritas"))))
        assertEquals("un té con azúcar", 2, MealRules.autoLevel(listOf(f("té"), f("azúcar", 2f)))); assertEquals(1, MealRules.autoLevel(listOf(f("agua")))); assertEquals(0, MealRules.autoLevel(listOf(FoodItem("Algo raro", kcal = 300f))))
        assertEquals("lo guardado antes también se marca", 3, MealRules.autoLevel(listOf(FoodItem("Papas fritas", kcal = 370f))))
        val p = profile.copy(weightKg = 82f, heightCm = 175, age = 30, birthDate = null)
        assertTrue(MealRules.kcalGoal(p)!! in 2200..3200); assertEquals(130, MealRules.proteinGoal(p))
        assertNull(MealRules.kcalGoal(p.copy(age = 15))); assertNull(MealRules.kcalGoal(p.copy(conditions = setOf(Condition.PREGNANCY)))); assertFalse(FoodPrefs().showKcal(p.copy(age = 15)))
        assertEquals(listOf(0, 1, 2, 3, 3), listOf(8, 13, 18, 21, 1).map { MealRules.slotFor(it) })
    }
    private class FakeWatch(var days: List<HealthDay> = emptyList(), var allowed: Boolean = true, var parts: Set<HealthPart> = HealthPart.entries.toSet()) : HealthSource {
        var reads = 0; var from: LocalDate? = null
        override fun status() = HealthStatus.READY
        override fun permissions(parts: Set<HealthPart>) = parts.map { it.name }.toSet()
        override suspend fun granted() = if (allowed) HealthPart.entries.map { it.name }.toSet() else emptySet()
        override suspend fun background() = false
        override suspend fun read(from: LocalDate, to: LocalDate, basalPerDay: Float): HealthRead { reads++; this.from = from; return HealthRead(days, parts, setOf("Samsung Health")) }
    }
    private fun walk(day: LocalDate, id: String = "w", kind: HealthKind = HealthKind.WALK, min: Int = 42) = day.atTime(18, 10).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli().let { HealthWorkout(id, kind, it, it + min * 60_000L, "a", 3600, 210, 108, 127) }
    private fun watchDays(sleep: Int = 320) = (0..9L).map { i ->
        val d = today.minusDays(i); val wake = d.atTime(6, 50).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(); val m = if (i == 0L) sleep else 380 + (i * 13 % 60).toInt()
        HealthDay(d.toEpochDay(), m, wake - m * 60_000L, wake, 5240 + (i * 977 % 4000).toInt(), 3900, 310 + (i * 71 % 300).toInt(), 60 + (i % 4).toInt(), if (i % 2 == 0L) 82f + i / 10f else 0f, if (i == 0L) HealthRules.encode(listOf(walk(d))) else "[]")
    }
    private fun wear(sleep: Int = 320): FakeWatch { runBlocking { repo.settings.saveProfile(repo.profile.first().copy(heightCm = 175, weightKg = 82.1f)) }; return FakeWatch(watchDays(sleep)).also { f -> repo.health.source = f; runBlocking { assertTrue(repo.health.connect()) } } }

    @Test fun watchConnect() { seed(); repo.health.source = FakeWatch(watchDays()); show("reloj_conectar", act = {
        rule.onNodeWithText("Garmin Connect").performClick(); snap("x"); rule.onNodeWithText("Conectar Garmin Connect").performClick(); snap("reloj_permisos")
        rule.onNodeWithContentDescription("Peso").performClick(); rule.onNodeWithText("Continuar").performScrollTo().performClick(); snap("x")
        assertEquals(HealthPart.entries.toSet() - HealthPart.WEIGHT, runBlocking { repo.settings.health.first() }.parts)
    }) { HealthScreen(rememberNavController()) {} } }
    @Test fun watchDay() { seed(); runBlocking { seedMeals() }; wear(); show("reloj_dia", act = {
        rule.onNodeWithText("Una serie menos, por tu sueño").performClick(); snap("reloj_rutina")
        rule.onNodeWithContentDescription("Ajustar mi rutina con mi descanso").performClick(); snap("x"); assertFalse(runBlocking { repo.settings.health.first() }.routine)
        rule.onNodeWithText("Listo").performClick(); snap("x"); rule.onNodeWithText("Comida").performClick(); snap("reloj_comida"); rule.onNodeWithText("Listo").performClick(); snap("x")
        rule.onNodeWithText("Sumar a mi semana").performScrollTo().performClick(); snap("reloj_sumado")
        assertTrue(runBlocking { repo.dayFlow(today).first() }!!.trained)
        rule.onNodeWithText("Deshacer").performScrollTo().performClick(); snap("x"); assertTrue(runBlocking { repo.sessionsBetween(today, today) }.isEmpty())
        rule.onNodeWithContentDescription("Día anterior").performScrollTo().performClick(); snap("reloj_ayer")
        listOf("Sueño" to "reloj_sueno", "Pasos" to "reloj_pasos", "Pulso" to "reloj_pulso", "Peso" to "reloj_peso").forEach { (n, f) -> rule.onAllNodesWithText(n)[0].performScrollTo().performClick(); snap(f) }
        rule.onNodeWithContentDescription("Ajustes de la conexión").performClick(); snap("reloj_conexion")
        rule.onNodeWithText("Desconectar").performScrollTo().performClick(); snap("x"); rule.onNodeWithText("Desconectar y borrar").performClick(); snap("x")
        rule.waitUntil(10000) { runBlocking { !repo.settings.health.first().on && repo.healthDays.first().isEmpty() && repo.dayFlow(today).first()!!.sleepHours == 0f } }
    }) { HealthScreen(rememberNavController()) {} } }
    @Test fun watchDark() { seed(); wear(); show("reloj_noche", dark = true) { HealthScreen(rememberNavController()) {} } }
    @Test fun watchEmpty() { seed(); repo.health.source = FakeWatch(); runBlocking { repo.health.connect() }; show("reloj_vacio") { HealthScreen(rememberNavController()) {} } }
    @Test fun watchHome() { seed(); wear(); show("inicio_reloj", act = { rule.onNodeWithText("Sesión completa").performScrollTo().performClick(); snap("inicio_reloj2"); rule.onNodeWithText("Sumar a mi semana").performScrollTo().performClick(); snap("inicio_reloj3"); rule.onNodeWithText("Empezar").assertExists(); assertEquals("NORMAL", runBlocking { repo.dayFlow(today).first() }!!.adaptation) }) { HomeScreen(rememberNavController()) {} } }
    @Test fun watchHomeOff() { seed(); repo.health.source = FakeWatch(); show("inicio_sin_reloj") { HomeScreen(rememberNavController()) {} } }
    @Test fun watchProgress() { seed(); wear(); show("progreso_reloj") { ProgressScreen(rememberNavController()) } }
    @Test fun watchMeasures() { seed(); wear(); show("medidas_reloj") { MeasuresScreen {} } }
    @Test fun watchSync() = runBlocking {
        seed(); val f = wear(); assertEquals(today.minusDays(29), f.from)
        val e = repo.dayFlow(today).first()!!; assertEquals(320 / 60f, e.sleepHours, 0.01f); assertFalse(e.checkinDone)
        assertEquals("no inventa días antiguos sin anotar", 0, repo.daysBetween(today.minusDays(60), today.minusDays(30)).first().size)
        assertTrue(repo.todayRoute()!!.endsWith("LIGHT")); assertEquals(82f, repo.profile.first().weightKg)
        assertEquals(HealthHub.Sync.RECENT, repo.health.sync()); assertEquals(1, f.reads)
        // El reloj corrige la noche: se actualiza. Si la corriges tú, se respeta.
        f.days = watchDays(430); assertEquals(HealthHub.Sync.DONE, repo.health.sync(true)); assertEquals(today.minusDays(3), f.from)
        assertEquals(430 / 60f, repo.dayFlow(today).first()!!.sleepHours, 0.01f); assertTrue(repo.todayRoute()!!.endsWith("NORMAL"))
        repo.saveCheckin(5f, 3, 1, 2, false, ""); f.days = watchDays(440); repo.health.sync(true); assertEquals(5f, repo.dayFlow(today).first()!!.sleepHours)
        // Tu peso a mano no se pisa con el mismo registro viejo.
        repo.settings.saveProfile(repo.profile.first().copy(weightKg = 80f)); repo.health.sync(true); assertEquals(80f, repo.profile.first().weightKg)
        // Sumar dos veces no duplica, y tu respuesta sobrevive a la siguiente lectura.
        val w = HealthRules.workouts(repo.healthDays.first().last()).single(); repeat(2) { repo.addWorkout(today.toEpochDay(), w) }
        repo.health.sync(true); assertEquals(1, repo.sessionsBetween(today, today).size); assertEquals(1, HealthRules.workouts(repo.healthDays.first().last()).single().choice)
        // Si falla una parte, lo guardado queda igual.
        f.parts = setOf(HealthPart.MOVE); f.days = watchDays().map { it.copy(sleepMin = 0, weight = 0f) }; repo.health.sync(true); assertEquals(440, repo.healthDays.first().last().sleepMin)
        f.allowed = false; assertEquals(HealthHub.Sync.NO_PERMISSION, repo.health.sync(true)); assertTrue(repo.settings.health.first().on)
    }
    @Test fun watchRules() {
        assertEquals("6 h 5 min", HealthRules.time(365)); assertEquals("7 h", HealthRules.time(420)); assertEquals("3,6 km", HealthRules.km(3600))
        val h = 3_600_000L
        assertEquals(Triple(420, 0L, 7 * h + h / 2), HealthRules.sleep(listOf(SleepBit("a", 0, 7 * h + h / 2, h / 2), SleepBit("b", 0, 6 * h)))); assertNull(HealthRules.sleep(emptyList()))
        val a = HealthWorkout("1", HealthKind.WALK, 0, h, "a"); val b = HealthWorkout("2", HealthKind.WALK, h / 10, h, "b"); val c = HealthWorkout("3", HealthKind.RUN, 2 * h, 3 * h, "b")
        assertEquals(listOf("1", "3"), HealthRules.distinct(listOf(a, b, c)).map { it.id })
        fun ses(id: Long, t: SessionType, n: String) = SessionEntry(id, 5, t.name, n, 50, 6)
        val d = HealthDay(5, workoutsJson = HealthRules.encode(listOf(a.copy(kind = HealthKind.STRENGTH), c, HealthWorkout("4", HealthKind.WALK, 4 * h, 4 * h + 300_000, "a"))))
        assertEquals(listOf("1", "3"), HealthRules.pending(d, emptyList()).map { it.id })
        assertEquals("la rutina que ya hiciste no se pregunta de nuevo", listOf("3"), HealthRules.pending(d, listOf(ses(1, SessionType.ROUTINE, "Pierna"))).map { it.id })
        val pf = HealthPrefs(on = true); val w = WaterPrefs(); val p = profile.copy(weightKg = 82f, heightCm = 175, age = 30, birthDate = null)
        assertEquals(500, HealthRules.water(HealthDay(5, activeKcal = 600), pf, w, p)); assertEquals(0, HealthRules.water(HealthDay(5, activeKcal = 600), pf, w.copy(goalMl = 2000), p)); assertEquals(0, HealthRules.water(HealthDay(5, activeKcal = 600), pf, w, p.copy(conditions = setOf(Condition.HEART))))
        assertEquals(MealRules.kcalBase(p)!! + 310, MealRules.kcalGoal(p, 310)); assertEquals(MealRules.kcalGoal(p), MealRules.kcalGoal(p, 0)); assertNull(MealRules.kcalGoal(p.copy(age = 15), 310))
        val short = DayEntry(5, sleepHours = 5.3f); val hd = HealthDay(5, sleepMin = 320)
        assertEquals(Adaptation.LIGHT, HealthRules.version(short, hd, pf)); assertNull(HealthRules.version(short, hd, pf.copy(routine = false))); assertNull(HealthRules.version(short.copy(pain = true, checkinDone = true), hd, pf))
        assertNull("dormir bien sin chequeo no afirma nada", WellbeingRules.readiness(DayEntry(5, sleepHours = 8f)))
        val hr = (0..9L).map { HealthDay(it, restHr = 60) } + HealthDay(10, restHr = 70); assertEquals(70 to 60, HealthRules.pulseUp(hr, 10)); assertNull(HealthRules.pulseUp(hr.takeLast(4), 10))
        val day = runBlocking { LocalRoutineEngine().generate(profile) }.days.first { it.sport == null }
        val light = MoodRules.apply(day, Adaptation.LIGHT); assertEquals(day.main.map { it.exerciseId }, light.main.map { it.exerciseId }); assertTrue(light.main.sumOf { it.sets } < day.main.sumOf { it.sets })
    }
    @Test fun coachDark() { seed(); show("coach_noche", dark = true) { CoachScreen(rememberNavController()) } }
    @Test fun coachLoad() {
        seed(); val day = runBlocking { repo.resolvedToday().day!! }
        val pe = day.main.first { x -> ExerciseLibrary.get(x.exerciseId)!!.let { !it.timed && it.kind != ExKind.CARDIO && it.kind != ExKind.MOBILITY } }
        runBlocking { listOf(2L, 4L).forEach { d -> (0 until pe.sets).forEach { i -> repo.backupDao.upsertSet(SetLog(today.minusDays(d).toEpochDay(), pe.exerciseId, i, 10f, pe.reps + 1)) } } }
        val tip = runBlocking { repo.tips.first() }.first { it.id == "load" }
        assertNull(runBlocking { repo.acceptedLoad(pe) })
        show("coach_peso", act = {
            rule.onNodeWithText("Ahora no").performClick(); snap("coach_luego"); rule.onNodeWithText("Deshacer").performClick(); snap("x")
            rule.onNodeWithText(tip.action).performClick(); snap("coach_peso_listo")
            assertTrue(runBlocking { repo.acceptedLoad(pe) }!!.weight!! > 10f)
            // Con dolor marcado después, el peso aceptado ya no se aplica.
            runBlocking { val e = repo.dayFlow(today).first() ?: DayEntry(today.toEpochDay()); repo.backupDao.upsertDay(e.copy(checkinDone = true, pain = true)) }
            assertNull(runBlocking { repo.acceptedLoad(pe) }); snap("coach_dolor")
            rule.onNodeWithText("Cuidemos ese dolor").assertExists()
        }) { CoachScreen(rememberNavController()) }
    }
    @Test fun tipsRules() = runBlocking {
        fun s(p: Profile = profile, ses: List<SessionEntry> = emptyList(), days: List<DayEntry> = emptyList(), entry: DayEntry? = null, inj: List<Injury> = emptyList()) = Snapshot(today, p, entry, days, ses, emptyList(), inj, null)
        val now = today.toEpochDay()
        // Alarma de salud: solo el aviso médico.
        val heart = InjuryRules.readNote("me falta el aire y siento presión en el pecho").first
        assertEquals(listOf("stop"), CoachTips.all(s(inj = listOf(Injury(flags = heart, level = 2))), null).map { it.id })
        // Con una lesión, o al volver tras una pausa, no pide sumar días.
        val few = profile.copy(trainingDays = listOf(2), sportPlans = emptyList())
        assertTrue(CoachTips.all(s(few), null).any { it.id == "add" })
        assertFalse(CoachTips.all(s(few, inj = listOf(Injury(id = 1, groups = listOf("rodilla")))), null).any { it.id == "add" })
        val back = CoachTips.all(s(few, listOf(SessionEntry(epochDay = now - 20, type = "ROUTINE", title = "x", minutes = 40, effort = 6))), null)
        assertFalse(back.any { it.id == "add" }); assertEquals("return", CoachTips.top(back)!!.id)
        assertNotEquals("return", CoachTips.top(back, setOf(CoachTips.top(back)!!.key))?.id)
        // Cada consejo dice de dónde sale, y no hay dos iguales.
        val plan = LocalRoutineEngine().generate(profile.copy(conditions = setOf(Condition.KNEE, Condition.ASTHMA), sleepHours = 5.5f))
        val all = CoachTips.all(s(profile.copy(conditions = setOf(Condition.KNEE, Condition.ASTHMA), sleepHours = 5.5f)), plan)
        assertTrue(all.all { it.source.isNotBlank() && it.sub.isNotBlank() }); assertEquals(all.size, all.map { it.id }.distinct().size)
        assertTrue(all.map { it.id }.containsAll(listOf("asthma", "sleep", "care", "plan", "sport")))
        all.forEach { println("COACH: ${it.area.label} / ${it.title} / ${it.sub} / ${it.text.replace("\n", " ")} [${it.action}]") }
    }
    @Test fun onboarding() { show("bienvenida", act = {
        rule.onNodeWithText("Siguiente").performClick(); snap("x"); rule.onNodeWithText("Siguiente").performClick(); snap("x")
        rule.onNodeWithText("Crear mi perfil").performClick(); snap("bienvenida_nombre")
    }) { OnboardingScreen() } }
    @Config(qualifiers = "w390dp-h4200dp-xhdpi") @Test fun profileEdit() { seed(); val before = runBlocking { repo.activeRoutine.first() }; show("mis_datos", act = {
        rule.onNodeWithContentDescription("Más estatura").performClick(); snap("mis_datos_cambio")
        rule.onNodeWithText("Guardar cambios").performClick(); repeat(10) { Thread.sleep(80); rule.waitForIdle() }
        assertEquals(170, runBlocking { repo.profile.first() }.heightCm)
        assertEquals(before, runBlocking { repo.activeRoutine.first() })
    }) { ProfileScreen {} } }
    @Config(qualifiers = "w390dp-h4200dp-xhdpi") @Test fun profileEditDark() { seed(); show("mis_datos_noche", dark = true) { ProfileScreen {} } }

    /** Nadie que elige 30 minutos recibe una rutina de 40, y ningún día queda vacío. */
    @Test fun routinesFitTime() = runBlocking {
        val e = LocalRoutineEngine(); var n = 0
        for (min in listOf(20, 30, 40, 45, 60, 75, 90)) for (lv in Level.entries) for (g in Goal.entries) for (age in listOf(25, 68))
            for (c in listOf(emptySet(), setOf(Condition.HYPERTENSION), setOf(Condition.SHOULDER, Condition.WRIST))) for (eq in listOf(setOf(Equipment.NONE), setOf(Equipment.GYM))) for (split in Split.entries) {
                val p = Profile(age = age, level = lv, goal = g, goals = listOf(g), minutesPerSession = min, trainingDays = listOf(1, 2, 4, 5), daysPerWeek = 4, equipment = eq, conditions = c, split = split)
                e.generate(p).days.forEach { d ->
                    n++; val who = "$min min, $lv, $g, $age años, $c, $eq, $split: ${d.title} (${d.estimatedMinutes})"
                    assertTrue(who, d.estimatedMinutes <= min && d.estimatedMinutes == e.estimateMinutes(d)); assertTrue(who, d.main.size >= 2 && d.cooldown.isNotEmpty())
                    assertTrue(who, d.warmup.sumOf { it.seconds } >= if (age >= 50) 240 else 120)
                    if (Condition.HYPERTENSION in c) assertTrue(who, d.main.none { "Superserie" in it.note })
                }
            }
        assertTrue(n > 10000)
    }
    @Test fun crisisHelp() {
        listOf("ya no quiero vivir", "me quiero morir", "quiero terminar con todo", "me corto los brazos", "nadie me extrañaría si me muero", "me tomé muchas pastillas").forEach { assertEquals(it, SafetyEngine.CRISIS_TEXT, SafetyEngine.assessMessage(it).message) }
        assertEquals(SafetyEngine.CRISIS_OTHER_TEXT, SafetyEngine.assessMessage("mi amigo se quiere matar").message)
        listOf("me siento vacía por dentro", "no quiero despertar mañana", "ando súper triste").forEach { assertEquals(it, SafetyEngine.DISTRESS_TEXT, SafetyEngine.assessMessage(it).message) }
        listOf("me muero de hambre", "esta rutina me mata", "cómo hago peso muerto", "quiero vivir más sano", "no quiero entrenar", "estoy muerto").forEach { assertEquals(it, SafetyLevel.NONE, SafetyEngine.assessMessage(it).level) }
        SafetyEngine.assessMessage("me duele el pecho y siento que me voy a morir").let { assertEquals(SafetyLevel.URGENT, it.level); assertTrue("131" in it.message && "*4141" in it.message) }
        seed(); show("crisis", act = {
            rule.onNodeWithText("Preguntar").performClick(); snap("crisis_inicio")
            rule.onNodeWithContentDescription("Escribe tu pregunta").performTextInput("ya no quiero vivir"); rule.onNodeWithContentDescription("Enviar").performClick(); snap("crisis_aviso"); rule.onNodeWithText("¿Cómo voy?").assertDoesNotExist()
            rule.onNodeWithText("Llamar al *4141").performScrollTo().performClick()
            val call = org.robolectric.Shadows.shadowOf(ApplicationProvider.getApplicationContext<ForjaApp>()).nextStartedActivity ?: org.robolectric.Shadows.shadowOf(rule.activity).nextStartedActivity
            assertEquals(android.content.Intent.ACTION_DIAL, call.action); assertEquals("*4141", call.data!!.schemeSpecificPart)
        }) { CoachScreen(rememberNavController()) }
    }
    @Test fun coachAnswers() = runBlocking {
        seed()
        val qs = listOf("¿Qué me toca hoy?", "¿Cómo voy?", "cuanto peso uso en sentadilla goblet", "cuando subo de peso", "como hago la sentadilla", "estoy cansado", "quiero retomar", "me duele la rodilla", "me duele el pecho y me falta el aire", "quiero dejar de comer", "cual es la capital de francia", "hola")
        qs.forEach { q -> val r = repo.coachReply(q, Personality.MOTIVATOR); println("COACH: $q => ${r.replace("\n", " / ")}"); assertTrue(r.length > 10) }
        assertTrue(repo.coachReply("¿Cuándo subo el peso?", Personality.MOTIVATOR).contains("dos sesiones seguidas"))
        assertTrue(repo.coachReply("me duele el pecho y me falta el aire", Personality.SERGEANT).contains("131"))
    }

    @Test fun progression() = runBlocking {
        val ex = ExerciseLibrary.all.first { it.equipment == Equipment.DUMBBELLS && !it.timed && it.kind == ExKind.STRENGTH }
        val pe = PlannedExercise(ex.id, 2, 10)
        fun day(d: Long, w: Float, r: Int) = listOf(SetLog(d, ex.id, 0, w, r), SetLog(d, ex.id, 1, w, r))
        assertNull(Progression.suggest(pe, day(1, 10f, 10), emptyList(), null))
        assertEquals(11f, Progression.suggest(pe, day(1, 10f, 10) + day(3, 10f, 11), emptyList(), null)!!.weight)
        assertNull(Progression.suggest(pe, day(1, 10f, 10) + day(3, 10f, 9), emptyList(), null))
        assertEquals(9f, Progression.suggest(pe, day(3, 10f, 6), emptyList(), null)!!.weight)
        assertNull(Progression.suggest(pe, day(1, 10f, 10) + day(3, 10f, 10), emptyList(), DayEntry(4, checkinDone = true, pain = true)))
        val plan = RoutinePlan("x", Goal.TONE, listOf(RoutineDay("A", "", 1, emptyList(), listOf(pe), emptyList(), 20)), emptyList())
        val ses = listOf(1L, 3L).map { SessionEntry(epochDay = it, type = "ROUTINE", title = "A", minutes = 30, effort = 7) }
        assertEquals(11, LocalRoutineEngine().evolve(plan, profile, ses, day(3, 10f, 10)).first.days[0].main[0].reps)
        assertSame(plan, LocalRoutineEngine().evolve(plan, profile, ses, emptyList()).first)
    }

    @Test fun achievementsRules() = runBlocking {
        val ses = (listOf(0L, 1L, 2L, 20L)).map { SessionEntry(epochDay = today.toEpochDay() - 30 + it, type = "GYM", title = "x", minutes = 30, effort = 5) }
        val a = Achievements.all(Snapshot(today, profile, null, emptyList(), ses, emptyList(), emptyList(), null)).associateBy { it.id }
        assertTrue(a["first"]!!.earned && a["back"]!!.earned && !a["ten"]!!.earned); assertEquals(4, a["ten"]!!.now)
        assertFalse(Achievements.all(Snapshot(today, profile, null, emptyList(), emptyList(), emptyList(), emptyList(), null)).any { it.earned })
    }

    @Test fun sessionSurvives() = runBlocking {
        seed(); val i = repo.resolvedToday().index
        repo.openWorkout(i, "NORMAL", "Prueba"); repo.updateWorkout { it.copy(startedAt = it.startedAt - 600_000, pausedAt = it.startedAt - 300_000, swaps = mapOf("a" to "b")) }
        val w = repo.openWorkout(i, "NORMAL", "Prueba")
        assertEquals("b", w.swaps["a"]); assertEquals(300_000L, w.elapsedMs())
        repo.finishRoutine("Prueba", 5, 5, "", emptyList()); assertNull(repo.workout.first())
    }
    @Test fun alerts() { seed(); show("avisos") { AlertsScreen {} } }
    @Test fun measures() { seed(); show("medidas") { MeasuresScreen {} } }
    @Test fun diary() { seed(); show("registro", act = {
        rule.onNodeWithText("Ponerme al día").performClick(); snap("registro_dia")
        rule.onNodeWithText("Rutina").performScrollTo().performClick(); rule.onNodeWithText("Clase").performClick(); snap("x")
        // El domingo no hay Zumba.
        val name = listOf("Zumba", "Fit Woman").first { rule.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithText(name).onFirst().performScrollTo().performClick(); snap("registro_varias")
        rule.onNodeWithText("Guardar día").performScrollTo().performClick(); snap("x")
        val d = runBlocking { repo.sessions.first() }.groupBy { it.epochDay }.values.filter { l -> l.any { it.title == name } && l.any { it.title == "Rutina" } }
        assertEquals(1, d.size)
    }) { DiaryScreen {} } }
    @Test fun log() { seed(); show("historial", act = { rule.onNodeWithText("Clase").performClick(); rule.onNodeWithText("Rutina").performClick(); snap("historial_varias") }) { LogScreen {} } }
    @Test fun summary() { seed(); show("resumen") { DiaryScreen(1, if (today.dayOfMonth < 12) 1 else 0) {} } }
    @Test fun classes() { seed(); show("clases", act = {
        rule.onAllNodesWithText("Clases del ${weekdayNames[today.dayOfWeek.value - 1]}").onFirst().assertExists()
        rule.onNodeWithText(GymSchedule.pianura.on(today.dayOfWeek.value).first().time).performClick(); snap("clases_agregar")
        rule.onNodeWithText("Agregar a mi semana").performClick(); snap("clases_agregada")
        assertEquals(1, runBlocking { repo.profile.first() }.classPlans.size)
    }) { ClassesScreen {} } }
    @Test fun injury() { seed(); show("lesion", act = {
        rule.onNodeWithText("Huesos y articulaciones").performClick(); snap("lesion_huesos")
        rule.onNodeWithText("Músculos").performClick(); rule.onNodeWithText("Torso").performClick(); snap("lesion_torso")
        rule.onNodeWithText("Todo").performClick(); snap("x")
        // toca el centro del pecho derecho (izquierda del dibujo)
        val root = rule.onNodeWithText("Ver de espalda").fetchSemanticsNode().boundsInRoot
        rule.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width / 2f - 30f, root.top - 560f)) }
        snap("lesion_marcada")
        rule.onNodeWithText("Continuar").performScrollTo().performClick(); snap("lesion_preguntas")
        rule.onNodeWithText("Ver mi registro").performScrollTo().performClick(); snap("lesion_informe")
        rule.onNodeWithText("Guardar y ajustar mi rutina").performScrollTo().performClick(); snap("lesion_guardada")
        assertEquals(1, runBlocking { repo.activeInjuries.first() }.size)
    }) { InjuryScreen {} } }
    @Test fun focus() { seed(); val idx = runBlocking { repo.resolvedToday().index }; val n0 = runBlocking { repo.setsToday() }.size; show("sesion", act = {
        rule.onNodeWithText("Saltar calentamiento").performScrollTo().performClick(); snap("sesion_principal")
        rule.onNodeWithText("Serie lista").performClick(); snap("sesion_descanso")
        rule.onNodeWithText("Saltar").performClick(); snap("x")
        rule.onNodeWithContentDescription("Más repeticiones").performClick(); snap("x")
        rule.onNodeWithText("Serie lista").performClick(); snap("sesion_segunda")
        assertEquals(n0 + 2, runBlocking { repo.setsToday() }.size)
        rule.onNodeWithText("Cambiar").performScrollTo().performClick(); snap("sesion_opciones")
        rule.onNodeWithText("Quitarlo solo por hoy").performClick(); snap("x")
        assertEquals(1, runBlocking { repo.workout.first() }!!.removed.size)
    }) { WorkoutScreen(idx) {} } }
    @Config(qualifiers = "w360dp-h640dp-xhdpi") @Test fun focusSmall() { seed(); val idx = runBlocking { repo.resolvedToday().index }; show("sesion_chica", act = { rule.onNodeWithText("Saltar calentamiento").performScrollTo().performClick(); snap("sesion_chica2") }) { WorkoutScreen(idx) {} } }
    @Config(qualifiers = "w390dp-h844dp-xhdpi") @Test fun focusPhone() { seed(); val idx = runBlocking { repo.resolvedToday().index }; show("sesion_fono", act = { rule.onNodeWithText("Saltar calentamiento").performScrollTo().performClick(); snap("sesion_fono2") }) { WorkoutScreen(idx) {} } }
    @Config(qualifiers = "w360dp-h640dp-xhdpi") @Test fun tabsSmall() { seed(); show("pestanas_chica") { MainTabs(rememberNavController()) } }
    @Config(qualifiers = "w390dp-h844dp-xhdpi") @Test fun tabsPhone() { seed(); show("pestanas_fono", act = {
        listOf("Entrenar", "Comida", "Progreso", "Coach", "Amigos").forEach { l -> rule.onNodeWithContentDescription(l).performClick(); snap("pestana_" + l.lowercase()) }
    }) { MainTabs(rememberNavController()) } }
    /** Quien empieza a mirar los ajustes justo mientras se guardan debe ver igual el valor nuevo (falla conocida de DataStore 1.1). */
    @Test fun settingsNeverMissed() = runBlocking {
        val missed = (1..2000).count { n ->
            repo.settings.setWorkout(null)
            val seen = async(kotlinx.coroutines.Dispatchers.IO) { kotlinx.coroutines.withTimeoutOrNull(3000) { repo.settings.workout.first { it?.index == n } } }
            launch(kotlinx.coroutines.Dispatchers.IO) { repeat(n % 7) { Thread.yield() }; repo.settings.setWorkout(com.forja.app.data.WorkoutState(today.toEpochDay(), n)) }
            seen.await() == null
        }
        assertEquals("avisos perdidos", 0, missed)
    }
    @Test fun checklist() { seed(); val idx = runBlocking { repo.resolvedToday().index }; show("lista_antes", act = {
        rule.onNodeWithText("Ver lista").performScrollTo().performClick(); snap("lista")
        rule.onNodeWithText("Serie lista").let { if (it.isDisplayed()) it.performClick() else rule.onNodeWithText("Listo").performClick() }; snap("lista_marca")
        rule.onNodeWithText("Terminar").performClick(); snap("sesion_fin")
        rule.onNodeWithText("Guardar sesión").performScrollTo().performClick(); snap("x")
        assertTrue(runBlocking { repo.dayFlow().first() }!!.trained); assertEquals(1, runBlocking { repo.setsToday() }.size)
    }) { WorkoutScreen(idx) {} } }
    @Test fun checklistDark() { seed(); val idx = runBlocking { repo.resolvedToday().index }; show("sesion_noche", dark = true) { WorkoutScreen(idx) {} } }
    @Test fun guided() { seed(); val idx = runBlocking { repo.resolvedToday().index }; show("guia", act = {
        rule.onNodeWithText("Ver lista").performScrollTo().performClick(); snap("x"); rule.onNodeWithText("Prefiero que me guíes paso a paso").performScrollTo().performClick(); snap("guia_paso")
    }) { WorkoutScreen(idx) {} } }
    @Test fun friends() { seed(); show("equipo") { TeamScreen(rememberNavController()) {} } }
    /** Tus otras rutinas: se eligen en Inicio con un toque y se ven en Entrenar. */
    @Test fun secondOptions() {
        seed(); val wd = today.dayOfWeek.value
        runBlocking { repo.ask("hazme una rutina de calistenia para el ${com.forja.app.domain.Coaching.dayName(wd)}", Personality.ZEN); assertTrue(repo.ask("guárdala", Personality.ZEN).saved) }
        show("segunda_inicio", act = {
            rule.onNodeWithText("Calistenia").performScrollTo().performClick(); snap("segunda_elegida"); assertEquals(com.forja.app.domain.ai.Way.CALI, runBlocking { repo.planBToday.first() }!!.second)
            rule.onNodeWithText("Cambiar lo de hoy").performScrollTo().performClick(); snap("segunda_hoja"); rule.onNodeWithText("Volver a tu plan").performClick(); snap("segunda_vuelta"); assertNull(runBlocking { repo.planBToday.first() })
            rule.onNodeWithContentDescription("Entrenar").performClick(); snap("x"); rule.onNodeWithText("Armar otra con Pudo").performScrollTo(); snap("segunda_entrenar")
            rule.onAllNodesWithText("en calistenia", substring = true).onFirst().performScrollTo().performClick(); snap("segunda_ver")
            rule.onNodeWithText("Ajustarla con Pudo").performScrollTo().performClick(); snap("segunda_chat"); rule.onNodeWithText("¿Qué le cambiamos?", substring = true).assertExists()
            rule.onNodeWithContentDescription("Inicio").performClick(); snap("x"); rule.onNodeWithContentDescription("Coach").performClick(); snap("segunda_sigue"); rule.onNodeWithText("¿Qué le cambiamos?", substring = true).assertExists()
        }) { MainTabs(rememberNavController()) }
    }
    @Test fun tabs() { seed(); show("pestanas") { MainTabs(rememberNavController()) } }
    @Test fun exercise() { show("ejercicio") { ExerciseDetailScreen("squat") {} } }

    // ───────── Plan B del día ─────────

    @Test fun planBRules() = runBlocking {
        val d0 = LocalDate.of(2026, 12, 26)
        // Días: 26 tren superior (0), 27 libre, 28 cuerpo completo (1), 29 básquetbol (fijo), 30 tren inferior (2), 31 libre
        val week = mapOf(d0 to PlanBRules.Slot(0, false, false), d0.plusDays(1) to PlanBRules.Slot(-1, true, false), d0.plusDays(2) to PlanBRules.Slot(1, false, false),
            d0.plusDays(3) to PlanBRules.Slot(-1, false, true), d0.plusDays(4) to PlanBRules.Slot(2, false, false), d0.plusDays(5) to PlanBRules.Slot(-1, true, false))
        val look = { d: LocalDate -> week[d] ?: PlanBRules.Slot(-1, true, false) }
        assertEquals(mapOf(d0.plusDays(1) to 5), PlanBRules.reschedule(5, d0.plusDays(1), true, look))
        assertEquals(mapOf(d0 to 5, d0.plusDays(1) to 0), PlanBRules.reschedule(5, d0, true, look))
        // Correr todo desde el 28: el básquetbol no se mueve y la cadena termina en el 31, que está libre.
        assertEquals(mapOf(d0.plusDays(2) to 5, d0.plusDays(4) to 1, d0.plusDays(5) to 2), PlanBRules.reschedule(5, d0.plusDays(2), true, look))
        // Cambiar solo el 28: lo que había pasa al próximo libre.
        assertEquals(mapOf(d0.plusDays(2) to 5, d0.plusDays(5) to 1), PlanBRules.reschedule(5, d0.plusDays(2), false, look))

        val plan = LocalRoutineEngine().generate(profile)
        val gymDay = plan.days.firstOrNull { it.sport == null && it.main.any { e -> ExerciseLibrary.get(e.exerciseId)!!.equipment == Equipment.GYM } } ?: plan.days.first { it.sport == null }
        val bare = PlanBRules.homeDay(gymDay, profile, emptyList(), emptyList(), 25)
        assertTrue(bare.main.isNotEmpty() && bare.main.size <= 5)
        (bare.warmup + bare.main + bare.cooldown).forEach { pe -> val ex = ExerciseLibrary.get(pe.exerciseId)!!; assertEquals(pe.exerciseId, Equipment.NONE, ex.equipment); assertFalse(pe.exerciseId, ex.id == "chair_dips" || ex.id == "bulgarian_split") }
        assertTrue(bare.main.all { it.sets <= 3 }); assertEquals(25, bare.estimatedMinutes)
        assertEquals(bare.main.map { it.exerciseId }.distinct().size, bare.main.size)
        val short = PlanBRules.homeDay(gymDay, profile, emptyList(), emptyList(), 15); assertTrue(short.main.size <= 4 && short.main.all { it.sets <= 2 })
        val long = PlanBRules.homeDay(gymDay, profile, emptyList(), emptyList(), 40); assertTrue(long.main.size >= bare.main.size)
        val kit = listOf(GearItem(Gear.DUMBBELLS, 8f), GearItem(Gear.BAND), GearItem(Gear.CHAIR))
        val loaded = PlanBRules.homeDay(gymDay, profile, emptyList(), kit, 40)
        assertTrue(loaded.main.any { ExerciseLibrary.get(it.exerciseId)!!.equipment != Equipment.NONE })
        assertTrue(loaded.main.none { ExerciseLibrary.get(it.exerciseId)!!.equipment == Equipment.GYM })
        assertTrue(loaded.main.any { "8 kg" in it.note } || loaded.main.none { ExerciseLibrary.get(it.exerciseId)!!.equipment == Equipment.DUMBBELLS })
        // Con la rodilla lesionada, nada de lo que se haga en casa choca con la lesión.
        val knee = listOf(Injury(groups = listOf("rodilla"), names = listOf("Rodilla"), level = 1))
        PlanBRules.homeDay(DayResolver.adjust(gymDay, emptyList(), knee, profile), profile, knee, kit, 40).main.forEach { assertNull(it.exerciseId, InjuryRules.conflicts(ExerciseLibrary.get(it.exerciseId)!!, knee)) }
        plan.days.filter { it.sport == null }.forEach { d -> listOf(emptyList(), kit).forEach { g -> assertTrue(d.title, PlanBRules.homeDay(d, profile, emptyList(), g, 25).main.isNotEmpty()) } }

        assertEquals(Outing.entries.toList(), PlanBRules.outings(profile, emptyList()))
        assertFalse(Outing.JOG in PlanBRules.outings(profile.copy(conditions = setOf(Condition.KNEE)), emptyList()))
        listOf(15, 30, 90).forEach { m -> assertEquals(m, PlanBRules.stretches(OutingPlan(Outing.JOG, m)).sumOf { it.minutes }) }
        assertEquals(15, PlanBRules.clampMinutes(7)); assertEquals(45, PlanBRules.clampMinutes(47)); assertEquals(90, PlanBRules.clampMinutes(200))
        assertEquals(listOf(Gear.DUMBBELLS, Gear.BAND, Gear.MAT), mergeGear(listOf(GearItem(Gear.DUMBBELLS, 4f), GearItem(Gear.MAT)), listOf(GearItem(Gear.DUMBBELLS, 8f), GearItem(Gear.BAND))).map { it.gear })
        assertEquals(8f, mergeGear(listOf(GearItem(Gear.DUMBBELLS, 4f)), listOf(GearItem(Gear.DUMBBELLS, 8f))).single().kg)
        assertEquals(GearItem(Gear.OTHER, 0f, "Barra"), GearSpot("other", "Barra", 3f).item); assertEquals(Gear.DUMBBELLS, GearSpot("dumbbells", "Mancuernas", 6f).item.gear)
    }

    @Test fun planBMove() = runBlocking {
        seed()
        val t = today.toEpochDay(); val idx = repo.resolvedToday().index
        assertTrue(idx >= 0)
        val days = repo.moveDays(); assertEquals(5, days.size)
        val target = days.first { !it.fixed }.date
        val before = repo.backupDao.day(target.toEpochDay())
        repo.moveTodayTo(target, idx, shiftAll = true, reason = "Trabajo")
        val e = repo.backupDao.day(t)!!
        assertTrue(e.swappedRest); assertTrue(StreakRules.trainOk(e, today, repo.profile.first().activeDays))
        val moved = repo.backupDao.day(target.toEpochDay())!!; assertTrue(moved.swappedTraining); assertEquals(idx, moved.routineOverride)
        assertEquals(PlanB.MOVE, repo.planBToday.first()!!.kind); assertEquals("Trabajo", repo.planBToday.first()!!.reason)
        repo.undoPlanB()
        assertFalse(repo.backupDao.day(t)!!.swappedRest); assertNull(repo.planBToday.first())
        val back = repo.backupDao.day(target.toEpochDay())
        assertEquals(before?.swappedTraining ?: false, back?.swappedTraining ?: false); assertEquals(before?.routineOverride ?: -1, back?.routineOverride ?: -1)
        assertEquals(idx, repo.resolvedToday().index)
        // En casa: el entrenamiento usa la versión de casa y el plan queda igual.
        val home = PlanBRules.homeDay(repo.resolvedToday().day!!, repo.profile.first(), emptyList(), emptyList(), 15)
        repo.useHomeDay(idx, home, false); assertEquals(home, repo.planBToday.first()!!.home)
        assertTrue(repo.todayInfo().title.contains("en casa"))
        repo.undoPlanB(); repo.useOuting(idx, OutingPlan(Outing.WALK, 40)); assertEquals(40, repo.planBToday.first()!!.outing!!.minutes)
        repo.undoPlanB(); assertNull(repo.planBToday.first())
    }

    @Test fun planBSheet() { seed(); show("planb_inicio", act = {
        rule.onNodeWithText("Cambiar lo de hoy").performScrollTo().performClick(); snap("planb_hoja")
        rule.onNodeWithText("Hoy no puedo").assertExists(); rule.onNodeWithText("No puedo ir al gimnasio").assertExists(); rule.onNodeWithText("Prefiero salir").assertExists()
    }) { HomeScreen(rememberNavController()) {} } }

    @Config(qualifiers = "w390dp-h844dp-xhdpi") @Test fun planBMoveScreen() { seed(); var done = false; show("planb_mover", act = {
        rule.onNodeWithText("Cansancio").performClick(); snap("x")
        snap("planb_mover2")
        rule.onNode(hasText("Mover al", substring = true)).performClick(); snap("x"); assertTrue(done)
        assertEquals("Cansancio", runBlocking { repo.planBToday.first()!!.reason })
    }) { MoveScreen(onDone = { done = true }) {} } }

    @Config(qualifiers = "w390dp-h1100dp-xhdpi") @Test fun planBHome() { seed(); var done = false; show("planb_casa", act = {
        rule.onNodeWithText("40 min").performClick(); snap("planb_casa_40")
        rule.onNodeWithText("Con lo que tengo").performClick(); snap("planb_casa_con_vacio")
        rule.onNodeWithContentDescription("Elegir de la lista").performClick(); snap("planb_lista")
        rule.onAllNodesWithText("Agregar")[0].performClick(); rule.onAllNodesWithText("Agregar")[0].performClick(); snap("x")
        rule.onNodeWithText("Guardar").performScrollTo().performClick(); snap("planb_casa_con")
        rule.onNodeWithText("Usar esta rutina hoy").performClick(); snap("x"); assertTrue(done)
        assertTrue(runBlocking { repo.planBToday.first()!!.withGear })
    }) { HomeTrainScreen(onDone = { done = true }, onPhoto = {}) {} } }

    @Config(qualifiers = "w390dp-h844dp-xhdpi") @Test fun planBHomeDark() { seed(); show("planb_casa_noche", dark = true) { HomeTrainScreen(onDone = {}, onPhoto = {}) {} } }

    @Config(qualifiers = "w390dp-h844dp-xhdpi") @Test fun planBOuting() { seed(); var done = false; show("planb_salir", act = {
        rule.onNodeWithText("Caminata").performClick(); rule.onNodeWithContentDescription("Más minutos").performClick(); snap("planb_salir2")
        rule.onNodeWithText("Hacer esto hoy").performClick(); snap("x"); assertTrue(done)
        assertEquals(Outing.WALK, runBlocking { repo.planBToday.first()!!.outing!!.kind })
    }) { OutingScreen(onDone = { done = true }) {} } }

    @Config(qualifiers = "w390dp-h844dp-xhdpi") @Test fun planBCamera() {
        seed(); val lens = FakeLens(plate()); val make = Lenses.make; val real = GearAi.transport; var sent = ""; var closed = false
        Lenses.make = { lens }; Lenses.needsPermission = false
        GearAi.transport = { sent = it; 200 to "{\"items\":[{\"kind\":\"dumbbells\",\"name\":\"Mancuernas\",\"kg\":8,\"x\":0.2,\"y\":0.45},{\"kind\":\"chair\",\"name\":\"Silla\",\"kg\":0,\"x\":0.6,\"y\":0.3},{\"kind\":\"band\",\"name\":\"Banda\",\"kg\":0,\"x\":0.5,\"y\":0.6},{\"kind\":\"backpack\",\"name\":\"Mochila\",\"kg\":0,\"x\":0.2,\"y\":0.2}],\"left\":5}" }
        try { show("planb_foto", act = {
            rule.onNodeWithContentDescription("Sacar la foto").performClick(); snap("planb_foto_lista")
            rule.onNodeWithText("¿Está bien?").assertExists(); assertTrue("\"image\"" in sent)
            rule.onNodeWithContentDescription("Más peso").performClick(); rule.onAllNodesWithText("Quitar")[3].performScrollTo().performClick(); snap("planb_foto_editada")
            rule.onNodeWithText("Guardar y armar rutina").performScrollTo().performClick(); snap("x"); assertTrue(closed)
            val g = runBlocking { repo.gear.first() }
            assertEquals(listOf(Gear.DUMBBELLS, Gear.CHAIR, Gear.BAND), g.map { it.gear }); assertEquals(9f, g.first().kg)
        }) { GearCameraScreen { closed = true } } } finally { Lenses.make = make; Lenses.needsPermission = true; GearAi.transport = real }
    }

    @Test fun planBHomeAfter() { seed(); runBlocking {
        val idx = repo.resolvedToday().index
        repo.useHomeDay(idx, PlanBRules.homeDay(repo.resolvedToday().day!!, repo.profile.first(), emptyList(), listOf(GearItem(Gear.DUMBBELLS, 8f)), 25), true)
    }; show("planb_inicio_casa", act = { rule.onNodeWithText("Deshacer el cambio").performScrollTo().assertExists() }) { HomeScreen(rememberNavController()) {} } }

    @Test fun planBMovedAfter() { seed(); runBlocking {
        val idx = repo.resolvedToday().index; repo.moveTodayTo(repo.moveDays().first { !it.fixed }.date, idx, true, "")
    }; show("planb_inicio_movida", act = { rule.onNodeWithText("Hoy descansas").assertExists(); rule.onNodeWithText("Deshacer el cambio").performScrollTo().performClick(); snap("planb_inicio_deshecha") }) { HomeScreen(rememberNavController()) {} } }

    @Test fun surveyAnswers() { seed(); runBlocking {
        repo.logSession(SessionType.CARDIO, "Trote", 30, 6, "")
        repo.answerSurvey(repo.survey.value!!, "Bien", 2, "Me costó la subida", "Rodilla")
        assertNull(repo.survey.value)
        val s = repo.sessionsBetween(today, today).single { it.title == "Trote" }
        assertEquals(9, s.effort); assertEquals("Bien,Con molestias", s.feel); assertEquals("Me costó la subida", s.notes)
        assertTrue(repo.activeInjuries.first().any { "rodilla" in it.groups })
        repo.logSession(SessionType.CARDIO, "Bici", 20, 6, "", today.minusDays(1)); assertNull(repo.survey.value)
    } }

    @Config(qualifiers = "w390dp-h844dp-xhdpi") @Test fun survey() { seed(); runBlocking { repo.logSession(SessionType.ROUTINE, "Tren inferior", 43, 7, "") }
        show("encuesta", act = {
            rule.onNodeWithText("Me costó").performClick(); rule.onNodeWithText("Me dolió algo").performScrollTo().performClick(); rule.onNodeWithText("Rodilla").performScrollTo().performClick(); snap("encuesta_dolor")
            rule.onNodeWithText("Guardar").performScrollTo().performClick(); snap("encuesta_cerrada"); assertNull(repo.survey.value)
        }) { SurveyHost { HomeScreen(rememberNavController()) {} } } }

    // ───────── Animaciones y máquinas ─────────

    @Test fun everyExerciseHasDrawing() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val files = ctx.assets.list("anim")!!.toSet()
        val missing = ExerciseLibrary.everything.filter { "${it.id}_0.webp" !in files }.map { it.id }
        assertEquals(emptyList<String>(), missing)
        assertEquals(ExerciseLibrary.everything.size, ExerciseLibrary.everything.map { it.id }.distinct().size)
    }

    @Test fun fullBodyUsesMachinesFirst() {
        fun gymShare(equipment: Set<Equipment>): Pair<Int, Int> {
            val p = profile.copy(goal = Goal.MUSCLE, trainingDays = listOf(1, 3, 5), sportPlans = emptyList(), equipment = equipment, level = Level.BEGINNER)
            val main = runBlocking { LocalRoutineEngine().generate(p) }.days.filter { it.title.startsWith("Cuerpo completo") }.flatMap { it.main }
            val strength = main.map { ExerciseLibrary.get(it.exerciseId)!! }.filter { it.pattern !in listOf(Pattern.CORE, Pattern.CALF) }
            return strength.count { it.equipment == Equipment.GYM || it.equipment == Equipment.DUMBBELLS } to strength.size
        }
        val (gym, total) = gymShare(setOf(Equipment.GYM))
        assertEquals(total, gym); assertTrue(total > 0)
        assertEquals(0, gymShare(setOf(Equipment.NONE)).first)
    }

    @Test fun machinesScreens() {
        show("ejercicio_maquina") { ExerciseDetailScreen("leg_extension") {} }
    }

    @Test fun catalog() {
        assertTrue(ExerciseLibrary.everything.size > 700)
        val lost = ExerciseLibrary.everything.filter { ExerciseCatalog.category(it.id) !in ExerciseCatalog.categories }.map { it.id }
        assertEquals(emptyList<String>(), lost)
        assertEquals("Sentadillas", ExerciseCatalog.category("squat"))
    }

    @Test fun swapTodayAndAlways() = runBlocking {
        seed()
        val idx = repo.resolvedToday().index
        val day = repo.activeRoutine.first()!!.days[idx]
        val pe = day.main.first()
        val alts = repo.alternatives(pe.exerciseId, day.main.map { it.exerciseId }.toSet())
        assertTrue(alts.size >= 2)
        repo.swapForToday(idx, pe.exerciseId, alts[0].id)
        assertEquals(idx to mapOf(pe.exerciseId to alts[0].id), repo.daySwaps.first())
        assertEquals(pe.exerciseId, repo.activeRoutine.first()!!.days[idx].main.first().exerciseId)
        assertTrue(repo.swapAlways(idx, alts[0].id, alts[1].id))
        assertEquals(alts[1].id, repo.activeRoutine.first()!!.days[idx].main.first().exerciseId)
        assertTrue(repo.daySwaps.first().second.isEmpty())
    }

    @Test fun libraryFamilies() { seed(); show("biblioteca", act = {
        rule.onNodeWithText("Sentadillas").performClick(); snap("biblioteca_sentadillas")
    }) { ExercisesScreen(rememberNavController()) {} } }

    @Test fun swapOptions() { seed(); show("cambiar_opciones") { androidx.compose.foundation.layout.Column(Modifier.padding(16.dp)) { SwapPicker(ExerciseLibrary.get("leg_extension")!!, emptySet(), true, true) { _, _ -> } } } }

    @Test fun swapSwipe() { seed(); runBlocking { repo.settings.setSwipeSwap(true) }
        show("cambiar_deslizar") { androidx.compose.foundation.layout.Column(Modifier.padding(16.dp)) { SwapPicker(ExerciseLibrary.get("chest_press")!!, emptySet(), true, true) { _, _ -> } } }
        runBlocking { repo.settings.setSwipeSwap(false) } }
}
