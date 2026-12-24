@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.forja.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.forja.app.LocalRepo
import com.forja.app.data.*
import com.forja.app.domain.FoodRules
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val esD = Locale("es", "CL")
private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", esD)
private val dayFmt = DateTimeFormatter.ofPattern("EEEE d", esD)
private fun String.cap() = replaceFirstChar { it.uppercase() }
private fun foodColor(l: Int) = when (l) { 1 -> Fx.Lime; 2 -> Fx.Gold; 3 -> JunkPink; else -> Fx.Line }
private fun levelOf(d: DayEntry?) = when { d == null -> 0; d.foodLevel > 0 -> d.foodLevel; d.ateWell -> 1; else -> 0 }

/** Calendario del mes (con días pasados editables) y resumen de comida y entrenamiento. */
@Composable
fun DiaryScreen(startTab: Int = 0, monthsBack: Int = 0, onBack: () -> Unit) {
    val repo = LocalRepo.current
    var seg by remember { mutableIntStateOf(startTab) }
    var month by remember { mutableStateOf(YearMonth.now().minusMonths(monthsBack.toLong())) }
    val days by remember(month) { repo.daysBetween(month.atDay(1), month.atEndOfMonth()) }.collectAsState(initial = emptyList())
    val byDay = days.associateBy { it.epochDay }
    var open by remember { mutableStateOf<LocalDate?>(null) }

    ScreenScaffold("Tu registro", onBack) {
        Segmented(listOf("Calendario", "Resumen del mes"), seg) { seg = it }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ month = month.minusMonths(1) }) { Icon(Icons.Rounded.ChevronLeft, "Mes anterior", tint = Fx.Text) }
            Text(month.format(monthFmt).cap(), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            IconButton({ month = month.plusMonths(1) }, enabled = month < YearMonth.now()) {
                Icon(Icons.Rounded.ChevronRight, "Mes siguiente", tint = if (month < YearMonth.now()) Fx.Text else Fx.Line)
            }
        }
        if (seg == 0) CalendarTab(month, byDay) { open = it } else SummaryTab(month, days)
    }
    open?.let { d -> DaySheet(d, byDay[d.toEpochDay()]) { open = null } }
}

@Composable
private fun CalendarTab(month: YearMonth, byDay: Map<Long, DayEntry>, onOpen: (LocalDate) -> Unit) {
    val repo = LocalRepo.current
    val today = repo.today()
    var missing by remember { mutableStateOf<List<LocalDate>>(emptyList()) }
    LaunchedEffect(byDay) { missing = repo.missingDays() }
    val lead = month.atDay(1).dayOfWeek.value - 1
    val cells = List(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row { "LMXJVSD".forEach { Text(it.toString(), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = Fx.Sub) } }
        cells.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (0 until 7).forEach { i ->
                    val d = week.getOrNull(i)
                    if (d == null) Spacer(Modifier.weight(1f)) else {
                        val e = byDay[d.toEpochDay()]
                        val future = d.isAfter(today)
                        Column(
                            Modifier.weight(1f).height(52.dp).then(if (future) Modifier else Modifier.pressable({ onOpen(d) }))
                                .clip(RoundedCornerShape(14.dp)).background(if (future) Color.Transparent else Fx.Surface)
                                .border(1.5.dp, when { d == today -> Fx.Ember; d in missing -> Fx.Gold; else -> Color.Transparent }, RoundedCornerShape(14.dp)),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Text("${d.dayOfMonth}", style = MaterialTheme.typography.labelLarge, color = if (future) Fx.Sub.copy(alpha = 0.5f) else Fx.Text)
                            if (!future) Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(if (e?.trained == true) Fx.Ember else if (e?.shieldUsedTrain == true) Fx.Blue else Fx.Line))
                                Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(foodColor(levelOf(e))))
                            }
                        }
                    }
                }
            }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("Entrenaste" to Fx.Ember, "Escudo" to Fx.Blue, "Sano" to Fx.Lime, "Más o menos" to Fx.Gold, "Chatarra" to JunkPink, "Sin marcar" to Fx.Line).forEach { (t, c) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(c)); Spacer(Modifier.width(6.dp))
                Text(t, style = MaterialTheme.typography.bodySmall, color = Fx.Soft)
            }
        }
    }
    ForjaCard(border = (if (missing.isEmpty()) Fx.Lime else Fx.Gold).copy(alpha = 0.5f)) {
        if (missing.isEmpty()) Text("Tienes todo marcado. ¡Así se ve un registro de verdad!", style = MaterialTheme.typography.bodyLarge)
        else {
            Text(if (missing.size <= 2) "Te falta marcar el ${missing.joinToString(" y el ") { it.format(dayFmt) }}." else "Te faltan ${missing.size} días por marcar.", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(10.dp))
            PrimaryButton("Ponerme al día", Modifier.fillMaxWidth()) { onOpen(missing.first()) }
        }
    }
}

/** Marcar o corregir un día. */
@Composable
private fun DaySheet(date: LocalDate, entry: DayEntry?, onDismiss: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val profile by repo.profile.collectAsState(initial = Profile())
    val today = repo.today()
    val editable = !date.isBefore(today.minusDays(14))
    var sessions by remember { mutableStateOf<List<SessionEntry>?>(null) }
    LaunchedEffect(date) { sessions = repo.sessionsBetween(date, date) }
    var act by remember { mutableStateOf(if (entry?.trained == true) "Rutina" else if (entry != null && !entry.blank) "No entrené" else "") }
    var cls by remember { mutableStateOf("") }
    var food by remember { mutableIntStateOf(levelOf(entry)) }
    var what by remember { mutableStateOf(entry?.foodWhat.orEmpty().split(",").filter { it.isNotBlank() }.toSet()) }
    var why by remember { mutableStateOf(entry?.foodWhy.orEmpty().split(",").filter { it.isNotBlank() }.toSet()) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (date == today) "Hoy" else date.format(dayFmt).cap(), style = MaterialTheme.typography.headlineSmall)
            Text(if (editable) "Puedes marcar y corregir los últimos 14 días. Tu racha se recalcula sola." else "Este día ya quedó cerrado: solo se pueden cambiar los últimos 14 días.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            val done = sessions.orEmpty()
            if (done.isNotEmpty()) {
                Text("Entrenaste", style = MaterialTheme.typography.titleSmall)
                done.forEach { Text("${it.title} · ${it.minutes} min", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft) }
                Text("Para borrar una actividad, entra a Más → Registro de actividad.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            } else if (editable) {
                Text("¿Entrenaste?", style = MaterialTheme.typography.titleSmall)
                Chips(listOf("Rutina", "Clase", "Deporte", "Otra actividad", "No entrené"), listOf(act)) { act = it }
                if (act == "Clase") {
                    Text("¿Cuál?", style = MaterialTheme.typography.labelMedium, color = Fx.Sub)
                    val gym by repo.settings.gym.collectAsState(initial = GymSchedule())
                    val names = (profile.classesOn(date).map { it.name } + gym.on(date.dayOfWeek.value).map { it.name }).distinct().ifEmpty { GymClasses.all.map { it.name } }
                    Chips(names, listOf(cls)) { cls = it }
                }
            }
            if (editable) {
                Text("¿Cómo comiste?", style = MaterialTheme.typography.titleSmall)
                FoodPicker(food, what, why, { food = it; if (it == 1) { what = emptySet(); why = emptySet() } }, { what = if (it in what) what - it else what + it }, { why = if (it in why) why - it else why + it })
                PrimaryButton("Guardar día", Modifier.fillMaxWidth(), enabled = sessions != null && (act.isNotBlank() || food > 0 || done.isNotEmpty()) && !(act == "Clase" && cls.isBlank() && done.isEmpty())) {
                    val sport = profile.sportOn(date.dayOfWeek.value)?.sport ?: profile.sportPlans.firstOrNull()?.sport
                    val (type, title, min) = when (act) {
                        "Clase" -> Triple(SessionType.CLASS, cls, GymClasses.get(cls).minutes)
                        "Deporte" -> Triple(if (sport?.team == false) SessionType.SPORT_SOLO else SessionType.SPORT_TEAM, sport?.label ?: "Deporte", 60)
                        "Rutina" -> Triple(SessionType.ROUTINE, "Rutina", profile.minutesPerSession)
                        "Otra actividad" -> Triple(SessionType.OTHER, "Otra actividad", 40)
                        else -> Triple(null, "", 0)
                    }
                    val already = entry?.trained == true && act == "Rutina"   // marcado sin sesión: no inventar una nueva
                    scope.launch {
                        repo.saveDay(date, if (done.isEmpty() && !already) type else null, title, min, done.isNotEmpty() || type != null, food, what.toList(), why.toList())
                        onDismiss()
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryTab(month: YearMonth, days: List<DayEntry>) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    var sessions by remember { mutableStateOf<List<SessionEntry>>(emptyList()) }
    LaunchedEffect(month, days) { sessions = repo.sessionsBetween(month.atDay(1), month.atEndOfMonth()) }
    val r = remember(days, sessions) { FoodRules.month(days, sessions) }
    val goal by repo.settings.foodGoal.collectAsState(initial = "")
    val total = r.good + r.soSo + r.junk
    val goalMonth = goal.substringBefore("|"); val goalMax = goal.substringAfter("|", "").toIntOrNull()
    if (goalMonth == month.toString() && goalMax != null) {
        val ok = r.junk <= goalMax
        InfoBox("Máximo $goalMax ${if (goalMax == 1) "día" else "días"} de chatarra. Llevas ${r.junk}.", color = if (ok) Fx.Lime else Fx.Gold, title = if (ok) "Tu meta del mes va bien" else "Te pasaste de tu meta, y no pasa nada: mañana se parte de nuevo")
    }
    if (total == 0) InfoBox("Marca cómo comiste cada día (sano, más o menos o chatarra) y aquí verás tu resumen.", title = "Aún no hay comidas marcadas este mes")
    else {
        ForjaCard {
            Text("Comiste sano ${r.good} de $total días", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(8.dp)), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf(r.good to Fx.Lime, r.soSo to Fx.Gold, r.junk to JunkPink).filter { it.first > 0 }.forEach { (n, c) -> Box(Modifier.weight(n.toFloat()).fillMaxHeight().background(c)) }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Sano ${r.good}", style = MaterialTheme.typography.labelMedium, color = Fx.Lime)
                Text("Más o menos ${r.soSo}", style = MaterialTheme.typography.labelMedium, color = Fx.Gold)
                Text("Chatarra ${r.junk}", style = MaterialTheme.typography.labelMedium, color = JunkPink)
            }
        }
        ForjaCard {
            Text("Cuándo aparece la chatarra", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            val top = r.junkByWeekday.max().coerceAtLeast(1)
            Row(Modifier.fillMaxWidth().height(104.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                r.junkByWeekday.forEachIndexed { i, n ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$n", style = MaterialTheme.typography.labelSmall, color = Fx.Soft)
                        Box(Modifier.fillMaxWidth().height((4 + 56 * n / top).dp).clip(RoundedCornerShape(6.dp)).background(if (n > 0) JunkPink else Fx.Line))
                        Text("LMXJVSD"[i].toString(), style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(r.pattern, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
        }
        val next = month.plusMonths(1)
        if (!next.isBefore(YearMonth.now())) ForjaCard(border = Fx.Lime.copy(alpha = 0.5f)) {
            Text("Para ${next.format(DateTimeFormatter.ofPattern("MMMM", esD))}", style = MaterialTheme.typography.titleMedium, color = Fx.Lime)
            Text(r.advice, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
            Spacer(Modifier.height(10.dp))
            if (goalMonth == next.toString()) Text("Meta guardada: máximo $goalMax ${if (goalMax == 1) "día" else "días"} de chatarra.", style = MaterialTheme.typography.titleSmall, color = Fx.Lime)
            else SecondaryButton("Tomar la meta: máximo ${r.nextMax} días", Modifier.fillMaxWidth()) { scope.launch { repo.settings.setFoodGoal("$next|${r.nextMax}") } }
        }
    }
    ForjaCard {
        Text("Y entrenando", style = MaterialTheme.typography.titleMedium)
        val parts = listOf(r.routines to "de rutina", r.classes to "de clases", r.sports to "de deporte", r.others to "de otras actividades").filter { it.first > 0 }
        Text(
            "${r.activeDays} ${if (r.activeDays == 1) "día activo" else "días activos"} y ${r.minutes} minutos." +
                if (parts.isNotEmpty()) " Sesiones: " + parts.joinToString(", ") { "${it.first} ${it.second}" } + "." else "",
            style = MaterialTheme.typography.bodyMedium, color = Fx.Soft,
        )
    }
}

/** Hoja rápida de comida para Inicio. */
@Composable
fun FoodSheet(entry: DayEntry?, onDismiss: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    var food by remember { mutableIntStateOf(levelOf(entry)) }
    var what by remember { mutableStateOf(entry?.foodWhat.orEmpty().split(",").filter { it.isNotBlank() }.toSet()) }
    var why by remember { mutableStateOf(entry?.foodWhy.orEmpty().split(",").filter { it.isNotBlank() }.toSet()) }
    fun save() = scope.launch { repo.setFood(food, what.toList(), why.toList()); onDismiss() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("¿Cómo comiste hoy?", style = MaterialTheme.typography.headlineSmall)
            FoodPicker(food, what, why, { food = it; if (it == 1) { what = emptySet(); why = emptySet(); save() } }, { what = if (it in what) what - it else what + it }, { why = if (it in why) why - it else why + it })
            if (food >= 2) {
                Text(if (food == 2) "Un día más o menos no corta tu racha." else "Anotarlo ya ayuda: así tu resumen del mes te muestra qué mejorar.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                PrimaryButton("Guardar", Modifier.fillMaxWidth()) { save() }
            }
            if (levelOf(entry) > 0) TextButton({ food = 0; what = emptySet(); why = emptySet(); save() }) { Text("Quitar la marca de hoy", color = Fx.Sub) }
        }
    }
}
