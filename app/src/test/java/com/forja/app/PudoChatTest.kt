package com.forja.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.forja.app.data.*
import com.forja.app.ui.screens.Chat
import com.forja.app.ui.screens.ChatState
import com.forja.app.ui.theme.ForjaTheme
import com.forja.app.ui.theme.ThemeMode
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PudoChatTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun find(text: String): SemanticsNodeInteraction {
        rule.waitUntil(15000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
        return rule.onAllNodesWithText(text, substring = true).onLast().performScrollTo()
    }

    @Test fun previewApplyUndo() {
        val repo = ApplicationProvider.getApplicationContext<ForjaApp>().repo
        // La rutina completa de 30 minutos, sin recortes: el caso en que antes no se ofrecía nada.
        val before = runBlocking {
            val p = Profile(name = "Ana", minutesPerSession = 30, equipment = setOf(Equipment.GYM)); repo.settings.saveProfile(p); repo.settings.setWorkout(null)
            repo.routineEngine.generate(p).also { repo.applyPlan(it) }
        }
        fun now() = runBlocking { repo.activeRoutine.first() }
        val chat = ChatState()
        rule.setContent { ForjaTheme(ThemeMode.LIGHT) { CompositionLocalProvider(LocalRepo provides repo) { androidx.compose.material3.Surface(color = com.forja.app.ui.theme.Fx.Bg) { Column(Modifier.fillMaxSize()) { Chat(chat, Personality.ZEN) } } } } }
        fun type(message: String) { rule.onNodeWithContentDescription("Escribe tu pregunta").performTextInput(message); rule.onNodeWithContentDescription("Enviar").performClick() }
        rule.waitForIdle(); captureScreenRoboImage("shots/pudo_inicio.png")
        type("quiero una serie menos"); find("Aplicar a mi rutina"); rule.waitForIdle(); captureScreenRoboImage("shots/pudo_propuesta.png"); assertEquals(before, now())
        val first = chat.messages.last().reply!!.changes.first()
        rule.onAllNodesWithText(first.title).onFirst().performClick(); find("Aplicar a mi rutina").performClick()
        find("Deshacer"); rule.waitForIdle(); captureScreenRoboImage("shots/pudo_aplicado.png"); assertEquals(first.after, now())
        find("Deshacer").performClick(); find("quedó como estaba"); assertEquals(before, now())
        type("cambia un ejercicio"); find("¿Cuál quieres cambiar?"); rule.waitForIdle(); captureScreenRoboImage("shots/pudo_cual.png")
        rule.onAllNodesWithText(chat.messages.last().reply!!.choices.first().label).onFirst().performScrollTo().performClick()
        find("Aplicar a mi rutina"); rule.waitForIdle(); captureScreenRoboImage("shots/pudo_cambio.png"); assertEquals(before, now())
        type("trululu lalala"); find("No te entendí"); rule.waitForIdle(); captureScreenRoboImage("shots/pudo_duda.png")
        type("¿cuánta agua llevo?"); find("No veo agua anotada hoy"); rule.waitForIdle(); captureScreenRoboImage("shots/pudo_agua.png")
        type("¿hay que llegar al fallo?"); find("Evidencia sólida"); rule.waitForIdle(); captureScreenRoboImage("shots/pudo_ciencia.png")
        rule.onAllNodesWithText("Evidencia sólida").onLast().performClick(); find("ACSM"); rule.waitForIdle(); captureScreenRoboImage("shots/pudo_fuentes.png")
        type("revisa mi rutina"); find("Revisé tu rutina"); rule.waitForIdle(); captureScreenRoboImage("shots/pudo_revision.png")
    }

    /** Pides otra rutina, la ajustas hablando y con toques, la guardas y queda para ese día. */
    @Test fun buildTogether() {
        com.forja.app.ui.components.PudoArt.moving = false
        val repo = ApplicationProvider.getApplicationContext<ForjaApp>().repo; val today = java.time.LocalDate.now().dayOfWeek.value; val other = today % 7 + 1
        val plan = runBlocking {
            val p = Profile(name = "Ana", minutesPerSession = 45, trainingDays = listOf(today, other), daysPerWeek = 2, equipment = setOf(Equipment.GYM)); repo.settings.saveProfile(p); repo.settings.setWorkout(null); repo.settings.setPlanB(null); repo.settings.setSeconds(emptyList())
            repo.routineEngine.generate(p).also { repo.applyPlan(it) }
        }
        val name = java.time.DayOfWeek.of(today).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale("es", "CL"))
        val chat = ChatState(); fun draft() = chat.messages.last { it.reply?.draft != null }.reply!!.draft!!
        rule.setContent { ForjaTheme(ThemeMode.LIGHT) { CompositionLocalProvider(LocalRepo provides repo) { androidx.compose.material3.Surface(color = com.forja.app.ui.theme.Fx.Bg) { Column(Modifier.fillMaxSize()) { Chat(chat, Personality.ZEN) } } } } }
        fun type(message: String) { rule.onNodeWithContentDescription("Escribe tu pregunta").performTextInput(message); rule.onNodeWithContentDescription("Enviar").performClick() }
        fun photo(n: String) { repeat(6) { Thread.sleep(80); rule.waitForIdle() }; captureScreenRoboImage("shots/$n.png") }
        rule.waitForIdle(); type("quiero una rutina paralela para el $name, en vez del gym quisiera hacer calistenia")
        runCatching { rule.waitUntil(20000) { chat.messages.lastOrNull()?.reply?.draft != null } }.onFailure { photo("arma_inicio"); throw AssertionError("${chat.typing} " + chat.messages.map { it.text } + chat.failure?.stackTraceToString(), chat.failure ?: it) }; photo("arma_inicio")
        find("Guardar para mis"); photo("arma_guardar")
        val first = draft(); assertEquals(today, first.weekday)
        // Un toque en un ejercicio ofrece cambiarlo ahí mismo.
        val ex = ExerciseLibrary.get(first.day.main.first().exerciseId)!!.name
        rule.onAllNodesWithText(ex).onFirst().performScrollTo().performClick(); find("Cambiar por"); photo("arma_opciones"); rule.onAllNodesWithText("Cambiar por", substring = true).onFirst().performScrollTo().performClick()
        rule.waitUntil(15000) { draft() != first }; photo("arma_cambiado"); assertEquals(first.day.main.size, draft().day.main.size)
        type("más corta"); rule.waitUntil(15000) { rule.onAllNodesWithText("Ahora dura", substring = true).fetchSemanticsNodes().isNotEmpty() }; photo("arma_corta")
        assertEquals(emptyList<Any>(), runBlocking { repo.seconds.first() }); assertEquals(plan, runBlocking { repo.activeRoutine.first() })
        val last = draft(); find("Guardar y hacerla hoy").performClick(); find("lista para hoy"); photo("arma_lista")
        runBlocking {
            val s = repo.seconds.first().single(); assertEquals(last.day, s.day); assertEquals(plan, repo.activeRoutine.first())
            assertEquals(com.forja.app.domain.ai.Way.CALI, repo.planBToday.first()!!.second); assertEquals(s.day.main, repo.planBToday.first()!!.home!!.main)
            repo.undoPlanB(); assertEquals(null, repo.planBToday.first()); assertEquals(1, repo.seconds.first().size)
        }
        // Escrito también se guarda, y ofrece seguir con el otro día.
        type("ármame una rutina en casa para el ${java.time.DayOfWeek.of(other).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale("es", "CL"))}")
        rule.waitUntil(15000) { chat.messages.lastOrNull()?.reply?.draft?.weekday == other }; rule.waitForIdle(); type("me gusta, guárdala"); find("Guardada como otra opción"); photo("arma_guardada")
        assertEquals(2, runBlocking { repo.seconds.first().size })
    }
}
