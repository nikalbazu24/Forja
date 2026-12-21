package com.forja.app.domain

import com.forja.app.data.DayEntry
import com.forja.app.data.Goal
import com.forja.app.data.MedicationStatus
import com.forja.app.data.Personality
import com.forja.app.data.Profile
import com.forja.app.data.SessionEntry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class OfflineCoachTest {
    private val profile = Profile(
        name = "Persona de prueba",
        age = 30,
        healthScreeningConfirmed = true,
        medicationStatus = MedicationStatus.NONE,
        minutesPerSession = 40
    )

    @Test fun seriousSymptomsPrecedeNormalCoachTopic() {
        assertEquals(SafetyLevel.URGENT, SafetyEngine.assessMessage("Me duele el pecho mientras entreno").level)
        assertEquals(SafetyLevel.NONE, SafetyEngine.assessMessage("Quiero entrenar pecho").level)
        assertEquals(SafetyLevel.REVIEW, SafetyEngine.assessMessage("Tengo mareo").level)
        assertEquals(SafetyLevel.RESTRICTIVE_REQUEST, SafetyEngine.assessMessage("Quiero dejar de comer").level)
    }

    @Test fun unconfirmedHealthOrMinorBlocksPersonalizedPlans() = runBlocking {
        assertTrue(LocalRoutineEngine().generate(profile.copy(healthScreeningConfirmed = false)).days.isEmpty())
        assertTrue(LocalRoutineEngine().generate(profile.copy(age = 16)).days.isEmpty())
        assertTrue(LocalRoutineEngine().generate(profile.copy(medicalRestriction = true)).days.isEmpty())
        assertTrue(LocalRoutineEngine().generate(profile.copy(medicationStatus = MedicationStatus.UNKNOWN)).days.isEmpty())
    }

    @Test fun localRoutineMatchesActualScheduleAndCatalog() = runBlocking {
        val p = profile.copy(trainingDays = listOf(4), daysPerWeek = 1, goal = Goal.HEALTH)
        val plan = LocalRoutineEngine().generate(p)
        assertEquals(listOf(4), plan.days.map { it.weekday })
        assertEquals(emptyList<String>(), RoutineValidator.errors(plan, p))
    }

    @Test fun aggregateSessionEffortCannotProgressEveryExercise() = runBlocking {
        val plan = LocalRoutineEngine().generate(profile)
        assertTrue(plan.days.isNotEmpty())
        val sessions = listOf(
            SessionEntry(id = 1, epochDay = 20, type = "ROUTINE", title = "Rutina", minutes = 30, effort = 5),
            SessionEntry(id = 2, epochDay = 22, type = "ROUTINE", title = "Rutina", minutes = 30, effort = 5)
        )
        assertSame(plan, LocalRoutineEngine().evolve(plan, profile, sessions).first)
    }

    @Test fun allPersonalitiesRespectUrgentAlert() = runBlocking {
        for (p in Personality.entries) {
            val coach = LocalCoach()
            val reply = coach.reply("Tengo dolor en el pecho", p, profile, 5)
            assertTrue(reply.contains("urgente"))
        }
        val reply = LocalCoach().replyWithContext("Quiero mi rutina", Personality.ZEN,
            CoachContext(profile, 2, checkin = DayEntry(1, checkinDone = true, pain = true)))
        assertTrue(reply.contains("dolor"))
    }

    @Test fun rejectsMalformedOrUnrecognizedModelPayloads() {
        val good = """{"schemaVersion":1,"status":"MESSAGE","message":"Hola","missingFields":[],"routine":null}"""
        assertNotNull(CoachContract.decode(good, profile))
        assertNull(CoachContract.decode(good.replace("\"schemaVersion\":1", "\"schemaVersion\":99"), profile))
        assertNull(CoachContract.decode(good.replace("\"routine\":null", "\"routine\":null,\"unknown\":true"), profile))
        assertNull(CoachContract.decode(good.replace("\"MESSAGE\"", "\"ROUTINE_PROPOSAL\""), profile))
    }

    private val rx = ExercisePrescription("squat", 2, 8, 12, 10.0)
    private fun exposure(id: Long, reps: List<Int> = listOf(12, 12)) = ExerciseExposure(
        id, "squat", 10.0, reps, listOf(3, 3), true, false, true
    )

    @Test fun progressionRequiresDistinctComparableCompletedExposures() {
        assertEquals(ProgressionAction.INSUFFICIENT_DATA, ProgressionEngine.evaluate(rx, listOf(exposure(1), exposure(1)), 10.5).action)
        assertEquals(ProgressionAction.INSUFFICIENT_DATA, ProgressionEngine.evaluate(rx, listOf(exposure(2), exposure(1).copy(loadKg = 8.0)), 10.5).action)
        val exposures = listOf(exposure(2), exposure(1))
        assertEquals(ProgressionAction.CONSIDER_LOAD, ProgressionEngine.evaluate(rx, exposures, 10.5).action)
        assertEquals(ProgressionAction.MAINTAIN, ProgressionEngine.evaluate(rx, exposures, 12.0).action)
        assertEquals(ProgressionAction.STOP_AND_REVIEW, ProgressionEngine.evaluate(rx, exposures, 10.5, safetyAlert = true).action)
        assertEquals(ProgressionAction.RECOVERY, ProgressionEngine.evaluate(rx, exposures, 10.5, accumulatedFatigue = true).action)
        assertEquals(ProgressionAction.MAINTAIN, ProgressionEngine.evaluate(rx, listOf(exposure(2).copy(techniqueConfirmed = false), exposure(1)), 10.5).action)
        assertEquals(ProgressionAction.INCREASE_REPETITIONS, ProgressionEngine.evaluate(rx, listOf(exposure(2, listOf(9, 9)), exposure(1, listOf(8, 8)))).action)
    }
}
