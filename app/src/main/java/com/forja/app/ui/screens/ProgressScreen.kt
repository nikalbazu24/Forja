package com.forja.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.forja.app.LocalRepo
import com.forja.app.domain.*
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val cl = Locale("es", "CL")
private val dayMonth = DateTimeFormatter.ofPattern("d 'de' MMM", cl)
private fun num(n: Int) = "%,d".format(cl, n)

/** Progreso: primero una lectura simple; el detalle está a un toque. */
@Composable
fun ProgressScreen(nav: NavController) {
    val repo = LocalRepo.current
    val snap by repo.snapshot.collectAsState(initial = null)
    val measures by repo.measures.collectAsState(initial = emptyList())
    val s = snap ?: return
    val weeks = remember(s) { Stats.weeks(s.sessions, s.sets, s.today, 8) }
    var pick by remember { mutableIntStateOf(7) }
    val strength = remember(s) { Stats.strength(s.sets) }
    val ach = remember(s) { Achievements.all(s) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Tu progreso", style = MaterialTheme.typography.headlineLarge)
        if (s.sessions.isEmpty()) {
            Empty(Icons.Rounded.Landscape, "Tu primera cumbre te espera", "Cuando registres tu primer entrenamiento, aquí verás crecer tus semanas, tu fuerza y tus logros.", "Ver qué toca hoy") { com.forja.app.work.DeepLink.route = "inicio" }
            return@Column
        }
        val w = weeks[pick]; val plan = s.profile.activeDays.size
        ForjaCard {
            Text(if (pick == 7) "Esta semana" else "Semana del ${w.monday.format(dayMonth)}", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.Bottom) {
                val d = w.minutes.count { it > 0 }
                Text("$d", style = MaterialTheme.typography.displayMedium)
                Text(if (d == 1) " día activo" else " días activos", style = MaterialTheme.typography.titleMedium, color = Fx.Soft, modifier = Modifier.padding(bottom = 5.dp).weight(1f))
                Text("${num(w.total)} min", style = MaterialTheme.typography.titleMedium, color = Fx.Soft, modifier = Modifier.padding(bottom = 5.dp))
            }
            Bars(weeks.map { it.total }, pick, Modifier.padding(top = 14.dp).height(120.dp), "Minutos por semana, últimas 8 semanas") { pick = it }
            Text("Toca una barra para ver esa semana.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub, modifier = Modifier.padding(top = 8.dp))
        }
        CoachNote("Qué significa", readWeeks(weeks, plan))

        Text("Mirar más de cerca", style = MaterialTheme.typography.titleLarge)
        Group {
            val up = strength.count { it.improved }
            LineRow(Icons.Rounded.FitnessCenter, "Fuerza", if (strength.isEmpty()) "Marca tus series con peso para verla" else if (up == 0) "${strength.size} ejercicios con registro" else "Subiste en $up ${if (up == 1) "ejercicio" else "ejercicios"}", Fx.Ember, onClick = { nav.navigate("progress/strength") })
            Hair()
            LineRow(Icons.Rounded.Accessibility, "Músculos trabajados", "Series por grupo, últimas 4 semanas", Fx.Blue, onClick = { nav.navigate("progress/muscles") })
            Hair()
            val last = measures.lastOrNull()?.let { MeasureRules.values(it)["peso"] }
            LineRow(Icons.Rounded.Straighten, "Cuerpo y medidas", if (measures.isEmpty()) "Peso, contornos y fotos, si quieres" else "${measures.size} ${if (measures.size == 1) "evaluación" else "evaluaciones"}", Fx.Violet, last?.let { "${MeasureRules.fmt(it)} kg" }, onClick = { nav.navigate("measures") })
            Hair()
            LineRow(Icons.Rounded.CalendarMonth, "Calendario y resumen del mes", "Entrenamiento y comida, día por día", Fx.Lime, onClick = { nav.navigate("diary") })
            Hair()
            LineRow(Icons.Rounded.History, "Historial", "Todas tus sesiones", Fx.Gold, onClick = { nav.navigate("log") })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Logros", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Text("Ver todos", style = MaterialTheme.typography.labelLarge, color = Fx.Ember, modifier = Modifier.pressable({ nav.navigate("achievements") }).padding(vertical = 10.dp))
        }
        ForjaCard(onClick = { nav.navigate("achievements") }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (ach.filter { it.earned }.sortedByDescending { it.date ?: 0 } + ach.filter { !it.earned }.sortedByDescending { it.now / it.goal.toFloat() }).take(3).forEach { a ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Peak(a.earned, 52.dp)
                        Text(a.title, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                        if (!a.earned) Text("${a.now} de ${a.goal}", style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
                    }
                }
            }
        }
    }
}

private fun readWeeks(w: List<WeekStat>, plan: Int): String {
    val done = w.dropLast(1).dropWhile { it.sessions == 0 }
    val now = w.last()
    if (done.isEmpty()) return "Es tu primera semana con registros. En la próxima podré comparar y contarte cómo vas."
    val recent = done.takeLast(3).map { it.total }.average(); val before = done.dropLast(3).map { it.total }
    val days = done.takeLast(4).map { x -> x.minutes.count { it > 0 } }.average()
    return buildString {
        append("En las últimas semanas te mueves cerca de ${"%.0f".format(days)} ${if ("%.0f".format(days) == "1") "día" else "días"} por semana")
        if (plan > 0) append(when { days >= plan - 0.3 -> ", justo lo que planificaste. "; days >= plan * 0.6 -> ", bastante cerca de tu plan de $plan. "; else -> ". Tu plan dice $plan: si te queda grande, ajustarlo también es avanzar. " }) else append(". ")
        if (before.size >= 2) { val b = before.average(); if (b > 0) append(when { recent > b * 1.15 -> "Estás sumando más minutos que antes. "; recent < b * 0.7 -> "Vienes con menos minutos que antes; una sesión corta esta semana ayuda a retomar. "; else -> "Tus minutos se mantienen parejos: eso es constancia. " }) }
        if (now.total >= 150) append("Esta semana ya pasaste los 150 minutos que recomienda la OMS para adultos.")
    }.trim()
}

/** Fuerza por ejercicio, con su evolución. */
@Composable
fun StrengthScreen(onBack: () -> Unit, onExercise: (String) -> Unit) {
    val repo = LocalRepo.current
    val logs by repo.allSets.collectAsState(initial = null)
    val l = logs ?: return
    val list = remember(l) { Stats.strength(l) }
    val today = repo.today()
    ScreenScaffold("Tu fuerza", onBack) {
        if (list.isEmpty()) { Empty(Icons.Rounded.FitnessCenter, "Aún no hay series con peso", "Mientras entrenas, marca cada serie con su peso. Desde la segunda vez verás cuánto subiste en cada ejercicio."); return@ScreenScaffold }
        val weeks = remember(l) { Stats.weeks(emptyList(), l, today, 8) }
        if (weeks.any { it.volume > 0 }) {
            var pick by remember { mutableIntStateOf(7) }
            ForjaCard {
                Text(if (pick == 7) "Peso movido esta semana" else "Peso movido, semana del ${weeks[pick].monday.format(dayMonth)}", style = MaterialTheme.typography.titleMedium)
                Text("${num(weeks[pick].volume)} kg", style = MaterialTheme.typography.headlineMedium)
                Bars(weeks.map { it.volume }, pick, Modifier.padding(top = 12.dp).height(100.dp), "Peso movido por semana") { pick = it }
                Text("Es la suma de peso por repeticiones de tus series. Sirve para comparar tus propias semanas, no con otras personas.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub, modifier = Modifier.padding(top = 8.dp))
            }
        }
        Text("Por ejercicio", style = MaterialTheme.typography.titleLarge)
        list.forEach { s -> StrengthCard(s) { onExercise(s.ex.id) } }
    }
}

@Composable
private fun StrengthCard(s: Strength, onTechnique: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    ForjaCard(onClick = { open = !open }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.ex.name, style = MaterialTheme.typography.titleMedium)
                Text(if (s.improved) "Partiste con ${Stats.mark(s.ex, s.first)}" else "Es tu marca base", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
            Text(Stats.mark(s.ex, s.best), style = MaterialTheme.typography.titleMedium, color = if (s.improved) Fx.Lime else Fx.Text)
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (s.points.size >= 2) {
                    TrendLine(s.points, Modifier.fillMaxWidth().height(120.dp))
                    Row { Text(LocalDate.ofEpochDay(s.points.first().first).format(dayMonth), style = MaterialTheme.typography.labelSmall, color = Fx.Sub, modifier = Modifier.weight(1f)); Text(LocalDate.ofEpochDay(s.points.last().first).format(dayMonth), style = MaterialTheme.typography.labelSmall, color = Fx.Sub) }
                } else Text("Con la próxima sesión aparece tu línea de avance.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
                Text("Ver técnica", style = MaterialTheme.typography.labelLarge, color = Fx.Ember, modifier = Modifier.pressable(onTechnique).padding(vertical = 10.dp))
            }
        }
    }
}

@Composable
fun MusclesScreen(onBack: () -> Unit) {
    val repo = LocalRepo.current
    val logs by repo.allSets.collectAsState(initial = null)
    val l = logs ?: return
    val c = remember(l) { Stats.muscleSets(l, repo.today().toEpochDay() - 28) }
    ScreenScaffold("Músculos trabajados", onBack) {
        if (c.all { it == 0 }) { Empty(Icons.Rounded.Accessibility, "Sin series en las últimas 4 semanas", "Marca las series de tu rutina y aquí verás cómo repartes el trabajo entre músculos."); return@ScreenScaffold }
        ForjaCard {
            Text("Series hechas en 4 semanas", style = MaterialTheme.typography.titleMedium)
            Stats.groups.zip(c).sortedByDescending { it.second }.forEach { (g, n) ->
                Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) { Text(g, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f)); Text("$n", style = MaterialTheme.typography.titleSmall) }
                Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(10.dp).clip(CircleShape).background(Fx.Surface2)) { Box(Modifier.fillMaxWidth(n / c.max().toFloat()).height(10.dp).clip(CircleShape).background(Fx.Blue)) }
            }
        }
        val zero = Stats.groups.zip(c).filter { it.second == 0 }.map { it.first.lowercase() }
        CoachNote("Qué significa", (if (zero.isNotEmpty()) "En este período no marcaste series de ${zero.joinToString(" ni de ")}. " else "Trabajaste todos los grupos. ") + "No tienen que quedar iguales: las piernas suelen llevar más series y los brazos ya ayudan en pecho y espalda. Cuento solo el músculo principal de cada ejercicio.")
    }
}

@Composable
fun AchievementsScreen(onBack: () -> Unit) {
    val snap by LocalRepo.current.snapshot.collectAsState(initial = null)
    val s = snap ?: return
    val all = remember(s) { Achievements.all(s) }
    ScreenScaffold("Tus logros", onBack) {
        Text("Reconocen lo que ya hiciste. No se pierden, aunque se corte una racha.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
        val (yes, no) = all.partition { it.earned }
        if (yes.isNotEmpty()) Group { yes.forEachIndexed { i, a -> if (i > 0) Hair(); AchRow(a) } }
        if (no.isNotEmpty()) { Text("En camino", style = MaterialTheme.typography.titleLarge); Group { no.sortedByDescending { it.now / it.goal.toFloat() }.forEachIndexed { i, a -> if (i > 0) Hair(); AchRow(a) } } }
    }
}

@Composable
private fun AchRow(a: Achievement) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Peak(a.earned, 46.dp); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(a.title, style = MaterialTheme.typography.titleSmall)
            Text(a.how, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            if (a.earned) a.date?.let { Text(LocalDate.ofEpochDay(it).format(dayMonth), style = MaterialTheme.typography.labelMedium, color = Fx.Lime) }
            else if (a.goal > 1) StepBar(a.now, a.goal, Modifier.padding(top = 8.dp))
        }
        if (!a.earned && a.goal > 1) Text("${a.now}/${a.goal}", style = MaterialTheme.typography.titleSmall, color = Fx.Sub, modifier = Modifier.padding(start = 10.dp))
    }
}

/** Una cumbre con bandera: el símbolo de los logros. Sin lograr se ve solo la silueta. */
@Composable
fun Peak(earned: Boolean, size: Dp) {
    Canvas(Modifier.size(size)) {
        val u = this.size.width / 48f
        fun tri(vararg v: Float) = Path().apply { v.toList().chunked(2).forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * u, y * u) else lineTo(x * u, y * u) }; close() }
        val back = if (earned) Color(0xFF86B1C2) else Fx.Line; val front = if (earned) Color(0xFF2B6475) else Fx.Surface2
        drawPath(tri(2f, 43f, 15f, 22f, 28f, 43f), back)
        drawPath(tri(10f, 43f, 28f, 15f, 46f, 43f), front)
        if (earned) {
            drawPath(tri(28f, 15f, 34.4f, 25f, 30.5f, 23.5f, 28f, 26.5f, 25.5f, 23.5f, 21.6f, 25f), Color.White)
            drawLine(Fx.Text, Offset(28f * u, 16f * u), Offset(28f * u, 3f * u), 1.8f * u, StrokeCap.Round)
            drawPath(tri(28f, 3f, 39f, 7f, 28f, 11f), Fx.Action)
        }
    }
}

/** Barras que se pueden tocar. La elegida se destaca; las demás dan contexto. */
@Composable
fun Bars(values: List<Int>, selected: Int, modifier: Modifier, label: String, onPick: (Int) -> Unit) {
    val top = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    val on = Fx.Action; val off = Fx.Line; val base = Fx.Surface2
    Canvas(modifier.fillMaxWidth().semantics { contentDescription = "$label: ${values.joinToString(", ")}" }.pointerInput(values.size) {
        detectTapGestures { p -> onPick((p.x / (size.width / values.size.toFloat())).toInt().coerceIn(0, values.lastIndex)) }
    }) {
        val slot = size.width / values.size; val bw = slot * 0.62f; val r = CornerRadius(5.dp.toPx())
        drawLine(base, Offset(0f, size.height), Offset(size.width, size.height), 2.dp.toPx())
        values.forEachIndexed { i, v ->
            val h = if (v == 0) 4.dp.toPx() else (size.height * v / top).coerceAtLeast(8.dp.toPx())
            drawRoundRect(if (i == selected) on else off, Offset(i * slot + (slot - bw) / 2, size.height - h), Size(bw, h), r)
        }
    }
}

@Composable
private fun TrendLine(points: List<Pair<Long, Float>>, modifier: Modifier) {
    val line = Fx.Lime; val grid = Fx.Line; val paper = Fx.Surface
    val lo = points.minOf { it.second }; val hi = points.maxOf { it.second }
    Canvas(modifier.semantics { contentDescription = "Evolución: de ${MeasureRules.fmt(points.first().second)} a ${MeasureRules.fmt(points.last().second)}" }) {
        val pad = 10.dp.toPx(); val span = (hi - lo).takeIf { it > 0 } ?: 1f
        val t0 = points.first().first; val dt = (points.last().first - t0).coerceAtLeast(1)
        fun at(p: Pair<Long, Float>) = Offset(pad + (size.width - 2 * pad) * (p.first - t0) / dt, size.height - pad - (size.height - 2 * pad) * (if (hi == lo) 0.5f else (p.second - lo) / span))
        drawLine(grid, Offset(0f, at(points.first()).y), Offset(size.width, at(points.first()).y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
        drawPath(Path().apply { points.forEachIndexed { i, p -> val o = at(p); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }, line, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        points.forEach { p -> drawCircle(paper, 6.dp.toPx(), at(p)); drawCircle(line, 4.5.dp.toPx(), at(p)) }
    }
}

/** Pantalla sin datos: explica qué falta y qué hacer. */
@Composable
fun Empty(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, tint = Fx.Blue, modifier = Modifier.size(56.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(text, style = MaterialTheme.typography.bodyLarge, color = Fx.Soft, textAlign = TextAlign.Center)
        if (action != null) PrimaryButton(action, Modifier.fillMaxWidth().padding(top = 8.dp), onClick = onAction)
    }
}
