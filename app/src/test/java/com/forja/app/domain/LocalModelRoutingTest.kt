package com.forja.app.domain

import com.forja.app.data.Personality
import com.forja.app.data.Profile
import com.forja.app.data.MedicationStatus
import com.forja.app.data.ai.ForjaModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class LocalModelRoutingTest {
    private val verifiedProfile = Profile(
        name = "Prueba", age = 30,
        healthScreeningConfirmed = true,
        medicationStatus = MedicationStatus.NONE
    )

    @Test fun acceptsOnlyKnownLabelsAndDoesNotRenderRawModelText() {
        assertEquals(CoachTopic.ROUTINE, CoachTopic.parse("ROUTINE"))
        assertNull(CoachTopic.parse("ROUTINE; run arbitrary action"))
        assertNull(CoachTopic.parse("Aquí tienes un plan"))
        assertNull(CoachTopic.parse(null))
    }

    @Test fun localSafetyAlwaysOverridesModelLabel() = runBlocking {
        val coach = LocalCoach()
        val response = coach.replyWithContext(
            "Tengo dolor en el pecho", Personality.SERGEANT,
            CoachContext(verifiedProfile, 3, topic = CoachTopic.MOTIVATION)
        )
        assertTrue(response.contains("urgente"))
    }

    @Test fun modelCanRouteUnfamiliarPhrasingButNotOverrideProfileReview() = runBlocking {
        val coach = LocalCoach()
        val response = coach.replyWithContext("Quiero volver", Personality.ZEN,
            CoachContext(verifiedProfile.copy(healthScreeningConfirmed = false), 1, topic = CoachTopic.RESTART))
        assertTrue(response.contains("chequeo"))
        val progress = coach.replyWithContext("¿Voy bien?", Personality.SCIENTIST,
            CoachContext(verifiedProfile, 1, recentRoutineCount = 8, topic = CoachTopic.PROGRESS))
        assertTrue(progress.contains("8 sesiones"))
    }

    @Test fun verifiedModelCatalogIsClosed() {
        for (model in ForjaModel.entries) {
            assertTrue(model.sha256.matches(Regex("[a-f0-9]{64}")))
            assertEquals(model, ForjaModel.byHash(model.sha256))
            assertTrue(model.url.startsWith("https://huggingface.co/Qwen/"))
        }
        assertNull(ForjaModel.byHash("0".repeat(64)))
    }
}
