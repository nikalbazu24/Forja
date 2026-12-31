package com.forja.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.forja.app.LocalRepo
import com.forja.app.data.*
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** Editar la rutina a mano: nombre, ejercicios, orden, series, repeticiones y descanso. Se guarda al instante. */
@Composable
fun RoutineEditScreen(start: Int, nav: NavController, onBack: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val plan by repo.activeRoutine.collectAsState(initial = null)
    var idx by remember { mutableIntStateOf(start) }
    var adding by remember { mutableStateOf(false) }
    var undo by remember { mutableStateOf<RoutinePlan?>(null) }
    ScreenScaffold("Editar mi rutina", onBack) {
        val p = plan
        val gym = p?.days.orEmpty().withIndex().filter { it.value.sport == null }
        if (p == null || gym.isEmpty()) { Empty(Icons.Rounded.EditNote, "Aún no hay una rutina que editar", "Créala en Entrenar y después la dejas a tu gusto."); return@ScreenScaffold }
        if (gym.none { it.index == idx }) idx = gym.first().index
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            gym.forEach { (i, d) -> Chip(DayOfWeek.of(d.weekday).getDisplayName(TextStyle.FULL, Locale("es", "CL")).replaceFirstChar { it.uppercase() }, i == idx) { idx = i } }
        }
        val day = p.days[idx]
        fun edit(change: (RoutineDay) -> RoutineDay) { undo = p; scope.launch { repo.editDay(idx, change) } }
        fun at(pos: Int, change: (PlannedExercise) -> PlannedExercise) = edit { d -> d.copy(main = d.main.mapIndexed { i, x -> if (i == pos) change(x) else x }) }
        var name by remember(idx) { mutableStateOf(day.title) }
        OutlinedTextField(name, { name = it.take(40); if (name.isNotBlank()) scope.launch { repo.editDay(idx) { d -> d.copy(title = name.trim()) } } }, label = { Text("Nombre de este día") }, singleLine = true, shape = Rx.Control, modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Fx.Ember, unfocusedBorderColor = Fx.Line, focusedContainerColor = Fx.Surface, unfocusedContainerColor = Fx.Surface))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${day.main.size} ejercicios, unos ${day.estimatedMinutes} minutos", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub, modifier = Modifier.weight(1f))
            undo?.let { u -> Text("Deshacer", style = MaterialTheme.typography.labelLarge, color = Fx.Ember, modifier = Modifier.pressable({ scope.launch { repo.applyPlan(u) }; undo = null }).padding(vertical = 10.dp)) }
        }
        day.main.forEachIndexed { pos, pe ->
            val ex = ExerciseLibrary.get(pe.exerciseId) ?: return@forEachIndexed
            key(pe.exerciseId) {
                ForjaCard(padding = PaddingValues(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(ex.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).pressable({ nav.navigate("exercise/${ex.id}") }))
                        IconButton({ edit { d -> d.copy(main = d.main.toMutableList().also { l -> l.add(pos - 1, l.removeAt(pos)) }) } }, enabled = pos > 0) { Icon(Icons.Rounded.KeyboardArrowUp, "Subir ${ex.name}", tint = if (pos > 0) Fx.Text else Fx.Line) }
                        IconButton({ edit { d -> d.copy(main = d.main.toMutableList().also { l -> l.add(pos + 1, l.removeAt(pos)) }) } }, enabled = pos < day.main.lastIndex) { Icon(Icons.Rounded.KeyboardArrowDown, "Bajar ${ex.name}", tint = if (pos < day.main.lastIndex) Fx.Text else Fx.Line) }
                        IconButton({ edit { d -> d.copy(main = d.main.filterIndexed { i, _ -> i != pos }) } }, enabled = day.main.size > 1) { Icon(Icons.Rounded.DeleteOutline, "Quitar ${ex.name}", tint = if (day.main.size > 1) Fx.Danger else Fx.Line) }
                    }
                    Row(Modifier.padding(end = 10.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Series", "${pe.sets}", Modifier.weight(1f), { at(pos) { it.copy(sets = (it.sets - 1).coerceAtLeast(1)) } }) { at(pos) { it.copy(sets = (it.sets + 1).coerceAtMost(8)) } }
                        if (pe.seconds > 0) { val st = if (pe.seconds >= 120) 60 else 5; Field("Tiempo", formatTime(pe.seconds), Modifier.weight(1f), { at(pos) { it.copy(seconds = (it.seconds - st).coerceAtLeast(10)) } }) { at(pos) { it.copy(seconds = (it.seconds + st).coerceAtMost(3600)) } } }
                        else Field("Repeticiones", "${pe.reps}", Modifier.weight(1f), { at(pos) { it.copy(reps = (it.reps - 1).coerceAtLeast(1)) } }) { at(pos) { it.copy(reps = (it.reps + 1).coerceAtMost(50)) } }
                    }
                    Row(Modifier.padding(end = 10.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Descanso entre series", if (pe.restSeconds == 0) "Sin descanso" else formatTime(pe.restSeconds), Modifier.weight(1f), { at(pos) { it.copy(restSeconds = (it.restSeconds - 15).coerceAtLeast(0)) } }) { at(pos) { it.copy(restSeconds = (it.restSeconds + 15).coerceAtMost(300)) } }
                    }
                }
            }
        }
        SecondaryButton("Agregar un ejercicio", Modifier.fillMaxWidth(), icon = Icons.Rounded.Add) { adding = true }
        Text("Si hoy tienes una clase o una molestia activa, la app ajusta este día por encima, sin cambiar lo que editaste.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
        if (adding) ExercisePicker("Agregar a tu rutina", day.main.map { it.exerciseId }.toSet(), { adding = false }) { ex ->
            adding = false
            edit { d -> d.copy(main = d.main + PlannedExercise(ex.id, if (ex.kind == ExKind.CARDIO || ex.kind == ExKind.MOBILITY) 1 else 3, if (ex.timed || ex.kind == ExKind.CARDIO) 0 else 12, if (ex.kind == ExKind.CARDIO) 600 else if (ex.timed) 30 else 0, reason = "Lo agregaste tú.")) }
        }
    }
}

@Composable
private fun Field(label: String, value: String, modifier: Modifier, onMinus: () -> Unit, onPlus: () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Fx.Sub, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Stepper(value, Modifier.fillMaxWidth(), onMinus, onPlus)
    }
}
