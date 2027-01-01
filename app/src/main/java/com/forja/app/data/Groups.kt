package com.forja.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GroupMember(
    val id: String, val name: String = "", val color: String = "#D2431B", val photo: String = "", val streak: Int = 0,
    /** Lunes a domingo: y entrenó, x entrenó en un día libre, r descanso, m le tocaba y no entrenó, punto sin dato. */
    val week: String = ".......",
    val me: Boolean = false, val owner: Boolean = false, val paused: Boolean = false, val blocked: Boolean = false, val friend: Boolean = false, val cheered: Boolean = false,
)

/** Un grupo con racha compartida, tal como lo entrega el servidor. */
@Serializable
data class TeamGroup(
    val id: String, val code: String = "", val name: String = "", val color: String = "#D2431B", val rule: String = "half",
    val goal: Int = 3, @SerialName("goal_auto") val goalAuto: Boolean = true, val mine: Boolean = false,
    val streak: Int = 0, val best: Int = 0, @SerialName("saved_on") val savedOn: String? = null,
    /** done: el día ya cuenta · rest: a nadie le tocaba · missed: todavía falta alguien. */
    val status: String = "missed", val trained: Int = 0, val need: Int = 1,
    @SerialName("week_total") val weekTotal: Int = 0, @SerialName("last_total") val lastTotal: Int = 0,
    val members: List<GroupMember> = emptyList(), val feed: List<FeedEvent> = emptyList(),
) {
    val me: GroupMember? get() = members.firstOrNull { it.me }
}
