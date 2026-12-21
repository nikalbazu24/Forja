package com.forja.app.domain

/** The model can select only one of these routes, never operational actions or advice. */
enum class CoachTopic {
    ROUTINE, PROGRESS, RECOVERY, NUTRITION, MOTIVATION, STREAK,
    TECHNIQUE, SCHEDULE, RESTART, GREETING, SAFETY_REVIEW, SAFETY_URGENT,
    RESTRICTIVE, OUT_OF_SCOPE, TODAY, SPORT, ADAPTATION, SOCIAL, WIDGETS;

    companion object {
        fun parse(raw: String?): CoachTopic? = entries.firstOrNull { it.name == raw?.trim() }
    }
}
