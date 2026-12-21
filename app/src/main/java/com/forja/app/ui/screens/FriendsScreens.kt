package com.forja.app.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.forja.app.ForjaApp
import com.forja.app.LocalRepo
import com.forja.app.data.FeedEvent
import com.forja.app.data.FriendProfile
import com.forja.app.data.Likes
import com.forja.app.data.Profile
import com.forja.app.data.SocialApi
import com.forja.app.data.SocialRepository
import com.forja.app.data.Sport
import com.forja.app.ui.components.Avatar
import com.forja.app.ui.components.Barbell
import com.forja.app.ui.components.ForjaCard
import com.forja.app.ui.components.InfoBox
import com.forja.app.ui.components.Pill
import com.forja.app.ui.components.PrimaryButton
import com.forja.app.ui.components.ProfileCard
import com.forja.app.ui.components.ProfileColors
import com.forja.app.ui.components.QrCode
import com.forja.app.ui.components.SecondaryButton
import com.forja.app.ui.components.SectionTitle
import com.forja.app.ui.components.TopBar
import com.forja.app.ui.components.encodePhoto
import com.forja.app.ui.components.parseColor
import com.forja.app.ui.components.pressable
import com.forja.app.ui.theme.Fx
import kotlinx.coroutines.launch

@Composable
private fun social(): SocialRepository = (LocalContext.current.applicationContext as ForjaApp).social

private val fieldColors @Composable get() = OutlinedTextFieldDefaults.colors(focusedBorderColor = Fx.Ember, unfocusedBorderColor = Fx.Line)

// ─────────────────────────── Pestaña Amigos ───────────────────────────

@Composable
fun FriendsScreen(nav: NavController) {
    val social = social()
    val account by social.account.collectAsState(initial = null)
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { social.loadCache(); loaded = true }

    Column(Modifier.fillMaxSize()) {
        when {
            !SocialApi.enabled -> Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Amigos", style = MaterialTheme.typography.headlineLarge)
                InfoBox("Estamos preparando el servidor de amigos. Llegará en una próxima actualización.", title = "Muy pronto")
            }
            !loaded -> Unit
            account == null -> JoinView()
            else -> TeamHome(nav)
        }
    }
}

@Composable
private fun JoinView() {
    val social = social()
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val profile by repo.profile.collectAsState(initial = Profile())
    var name by remember(profile.name) { mutableStateOf(profile.name) }
    var color by remember { mutableStateOf(ProfileColors.first()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var recovering by remember { mutableStateOf(false) }
    var recovery by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp).imePadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Entrena con tus amigos", style = MaterialTheme.typography.headlineLarge)
        com.forja.app.Invite.code?.let { InfoBox("Te invitaron con el código $it. Crea tu perfil y lo agregamos al tiro.", color = Fx.Lime, title = "Invitación") }
        Text("Crea tu perfil, agrega amigos con un código y cargan la barra juntos cada día.", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
        Barbell(listOf(ProfileColors[0] to true, ProfileColors[1] to true, ProfileColors[2] to true, ProfileColors[3] to false))
        if (!recovering) {
            OutlinedTextField(name, { name = it.take(30) }, label = { Text("Tu nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors)
            Text("Tu color", style = MaterialTheme.typography.titleSmall)
            ColorPicker(color) { color = it }
            InfoBox("Tus amigos verán tu nombre, foto, rachas, días activos, deportes y gustos. Nunca tu peso, salud, ánimo ni tu chequeo diario.", color = Fx.Lime, title = "Privacidad")
            PrimaryButton(if (busy) "Creando…" else "Crear mi perfil", Modifier.fillMaxWidth(), enabled = !busy && name.isNotBlank()) {
                busy = true; error = null
                scope.launch {
                    runCatching { social.register(name.trim(), color) }.onFailure { error = it.message }
                    busy = false
                }
            }
            TextButton({ recovering = true }) { Text("Ya tenía cuenta: recuperarla", color = Fx.Sub) }
        } else {
            OutlinedTextField(recovery, { recovery = it }, label = { Text("Código de recuperación") }, modifier = Modifier.fillMaxWidth(), colors = fieldColors)
            PrimaryButton(if (busy) "Recuperando…" else "Recuperar cuenta", Modifier.fillMaxWidth(), enabled = !busy && recovery.isNotBlank()) {
                busy = true; error = null
                scope.launch { runCatching { social.recover(recovery) }.onFailure { error = it.message }; busy = false }
            }
            TextButton({ recovering = false }) { Text("Crear un perfil nuevo", color = Fx.Sub) }
        }
        error?.let { InfoBox(it, color = Fx.Danger) }
    }
}

@Composable
private fun ColorPicker(selected: String, onPick: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ProfileColors.forEach { c ->
            Box(
                Modifier.size(40.dp).pressable({ onPick(c) }).clip(CircleShape)
                    .border(3.dp, if (c == selected) Fx.Text else Color.Transparent, CircleShape).padding(5.dp).clip(CircleShape).background(parseColor(c)),
            )
        }
    }
}

@Composable
private fun TeamHome(nav: NavController) {
    val social = social()
    val scope = rememberCoroutineScope()
    val me by social.me.collectAsState()
    val friends by social.friends.collectAsState()
    val feed by social.feed.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        runCatching { social.pushStats(); social.refreshAll() }.onFailure { error = it.message }
    }
    var invited by remember { mutableStateOf("") }
    LaunchedEffect(com.forja.app.Invite.code) {
        com.forja.app.Invite.code?.let { invited = it; com.forja.app.Invite.code = null; showAdd = true }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Amigos", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
            TextButton({ showAdd = true }) {
                Icon(Icons.Rounded.PersonAdd, null, tint = Fx.Ember); Spacer(Modifier.width(6.dp)); Text("Agregar", color = Fx.Ember)
            }
        }
        Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Equipo", tab == 0, Modifier.weight(1f)) { tab = 0 }
            Pill("Mi perfil", tab == 1, Modifier.weight(1f)) { tab = 1 }
        }
        AnimatedContent(tab, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "friends", modifier = Modifier.weight(1f)) { t ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                error?.let { InfoBox(it, color = Fx.Gold) }
                if (t == 0) TeamTab(me, friends, feed, nav, onAdd = { showAdd = true }, onReact = { id, k -> scope.launch { runCatching { social.react(id, k) } } },
                    onNudge = { id -> scope.launch { runCatching { social.nudge(id, "animo") } } })
                else me?.let { MyProfileTab(it, nav) }
            }
        }
    }
    if (showAdd) AddFriendDialog(me?.code.orEmpty(), initial = invited) { showAdd = false; invited = "" }
}

@Composable
private fun TeamTab(
    me: FriendProfile?, friends: List<FriendProfile>, feed: List<FeedEvent>, nav: NavController,
    onAdd: () -> Unit, onReact: (Long, String) -> Unit, onNudge: (String) -> Unit,
) {
    val team = listOfNotNull(me) + friends
    val loaded = team.count { it.trainedToday }
    var nudged by remember { mutableStateOf(setOf<String>()) }
    ForjaCard(background = androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF241A14), Fx.Surface))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("La Barra del equipo", style = MaterialTheme.typography.titleLarge)
                Text("Cada uno que entrena hoy carga un disco", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
            Text("$loaded/${team.size}", style = MaterialTheme.typography.headlineMedium, color = Fx.Gold)
        }
        Barbell(team.map { it.color to it.trainedToday })
        Text(
            when {
                team.size <= 1 -> "Agrega amigos para cargar la barra juntos."
                loaded == team.size -> "¡Barra cargada! Todo el equipo entrenó hoy."
                else -> "Faltan ${team.size - loaded} discos para cargar la barra."
            },
            style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            color = if (loaded == team.size && team.size > 1) Fx.Gold else Fx.Soft,
        )
    }
    if (friends.isEmpty()) {
        ForjaCard(onClick = onAdd, border = Fx.Ember) {
            Text("Agrega a tu primer amigo", style = MaterialTheme.typography.titleLarge)
            Text("Comparte tu código o escribe el suyo.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        }
        return
    }
    // Fila de amigos
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        team.forEach { f ->
            Column(
                Modifier.widthIn(min = 64.dp).pressable({ if (f.id != me?.id) nav.navigate("friend/${f.id}") }),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Avatar(f.name, f.photo, f.color, 58.dp, f.streak, lit = f.trainedToday)
                Text(if (f.id == me?.id) "Tú" else f.name, style = MaterialTheme.typography.labelMedium)
                Text(if (f.perfectToday) "Día perfecto" else if (f.trainedToday) "Entrenó" else "Aún no", style = MaterialTheme.typography.labelSmall,
                    color = if (f.perfectToday) Fx.Lime else if (f.trainedToday) Fx.Ember else Fx.Sub)
            }
        }
    }
    // Ranking de la semana
    SectionTitle("Ranking de la semana")
    team.sortedWith(compareByDescending<FriendProfile> { it.weekActive }.thenByDescending { it.streak }).forEachIndexed { i, f ->
        val mine = f.id == me?.id
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (mine) Fx.EmberDeep else Fx.Surface)
                .border(1.5.dp, if (mine) Fx.Ember else Color.Transparent, RoundedCornerShape(18.dp)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${i + 1}", style = MaterialTheme.typography.headlineMedium, color = listOf(Fx.Gold, Fx.Soft, Color(0xFFC98A5A)).getOrElse(i) { Fx.Sub }, modifier = Modifier.width(28.dp))
            Avatar(f.name, f.photo, f.color, 40.dp, f.streak, lit = f.trainedToday)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(if (mine) "Tú" else f.name, style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.padding(top = 4.dp)) {
                    (0 until 7).forEach { d -> Box(Modifier.width(14.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (f.week.getOrElse(d) { false }) parseColor(f.color) else Fx.Line)) }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${f.weekActive}/7", style = MaterialTheme.typography.titleLarge)
                Text("racha ${f.streak}", style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
            }
        }
    }
    // Empujones
    val pending = friends.filter { !it.trainedToday }
    if (pending.isNotEmpty()) {
        SectionTitle("Necesitan un empujón")
        pending.forEach { f ->
            ForjaCard(color = Fx.EmberDeep, border = Fx.Ember.copy(alpha = 0.4f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(f.name, f.photo, f.color, 40.dp, f.streak, lit = false)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${f.name} aún no entrena hoy", style = MaterialTheme.typography.titleSmall)
                        if (f.streak > 0) Text("Su racha de ${f.streak} días está en juego.", style = MaterialTheme.typography.bodySmall, color = Fx.Soft)
                    }
                    val sent = f.id in nudged
                    TextButton({ if (!sent) { onNudge(f.id); nudged = nudged + f.id } }) { Text(if (sent) "Enviado" else "Dar ánimo", color = if (sent) Fx.Lime else Fx.Ember) }
                }
            }
        }
    }
    // Actividad
    if (feed.isNotEmpty()) {
        SectionTitle("Actividad del equipo")
        feed.forEach { e ->
            val who = team.firstOrNull { it.id == e.profileId } ?: return@forEach
            FeedCard(e, who, isMe = who.id == me?.id, onReact = onReact)
        }
    }
}

@Composable
private fun FeedCard(e: FeedEvent, who: FriendProfile, isMe: Boolean, onReact: (Long, String) -> Unit) {
    val accent = parseColor(who.color)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Fx.Surface)) {
        Box(Modifier.width(4.dp).height(118.dp).background(accent))
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(who.name, who.photo, who.color, 36.dp, who.streak)
                Spacer(Modifier.width(10.dp))
                Text((if (isMe) "Tú " else "${who.name} ") + e.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(Triple("vamos", "¡Vamos!", e.vamos), Triple("punos", "Puños", e.punos), Triple("fuego", "Fuego", e.fuego)).forEach { (k, label, count) ->
                    val on = k in e.mine
                    Text(
                        "$label $count", style = MaterialTheme.typography.labelMedium, color = if (on) accent else Fx.Soft,
                        modifier = Modifier.pressable({ onReact(e.id, k) }).clip(RoundedCornerShape(999.dp))
                            .background(if (on) accent.copy(alpha = 0.18f) else Fx.Surface2)
                            .border(1.dp, if (on) accent else Fx.Line, RoundedCornerShape(999.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MyProfileTab(me: FriendProfile, nav: NavController) {
    val social = social()
    var showRecovery by remember { mutableStateOf(false) }
    val account by social.account.collectAsState(initial = null)
    ProfileCard(me)
    PrimaryButton("Editar mi perfil", Modifier.fillMaxWidth(), icon = Icons.Rounded.Edit) { nav.navigate("profile_social") }
    ForjaCard {
        Text("Tu código de amigo", style = MaterialTheme.typography.titleSmall, color = Fx.Sub)
        Text(me.code, style = MaterialTheme.typography.headlineLarge, color = Fx.Ember)
        Text("Compártelo para que te agreguen.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
    }
    ForjaCard {
        Text("Código de recuperación", style = MaterialTheme.typography.titleSmall)
        Text("Guárdalo: sirve para recuperar tu perfil si cambias de teléfono. No lo compartas.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        Spacer(Modifier.height(8.dp))
        if (showRecovery) Text(account?.recovery.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Fx.Gold)
        else TextButton({ showRecovery = true }) { Text("Mostrar código", color = Fx.Ember) }
    }
}

@Composable
private fun AddFriendDialog(myCode: String, initial: String = "", onClose: () -> Unit) {
    val social = social()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf(initial) }
    var msg by remember { mutableStateOf<String?>(if (initial.isNotBlank()) "Te invitaron con este código. Toca Agregar." else null) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Agregar amigos") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (myCode.isNotBlank()) {
                    QrCode(myCode, 150.dp)
                    Text(myCode, style = MaterialTheme.typography.headlineMedium, color = Fx.Ember)
                    SecondaryButton("Compartir mi código", icon = Icons.Rounded.Share) {
                        val text = com.forja.app.Invite.shareText(myCode)
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Compartir código"))
                    }
                }
                OutlinedTextField(code, { code = it.uppercase().take(12) }, label = { Text("Código de tu amigo (FORJA-XXXX)") }, singleLine = true, colors = fieldColors)
                msg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (it.startsWith("¡") || it.startsWith("Te invitaron")) Fx.Lime else Fx.Danger) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && code.length >= 6, onClick = {
                busy = true
                scope.launch {
                    val c = if (code.startsWith("FORJA-")) code else "FORJA-$code"
                    runCatching { social.addFriend(c) }.onSuccess { msg = "¡${it.name} ahora es tu amigo!"; code = "" }.onFailure { msg = it.message }
                    busy = false
                }
            }) { Text("Agregar", color = Fx.Ember) }
        },
        dismissButton = { TextButton(onClose) { Text("Cerrar", color = Fx.Sub) } },
    )
}

// ─────────────────────────── Perfil de un amigo ───────────────────────────

@Composable
fun FriendProfileScreen(id: String, onBack: () -> Unit) {
    val social = social()
    val scope = rememberCoroutineScope()
    val friends by social.friends.collectAsState()
    val me by social.me.collectAsState()
    val duels by social.duels.collectAsState()
    val f = friends.firstOrNull { it.id == id }
    var sent by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding().navigationBarsPadding()) {
        TopBar(f?.name ?: "Amigo", onBack)
        if (f == null) return@Column
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ProfileCard(f)
            val m = me
            if (m != null) {
                val shared = f.sports.intersect(m.sports.toSet())
                val sameTime = f.likes.schedule.isNotBlank() && f.likes.schedule == m.likes.schedule
                if (shared.isNotEmpty() || sameTime) {
                    InfoBox(
                        buildString {
                            append("Ambos ")
                            if (sameTime) append("entrenan en la ${f.likes.schedule.lowercase()}")
                            if (sameTime && shared.isNotEmpty()) append(" y ")
                            if (shared.isNotEmpty()) append("disfrutan ${shared.joinToString(" y ") { it.lowercase() }}")
                            append(". ¿Y si entrenan juntos?")
                        },
                        color = Fx.Lime, title = "Compañeros ideales",
                    )
                }
                if (id in duels) {
                    ForjaCard(border = Fx.Ember) {
                        Text("DUELO DE LA SEMANA", style = MaterialTheme.typography.labelSmall, color = Fx.Gold)
                        Text("¿Quién suma más días activos?", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(10.dp))
                        DuelBar("Tú", m.weekActive, m.color)
                        Spacer(Modifier.height(6.dp))
                        DuelBar(f.name, f.weekActive, f.color)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            when {
                                m.weekActive > f.weekActive -> "¡Vas ganando! No aflojes."
                                m.weekActive < f.weekActive -> "Vas ${f.weekActive - m.weekActive} abajo: todavía puedes darlo vuelta."
                                else -> "Empate. El próximo entrenamiento decide."
                            }, style = MaterialTheme.typography.bodySmall, color = Fx.Soft,
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Dar ánimo", Modifier.weight(1f)) {
                    scope.launch { runCatching { social.nudge(id, "animo") }.onSuccess { sent = "Le mandaste ánimo a ${f.name}." } }
                }
                PrimaryButton("Retar a duelo", Modifier.weight(1f)) {
                    scope.launch { runCatching { social.nudge(id, "duelo") }.onSuccess { sent = "¡Duelo enviado! Gana quien sume más días activos esta semana." } }
                }
            }
            sent?.let { InfoBox(it, color = Fx.Lime) }
            TextButton({ confirmRemove = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Quitar de amigos", color = Fx.Sub) }
        }
    }
    if (confirmRemove) AlertDialog(
        onDismissRequest = { confirmRemove = false },
        title = { Text("¿Quitar a ${f?.name}?") },
        text = { Text("Dejarán de ver sus rachas y actividad. Pueden volver a agregarse con el código.") },
        confirmButton = { TextButton({ confirmRemove = false; scope.launch { runCatching { social.removeFriend(id) }; onBack() } }) { Text("Quitar", color = Fx.Danger) } },
        dismissButton = { TextButton({ confirmRemove = false }) { Text("Cancelar") } },
    )
}

@Composable
private fun DuelBar(name: String, value: Int, color: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(72.dp))
        Box(Modifier.weight(1f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(Fx.Surface2)) {
            Box(Modifier.fillMaxWidth(value / 7f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(parseColor(color)))
        }
        Text("  $value/7", style = MaterialTheme.typography.titleSmall)
    }
}

// ─────────────────────────── Editar perfil social ───────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SocialProfileEditScreen(onBack: () -> Unit) {
    val social = social()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val me by social.me.collectAsState()
    val base = me ?: return
    var name by remember { mutableStateOf(base.name) }
    var motto by remember { mutableStateOf(base.motto) }
    var color by remember { mutableStateOf(base.color) }
    var photo by remember { mutableStateOf<String?>(null) }
    var sports by remember { mutableStateOf(base.sports.toSet()) }
    var schedule by remember { mutableStateOf(base.likes.schedule) }
    var music by remember { mutableStateOf(base.likes.music) }
    var exercise by remember { mutableStateOf(base.likes.exercise) }
    var food by remember { mutableStateOf(base.likes.food) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) photo = encodePhoto(context, uri)
    }
    Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        TopBar("Mi perfil", onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).pressable({ picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })) {
                Avatar(name, photo ?: base.photo, color, 120.dp, base.streak)
                Box(Modifier.align(Alignment.BottomEnd).size(38.dp).clip(CircleShape).background(Fx.Ember), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.CameraAlt, "Cambiar foto", tint = Fx.Bg, modifier = Modifier.size(20.dp))
                }
            }
            Text("Toca la foto para cambiarla", style = MaterialTheme.typography.bodySmall, color = Fx.Sub, modifier = Modifier.align(Alignment.CenterHorizontally))
            OutlinedTextField(name, { name = it.take(30) }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors)
            OutlinedTextField(motto, { motto = it.take(80) }, label = { Text("Tu lema (ej: Un día a la vez)") }, modifier = Modifier.fillMaxWidth(), colors = fieldColors)
            Text("Tu color", style = MaterialTheme.typography.titleSmall)
            ColorPicker(color) { color = it }
            Text("Tus deportes", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf("Gimnasio") + Sport.entries.map { it.label }).forEach { s ->
                    Pill(s, s in sports) { sports = if (s in sports) sports - s else sports + s }
                }
            }
            Text("Horario favorito para entrenar", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Mañana", "Mediodía", "Tarde", "Noche").forEach { h -> Pill(h, schedule == h, Modifier.weight(1f)) { schedule = if (schedule == h) "" else h } }
            }
            OutlinedTextField(music, { music = it.take(40) }, label = { Text("Música para entrenar") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors)
            OutlinedTextField(exercise, { exercise = it.take(40) }, label = { Text("Ejercicio favorito") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors)
            OutlinedTextField(food, { food = it.take(40) }, label = { Text("Comida sana preferida") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors)
            error?.let { InfoBox(it, color = Fx.Danger) }
        }
        PrimaryButton(if (busy) "Guardando…" else "Guardar", Modifier.fillMaxWidth().padding(20.dp), enabled = !busy && name.isNotBlank()) {
            busy = true; error = null
            scope.launch {
                runCatching { social.updateProfile(name.trim(), motto.trim(), color, photo, sports.toList(), Likes(schedule, music.trim(), exercise.trim(), food.trim())) }
                    .onSuccess { onBack() }.onFailure { error = it.message }
                busy = false
            }
        }
    }
}

