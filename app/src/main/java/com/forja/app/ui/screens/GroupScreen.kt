@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forja.app.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.forja.app.ForjaApp
import com.forja.app.Invite
import com.forja.app.LocalRepo
import com.forja.app.Store
import com.forja.app.data.FriendProfile
import com.forja.app.data.GroupMember
import com.forja.app.data.SocialApi
import com.forja.app.data.SocialRepository
import com.forja.app.data.TeamGroup
import com.forja.app.domain.GroupRules
import com.forja.app.domain.PudoMood
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.LocalBarSpace
import com.forja.app.ui.theme.Rx
import java.time.LocalDate
import kotlinx.coroutines.launch

/** El mensaje para mostrar. Salir de la pantalla corta lo que estaba en curso, y eso no es un error. */
internal fun problem(e: Throwable): String? = if (e is kotlinx.coroutines.CancellationException) null else e.message

/** Colores del grupo: todos aguantan texto blanco encima. */
val GroupColors = listOf("#D2431B", "#1B669F", "#27694B", "#6B4AA8", "#B02B5E", "#855500")
private val colorNames = listOf("Rojo brasa", "Azul", "Verde", "Violeta", "Frambuesa", "Mostaza")

@Composable
private fun social(): SocialRepository = (LocalContext.current.applicationContext as ForjaApp).social

@Composable
private fun GroupBadge(color: String, size: Dp) = Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(parseColor(color)), contentAlignment = Alignment.Center) {
    Icon(Icons.Rounded.LocalFireDepartment, null, tint = Color.White, modifier = Modifier.size(size * 0.58f))
}

// ─────────────────────────── Pestaña Amigos ───────────────────────────

/** Todo lo que se comparte, en un solo lugar: el grupo, tus amigos con lo que te mandaron, y tu perfil. */
@Composable
fun SocialTab(nav: NavController, goToTab: (Int) -> Unit) {
    val shared by social().shared.collectAsState(); val n = shared.count { it.fresh }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(top = 12.dp, bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Grupo", if (n > 0) "Amigos ($n)" else "Amigos", "Mi perfil").forEachIndexed { i, t -> Pill(t, SessionFlags.social == i) { SessionFlags.social = i } }
        }
        Box(Modifier.weight(1f)) { if (SessionFlags.social == 0) GroupScreen(nav, goToTab) else FriendsScreen(nav, SessionFlags.social - 1) }
    }
}

/** Las rutinas que te mandaron. */
@Composable
internal fun SharedList(nav: NavController) {
    val social = social(); val list by social.shared.collectAsState()
    var all by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { social.refreshShared() } }
    if (list.isEmpty()) return
    Text("Rutinas que te compartieron", style = MaterialTheme.typography.titleLarge)
    Group {
        list.take(if (all) 30 else 3).forEachIndexed { i, r ->
            if (i > 0) Hair()
            LineRow(Icons.Rounded.FitnessCenter, r.title, "De ${r.from}, ${r.day.split("-").let { if (it.size == 3) "${it[2]}-${it[1]}" else r.day }}", if (r.fresh) Fx.Ember else Fx.Sub, value = if (r.fresh) "Nueva" else null, onClick = { nav.navigate("compartida/${r.id}") })
        }
    }
    if (list.size > 3 && !all) TextButton({ all = true }, Modifier.fillMaxWidth()) { Text("Ver las ${list.size}", color = Fx.Ember) }
}

/** Una rutina recibida: mirarla, hacerla o ponerla en tu semana. */
@Composable
fun SharedScreen(id: Long, nav: NavController, onBack: () -> Unit) {
    val social = social(); val repo = LocalRepo.current; val scope = rememberCoroutineScope()
    val list by social.shared.collectAsState(); val p by repo.profile.collectAsState(initial = com.forja.app.data.Profile())
    var looked by remember { mutableStateOf(false) }; var error by remember { mutableStateOf<String?>(null) }
    val r = list.firstOrNull { it.id == id }
    LaunchedEffect(Unit) { if (r == null) runCatching { social.refreshShared() }.onFailure { error = problem(it) }; looked = true }
    LaunchedEffect(r?.id) { if (r?.fresh == true) runCatching { social.markShared(r.id, keep = true) } }
    ScreenScaffold(if (r == null) "Rutina compartida" else r.title, onBack) {
        if (r == null) { if (looked) InfoBox(error ?: "Esta rutina ya no está en tu lista."); return@ScreenScaffold }
        val (day, notes) = remember(r.id, p) { com.forja.app.domain.CaliRoutines.fit(r.routine(), p, checkGear = false) }
        Text("${r.from} la hizo y te la mandó. Van los ejercicios, las series y las repeticiones, nunca los kilos.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
        Notes(notes); DayList(day, nav)
        if (day.main.isNotEmpty()) { StartOrPlace(day, nav); AlreadyDone(r, r.routine()) }
        TextButton({ scope.launch { runCatching { social.markShared(r.id, keep = false) } }; onBack() }, Modifier.fillMaxWidth()) { Text("Quitar de mi lista", color = Fx.Sub) }
    }
}

/** «Ya la hice»: si entrenaron juntos, queda en tu registro el mismo día en que la hizo la otra persona, o en el que elijas. */
@Composable
private fun AlreadyDone(r: com.forja.app.data.SharedRoutine, day: com.forja.app.data.RoutineDay) {
    val repo = LocalRepo.current; val scope = rememberCoroutineScope(); val today = repo.today()
    var pick by remember { mutableStateOf(false) }; var saved by remember { mutableStateOf<LocalDate?>(null) }
    fun name(d: LocalDate) = when (d) { today -> "Hoy"; today.minusDays(1) -> "Ayer, ${com.forja.app.domain.Coaching.dayName(d.dayOfWeek.value)} ${d.dayOfMonth}"; else -> "${com.forja.app.domain.Coaching.dayName(d.dayOfWeek.value).replaceFirstChar { it.uppercase() }} ${d.dayOfMonth}" }
    saved?.let { InfoBox("Quedó en tu registro: ${name(it).replaceFirstChar { c -> c.lowercase() }}. Si quieres cambiarla, está en Registro.", color = Fx.Lime, title = "Anotada"); return }
    SecondaryButton("Ya la hice", Modifier.fillMaxWidth(), icon = Icons.Rounded.Check) { pick = true }
    if (pick) Sheet({ pick = false }) {
        Text("¿Qué día la hiciste?", style = MaterialTheme.typography.headlineSmall)
        Text("Se anotan los ejercicios, las series y las repeticiones, sin kilos. Tu racha se recalcula.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
        val made = r.madeOn?.takeIf { !it.isAfter(today) && !it.isBefore(today.minusDays(14)) }
        Group { (listOfNotNull(made) + (0L..14L).map { today.minusDays(it) }.filter { it != made }).forEachIndexed { i, d ->
            if (i > 0) Hair()
            LineRow(Icons.Rounded.EditCalendar, name(d), if (d == made) "El día en que la hizo ${r.from}" else null, if (d == made) Fx.Ember else Fx.Sub, onClick = { pick = false; scope.launch { repo.addDone(day, d); saved = d } })
        } }
    }
}

// ─────────────────────────── Grupo ───────────────────────────

@Composable
fun GroupScreen(nav: NavController, goToTab: (Int) -> Unit) {
    val social = social()
    val scope = rememberCoroutineScope()
    val account by social.account.collectAsState(initial = null)
    val groups by social.groups.collectAsState()
    val open by social.openGroup.collectAsState(initial = "")
    var ready by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var join by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(account?.id) {
        social.loadCache(); ready = true
        if (account != null && SocialApi.enabled) runCatching { social.refreshGroups() }.onSuccess { error = null }.onFailure { error = problem(it) }
    }
    LaunchedEffect(Invite.group, account?.id) { if (account != null) Invite.group?.let { join = it; Invite.group = null } }

    when {
        !SocialApi.enabled -> Column(Modifier.padding(20.dp)) { InfoBox("Los grupos necesitan el servidor de Forja, que no está disponible en esta versión.", title = "Sin conexión al servidor") }
        !ready -> Unit
        account == null -> JoinView("Entrena en grupo", "Cada uno entrena lo suyo y entre todos cuidan una racha. Primero crea tu perfil, para que sepan quién eres.")
        else -> {
            TermsGate()
            val list = groups.orEmpty(); val g = list.firstOrNull { it.id == open } ?: list.firstOrNull()
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 18.dp).padding(top = 12.dp, bottom = 28.dp + LocalBarSpace.current),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                error?.let { InfoBox(it, color = Fx.Gold) }
                if (g == null) NoGroup({ nav.navigate("group_new") }, { join = "" })
                else {
                    if (list.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        list.forEach { x -> Pill(x.name, x.id == g.id) { scope.launch { social.openGroup(x.id) } } }
                    }
                    key(g.id) { GroupPage(g, nav, { error = it }, { nav.navigate("group_new") }, { join = "" }, goToTab) }
                }
            }
        }
    }
    join?.let { JoinSheet(it) { join = null } }
}

@Composable
private fun NoGroup(onNew: () -> Unit, onJoin: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Pudo(PudoMood.STRONG, Modifier.size(190.dp), moving = true)
        Text("Arma tu grupo", style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        Text("Con tu familia, tu trabajo o tus amigos. Cada uno entrena lo suyo, y entre todos cuidan una racha.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft, textAlign = TextAlign.Center)
    }
    PrimaryButton("Crear un grupo", Modifier.fillMaxWidth(), icon = Icons.Rounded.Groups, onClick = onNew)
    SecondaryButton("Tengo un código", Modifier.fillMaxWidth(), onClick = onJoin)
    Group {
        LineRow(Icons.Rounded.LocalFireDepartment, "Una racha entre todos", "Cuenta el día si entrenan los suficientes", Fx.Ember); Hair()
        LineRow(Icons.Rounded.Shield, "Un comodín cada semana", "Salva la racha si un día no llegan", Fx.Sky); Hair()
        LineRow(Icons.Rounded.Bedtime, "El descanso no resta", "Solo cuentan los días que a cada uno le tocan", Fx.Violet)
    }
}

@Composable
private fun GroupPage(g: TeamGroup, nav: NavController, onError: (String?) -> Unit, onNew: () -> Unit, onJoin: () -> Unit, goToTab: (Int) -> Unit) {
    val social = social(); val repo = LocalRepo.current; val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = repo.today()
    var person by remember { mutableStateOf<String?>(null) }
    var settings by remember { mutableStateOf(false) }
    var invite by remember { mutableStateOf(false) }
    fun run(block: suspend () -> Unit) { scope.launch { runCatching { block() }.onSuccess { onError(null) }.onFailure { onError(problem(it)) } } }

    Row(verticalAlignment = Alignment.CenterVertically) {
        GroupBadge(g.color, 50.dp); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(g.name, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(GroupRules.people(g.members.size), style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        }
        RoundButton(Icons.Rounded.PersonAdd, "Invitar al grupo") { invite = true }; Spacer(Modifier.width(8.dp))
        RoundButton(Icons.Rounded.Tune, "Ajustes del grupo") { settings = true }
    }

    Board(g, today) { person = it }

    val mine = g.me?.let { GroupRules.today(it, today) } ?: '.'
    when {
        GroupRules.did(mine) -> Row(Modifier.fillMaxWidth().clip(Rx.Round).background(Fx.Surface2).heightIn(min = 56.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Icon(Icons.Rounded.Check, null, tint = Fx.Lime); Spacer(Modifier.width(8.dp)); Text("Ya sumaste hoy", style = MaterialTheme.typography.titleMedium)
        }
        mine == 'r' -> SecondaryButton("Hoy descansas. Sumar igual", Modifier.fillMaxWidth()) { nav.navigate("log") }
        else -> PrimaryButton("Entrenar y sumar al grupo", Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow) { scope.launch { repo.todayRoute()?.let { nav.navigate(it) } ?: goToTab(0) } }
    }

    if (g.members.size == 1) ForjaCard(onClick = { invite = true }, border = Fx.Ember) {
        Text("Falta tu gente", style = MaterialTheme.typography.titleLarge)
        Text("Comparte el código ${g.code}. Caben hasta 12 personas.", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
    }

    val waiting = GroupRules.waiting(g, today)
    if (waiting.isNotEmpty()) ForjaCard {
        Text("Aún pueden sumarse hoy", style = MaterialTheme.typography.titleMedium)
        waiting.forEach { m ->
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.pressable({ person = m.id })) { Avatar(m.name, m.photo, m.color, 42.dp, m.streak, lit = false) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(m.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (m.streak > 0) "Racha de ${GroupRules.days(m.streak)}" else "Por empezar su racha", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                }
                Text(if (m.cheered) "Enviado" else "Dar ánimo", style = MaterialTheme.typography.labelLarge, color = if (m.cheered) Fx.Sub else Fx.OnInk,
                    modifier = Modifier.pressable({ if (!m.cheered) run { social.cheer(m.id) } }).clip(Rx.Round).background(if (m.cheered) Fx.Surface2 else Fx.Ink).heightIn(min = 46.dp).padding(horizontal = 18.dp).wrapContentHeight())
            }
        }
    }

    ForjaCard {
        val left = 7 - today.dayOfWeek.value; val done = g.weekTotal >= g.goal
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Meta de la semana", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text("${g.weekTotal} de ${g.goal}", style = MaterialTheme.typography.titleMedium, color = if (done) Fx.Lime else Fx.Text)
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(12.dp).clip(Rx.Round).background(Fx.Surface2)) {
            Box(Modifier.fillMaxWidth((g.weekTotal / g.goal.toFloat()).coerceIn(0f, 1f)).fillMaxHeight().clip(Rx.Round).background(if (done) Fx.Lime else Fx.Ring))
        }
        Text((if (done) "Meta cumplida entre todos." else if (left == 0) "Entrenamientos entre todos. Hoy es el último día." else "Entrenamientos entre todos. " + (if (left == 1) "Queda 1 día." else "Quedan $left días.")) +
            if (g.lastTotal > 0) " La semana pasada hicieron ${g.lastTotal}." else "", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
    }

    val (passTitle, passText) = GroupRules.pass(g)
    ForjaCard { Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Shield, null, tint = if (g.savedOn == null) Fx.Sky else Fx.Sub, modifier = Modifier.size(30.dp)); Spacer(Modifier.width(14.dp))
        Column { Text(passTitle, style = MaterialTheme.typography.titleSmall); Text(passText, style = MaterialTheme.typography.bodyMedium, color = Fx.Sub) }
    } }

    val feed = g.feed.filter { e -> g.members.any { it.id == e.profileId } }
    if (feed.isNotEmpty()) {
        Text("Lo que pasa en el grupo", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 6.dp))
        feed.take(12).forEach { e ->
            val m = g.members.firstOrNull { it.id == e.profileId } ?: return@forEach
            FeedCard(e, FriendProfile(m.id, name = m.name, color = m.color, photo = m.photo, streak = m.streak), m.me) { id, k -> run { social.reactInGroup(id, k) } }
        }
    }

    person?.let { id -> g.members.firstOrNull { it.id == id }?.let { m -> MemberSheet(g, m, { person = null }, onError) } ?: run { person = null } }
    if (settings) SettingsSheet(g, { settings = false }, onError, { settings = false; onNew() }, { settings = false; onJoin() })
    if (invite) InviteSheet(g) { invite = false }
}

/** La pizarra del gimnasio: la semana de cada uno, a simple vista. */
@Composable
private fun Board(g: TeamGroup, today: LocalDate, onPerson: (String) -> Unit) {
    val dx = today.dayOfWeek.value - 1
    ForjaCard {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f).padding(bottom = 6.dp)) {
                Text("Racha del grupo", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${g.streak}", style = MaterialTheme.typography.displayLarge.copy(fontSize = 66.sp, lineHeight = 66.sp, letterSpacing = (-2).sp))
                    Text(if (g.streak == 1) "día" else "días", style = MaterialTheme.typography.titleMedium, color = Fx.Sub, modifier = Modifier.padding(start = 8.dp, bottom = 12.dp))
                }
            }
            Pudo(when (g.status) { "done" -> PudoMood.PROUD; "rest" -> PudoMood.REST; else -> PudoMood.STRONG }, Modifier.size(112.dp))
        }
        Text(GroupRules.line(g, today), style = MaterialTheme.typography.titleSmall)
        GroupRules.sub(g).takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Fx.Sub, modifier = Modifier.padding(top = 2.dp)) }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }, verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(92.dp))
            "LMXJVSD".forEachIndexed { i, l -> Text("$l", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = if (i == dx) Fx.Text else Fx.Sub) }
        }
        g.members.forEach { m ->
            val say = GroupRules.say(m)
            Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = say; onClick { onPerson(m.id); true } }.pressable({ onPerson(m.id) }).heightIn(min = 44.dp).alpha(if (m.paused) 0.5f else 1f), verticalAlignment = Alignment.CenterVertically) {
                Text(if (m.me) "Tú" else m.name, Modifier.width(92.dp).padding(end = 6.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                m.week.padEnd(7, '.').take(7).forEachIndexed { i, c -> Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Cell(c, parseColor(m.color), i == dx) } }
            }
        }
        val paused = g.members.any { it.paused }
        Text("Punteado es descanso: no le quita nada al grupo." + if (paused) " Quien lleva 10 días sin entrenar queda en pausa y vuelve apenas entrena." else "",
            style = MaterialTheme.typography.bodySmall, color = Fx.Sub, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun Cell(c: Char, color: Color, today: Boolean) {
    val line = Fx.Sub.copy(alpha = 0.7f)
    Box(
        Modifier.size(30.dp).then(when {
            GroupRules.did(c) -> Modifier.clip(CircleShape).background(color)
            c == 'r' -> Modifier.drawBehind { drawRoundRect(line, cornerRadius = CornerRadius(size.width), style = Stroke(1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.5.dp.toPx())))) }
            else -> Modifier.clip(CircleShape).background(Fx.Surface2).then(if (today) Modifier.border(2.dp, Fx.Ring, CircleShape) else Modifier)
        }),
        contentAlignment = Alignment.Center,
    ) { if (GroupRules.did(c)) Icon(Icons.Rounded.Check, null, tint = if (color.luminance() > 0.22f) Color(0xFF18181B) else Color.White, modifier = Modifier.size(19.dp)) }
}

// ─────────────────────────── Hojas ───────────────────────────

@Composable
private fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Bg) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }

@Composable
private fun MemberSheet(g: TeamGroup, m: GroupMember, onClose: () -> Unit, onError: (String?) -> Unit) {
    val social = social(); val scope = rememberCoroutineScope()
    var ask by remember { mutableStateOf<String?>(null) }
    var report by remember { mutableStateOf(false) }
    fun go(block: suspend () -> Unit) { scope.launch { runCatching { block() }.onFailure { onError(it.message) }; onClose() } }
    if (report) { ReportSheet("perfil", "Reportar a ${m.name}", "Lo revisa una persona. ${m.name} no sabrá que fuiste tú.", listOf("Foto inapropiada", "Nombre o frase ofensiva", "Se hace pasar por otra persona", "Otra cosa"), about = m.id, onClose = onClose); return }
    Sheet(onClose) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Avatar(m.name, m.photo, m.color, 84.dp, m.streak, lit = GroupRules.did(GroupRules.today(m, LocalRepo.current.today())))
            Text(if (m.me) "Tú" else m.name, style = MaterialTheme.typography.headlineSmall)
            val n = m.week.count { GroupRules.did(it) }
            Text(listOfNotNull("A cargo del grupo.".takeIf { m.owner }, if (m.paused) "En pausa: vuelve a contar apenas entrene." else if (m.streak > 0) "Racha de ${GroupRules.days(m.streak)}." else null,
                if (n == 1) "1 entrenamiento esta semana." else "$n entrenamientos esta semana.").joinToString(" "), style = MaterialTheme.typography.bodyLarge, color = Fx.Soft, textAlign = TextAlign.Center)
        }
        if (!m.me && !m.blocked) {
            PrimaryButton(if (m.cheered) "Ánimo enviado" else "Dar ánimo", Modifier.fillMaxWidth(), enabled = !m.cheered) { go { social.cheer(m.id) } }
            Group {
                if (g.mine) { LineRow(Icons.Rounded.PersonRemove, "Sacar del grupo", "El código del grupo cambia", Fx.Sub, onClick = { ask = "sacar" }); Hair() }
                LineRow(Icons.Rounded.Block, "Bloquear", "Dejan de ver el nombre, la foto y la actividad del otro", Fx.Danger, onClick = { ask = "bloquear" }); Hair()
                LineRow(Icons.Rounded.Flag, "Reportar", "Si su nombre o foto no respetan las reglas", Fx.Danger, onClick = { report = true })
            }
        }
        if (m.blocked) Text("Hay un bloqueo entre ustedes, así que no se ven los datos del otro. Si lo pusiste tú, puedes quitarlo en Ajustes, Privacidad y mis datos.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
    }
    ask?.let { a -> AlertDialog(
        onDismissRequest = { ask = null }, containerColor = Fx.Surface,
        title = { Text(if (a == "sacar") "¿Sacar a ${m.name}?" else "¿Bloquear a ${m.name}?") },
        text = { Text(if (a == "sacar") "Deja de ver al grupo. El código cambia, así que no puede volver con el antiguo." else "Siguen en el mismo grupo, pero no verán sus nombres, fotos ni actividad. No le avisamos. Puedes desbloquear en Ajustes.") },
        confirmButton = { TextButton({ ask = null; go { if (a == "sacar") social.leaveGroup(g.id, m.id) else { social.block(m.id, true); social.refreshGroups() } } }) { Text(if (a == "sacar") "Sacar" else "Bloquear", color = Fx.Danger) } },
        dismissButton = { TextButton({ ask = null }) { Text("Cancelar", color = Fx.Sub) } },
    ) }
}

@Composable
private fun SettingsSheet(g: TeamGroup, onClose: () -> Unit, onError: (String?) -> Unit, onNew: () -> Unit, onJoin: () -> Unit) {
    val social = social(); val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(g.name) }; var color by remember { mutableStateOf(g.color) }; var rule by remember { mutableStateOf(g.rule) }
    var goal by remember { mutableIntStateOf(if (g.goalAuto) 0 else g.goal) }
    var leave by remember { mutableStateOf(false) }; var report by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    if (report) { ReportSheet("grupo", "Reportar este grupo", "Lo revisa una persona. El grupo no sabrá que fuiste tú.", listOf("Nombre ofensivo", "Acoso o malos tratos", "Otra cosa"), about = g.id, onClose = onClose); return }
    Sheet(onClose) {
        Text("Ajustes del grupo", style = MaterialTheme.typography.headlineSmall)
        if (g.mine) {
            GroupForm(name, { name = it }, color, { color = it }, rule) { rule = it }
            ForjaCard {
                Text("Meta de la semana", style = MaterialTheme.typography.titleMedium)
                Text(if (goal == 0) "Automática: ${g.goal} entrenamientos, según los planes de todos." else "Entrenamientos entre todos.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val now = if (goal == 0) g.goal else goal
                    RoundButton(Icons.Rounded.Remove, "Bajar la meta", color = Fx.Surface2, enabled = now > 1) { goal = now - 1 }
                    Text("$now", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.widthIn(min = 44.dp), textAlign = TextAlign.Center)
                    RoundButton(Icons.Rounded.Add, "Subir la meta", color = Fx.Surface2, enabled = now < 84) { goal = now + 1 }
                    Spacer(Modifier.weight(1f))
                    if (goal != 0) TextButton({ goal = 0 }) { Text("Automática", color = Fx.Ember) }
                }
            }
            problem?.let { InfoBox(it, color = Fx.Danger) }
            val same = name.trim() == g.name && color == g.color && rule == g.rule && goal == (if (g.goalAuto) 0 else g.goal)
            PrimaryButton(if (busy) "Guardando…" else "Guardar cambios", Modifier.fillMaxWidth(), enabled = !busy && !same && name.isNotBlank()) {
                busy = true; scope.launch { runCatching { social.editGroup(g.id, name.trim(), color, rule, goal) }.onSuccess { onClose() }.onFailure { problem = it.message }; busy = false }
            }
        } else ForjaCard {
            Text("¿Cuándo cuenta el día?", style = MaterialTheme.typography.titleSmall)
            Text("${GroupRules.rule(g.rule)}. Lo decide ${g.members.firstOrNull { it.owner }?.name ?: "quien está a cargo"}.", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
        }
        Group {
            LineRow(Icons.Rounded.Groups, "Crear otro grupo", "Puedes estar en 5 a la vez", Fx.Ember, onClick = onNew); Hair()
            LineRow(Icons.Rounded.Key, "Entrar con un código", null, Fx.Blue, onClick = onJoin); Hair()
            if (!g.mine) { LineRow(Icons.Rounded.Flag, "Reportar este grupo", "Si su nombre o el trato no respetan las reglas", Fx.Danger, onClick = { report = true }); Hair() }
            LineRow(Icons.AutoMirrored.Rounded.Logout, "Salir del grupo", if (g.mine && g.members.size > 1) "Queda a cargo la persona más antigua" else if (g.members.size == 1) "Como no queda nadie, el grupo se borra" else null, Fx.Danger, onClick = { leave = true })
        }
    }
    if (leave) AlertDialog(
        onDismissRequest = { leave = false }, containerColor = Fx.Surface,
        title = { Text("¿Salir de ${g.name}?") },
        text = { Text(if (g.members.size == 1) "Eres la última persona, así que el grupo y su racha se borran." else "El grupo sigue con su racha. Puedes volver con el código.") },
        confirmButton = { TextButton({ leave = false; scope.launch { runCatching { social.leaveGroup(g.id) }.onFailure { onError(it.message) }; onClose() } }) { Text("Salir", color = Fx.Danger) } },
        dismissButton = { TextButton({ leave = false }) { Text("Cancelar", color = Fx.Sub) } },
    )
}

@Composable
private fun InviteSheet(g: TeamGroup, onClose: () -> Unit) {
    Sheet(onClose) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Invita a ${g.name}", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Box(Modifier.clip(Rx.Control).background(Color.White).padding(12.dp)) { QrCode(Invite.groupLink(g.code), 190.dp) }
            CodeText(g.code)
            Text("Quien tenga este código puede entrar. Compártelo solo con gente que conozcas.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub, textAlign = TextAlign.Center)
        }
        ShareGroup(g.code, g.name)
    }
}

@Composable
private fun CodeText(code: String) = Text(code, style = MaterialTheme.typography.headlineLarge.copy(letterSpacing = 1.sp), color = Fx.Ember, textAlign = TextAlign.Center)

@Composable
private fun ShareGroup(code: String, name: String) {
    val context = LocalContext.current; val scope = rememberCoroutineScope()
    PrimaryButton("Compartir la invitación", Modifier.fillMaxWidth(), icon = Icons.Rounded.Share) { scope.launch { shareGroup(context, code, name) } }
}

private suspend fun shareGroup(context: Context, code: String, name: String) {
    if (Store.SHARE_QR && runCatching { InviteCard.share(context, code, "", name) }.isSuccess) return
    runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Invite.groupText(code, name)), "Invitar al grupo")) }
}

@Composable
private fun JoinSheet(initial: String, onClose: () -> Unit) {
    val social = social(); val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf(initial) }; var busy by remember { mutableStateOf(false) }; var problem by remember { mutableStateOf<String?>(null) }
    Sheet(onClose) {
        Text("Entrar a un grupo", style = MaterialTheme.typography.headlineSmall)
        SoftField(code, "GRUPO-XXXXXX", "Código del grupo") { code = it.uppercase().take(14) }
        SeesNote()
        problem?.let { InfoBox(it, color = Fx.Danger) }
        PrimaryButton(if (busy) "Entrando…" else "Entrar", Modifier.fillMaxWidth(), enabled = !busy && Invite.groupCode(code) != null) {
            busy = true; problem = null
            scope.launch { runCatching { social.joinGroup(Invite.groupCode(code)!!) }.onSuccess { onClose() }.onFailure { problem = it.message }; busy = false }
        }
    }
}

@Composable
private fun SeesNote() = Text("El grupo ve tu nombre, tu foto, tu racha, qué días entrenaste o descansabas y los entrenamientos que terminas. Nunca tu peso, tu salud, tu ánimo ni lo que comes.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)

// ─────────────────────────── Crear ───────────────────────────

@Composable
private fun GroupForm(name: String, onName: (String) -> Unit, color: String, onColor: (String) -> Unit, rule: String, onRule: (String) -> Unit) {
    Text("Nombre", style = MaterialTheme.typography.titleSmall)
    SoftField(name, "Por ejemplo, Los de siempre", "Nombre del grupo") { onName(it.take(24)) }
    Text("Color", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        GroupColors.forEachIndexed { i, c ->
            val on = c.equals(color, true)
            Box(Modifier.semantics { contentDescription = colorNames[i]; selected = on }.pressable({ onColor(c) }).border(3.dp, if (on) Fx.Ink else Color.Transparent, RoundedCornerShape(18.dp)).padding(6.dp)) { GroupBadge(c, 40.dp) }
        }
    }
    Text("¿Cuándo cuenta el día?", style = MaterialTheme.typography.titleSmall)
    GroupRules.rules.forEach { (id, title, sub) ->
        val on = id == rule
        Column(Modifier.fillMaxWidth().semantics { selected = on }.pressable({ onRule(id) }).clip(Rx.Control).background(Fx.Surface).border(3.dp, if (on) Fx.Ring else Color.Transparent, Rx.Control).padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall); Text(sub, style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
        }
    }
}

@Composable
fun GroupNewScreen(onBack: () -> Unit) {
    val social = social(); val scope = rememberCoroutineScope()
    val groups by social.groups.collectAsState()
    var name by rememberSaveable { mutableStateOf("") }; var color by rememberSaveable { mutableStateOf(GroupColors[0]) }; var rule by rememberSaveable { mutableStateOf("half") }
    var made by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }; var problem by remember { mutableStateOf<String?>(null) }
    val g = groups.orEmpty().firstOrNull { it.id == made }
    ScreenScaffold(if (g == null) "Crea tu grupo" else "Listo", onBack) {
        if (g == null) {
            Text("Caben hasta 12 personas.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
            GroupForm(name, { name = it }, color, { color = it }, rule) { rule = it }
            SeesNote()
            problem?.let { InfoBox(it, color = Fx.Danger) }
            PrimaryButton(if (busy) "Creando…" else "Crear grupo", Modifier.fillMaxWidth(), enabled = !busy && name.isNotBlank()) {
                busy = true; problem = null
                scope.launch { runCatching { social.createGroup(name.trim(), color, rule) }.onSuccess { made = it }.onFailure { problem = it.message }; busy = false }
            }
        } else {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Pudo(PudoMood.PROUD, Modifier.size(180.dp), moving = true)
                Text(g.name, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
                Text("Comparte el código y armen la primera semana.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft, textAlign = TextAlign.Center)
                CodeText(g.code)
            }
            ShareGroup(g.code, g.name)
            SecondaryButton("Ir al grupo", Modifier.fillMaxWidth(), onClick = onBack)
        }
    }
}

// ─────────────────────────── En Inicio ───────────────────────────

/** Cómo va el grupo hoy, arriba de todo. Si estás en varios, el que tiene la racha más larga. */
@Composable
fun GroupHome(today: LocalDate, onOpen: () -> Unit) {
    val groups by social().groups.collectAsState()
    val g = groups.orEmpty().maxByOrNull { it.streak } ?: return
    Column(Modifier.fillMaxWidth().padding(top = 14.dp).pressable(onOpen).clip(Rx.Card).background(Fx.Surface).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GroupBadge(g.color, 44.dp); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (g.streak > 0) "${GroupRules.days(g.streak)} con ${g.name}" else g.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(GroupRules.line(g, today), style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            g.members.take(7).forEach { m -> val on = GroupRules.did(GroupRules.today(m, today)); Box(Modifier.alpha(if (on) 1f else 0.4f)) { Avatar(m.name, m.photo, m.color, 32.dp, m.streak, lit = on) } }
            Spacer(Modifier.weight(1f))
            Text("${g.trained} de ${g.members.size}", style = MaterialTheme.typography.labelLarge, color = Fx.Sub)
        }
    }
}

/** Para quien aún no tiene grupo. */
@Composable
fun GroupInvite(onOpen: () -> Unit) {
    val social = social(); val groups by social.groups.collectAsState()
    LaunchedEffect(Unit) { social.loadCache() }
    if (!SocialApi.enabled || !groups.isNullOrEmpty()) return
    ForjaCard(onClick = onOpen) { Row(verticalAlignment = Alignment.CenterVertically) {
        GroupBadge(GroupColors[0], 44.dp); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Entrena en grupo", style = MaterialTheme.typography.titleMedium)
            Text("Arma uno con tu gente y cuiden una racha juntos.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = Fx.Sub)
    } }
}
