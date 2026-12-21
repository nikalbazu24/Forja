package com.forja.app.domain

import com.forja.app.data.DayEntry
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.Profile
import com.forja.app.data.RoutinePlan
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Snapshot built from local data; never transmit it to a network by default. */
data class CoachContext(
    val profile: Profile,
    val streak: Int,
    val activePlan: RoutinePlan? = null,
    val checkin: DayEntry? = null,
    val recentRoutineCount: Int = 0,
    val topic: CoachTopic? = null,
    val todayTitle: String = "",
    val todayDetail: String = "",
    val recentSessionCount: Int = recentRoutineCount,
    val recentSportCount: Int = 0,
    val recentMinutes: Int = 0,
    val recentTrainingDays: Int = 0,
    val previousTopic: CoachTopic? = null
)

@Serializable
enum class CoachStatus { MESSAGE, NEEDS_INFORMATION, SAFETY_ALERT, ROUTINE_PROPOSAL }

@Serializable
data class CoachEnvelope(
    val schemaVersion: Int,
    val status: CoachStatus,
    val message: String,
    val missingFields: List<String> = emptyList(),
    val routine: RoutinePlan? = null
)

/** Strict boundary for future on-device model output, separate from Room JSON. */
object CoachContract {
    private val json = Json { ignoreUnknownKeys = false; isLenient = false; encodeDefaults = true }
    const val MAX_JSON_CHARS = 32_768

    fun decode(raw: String, profile: Profile, checkin: DayEntry? = null): CoachEnvelope? {
        if (raw.length > MAX_JSON_CHARS) return null
        val answer = runCatching { json.decodeFromString(CoachEnvelope.serializer(), raw) }.getOrNull() ?: return null
        if (answer.schemaVersion != 1 || answer.message.isBlank() || answer.message.length > 2000) return null
        if (answer.missingFields.size > 15 ||
            answer.missingFields.any { it !in allowedFields }) return null
        if (answer.status == CoachStatus.ROUTINE_PROPOSAL) {
            val plan = answer.routine ?: return null
            if (answer.missingFields.isNotEmpty() || plan.week != 1 ||
                SafetyEngine.assessCheckin(checkin).level != SafetyLevel.NONE ||
                RoutineValidator.errors(plan, profile).isNotEmpty()) return null
        } else if (answer.routine != null) return null
        if ((answer.status == CoachStatus.NEEDS_INFORMATION) != answer.missingFields.isNotEmpty()) return null
        return answer
    }

    private val allowedFields = setOf(
        "age", "goal", "level", "activity", "conditions", "injuries", "medications",
        "sleep", "availability", "sessionMinutes", "equipment", "professionalRestrictions"
    )
}

/**
 * A proposal is just a draft: validation is necessary, but not medical clearance.
 * The catalog and profile, not generated text, are the source of truth.
 */
object RoutineValidator {
    fun profileScheduleErrors(profile: Profile): List<String> {
        val result = mutableListOf<String>()
        if (profile.trainingDays.any { it !in 1..7 } || profile.trainingDays.distinct().size != profile.trainingDays.size ||
            profile.gymDays.size > 6 || profile.activeDays.isEmpty() || profile.minutesPerSession !in 15..180) result += "SCHEDULE"
        if (profile.sportPlans.map { it.sport }.distinct().size != profile.sportPlans.size ||
            profile.sportPlans.any { it.days.isEmpty() || it.days.distinct().size != it.days.size || it.days.any { d -> d !in 1..7 } || it.minutes !in 15..180 }) result += "SPORT_SCHEDULE"
        return result
    }

    fun errors(plan: RoutinePlan, profile: Profile): List<String> {
        val result = mutableListOf<String>()
        if (SafetyEngine.assessProfile(profile).level != SafetyLevel.NONE) result += "PROFILE_REVIEW"
        if (plan.name.isBlank() || plan.name.length > 100 || plan.goal != profile.goal ||
            plan.notes.size > 20 || plan.notes.any { it.length > 500 }) result += "PLAN_METADATA"
        result += profileScheduleErrors(profile)
        if (plan.summary.length > 1500) result += "SUMMARY"
        val gyms = plan.days.filter { it.sport == null }
        if (gyms.map { it.weekday }.sorted() != profile.gymDays) result += "SCHEDULE"
        val expectedSports = profile.sportPlans.flatMap { sp -> sp.days.map { Triple(it, sp.sport, sp.minutes) } }.toSet()
        val sportDays = plan.days.filter { it.sport != null }
        val actualSports = sportDays.map { Triple(it.weekday, it.sport, it.estimatedMinutes) }
        if (actualSports.size != expectedSports.size || actualSports.toSet() != expectedSports) result += "SPORT_SCHEDULE"
        if (plan.days.isEmpty() || sportDays.any { it.main.isNotEmpty() || it.warmup.isNotEmpty() || it.cooldown.isNotEmpty() }) result += "DAY_COUNT"
        gyms.forEach { result += dayErrors(it, profile) }
        return result.distinct()
    }

    fun dayErrors(day: com.forja.app.data.RoutineDay, profile: Profile): List<String> {
        val result = mutableListOf<String>()
        val catalog = ExerciseLibrary.available(profile).associateBy { it.id }
        run {
            if (day.title.isBlank() || day.title.length > 100 || day.focus.length > 150 || day.why.length > 1000 ||
                day.main.isEmpty() || day.main.size > 10 || day.warmup.size > 5 || day.cooldown.size > 5) {
                result += "DAY_STRUCTURE"
            }
            if (day.estimatedMinutes !in 1..(profile.minutesPerSession.coerceIn(5, 180) + 5)) result += "DURATION"
            val exercises = day.warmup + day.main + day.cooldown
            if (day.main.map { it.exerciseId }.distinct().size != day.main.size) result += "DUPLICATE_EXERCISE"
            for (item in exercises) {
                val exercise = catalog[item.exerciseId]
                if (exercise == null || exercise.difficulty > profile.level.rank + 1) result += "EXERCISE_NOT_ALLOWED"
                if (item.sets !in 1..5 || item.restSeconds !in 0..300 ||
                    item.reps !in 0..30 || item.seconds !in 0..3600 ||
                    (item.reps > 0) == (item.seconds > 0)) result += "DOSE"
                if (exercise != null) {
                    val timed = exercise.timed || exercise.kind == com.forja.app.data.ExKind.CARDIO
                    if (timed != (item.seconds > 0)) result += "DOSE_TYPE"
                }
                if (item.note.length > 200 || item.reason.length > 500) result += "NOTE_LENGTH"
            }
            // Recalculate a conservative time estimate; do not trust a model's claim.
            val totalSeconds = exercises.sumOf {
                val work = if (it.seconds > 0) it.seconds else it.reps * 3 + 5
                it.sets.coerceIn(0, 5) * (work.coerceIn(0, 3600) * (if (it.note.contains("lado")) 2 else 1) + it.restSeconds.coerceIn(0, 300)) + 30
            }
            if (totalSeconds > (profile.minutesPerSession.coerceIn(5, 180) + 5) * 60) result += "TIME_BUDGET"
        }
        return result.distinct()
    }
}
