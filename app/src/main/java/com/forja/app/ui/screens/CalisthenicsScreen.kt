@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forja.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.forja.app.ForjaApp
import com.forja.app.LocalRepo
import com.forja.app.data.Equipment
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.ForjaRepository
import com.forja.app.data.Level
import com.forja.app.data.PlannedExercise
import com.forja.app.data.Profile
import com.forja.app.data.RoutineDay
import com.forja.app.data.Style
import com.forja.app.domain.CaliGuides
import com.forja.app.domain.CaliRoutines
import com.forja.app.domain.CaliTips
import com.forja.app.domain.Calisthenics
import com.forja.app.domain.Coaching
import com.forja.app.domain.Ladder
import com.forja.app.domain.LadderGroup
import com.forja.app.domain.PudoMood
import com.forja.app.domain.Ready
import com.forja.app.domain.Skills
import com.forja.app.domain.Step
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.launch

private fun Step.name() = exercise?.name ?: id
private val hasBar: (Profile) -> Boolean = { Equipment.BAR in it.equipment || Equipment.GYM in it.equipment }

@Composable
private fun Picture(id: String, name: String, size: Dp, end: Boolean = false) = ExerciseAnim(id, name, Modifier.size(size).clip(Rx.Small), paused = true, inset = 3.dp, end = end)

@Composable
private fun Meter(part: Float, color: Color = Fx.Ring) = Box(Modifier.fillMaxWidth().height(8.dp).clip(Rx.Round).background(Fx.Surface2)) { Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).fillMaxHeight().clip(Rx.Round).background(color)) }

// ─────────────────────────── Portada ───────────────────────────

@Composable
fun CalisthenicsScreen(nav: NavController, onBack: () -> Unit) {
    val repo = LocalRepo.current
    val p by repo.profile.collectAsState(initial = Profile())
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var test by remember { mutableStateOf(false) }
    var guide by rememberSaveable { mutableStateOf<String?>(null) }
    ScreenScaffold("Calistenia", onBack) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Escaleras", "Metas", "Rutinas", "Guías").forEachIndexed { i, t -> Pill(t, tab == i) { tab = i } }
        }
        when (tab) {
            0 -> Ladders(p, nav) { test = true }
            1 -> Goals(p, nav)
            2 -> Routines(p, nav)
            else -> {
                Text("Lo que se aprende practicando. Son guías prácticas: si quieres estudios y fuentes, pregúntale a Pudo.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
                CaliGuides.all.forEach { g ->
                    val open = guide == g.id
                    ForjaCard(onClick = { guide = if (open) null else g.id }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(g.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (open) "Cerrar" else "Abrir", tint = Fx.Sub)
                        }
                        if (open) { Text(g.text, style = MaterialTheme.typography.bodyLarge, color = Fx.Soft, modifier = Modifier.padding(top = 8.dp)); Points(g.points) }
                    }
                }
            }
        }
    }
    if (test) LevelTest(p) { test = false }
}

@Composable
private fun Points(list: List<String>) = Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    list.forEach { Row { Box(Modifier.padding(top = 8.dp, end = 10.dp).size(7.dp).clip(CircleShape).background(Fx.Ring)); Text(it, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f)) } }
}

@Composable
private fun Ladders(p: Profile, nav: NavController, onTest: () -> Unit) {
    if (p.skills.isEmpty()) ForjaCard(onClick = onTest, border = Fx.Ring) { Row(verticalAlignment = Alignment.CenterVertically) {
        Pudo(PudoMood.READY, Modifier.size(84.dp)); Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("¿En qué escalón vas?", style = MaterialTheme.typography.titleMedium)
            Text("Responde lo que sabes que puedes hacer y te ubico en cada escalera. Toma un minuto.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
        }
    } }
    if (p.style == Style.CLASSIC) Group { LineRow(Icons.Rounded.Tune, "Usarla en mi rutina", "Elige Calistenia o Las dos en Mis datos", Fx.Blue, onClick = { nav.navigate("profile") }) }
    if (!hasBar(p)) Group { LineRow(Icons.Rounded.AddHome, "¿Tienes una barra cerca?", "Márcala en Mis datos y se abren más escalones", Fx.Ember, onClick = { nav.navigate("profile") }) }
    LadderGroup.entries.forEach { g ->
        Column(Modifier.padding(top = 6.dp)) { Text(g.label, style = MaterialTheme.typography.titleLarge); Text(g.about, style = MaterialTheme.typography.bodyMedium, color = Fx.Sub) }
        Calisthenics.ladders.filter { it.group == g }.forEach { l ->
            val at = Calisthenics.current(l, p); val known = l.id in p.skills; val s = l.steps[at]
            val can = l.steps.any { Calisthenics.canDo(it, p) }
            ForjaCard(onClick = { nav.navigate("escalera/${l.id}") }, padding = PaddingValues(12.dp)) { Row(Modifier.alpha(if (can) 1f else 0.6f), verticalAlignment = Alignment.CenterVertically) {
                Picture(s.id, s.name(), 76.dp); Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(l.name, style = MaterialTheme.typography.titleMedium)
                    Text(if (known) s.name() else l.about, style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
                    if (known) { Meter((at + 1f) / l.steps.size); Text("Escalón ${at + 1} de ${l.steps.size}", style = MaterialTheme.typography.bodySmall, color = Fx.Sub) }
                    else Text("${l.steps.size} escalones", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = Fx.Sub)
            } }
        }
    }
    if (p.skills.isNotEmpty()) SecondaryButton("Repetir la prueba de nivel", Modifier.fillMaxWidth(), icon = Icons.Rounded.Refresh, onClick = onTest)
}

@Composable
private fun Goals(p: Profile, nav: NavController) {
    Text("Elige una habilidad para perseguir. Si tu rutina es de calistenia, le suma trabajo para llegar.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
    val (done, rest) = Skills.all.partition { it.id in p.skillsDone }
    (rest.sortedBy { if (it.id == p.skillGoal) -1 else it.level.rank } + done).forEach { s ->
        val mine = s.id == p.skillGoal; val ok = s.id in p.skillsDone
        ForjaCard(onClick = { nav.navigate("cali_meta/${s.id}") }, border = if (mine) Fx.Ring else null, padding = PaddingValues(12.dp)) { Row(verticalAlignment = Alignment.CenterVertically) {
            Picture(s.target, s.name, 76.dp, end = true); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(s.name, style = MaterialTheme.typography.titleMedium)
                Text(if (ok) "Lograda" else if (mine) "Tu meta ahora" else s.level.label, style = MaterialTheme.typography.bodyMedium, color = if (ok) Fx.Lime else if (mine) Fx.Ember else Fx.Sub)
            }
            Icon(if (ok) Icons.Rounded.EmojiEvents else Icons.Rounded.ChevronRight, null, tint = if (ok) Fx.Gold else Fx.Sub)
        } }
    }
}

@Composable
private fun Routines(p: Profile, nav: NavController) {
    var bar by rememberSaveable { mutableStateOf<Boolean?>(null) }
    Text("Para hacer hoy o poner en tu semana.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("Todas", bar == null) { bar = null }; Chip("Sin equipo", bar == false) { bar = false }; Chip("Con barra", bar == true) { bar = true }
    }
    Level.entries.forEach { lv ->
        val list = CaliRoutines.all.filter { it.level == lv && (bar == null || it.bar == bar) }
        if (list.isNotEmpty()) Text(lv.label, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 6.dp))
        list.forEach { r ->
            ForjaCard(onClick = { nav.navigate("cali_rutina/${r.id}") }, padding = PaddingValues(12.dp)) { Row(verticalAlignment = Alignment.CenterVertically) {
                r.day.main.first().let { Picture(it.exerciseId, ExerciseLibrary.get(it.exerciseId)?.name.orEmpty(), 76.dp) }; Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(r.name, style = MaterialTheme.typography.titleMedium)
                    Text("${r.focus}. Unos ${r.day.estimatedMinutes} minutos" + if (r.bar) ", con barra." else ".", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = Fx.Sub)
            } }
        }
    }
}

// ─────────────────────────── Prueba de nivel ───────────────────────────

@Composable
private fun LevelTest(p: Profile, onClose: () -> Unit) {
    val repo = LocalRepo.current; val scope = rememberCoroutineScope()
    val v = remember { mutableStateMapOf<String, Int>() }
    val rows = listOf(Triple("push", "Flexiones completas seguidas", 1), Triple("leg", "Sentadillas búlgaras por pierna", 1), Triple("plank", "Plancha, en segundos", 5)) +
        if (hasBar(p)) listOf(Triple("hang", "Colgado de la barra, en segundos", 5), Triple("pull", "Dominadas seguidas", 1), Triple("dip", "Fondos en paralelas seguidos", 1)) else emptyList()
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Bg) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("¿Cuánto haces hoy?", style = MaterialTheme.typography.headlineSmall)
            Text("Con buena técnica y guardándote 1 o 2. Si no sabes, déjalo en blanco: no hace falta probarlo ahora.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
            rows.forEach { (k, t, by) ->
                Row(Modifier.fillMaxWidth().clip(Rx.Control).background(Fx.Surface).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    RoundButton(Icons.Rounded.Remove, "Menos: $t", size = 44.dp, color = Fx.Surface2, enabled = v[k] != null) { v[k]?.let { if (it <= 0) v.remove(k) else v[k] = it - by } }
                    Text(v[k]?.toString() ?: "–", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.width(52.dp).semantics { if (v[k] == null) contentDescription = "Sin responder" })
                    RoundButton(Icons.Rounded.Add, "Más: $t", size = 44.dp, color = Fx.Surface2) { v[k] = ((v[k] ?: -by) + by).coerceAtMost(300) }
                }
            }
            PrimaryButton("Ubicarme", Modifier.fillMaxWidth(), enabled = v.isNotEmpty()) { scope.launch { repo.setSteps(Calisthenics.place(v["push"], v["pull"], v["dip"], v["leg"], v["plank"], v["hang"])); onClose() } }
        }
    }
}

// ─────────────────────────── Una escalera ───────────────────────────

@Composable
fun LadderScreen(id: String, nav: NavController, onBack: () -> Unit) {
    val l = Calisthenics.ladder(id) ?: return
    val repo = LocalRepo.current; val scope = rememberCoroutineScope()
    val p by repo.profile.collectAsState(initial = Profile())
    val at = Calisthenics.current(l, p); val now = l.steps[at]; val can = Calisthenics.canDo(now, p)
    var up by remember { mutableStateOf<String?>(null) }
    ScreenScaffold(l.name, onBack) {
        Text("${l.about}. " + if (l.id in p.skills) "Vas en el escalón ${at + 1} de ${l.steps.size}." else "Según tu nivel, puedes empezar en el escalón ${at + 1} de ${l.steps.size}.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
        up?.let { Achieved("¡Subiste de escalón!", it, "completó ${l.steps[(at - 1).coerceAtLeast(0)].name().lowercase()} y subió de escalón en ${l.name.lowercase()}.") }
        ForjaCard {
            ExerciseAnim(now.id, now.name(), Modifier.fillMaxWidth().height(190.dp).clip(Rx.Control), inset = 6.dp)
            Text(now.name(), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 12.dp))
            Text("Meta: ${now.goalText()}" + if (now.id in CaliTips.sides) " por lado" else "", style = MaterialTheme.typography.titleMedium, color = Fx.Ember)
            Text(CaliTips.of(now.id), style = MaterialTheme.typography.bodyLarge, color = Fx.Soft, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(14.dp))
            if (can) PrimaryButton("Practicar ahora", Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow) { scope.launch { repo.startFree(practice(l, now, p)); nav.navigate("workout/${ForjaRepository.FREE}?adapt=NORMAL") } }
            else InfoBox(why(now, p), color = Fx.Gold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Ver técnica", Modifier.weight(1f)) { nav.navigate("exercise/${now.id}") }
                if (at < l.steps.lastIndex) SecondaryButton("Meta cumplida", Modifier.weight(1f)) { scope.launch { repo.setStep(l, at + 1); up = "Ahora sigue ${l.steps[at + 1].name().lowercase()}, desde ${l.steps[at + 1].from}${if (l.steps[at + 1].timed) " segundos" else " repeticiones"}." } }
            }
        }
        Text("La escalera completa", style = MaterialTheme.typography.titleLarge)
        ForjaCard(padding = PaddingValues(8.dp)) {
            l.steps.forEachIndexed { i, s ->
                Row(Modifier.fillMaxWidth().semantics { contentDescription = "Escalón ${i + 1}: ${s.name()}${if (i == at) ", aquí vas" else ""}" }.pressable({ up = null; scope.launch { repo.setStep(l, i) } }).clip(Rx.Small).background(if (i == at) Fx.Glow else Color.Transparent).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Picture(s.id, s.name(), 60.dp); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.name(), style = MaterialTheme.typography.titleSmall)
                        Text(if (Calisthenics.canDo(s, p)) s.goalText() else why(s, p), style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                    }
                    if (i < at) Icon(Icons.Rounded.Check, "Listo", tint = Fx.Lime) else if (i == at) Text("Aquí vas", style = MaterialTheme.typography.labelLarge, color = Fx.Ember)
                }
            }
        }
        Text("Toca un escalón si quieres cambiar dónde vas. El orden es una guía práctica: puedes quedarte en uno o volver atrás.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
    }
}

private fun why(s: Step, p: Profile): String {
    val ex = s.exercise ?: return ""
    return when {
        ex.avoidIf.any { it in p.conditions } || (ex.impact && p.noImpact) || ((p.gentleOnly || p.age >= 65) && ex.difficulty >= 3) -> "No te lo recomiendo por lo que marcaste en tu salud"
        s.id in Calisthenics.barMoves -> "Necesitas una barra o paralelas"
        else -> "Necesitas equipo de gimnasio"
    }
}

/** Una sesión corta para un solo escalón: calentar, practicarlo y cerrar con el anterior, más fácil. */
private fun practice(l: Ladder, s: Step, p: Profile): RoutineDay {
    fun pe(x: Step, sets: Int, n: Int) = PlannedExercise(x.id, sets, if (x.timed) 0 else n, if (x.timed) n else 0, if (x.goal <= 8) 120 else 90, if (x.id in CaliTips.sides) "Por cada lado." else "")
    val easy = (l.steps.indexOf(s) - 1 downTo 0).map { l.steps[it] }.firstOrNull { Calisthenics.canDo(it, p) }
    return CaliRoutines.practice("${l.name}: ${s.name().lowercase()}", l.about, listOfNotNull(pe(s, 4, s.from), easy?.let { pe(it, 2, it.from) }), p)
}

/** Celebra y deja contárselo al grupo, solo si quieres. */
@Composable
private fun Achieved(title: String, text: String, share: String) {
    val app = LocalContext.current.applicationContext as ForjaApp; val scope = rememberCoroutineScope()
    val can by app.social.canShare.collectAsState(initial = false)
    var sent by remember(share) { mutableStateOf(0) }
    ForjaCard(color = Fx.Glow) { Row(verticalAlignment = Alignment.CenterVertically) {
        Pudo(PudoMood.PROUD, Modifier.size(88.dp)); Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge); Text(text, style = MaterialTheme.typography.bodyMedium)
            if (can) TextButton({ if (sent == 0) { sent = 1; scope.launch { sent = if (runCatching { app.social.shareProgress("skill", share) }.isSuccess) 2 else 0 } } }, contentPadding = PaddingValues(0.dp)) {
                Text(when (sent) { 0 -> "Contarlo a mis grupos y amigos"; 1 -> "Enviando…"; else -> "Ya lo saben" }, color = Fx.Ember)
            }
        }
    } }
}

// ─────────────────────────── Una meta ───────────────────────────

@Composable
fun SkillScreen(id: String, nav: NavController, onBack: () -> Unit) {
    val s = Skills.get(id) ?: return
    val repo = LocalRepo.current; val scope = rememberCoroutineScope()
    val p by repo.profile.collectAsState(initial = Profile())
    val done = s.id in p.skillsDone; val mine = s.id == p.skillGoal; val fits = Skills.fits(s, p)
    var party by remember { mutableStateOf(false) }
    val (day, notes) = remember(s, p) { CaliRoutines.fit(s.day(), p) }
    ScreenScaffold(s.name, onBack) {
        ExerciseAnim(s.target, s.name, Modifier.fillMaxWidth().height(210.dp).clip(Rx.Card), inset = 8.dp)
        Text(s.about, style = MaterialTheme.typography.bodyLarge)
        if (!fits) InfoBox(Calisthenics.ladders.firstNotNullOf { l -> l.steps.firstOrNull { it.id == s.target } }.let { why(it, p) } + ".", color = Fx.Gold, title = "Antes de elegirla")
        ForjaCard {
            Text("Conviene tener primero", style = MaterialTheme.typography.titleMedium)
            s.needs.forEach { n ->
                val r = Skills.ready(n, p)
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (r == Ready.YES) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, if (r == Ready.YES) "Lo tienes" else "Pendiente", tint = if (r == Ready.YES) Fx.Lime else Fx.Sub); Spacer(Modifier.width(10.dp))
                    Text(n.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                }
            }
        }
        if (!done && fits) { if (mine) SecondaryButton("Dejar de perseguirla", Modifier.fillMaxWidth()) { scope.launch { repo.setSkillGoal("") } }
            else PrimaryButton("Elegir como mi meta", Modifier.fillMaxWidth(), icon = Icons.Rounded.Flag) { scope.launch { repo.setSkillGoal(s.id) } } }
        if (mine) Text(if (p.style == Style.CLASSIC) "Es tu meta. Practícala con la sesión de abajo, o elige Calistenia en Mis datos para que tu rutina la incluya." else "Es tu meta. Cuando vuelvas a armar tu rutina, le sumo trabajo para llegar.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
        if (fits && day.main.size >= 2) { Text("Sesión para practicarla", style = MaterialTheme.typography.titleLarge); DayList(day, nav); Notes(notes); StartOrPlace(day, nav) }
        ForjaCard { Text("En qué fijarte", style = MaterialTheme.typography.titleMedium); Points(s.tips) }
        if (party && done) Achieved("¡Lo lograste!", "Queda guardado entre tus metas.", s.done)
        if (done) TextButton({ scope.launch { repo.setSkillDone(s.id, false) } }, Modifier.fillMaxWidth()) { Text("Quitar de mis logros", color = Fx.Sub) }
        else SecondaryButton("¡Ya me sale!", Modifier.fillMaxWidth(), icon = Icons.Rounded.EmojiEvents) { party = true; scope.launch { repo.setSkillDone(s.id, true) } }
    }
}

// ─────────────────────────── Una rutina ───────────────────────────

@Composable
fun CaliRoutineScreen(id: String, nav: NavController, onBack: () -> Unit) {
    val r = CaliRoutines.get(id) ?: return
    val repo = LocalRepo.current
    val p by repo.profile.collectAsState(initial = Profile())
    val (day, notes) = remember(r, p) { CaliRoutines.fit(r.day, p) }
    ScreenScaffold(r.name, onBack) {
        Text(r.about, style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
        Text("${r.level.label}. Unos ${day.estimatedMinutes} minutos.", style = MaterialTheme.typography.titleSmall)
        if (r.bar && !hasBar(p)) {
            InfoBox("Esta rutina necesita una barra o paralelas. Si tienes una en casa o en una plaza, márcala en Mis datos.", color = Fx.Gold, title = "Falta la barra")
            SecondaryButton("Ir a Mis datos", Modifier.fillMaxWidth()) { nav.navigate("profile") }
            DayList(r.day, nav)
        } else if (day.main.size < 2) InfoBox("Por lo que marcaste en tu salud, casi todos sus ejercicios quedan fuera. Prueba una de nivel principiante.", color = Fx.Gold)
        else { Notes(notes); DayList(day, nav); StartOrPlace(day, nav) }
    }
}

@Composable
internal fun Notes(list: List<String>) { if (list.isNotEmpty()) InfoBox(list.joinToString(" "), color = Fx.Gold, title = "La ajusté para ti") }

@Composable
internal fun DayList(d: RoutineDay, nav: NavController) = ForjaCard(padding = PaddingValues(10.dp)) {
    listOf("Calentar" to d.warmup, "Principal" to d.main, "Calma" to d.cooldown).forEach { (t, l) ->
        if (l.isNotEmpty()) Text(t, style = MaterialTheme.typography.labelLarge, color = Fx.Sub, modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp))
        l.forEach { pe -> ExerciseLibrary.get(pe.exerciseId)?.let { ex ->
            Row(Modifier.fillMaxWidth().pressable({ nav.navigate("exercise/${ex.id}") }).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Picture(ex.id, ex.name, if (t == "Principal") 58.dp else 44.dp); Spacer(Modifier.width(12.dp))
                Text(ex.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).padding(end = 8.dp))
                Column(horizontalAlignment = Alignment.End) { Text(dose(pe), style = MaterialTheme.typography.titleSmall, color = Fx.Ember); if (pe.note.isNotBlank()) Text("por lado", style = MaterialTheme.typography.bodySmall, color = Fx.Sub) }
            }
        } }
    }
}

@Composable
internal fun StartOrPlace(day: RoutineDay, nav: NavController) {
    val repo = LocalRepo.current; val scope = rememberCoroutineScope()
    val plan by repo.activeRoutine.collectAsState(initial = null)
    var pick by remember { mutableStateOf(false) }; var note by remember { mutableStateOf<String?>(null) }
    PrimaryButton("Hacerla ahora", Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow) { scope.launch { repo.startFree(day); nav.navigate("workout/${ForjaRepository.FREE}?adapt=NORMAL") } }
    val days = plan?.days.orEmpty().withIndex().filter { it.value.sport == null }
    if (days.isNotEmpty()) SecondaryButton("Ponerla en mi semana", Modifier.fillMaxWidth(), icon = Icons.Rounded.EditCalendar) { pick = true }
    note?.let { InfoBox(it, color = Fx.Lime) }
    if (pick) ModalBottomSheet(onDismissRequest = { pick = false }, containerColor = Fx.Bg) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("¿Qué día la pones?", style = MaterialTheme.typography.headlineSmall)
            Text("Reemplaza la rutina que tenías ese día, todas las semanas.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
            Group { days.forEachIndexed { n, (i, d) -> if (n > 0) Hair(); val name = Coaching.dayName(d.weekday).replaceFirstChar { it.uppercase() }
                LineRow(Icons.Rounded.EditCalendar, name, "Ahora: ${d.title}", Fx.Ember, onClick = { pick = false; scope.launch { repo.putInWeek(i, day); note = "Listo: «${day.title}» queda los ${Coaching.dayName(d.weekday).let { if (it.endsWith("s")) it else it + "s" }}." } }) } }
        }
    }
}
