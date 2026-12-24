@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.forja.app.ui.screens

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.forja.app.LocalRepo
import com.forja.app.data.*
import com.forja.app.domain.DayResolver
import com.forja.app.domain.InjuryRules
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

val weekdayNames = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")
fun intensityColor(i: String) = when (i) { "Suave" -> Fx.Lime; "Media" -> Fx.Gold; "Alta" -> Fx.Ember; else -> JunkPink }
fun groupColor(g: String) = when (g) { "Fuerza" -> Fx.Ember; "Cardio" -> JunkPink; "Combate" -> Fx.Gold; "Cuerpo y mente" -> Fx.Lime; else -> SkyBlue }

fun pickTime(context: android.content.Context, current: String, onPick: (String) -> Unit) {
    val (h, m) = current.split(":").map { it.toIntOrNull() ?: 0 }.let { it[0] to it.getOrElse(1) { 0 } }
    TimePickerDialog(context, { _, hh, mm -> onPick("%02d:%02d".format(hh, mm)) }, h, m, true).show()
}

@Composable
fun ClassesScreen(onBack: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val profile by repo.profile.collectAsState(initial = Profile())
    val gym by repo.settings.gym.collectAsState(initial = null)
    val plan by repo.activeRoutine.collectAsState(initial = null)
    val injuries by repo.activeInjuries.collectAsState(initial = emptyList())
    val sessions by repo.sessions.collectAsState(initial = emptyList())
    val today = remember { repo.today() }
    var seg by remember { mutableIntStateOf(0) }
    var day by remember { mutableIntStateOf(today.dayOfWeek.value) }
    var open by remember { mutableStateOf<ScheduledClass?>(null) }
    var editing by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    val g = gym ?: return
    val date = today.plusDays(((day - today.dayOfWeek.value + 7) % 7).toLong())
    val mine = profile.classesOn(date)

    ScreenScaffold("Clases", onBack) {
        Segmented(listOf(g.name.ifBlank { "Mi gimnasio" }, "Todas las clases"), seg) { seg = it }
        toast?.let { InfoBox(it, color = Fx.Lime) }
        if (seg == 0) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                (1..7).forEach { d ->
                    val on = d == day
                    Column(
                        Modifier.width(44.dp).heightIn(min = 60.dp).pressable({ day = d; toast = null }).clip(RoundedCornerShape(16.dp)).background(if (on) Fx.Ember.copy(alpha = 0.14f) else Fx.Surface)
                            .border(1.5.dp, if (on) Fx.Ember else Fx.Line, RoundedCornerShape(16.dp)).padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Text("LMXJVSD"[d - 1].toString(), style = MaterialTheme.typography.titleSmall)
                        Text("${g.on(d).size}", style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
                    }
                }
            }
            // Tu plan de ese día
            val r = DayResolver.resolve(plan, profile, null, date, injuries)
            ForjaCard {
                Text("Tu plan del ${weekdayNames[day - 1]}", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                val base = r.day?.let { it.sport?.label ?: it.title }
                Text((listOfNotNull(base) + mine.map { it.name }).joinToString(" + ").ifBlank { "Descanso" }, style = MaterialTheme.typography.titleMedium)
            }
            mine.forEach { c ->
                val done = sessions.any { it.epochDay == date.toEpochDay() && it.type == SessionType.CLASS.name && it.title == c.name }
                ForjaCard(border = Fx.Lime.copy(alpha = 0.5f)) {
                    Text("${c.time} · ${c.name}", style = MaterialTheme.typography.titleMedium)
                    Text((if (c.weekly) "Todas las semanas" else "Solo este día") + " · " + c.mode.label, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                    InjuryRules.classWarning(GymClasses.get(c.name), injuries)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Fx.Gold) }
                    Spacer(Modifier.height(8.dp))
                    if (date == today && !done) PrimaryButton("Ya fui, marcar hecha", Modifier.fillMaxWidth(), icon = Icons.Rounded.Check) {
                        scope.launch { repo.logSession(SessionType.CLASS, c.name, GymClasses.get(c.name).minutes, 7, ""); toast = "¡${c.name} hecha! Suma a tu racha." }
                    }
                    if (done) Text("Hecha", style = MaterialTheme.typography.titleSmall, color = Fx.Lime)
                    Row {
                        if (c.weekly && !done) TextButton({
                            scope.launch { repo.saveClassPlans { l -> l.map { if (it.id == c.id) it.copy(skips = (it.skips + date.toEpochDay()).takeLast(20)) else it } }; toast = "Listo, esta semana te saltas ${c.name}." }
                        }) { Text("Esta semana no", color = Fx.Sub) }
                        TextButton({
                            scope.launch {
                                val rebuilt = repo.saveClassPlans { l -> l.filter { it.id != c.id } }
                                toast = "Saqué ${c.name} de tu semana." + if (rebuilt) " Reacomodé tu rutina." else ""
                            }
                        }) { Text("Quitar", color = Fx.Danger) }
                    }
                }
            }
            if (g.classes.isEmpty()) {
                ForjaCard {
                    Text("Agrega el horario de tu gimnasio", style = MaterialTheme.typography.titleMedium)
                    Text("Así eliges tus clases con un toque. Puedes partir de un horario ya cargado o crear el tuyo.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton("Usar el de Pianura Center", Modifier.fillMaxWidth()) { scope.launch { repo.settings.setGym(GymSchedule.pianura) } }
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton("Crear el horario de mi gimnasio", Modifier.fillMaxWidth(), icon = Icons.Rounded.EditCalendar) { editing = true }
                }
            } else {
                Text("Clases del ${weekdayNames[day - 1]}", style = MaterialTheme.typography.titleLarge)
                val list = g.on(day)
                if (list.isEmpty()) Text("Este día no hay clases en el horario.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
                list.forEach { c -> ClassRow(c, added = mine.any { it.name == c.name && it.time == c.time }) { open = c } }
                SecondaryButton("Editar el horario de mi gimnasio", Modifier.fillMaxWidth(), icon = Icons.Rounded.EditCalendar) { editing = true }
            }
        } else {
            Text("Elige una clase y después el día y la hora.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
            GymClasses.groups.forEach { gr ->
                Text(gr, style = MaterialTheme.typography.titleSmall, color = groupColor(gr))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GymClasses.all.filter { it.group == gr }.forEach { c -> Chip(c.name, false) { open = ScheduledClass(day, "", c.name) } }
                }
            }
        }
    }

    open?.let { c ->
        AddClassSheet(c, profile, plan, injuries, onDismiss = { open = null }) { p ->
            open = null
            scope.launch {
                val rebuilt = repo.saveClassPlans { l -> l.filterNot { it.name == p.name && it.weekday == p.weekday && it.time == p.time } + p }
                day = p.weekday; seg = 0
                toast = "${p.name} quedó en tu ${weekdayNames[p.weekday - 1]}${if (p.weekly) ", todas las semanas" else ""}." + if (rebuilt) " Repartí tu rutina en los otros días." else ""
            }
        }
    }
    if (editing) EditScheduleSheet(g, day, onDismiss = { editing = false }) { scope.launch { repo.settings.setGym(it) } }
}

@Composable
private fun ClassRow(c: ScheduledClass, added: Boolean, onClick: () -> Unit) {
    val info = GymClasses.get(c.name)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).pressable(onClick).clip(RoundedCornerShape(18.dp)).background(Fx.Surface)
            .border(1.5.dp, if (added) Fx.Lime else Fx.Line, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(c.time, style = MaterialTheme.typography.titleSmall, color = Fx.Gold, modifier = Modifier.width(54.dp))
        Column(Modifier.weight(1f)) {
            Text(c.name, style = MaterialTheme.typography.titleSmall)
            Text(info.focus, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        }
        if (added) Icon(Icons.Rounded.Check, "En tu semana", tint = Fx.Lime)
        else Text(info.intensity, style = MaterialTheme.typography.labelMedium, color = intensityColor(info.intensity))
    }
}

@Composable
private fun AddClassSheet(c: ScheduledClass, p: Profile, plan: RoutinePlan?, injuries: List<com.forja.app.domain.Injury>, onDismiss: () -> Unit, onSave: (ClassPlan) -> Unit) {
    val context = LocalContext.current
    val info = GymClasses.get(c.name)
    val fromCatalog = c.time.isBlank()
    var weekday by remember { mutableIntStateOf(c.weekday) }
    var time by remember { mutableStateOf(c.time.ifBlank { "19:00" }) }
    var weekly by remember { mutableStateOf(true) }
    val today = LocalDate.now()
    val date = today.plusDays(((weekday - today.dayOfWeek.value + 7) % 7).toLong())
    val base = DayResolver.resolve(plan, p.copy(classPlans = p.classPlans.filter { it.mode != ClassMode.REPLACE }), null, date, emptyList()).day
    val isSport = base?.sport != null
    var mode by remember(weekday) { mutableStateOf(if (base == null) ClassMode.BOTH else ClassMode.ADJUST) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(info.name, style = MaterialTheme.typography.headlineMedium)
            Text("${info.focus} · ~${info.minutes} min", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            Text(info.about, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
            InjuryRules.classWarning(info, injuries)?.let { InfoBox(it, color = Fx.Gold) }
            if (p.gentleOnly || (info.impact && p.noImpact)) InfoBox("Tiene impacto o intensidad alta para lo que marcaste en tu salud. Avísale al profe y pide la versión suave.", color = Fx.Gold)
            if (fromCatalog) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..7).forEach { d -> Box(Modifier.weight(1f)) { DayDot("LMXJVSD"[d - 1].toString(), d == weekday) { weekday = d } } }
                }
                SecondaryButton("Hora: $time", Modifier.fillMaxWidth(), icon = Icons.Rounded.Schedule) { pickTime(context, time) { time = it } }
            } else Text("${weekdayNames[weekday - 1].replaceFirstChar { it.uppercase() }} a las $time", style = MaterialTheme.typography.titleSmall, color = Fx.Gold)

            if (base == null) InfoBox("Ese día tienes descanso. Con la clase pasa a ser un día activo de tu semana.", color = SkyBlue)
            else {
                val what = base.sport?.label ?: base.title
                Text("¿Qué hago con ${if (isSport) what.lowercase() else "tu rutina de ${what.lowercase()}"}?", style = MaterialTheme.typography.titleSmall)
                ModeCard("Cambiarla por la clase", if (isSport) "Ese día haces solo la clase." else "Ese día haces solo la clase." + if (weekly) " Lo que quede sin entrenar se reparte en los otros días." else "", mode == ClassMode.REPLACE) { mode = ClassMode.REPLACE }
                if (!isSport) ModeCard("Hacer las dos, con rutina ajustada", "Saco ${info.work.drops} para que no te pases de carga.", mode == ClassMode.ADJUST) { mode = ClassMode.ADJUST }
                ModeCard("Hacer las dos completas", "Solo si vienes descansado. Son cerca de ${info.minutes + base.estimatedMinutes} minutos.", mode == ClassMode.BOTH || (isSport && mode == ClassMode.ADJUST)) { mode = ClassMode.BOTH }
            }
            SwitchRow("Repetir todas las semanas", weekly) { weekly = it }
            PrimaryButton("Agregar a mi semana", Modifier.fillMaxWidth()) {
                onSave(ClassPlan(UUID.randomUUID().toString(), info.name, weekday, time, mode, weekly, if (weekly) null else date.toEpochDay()))
            }
        }
    }
}

@Composable
private fun DayDot(t: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(46.dp).pressable(onClick).clip(RoundedCornerShape(14.dp)).background(if (on) Fx.Ember else Fx.Surface2),
        contentAlignment = Alignment.Center,
    ) { Text(t, style = MaterialTheme.typography.titleSmall, color = if (on) Fx.Bg else Fx.Text) }
}

@Composable
private fun ModeCard(title: String, sub: String, on: Boolean, onClick: () -> Unit) = ChoiceCard(title, sub, on, Modifier.fillMaxWidth(), onClick = onClick)

@Composable
private fun EditScheduleSheet(g: GymSchedule, startDay: Int, onDismiss: () -> Unit, onChange: (GymSchedule) -> Unit) {
    val context = LocalContext.current
    var day by remember { mutableIntStateOf(startDay) }
    var name by remember { mutableStateOf(g.name) }
    var cls by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("19:00") }
    val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Fx.Ember, unfocusedBorderColor = Fx.Line)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Horario de mi gimnasio", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(name, { name = it.take(30); onChange(g.copy(name = it.take(30))) }, Modifier.fillMaxWidth(), label = { Text("Nombre del gimnasio") }, singleLine = true, colors = colors)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..7).forEach { d -> Box(Modifier.weight(1f)) { DayDot("LMXJVSD"[d - 1].toString(), d == day) { day = d } } }
            }
            g.on(day).forEach { c ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Fx.Bg).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(c.time, style = MaterialTheme.typography.titleSmall, color = Fx.Gold, modifier = Modifier.width(54.dp))
                    Text(c.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    IconButton({ onChange(g.copy(classes = g.classes - c)) }) { Icon(Icons.Rounded.Close, "Quitar ${c.name}", tint = Fx.Sub) }
                }
            }
            Text("Agregar una clase al ${weekdayNames[day - 1]}", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(cls, { cls = it.take(30) }, Modifier.fillMaxWidth(), label = { Text("Nombre de la clase") }, singleLine = true, colors = colors)
            val hints = GymClasses.all.map { it.name }.filter { cls.isNotBlank() && it.contains(cls.trim(), ignoreCase = true) && !it.equals(cls.trim(), ignoreCase = true) }.take(4)
            if (hints.isNotEmpty()) Chips(hints, emptyList()) { cls = it }
            SecondaryButton("Hora: $time", Modifier.fillMaxWidth(), icon = Icons.Rounded.Schedule) { pickTime(context, time) { time = it } }
            PrimaryButton("Agregar", Modifier.fillMaxWidth(), enabled = cls.isNotBlank()) {
                onChange(g.copy(classes = g.classes + ScheduledClass(day, time, GymClasses.get(cls.trim()).name))); cls = ""
            }
        }
    }
}
