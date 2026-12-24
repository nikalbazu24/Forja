package com.forja.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.forja.app.LocalRepo
import com.forja.app.data.Activity
import com.forja.app.data.GymClasses
import com.forja.app.data.GymSchedule
import com.forja.app.data.Profile
import com.forja.app.data.SessionType
import com.forja.app.ui.components.Chips
import com.forja.app.ui.components.RoundButton
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import java.time.LocalDate

private const val ROUTINE = "Rutina"
private const val CLASS = "Clase"
private const val SPORT = "Deporte"
private const val GYM = "Gimnasio libre"
private const val CARDIO = "Caminar, trotar o bici"
private const val OTHER = "Otra actividad"
private val kinds = listOf(ROUTINE, CLASS, SPORT, GYM, CARDIO, OTHER)

/** Lo que se hizo en un día. Se puede marcar más de una cosa: por ejemplo, una clase y también la rutina. */
class ActivityPick(private val profile: Profile, private val date: LocalDate, initial: List<String> = emptyList()) {
    /** Cada tipo marcado, con sus actividades. Una clase sin elegir deja la lista vacía. */
    var chosen by mutableStateOf<Map<String, List<Activity>>>(emptyMap())
        private set

    init { initial.forEach { toggle(it) } }

    val list: List<Activity> get() = kinds.flatMap { chosen[it].orEmpty() }
    val valid: Boolean get() = chosen.isNotEmpty() && chosen.values.all { it.isNotEmpty() }

    fun toggle(kind: String) { chosen = if (kind in chosen) chosen - kind else chosen + (kind to first(kind)) }
    fun clear() { chosen = emptyMap() }

    fun toggleName(kind: String, name: String) {
        val l = chosen[kind].orEmpty()
        chosen = chosen + (kind to if (l.any { it.title == name }) l.filter { it.title != name } else l + make(kind, name))
    }

    fun minutes(a: Activity, to: Int) { chosen = chosen.mapValues { (_, l) -> l.map { if (it == a) it.copy(minutes = to.coerceIn(5, 240)) else it } } }

    private fun make(kind: String, name: String): Activity = when (kind) {
        CLASS -> Activity(SessionType.CLASS, name, GymClasses.get(name).minutes)
        SPORT -> profile.sportPlans.firstOrNull { it.sport.label == name }.let { sp -> Activity(if (sp?.sport?.team == false) SessionType.SPORT_SOLO else SessionType.SPORT_TEAM, name, sp?.minutes ?: 60) }
        ROUTINE -> Activity(SessionType.ROUTINE, ROUTINE, profile.minutesPerSession)
        GYM -> Activity(SessionType.GYM, "Gimnasio", 50)
        CARDIO -> Activity(SessionType.CARDIO, CARDIO, 30)
        else -> Activity(SessionType.OTHER, OTHER, 40)
    }

    private fun first(kind: String): List<Activity> = when (kind) {
        CLASS -> profile.classesOn(date).firstOrNull()?.let { listOf(make(kind, it.name)) } ?: emptyList()
        SPORT -> listOf(make(kind, (profile.sportOn(date.dayOfWeek.value) ?: profile.sportPlans.firstOrNull())?.sport?.label ?: SPORT))
        else -> listOf(make(kind, kind))
    }

    val sports: List<String> get() = profile.sportPlans.map { it.sport.label }.distinct()
    fun classes(gym: GymSchedule): List<String> = (profile.classesOn(date).map { it.name } + gym.on(date.dayOfWeek.value).map { it.name }).distinct().ifEmpty { GymClasses.all.map { it.name } }
}

@Composable
fun ActivityPicker(pick: ActivityPick, none: Boolean? = null, onNone: () -> Unit = {}) {
    val gym by LocalRepo.current.settings.gym.collectAsState(initial = GymSchedule())
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Marca todo lo que hiciste.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        Chips(if (none == null) kinds else kinds + "No entrené", if (none == true) listOf("No entrené") else pick.chosen.keys) { if (it == "No entrené") onNone() else pick.toggle(it) }
        if (CLASS in pick.chosen) {
            Text("¿Qué clase?", style = MaterialTheme.typography.titleSmall)
            Chips(pick.classes(gym), pick.chosen[CLASS].orEmpty().map { it.title }) { pick.toggleName(CLASS, it) }
        }
        if (SPORT in pick.chosen && pick.sports.size > 1) {
            Text("¿Qué deporte?", style = MaterialTheme.typography.titleSmall)
            Chips(pick.sports, pick.chosen[SPORT].orEmpty().map { it.title }) { pick.toggleName(SPORT, it) }
        }
        pick.list.forEach { a ->
            Row(Modifier.fillMaxWidth().clip(Rx.Control).background(Fx.Surface2).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(a.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                RoundButton(Icons.Rounded.Remove, "Menos minutos de ${a.title}", size = 44.dp) { pick.minutes(a, a.minutes - 5) }
                Text("${a.minutes} min", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 10.dp))
                RoundButton(Icons.Rounded.Add, "Más minutos de ${a.title}", size = 44.dp, color = Fx.Ink, tint = Fx.OnInk) { pick.minutes(a, a.minutes + 5) }
            }
        }
    }
}
