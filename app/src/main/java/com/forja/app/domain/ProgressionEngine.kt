package com.forja.app.domain

/**
 * Pure per-exercise progression policy. The app must supply comparable,
 * verified logs from the same exercise, variation and prescription.
 * No session-wide effort score or language model output substitutes for logs.
 */
enum class ProgressionAction {
    MAINTAIN, INCREASE_REPETITIONS, CONSIDER_LOAD, REDUCE_DIFFICULTY,
    RECOVERY, STOP_AND_REVIEW, INSUFFICIENT_DATA
}

data class ExercisePrescription(
    val exerciseId: String,
    val sets: Int,
    val minReps: Int,
    val maxReps: Int,
    val loadKg: Double?,
    val targetRir: Int = 3
)

data class ExerciseExposure(
    val sessionId: Long,
    val exerciseId: String,
    val loadKg: Double?,
    val repsBySet: List<Int>,
    val rirBySet: List<Int>,
    val techniqueConfirmed: Boolean,
    val symptomsReported: Boolean,
    val recoveryConfirmed: Boolean,
    val excessiveDifficulty: Boolean = false
)

data class ProgressionDecision(
    val action: ProgressionAction,
    val reason: String,
    val proposedLoadKg: Double? = null
)

object ProgressionEngine {
    /** Exposures must be supplied latest first. */
    fun evaluate(
        prescription: ExercisePrescription,
        exposures: List<ExerciseExposure>,
        availableLoadKg: Double? = null,
        safetyAlert: Boolean = false,
        accumulatedFatigue: Boolean = false
    ): ProgressionDecision {
        fun decision(action: ProgressionAction, reason: String) = ProgressionDecision(action, reason)
        if (safetyAlert || exposures.any { it.symptomsReported }) {
            return decision(ProgressionAction.STOP_AND_REVIEW, "Hay una alerta de seguridad; no progresar.")
        }
        if (accumulatedFatigue) return decision(ProgressionAction.RECOVERY, "Prioriza la recuperación.")
        if (prescription.exerciseId.isBlank() || prescription.sets !in 1..5 ||
            prescription.minReps !in 1..30 || prescription.maxReps !in prescription.minReps..30 ||
            prescription.targetRir !in 2..5 ||
            prescription.loadKg?.let { !it.isFinite() || it <= 0.0 } == true) {
            return decision(ProgressionAction.INSUFFICIENT_DATA, "Prescripción incompleta o no válida.")
        }
        val last = exposures.distinctBy { it.sessionId }.take(2)
        if (last.size < 2 || last.any {
                it.exerciseId != prescription.exerciseId ||
                    it.loadKg != prescription.loadKg ||
                    it.repsBySet.size != prescription.sets ||
                    it.rirBySet.size != prescription.sets ||
                    it.repsBySet.any { r -> r !in 0..30 } ||
                    it.rirBySet.any { r -> r !in 0..10 }
            }) {
            return decision(ProgressionAction.INSUFFICIENT_DATA, "Se requieren dos sesiones distintas, comparables y registradas por serie.")
        }
        if (last.all { it.excessiveDifficulty || it.repsBySet.any { r -> r < prescription.minReps } }) {
            return decision(ProgressionAction.REDUCE_DIFFICULTY, "Dificultad excesiva reiterada; considera una variante más accesible.")
        }
        if (last.any { !it.recoveryConfirmed || !it.techniqueConfirmed || it.excessiveDifficulty }) {
            return decision(ProgressionAction.MAINTAIN, "Confirma recuperación y técnica antes de aumentar.")
        }
        val latest = last.first()
        val upperReached = last.all { e ->
            e.repsBySet.all { it >= prescription.maxReps } &&
                e.rirBySet.all { it >= prescription.targetRir }
        }
        if (upperReached) {
            val current = prescription.loadKg
            // A conservative app default, not a universal medical limit.
            if (current != null && availableLoadKg != null && availableLoadKg.isFinite() &&
                availableLoadKg > current && availableLoadKg <= current * 1.05 + 1e-9) {
                return ProgressionDecision(
                    ProgressionAction.CONSIDER_LOAD,
                    "Dos sesiones comparables al máximo con margen: puedes considerar este incremento si mantienes la técnica.",
                    availableLoadKg
                )
            }
            return decision(ProgressionAction.MAINTAIN, "Mantén la carga; no hay un incremento pequeño y confirmado.")
        }
        if (latest.repsBySet.all { it >= prescription.minReps } &&
            latest.repsBySet.any { it < prescription.maxReps } &&
            latest.rirBySet.all { it >= prescription.targetRir }) {
            return decision(ProgressionAction.INCREASE_REPETITIONS, "Considera una repetición adicional dentro del rango, sin subir carga.")
        }
        return decision(ProgressionAction.MAINTAIN, "Mantén la dificultad y registra tu próxima sesión.")
    }
}
