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
import com.forja.app.domain.ai.CoachModel
import com.forja.app.ui.screens.Chat
import com.forja.app.ui.screens.ChatState
import com.forja.app.ui.theme.ForjaTheme
import com.forja.app.ui.theme.ThemeMode
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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

    @Test fun previewApplyUndo() {
        val repo = ApplicationProvider.getApplicationContext<ForjaApp>().repo
        val before = runBlocking {
            val p = Profile(minutesPerSession = 90)
            repo.settings.saveProfile(p)
            repo.settings.setWorkout(null)
            val plan = repo.routineEngine.generate(p.copy(minutesPerSession = 40))
            repo.applyPlan(plan)
            plan
        }
        val chat = ChatState()
        val fake = CoachModel { prompt, _, _ -> prompt.substringAfterLast("Ejemplo: ") }
        rule.setContent {
            ForjaTheme(ThemeMode.LIGHT) {
                CompositionLocalProvider(LocalRepo provides repo) {
                    Column(Modifier.fillMaxSize()) { Chat(chat, Personality.ZEN, fake) }
                }
            }
        }
        fun find(text: String): SemanticsNodeInteraction {
            rule.waitUntil(10000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
            return rule.onNodeWithText(text).performScrollTo()
        }
        find("Quiero una serie menos").performClick()
        find("Aplicar cambio")
        assertEquals(before, runBlocking { repo.activeRoutine.first() })
        rule.waitForIdle()
        captureScreenRoboImage("shots/pudo_propuesta.png")
        find("Aplicar cambio").performClick()
        find("Deshacer cambio")
        assertNotEquals(before, runBlocking { repo.activeRoutine.first() })
        find("Deshacer cambio").performClick()
        find("Listo, restauré tu rutina anterior.")
        assertEquals(before, runBlocking { repo.activeRoutine.first() })
        fun type(message: String) {
            rule.onNodeWithContentDescription("Escribe tu pregunta").performTextInput(message)
            rule.onNodeWithContentDescription("Enviar").performClick()
        }
        type("Quiero una serie menos")
        find("Dejar como está").performClick()
        find("De acuerdo, tu rutina sigue igual.")
        assertEquals(before, runBlocking { repo.activeRoutine.first() })
    }
}
