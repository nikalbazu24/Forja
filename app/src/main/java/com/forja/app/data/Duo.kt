package com.forja.app.data

import kotlinx.serialization.Serializable

/** Lo que viaja de la rutina: solo ejercicios y dosis. Ni notas, ni motivos, ni kilos. */
@Serializable
data class DuoPlan(
    val focus: String = "",
    val warmup: List<PlannedExercise> = emptyList(),
    val main: List<PlannedExercise> = emptyList(),
    val cooldown: List<PlannedExercise> = emptyList(),
    val minutes: Int = 45,
    /** Ya la hizo quien la envía: no es para entrenar al mismo tiempo, sino para hacerla cuando quieras. */
    val done: Boolean = false,
    /** Qué día la hizo (AAAA-MM-DD), para que puedas anotarla en el mismo. */
    val day: String = "",
)

@Serializable
data class DuoInvite(val id: Long, val from: String, val title: String, val plan: DuoPlan)

/** Una rutina que alguien ya hizo y te mandó. Queda 30 días en Amigos. */
@Serializable
data class SharedRoutine(val id: Long, val from: String = "", val color: String = "#FF6A2B", val title: String = "", val day: String = "", val plan: DuoPlan = DuoPlan(), val fresh: Boolean = false) {
    /** El día en que se hizo o, si viene de una versión anterior, el día en que llegó. */
    val madeOn: java.time.LocalDate? get() = runCatching { java.time.LocalDate.parse(plan.day.ifBlank { day }) }.getOrNull()
    fun routine() = RoutineDay(title, plan.focus, 1, plan.warmup, plan.main, plan.cooldown, plan.minutes)
}

/** Cuánto lleva cada uno: nombre del ejercicio y series contadas. Nada más. */
@Serializable
data class DuoState(val name: String = "", val n: Int = 0, val of: Int = 0, val done: Int = 0, val total: Int = 0, val finished: Boolean = false)

@Serializable
data class DuoReply(val status: String = "ended", val partner: DuoState? = null)

/** La sesión compartida de hoy en este teléfono. index = -1 cuando la rutina es de la otra persona. */
@Serializable
data class DuoLink(
    val id: Long,
    val partner: String,
    val day: Long,
    val index: Int,
    val plan: RoutineDay? = null,
    val joined: Boolean = false,
    val over: Boolean = false,
)
