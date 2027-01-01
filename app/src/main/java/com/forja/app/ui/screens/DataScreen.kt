@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forja.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Height
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.forja.app.LocalRepo
import com.forja.app.data.Condition
import com.forja.app.data.Equipment
import com.forja.app.data.Goal
import com.forja.app.data.Level
import com.forja.app.data.Profile
import com.forja.app.data.Split
import com.forja.app.data.Sport
import com.forja.app.data.SportPlan
import com.forja.app.domain.MeasureRules
import com.forja.app.ui.components.ForjaCard
import com.forja.app.ui.components.Hair
import com.forja.app.ui.components.PrimaryButton
import com.forja.app.ui.components.RoundButton
import com.forja.app.ui.components.StepBar
import com.forja.app.ui.components.TopBar
import com.forja.app.ui.components.pressable
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val letters = listOf("L", "M", "M", "J", "V", "S", "D")
private val names = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")

/** ¿Cambió algo que obliga a armar la rutina de nuevo? Nombre, peso o sueño no la cambian. */
internal fun changesRoutine(a: Profile, b: Profile) =
    a.allGoals != b.allGoals || a.level != b.level || a.split != b.split || a.style != b.style || a.trainingDays != b.trainingDays || a.minutesPerSession != b.minutesPerSession ||
        a.equipment != b.equipment || a.conditions != b.conditions || a.medicalRestriction != b.medicalRestriction || a.sportPlans != b.sportPlans

/** Mis datos: todo lo que Forja sabe de ti, con el mismo diseño del resto de la app. */
@Composable
fun ProfileScreen(onBack: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val saved by repo.profile.collectAsState(initial = null)
    val base = saved ?: return
    var p by remember(base) { mutableStateOf(base) }
    var choice by remember { mutableStateOf<Boolean?>(null) }          // lo que tú marcaste; si no, se decide solo
    var birth by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val dirty = p != base || choice == true
    val rebuild = choice ?: changesRoutine(base, p)
    val leave = { if (dirty && !saving) leaving = true else onBack() }
    BackHandler(dirty) { leave() }

    Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        TopBar("Mis datos", leave)
        Box(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 104.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Section("Sobre ti") {
                    Line(Icons.Rounded.Person, Fx.Ember, "Nombre") {
                        BasicTextField(p.name, { p = p.copy(name = it.take(30)) }, singleLine = true, cursorBrush = SolidColor(Fx.Ember), textStyle = MaterialTheme.typography.titleSmall.copy(color = Fx.Text, textAlign = TextAlign.Center),
                            modifier = Modifier.width(CONTROL).semantics { contentDescription = "Tu nombre o apodo" }, decorationBox = { inner -> Box(Modifier.fillMaxWidth().height(50.dp).clip(Rx.Round).background(Fx.Surface2).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) { if (p.name.isEmpty()) Text("Ej: Nico", color = Fx.Sub, style = MaterialTheme.typography.titleSmall); inner() } })
                    }
                    Hair()
                    val date = p.birthDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    Line(Icons.Rounded.Cake, Fx.Gold, "Nacimiento", date?.let { "${p.currentAge()} años" }) {
                        Box(Modifier.width(CONTROL).pressable({ birth = true }).clip(Rx.Round).background(Fx.Surface2).height(50.dp), contentAlignment = Alignment.Center) { Text(date?.format(DateTimeFormatter.ofPattern("dd-MM-yyyy")) ?: "Elegir fecha", style = MaterialTheme.typography.titleSmall) }
                    }
                    if (birth) BirthDialog(date, { birth = false }) { p = p.withBirthDate(it) }
                    Hair()
                    Line(Icons.Rounded.MonitorWeight, Fx.Pink, "Peso", if (p.weightKg == null) "Opcional" else null) {
                        Stepper(p.weightKg?.let { "${MeasureRules.fmt(it)} kg" } ?: "Sin dato", "peso", { p = p.copy(weightKg = ((p.weightKg ?: 71f) - 1f).coerceIn(30f, 250f)) }) { p = p.copy(weightKg = ((p.weightKg ?: 69f) + 1f).coerceIn(30f, 250f)) }
                    }
                    Hair()
                    Line(Icons.Rounded.Height, Fx.Lime, "Estatura", if (p.heightCm == null) "Opcional" else null) {
                        Stepper(p.heightCm?.let { "$it cm" } ?: "Sin dato", "estatura", { p = p.copy(heightCm = ((p.heightCm ?: 171) - 1).coerceIn(100, 230)) }) { p = p.copy(heightCm = ((p.heightCm ?: 169) + 1).coerceIn(100, 230)) }
                    }
                }
                Section("Tu objetivo", "Elige uno o varios. El primero que marques es el principal.") {
                    val chosen = if (p.goals.isEmpty()) listOf(p.goal) else p.allGoals
                    Goal.entries.forEach { g ->
                        val (icon, color) = goalLook(g); val i = chosen.indexOf(g)
                        Option(icon, color, g.label, g.sub, i >= 0, when (i) { -1 -> null; 0 -> "Principal"; else -> "Extra" }) { if (!(i >= 0 && chosen.size == 1)) p = (if (p.goals.isEmpty()) p.copy(goals = listOf(p.goal)) else p).toggleGoal(g) }
                    }
                }
                Section("Tu semana", "Días de gimnasio o casa. Tus deportes van más abajo.") {
                    Days(p.trainingDays, Fx.Action) { d ->
                        val days = if (d in p.trainingDays) p.trainingDays - d else (p.trainingDays + d).sorted()
                        if (days.size in 1..6) p = p.copy(trainingDays = days, daysPerWeek = days.size.coerceIn(2, 6))
                    }
                    Label("Tiempo por sesión")
                    val mins = (listOf(30, 45, 60, 90) + p.minutesPerSession).distinct().sorted()
                    Box(Modifier.clip(Rx.Round).background(Fx.Surface2)) { SheetTabs(mins.map { "$it min" }, mins.indexOf(p.minutesPerSession)) { p = p.copy(minutesPerSession = mins[it]) } }
                    val weekly = p.gymDays.size * p.minutesPerSession + p.sportPlans.sumOf { it.minutes * it.days.size }
                    Row(Modifier.padding(top = 6.dp)) {
                        Text("$weekly min a la semana", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(if (weekly >= 150) "Buena semana" else "Suma un poco si puedes", style = MaterialTheme.typography.labelMedium, color = if (weekly >= 150) Fx.Lime else Fx.Gold)
                    }
                    StepBar(weekly.coerceAtMost(150), 150, color = if (weekly >= 150) Fx.Lime else Fx.Ring)
                    Text("Para la salud, la OMS recomienda 150 minutos de cardio moderado, como caminar rápido, además de 2 días de fuerza.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                }
                Section("Tu nivel") {
                    Level.entries.forEach { l -> val (icon, color) = levelLook(l); Option(icon, color, l.label, l.sub, p.level == l) { p = p.copy(level = l, split = if (l == Level.BEGINNER) Split.AUTO else p.split) } }
                }
                Section("Cómo quieres entrenar") {
                    com.forja.app.data.Style.entries.forEach { st -> val (icon, color) = styleLook(st); Option(icon, color, st.label, st.sub, p.style == st) { p = p.copy(style = st) } }
                    if (p.style != com.forja.app.data.Style.CLASSIC && Equipment.BAR !in p.equipment && Equipment.GYM !in p.equipment)
                        Text("Para dominadas y fondos necesitas una barra. Si tienes una en casa o en una plaza, márcala en «Con qué entrenas».", style = MaterialTheme.typography.bodySmall, color = Fx.Soft)
                }
                AnimatedVisibility(p.level != Level.BEGINNER && p.style != com.forja.app.data.Style.CALISTHENICS) {
                    Section("Cómo repartes los músculos") {
                        Split.entries.forEach { sp -> val (icon, color) = splitLook(sp); Option(icon, color, sp.label, if (sp == Split.AUTO) "Recomendado. ${sp.sub}" else sp.sub, p.split == sp) { p = p.copy(split = sp) } }
                        val n = p.gymDays.size.coerceIn(2, 6); val week = splitWeek(p.split, n)
                        if (week.isNotEmpty()) { Label("Así quedaría tu semana ($n días)"); Text(week.mapIndexed { i, t -> "${i + 1}. $t" }.joinToString("\n"), style = MaterialTheme.typography.bodyMedium, color = Fx.Soft) }
                    }
                }
                Section("Con qué entrenas", "Marca todo lo que tengas a mano.") {
                    Tokens { Equipment.entries.forEach { e -> val (icon, color) = gearLook(e); Token(icon, color, e.label, e in p.equipment) { p = p.copy(equipment = (if (e in p.equipment) p.equipment - e else p.equipment + e).ifEmpty { setOf(Equipment.NONE) }) } } }
                }
                Section("Tus deportes", "Esos días tu deporte es el entrenamiento y cuenta para tu racha.") {
                    Tokens { Sport.entries.forEach { sp -> val on = p.sportPlans.any { it.sport == sp }; val (icon, color) = sportLook(sp); Token(icon, color, sp.label, on) { p = p.copy(sportPlans = if (on) p.sportPlans.filter { it.sport != sp } else p.sportPlans + SportPlan(sp, emptyList())) } } }
                    p.sportPlans.forEach { sp ->
                        val color = sportLook(sp.sport).second
                        fun set(n: SportPlan) { p = p.copy(sportPlans = p.sportPlans.map { if (it.sport == sp.sport) n else it }) }
                        Hair()
                        Label("${sp.sport.label}: ¿qué días?")
                        Days(sp.days, color) { d -> set(sp.copy(days = if (d in sp.days) sp.days - d else (sp.days + d).sorted())) }
                        val mins = (listOf(45, 60, 90, 120) + sp.minutes).distinct().sorted()
                        Box(Modifier.clip(Rx.Round).background(Fx.Surface2)) { SheetTabs(mins.map { "$it min" }, mins.indexOf(sp.minutes)) { set(sp.copy(minutes = mins[it])) } }
                        if (sp.days.isEmpty()) Text("Elige al menos un día para sumarlo al plan.", style = MaterialTheme.typography.bodySmall, color = Fx.Gold)
                        else if (sp.days.any { it in p.trainingDays }) Text("Los días que coinciden no te ponemos gimnasio.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                    }
                }
                Section("Tu salud", "Es voluntario. Lo que marques cambia los ejercicios.") {
                    Tokens { Condition.entries.forEach { c -> val (icon, color) = conditionLook(c); Token(icon, color, c.label, c in p.conditions) { p = p.copy(conditions = if (c in p.conditions) p.conditions - c else p.conditions + c) } } }
                    Hair()
                    Line(Icons.Rounded.MedicalServices, Fx.Danger, "Un médico me puso límites para hacer ejercicio") { Switch(p.medicalRestriction, { p = p.copy(medicalRestriction = it) }, colors = SwitchDefaults.colors(checkedTrackColor = Fx.Danger)) }
                    if (p.gentleOnly) Text("Tu rutina será suave. Muéstrala a tu médico antes de empezar.", style = MaterialTheme.typography.bodyMedium, color = Fx.Gold)
                    Hair()
                    Line(Icons.Rounded.Bedtime, Fx.Sky, "Sueño", if (p.sleepHours < 7f) "Menos de lo ideal" else "Muy bien") {
                        Stepper("${MeasureRules.fmt(p.sleepHours)} h", "horas de sueño", { p = p.copy(sleepHours = (p.sleepHours - 0.5f).coerceIn(3f, 11f)) }) { p = p.copy(sleepHours = (p.sleepHours + 0.5f).coerceIn(3f, 11f)) }
                    }
                }
                ForjaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Badge(Icons.Rounded.Refresh, Fx.Ember); Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Rearmar mi rutina", style = MaterialTheme.typography.titleSmall)
                            Text(if (rebuild) "Se crea una nueva con estos datos y reemplaza la actual, con los cambios que le hayas hecho." else "Tu rutina actual queda igual.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                        }
                        Switch(rebuild, { choice = it }, Modifier.padding(start = 8.dp), colors = SwitchDefaults.colors(checkedThumbColor = Fx.OnAction, checkedTrackColor = Fx.Action))
                    }
                }
                Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Lock, null, tint = Fx.Sub, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(8.dp))
                    Text("Estos datos quedan en tu teléfono y, si lo activas, en tu respaldo de Google.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                }
            }
            PrimaryButton(if (saving) "Guardando…" else if (dirty) "Guardar cambios" else "Sin cambios", Modifier.align(Alignment.BottomCenter).padding(18.dp).fillMaxWidth().shadow(if (dirty) 14.dp else 0.dp, Rx.Round), enabled = dirty && !saving && p.name.isNotBlank()) {
                saving = true
                scope.launch { if (rebuild) repo.generateRoutine(p); repo.settings.saveProfile(p); onBack() }
            }
        }
    }
    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false }, containerColor = Fx.Surface,
        title = { Text("¿Salir sin guardar?") }, text = { Text("Vas a perder los cambios que hiciste aquí.") },
        confirmButton = { TextButton({ leaving = false }) { Text("Seguir editando", color = Fx.Ember) } },
        dismissButton = { TextButton({ leaving = false; onBack() }) { Text("Salir", color = Fx.Sub) } },
    )
}

private val CONTROL = 166.dp

@Composable
private fun Section(title: String, sub: String? = null, content: @Composable ColumnScope.() -> Unit) = ForjaCard {
    Text(title, style = MaterialTheme.typography.titleLarge)
    if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
    Spacer(Modifier.height(10.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))

@Composable
private fun Line(icon: ImageVector, color: Color, title: String, sub: String? = null, control: @Composable () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 58.dp), verticalAlignment = Alignment.CenterVertically) {
    Badge(icon, color, 40.dp); Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f).padding(end = 8.dp)) { Text(title, style = MaterialTheme.typography.titleSmall); if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Fx.Sub) }
    control()
}

@Composable
private fun Stepper(value: String, what: String, onLess: () -> Unit, onMore: () -> Unit) = Row(Modifier.width(CONTROL).clip(Rx.Round).background(Fx.Surface2).padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
    RoundButton(Icons.Rounded.Remove, "Menos $what", size = 46.dp, onClick = onLess)
    Text(value, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f))
    RoundButton(Icons.Rounded.Add, "Más $what", size = 46.dp, onClick = onMore)
}

/** Opción con su ícono, su color y una explicación corta. */
@Composable
private fun Option(icon: ImageVector, color: Color, title: String, sub: String, on: Boolean, tag: String? = null, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().pressable(onClick).semantics { selected = on }.clip(Rx.Small).background(if (on) color.copy(alpha = 0.13f) else Color.Transparent).heightIn(min = 62.dp).padding(horizontal = 10.dp, vertical = 9.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Badge(icon, color, 42.dp); Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleSmall); Text(sub, style = MaterialTheme.typography.bodySmall, color = Fx.Sub) }
    if (tag != null) Text(tag, style = MaterialTheme.typography.labelMedium, color = color, modifier = Modifier.padding(start = 8.dp))
    if (on) Box(Modifier.padding(start = 8.dp).size(24.dp).clip(Rx.Round).background(color), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Check, null, tint = Fx.Surface, modifier = Modifier.size(16.dp)) }
}

@Composable
private fun Tokens(content: @Composable () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
private fun Token(icon: ImageVector, color: Color, text: String, on: Boolean, onClick: () -> Unit) = Row(
    Modifier.pressable(onClick).semantics { selected = on }.clip(Rx.Round).background(if (on) color.copy(alpha = 0.16f) else Fx.Surface2).border(2.dp, if (on) color else Color.Transparent, Rx.Round).heightIn(min = 48.dp).padding(start = 12.dp, end = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
) { Icon(icon, null, tint = color, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(8.dp)); Text(text, style = MaterialTheme.typography.labelMedium) }

@Composable
private fun Days(selectedDays: List<Int>, color: Color, onToggle: (Int) -> Unit) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    (1..7).forEach { d ->
        val on = d in selectedDays
        Box(Modifier.weight(1f).height(50.dp).pressable({ onToggle(d) }).semantics { contentDescription = names[d - 1]; selected = on }.clip(Rx.Round).background(if (on) color else Fx.Surface2), contentAlignment = Alignment.Center) {
            Text(letters[d - 1], style = MaterialTheme.typography.titleSmall, color = if (!on) Fx.Text else if (color == Fx.Action) Fx.OnAction else Fx.Surface)
        }
    }
}
