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
}
