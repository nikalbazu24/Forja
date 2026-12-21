package com.forja.app.domain

import com.forja.app.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ForjaContextIntegrationTest {
    private val p = Profile(name = "Prueba", age = 30, healthScreeningConfirmed = true,
        medicationStatus = MedicationStatus.NONE, trainingDays = listOf(1, 3, 5), minutesPerSession = 40)

    @Test fun sportsReplaceGymAndMultipleSportsMayShareDay() = runBlocking {
        val profile = p.copy(sportPlans = listOf(SportPlan(Sport.FOOTBALL, listOf(1), 60), SportPlan(Sport.SWIMMING, listOf(1), 30)))
        val plan = LocalRoutineEngine().generate(profile)
        assertEquals(listOf(3, 5), plan.days.filter { it.sport == null }.map { it.weekday })
        assertEquals(2, plan.days.count { it.weekday == 1 && it.sport != null })
        assertTrue(RoutineValidator.errors(plan, profile).isEmpty())
        assertTrue(RoutineValidator.errors(plan.copy(days = plan.days.drop(1)), profile).contains("SPORT_SCHEDULE"))
    }

    @Test fun sportOnlyDoesNotInventGymDays() = runBlocking {
        val profile = p.copy(trainingDays = emptyList(), sportPlans = listOf(SportPlan(Sport.CYCLING, listOf(2, 4))))
        val plan = LocalRoutineEngine().generate(profile)
        assertEquals(2, plan.days.size)
        assertTrue(plan.days.all { it.sport != null && it.main.isEmpty() })
        assertTrue(RoutineValidator.errors(plan, profile).isEmpty())
    }

    @Test fun moodCannotIncreaseDoseAndPainTakesPriority() {
        val day = RoutineDay("Prueba", "Fuerza", 1, emptyList(), listOf(PlannedExercise("squat", 2, reps = 10)), emptyList(), 5)
        assertEquals(day.main, MoodRules.apply(day, Adaptation.PLUS).main)
        val painful = DayEntry(1, checkinDone = true, pain = true, mood = 5)
        assertEquals(listOf(Adaptation.REST), MoodRules.options(Adaptation.PLUS, painful))
        assertEquals(Adaptation.REST, MoodRules.resolve(Adaptation.PLUS, painful))
    }

    @Test fun contextAnswersActualScheduleAndSessionData() = runBlocking {
        val ctx = CoachContext(p, 2, todayTitle = "Descanso planificado", todayDetail = "Sesión movida",
            recentSessionCount = 6, recentTrainingDays = 5, recentMinutes = 200, recentRoutineCount = 3, recentSportCount = 2)
        val c = LocalCoach()
        val today = c.replyWithContext("¿Qué toca hoy?", Personality.ZEN, ctx)
        assertTrue(today.contains("Descanso planificado"))
        val progress = c.replyWithContext("¿Cuántas sesiones llevo?", Personality.SCIENTIST, ctx)
        assertTrue(progress.contains("6 sesiones"))
        assertTrue(progress.contains("200 minutos"))
        assertEquals(CoachTopic.SPORT, LocalCoach.contextualTopic("¿Qué deportes tengo?"))
        assertEquals(CoachTopic.SPORT, LocalCoach.contextualTopic("¿Y eso?", CoachTopic.SPORT))
        assertEquals(null, LocalCoach.contextualTopic("¿Y eso?"))
        assertTrue(c.replyWithContext("Me duele el pecho", Personality.ZEN, ctx.copy(topic = CoachTopic.TODAY)).contains("urgente"))
    }
}
