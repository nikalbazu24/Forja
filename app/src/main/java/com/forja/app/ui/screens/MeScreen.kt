@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forja.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.forja.app.LocalRepo
import com.forja.app.data.Profile
import com.forja.app.data.ProfileLook
import com.forja.app.domain.Achievements
import com.forja.app.domain.Snapshot
import com.forja.app.domain.Stats
import com.forja.app.domain.StreakState
import com.forja.app.ui.components.ForjaCard
import com.forja.app.ui.components.Group
import com.forja.app.ui.components.Hair
import com.forja.app.ui.components.PhotoSheet
import com.forja.app.ui.components.Pill
import com.forja.app.ui.components.RoundButton
import com.forja.app.ui.components.Segmented
import com.forja.app.ui.components.TopBar
import com.forja.app.ui.components.parseColor
import com.forja.app.ui.components.pressable
import com.forja.app.ui.components.rememberPhoto
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.LocalBarSpace
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.launch

private data class Fact(val id: String, val label: String, val value: String)

/** Los datos que puedes poner en tu tarjeta. Todos salen de tus registros. */
private fun facts(s: Snapshot, st: StreakState): List<Fact> {
    val mon = s.today.minusDays((s.today.dayOfWeek.value - 1).toLong()).toEpochDay()
    val week = s.sessions.filter { it.epochDay >= mon }.map { it.epochDay }.distinct().size
    val ach = Achievements.all(s)
    fun d(n: Int) = if (n == 1) "1 día" else "$n días"
    return listOf(
        Fact("streak", "Racha", d(st.train)), Fact("sessions", "Sesiones", "${s.sessions.size}"),
        Fact("week", "Esta semana", s.profile.activeDays.size.let { if (it > 0) "$week de $it" else "$week" }),
        Fact("minutes", "Minutos", "%,d".format(java.util.Locale("es", "CL"), s.sessions.sumOf { it.minutes })),
        Fact("best", "Mejor racha", d(st.bestTrain)), Fact("food", "Sin chatarra", d(st.food)), Fact("bestfood", "Mejor sin chatarra", d(st.bestFood)),
        Fact("shields", "Escudos", "${st.shields} de 2"), Fact("records", "Récords", "${Stats.strength(s.sets).count { it.improved }}"),
        Fact("achievements", "Logros", "${ach.count { it.earned }} de ${ach.size}"),
    )
}

private val avatarIcons = listOf(
    Triple("dumbbell", "Pesa", Icons.Rounded.FitnessCenter), Triple("fire", "Fuego", Icons.Rounded.LocalFireDepartment),
    Triple("ball", "Básquetbol", Icons.Rounded.SportsBasketball), Triple("bolt", "Rayo", Icons.Rounded.Bolt),
)

/** Perfil: tu tarjeta, a tu gusto, y todo lo tuyo. Lo de la app vive en Ajustes. */
@Composable
fun MeScreen(nav: NavController, onBack: (() -> Unit)?) {
    val repo = LocalRepo.current
    val app = LocalContext.current.applicationContext as com.forja.app.ForjaApp
    val scope = rememberCoroutineScope()
    val streak by repo.streaks.collectAsState(initial = StreakState())
    val profile by repo.profile.collectAsState(initial = Profile())
    val photo by repo.settings.photo.collectAsState(initial = "")
    val saved by repo.settings.look.collectAsState(initial = null)
    val snap by repo.snapshot.collectAsState(initial = null)
    val google by app.backup.state.collectAsState(initial = com.forja.app.backup.BackupState(null, 0))
    var draft by remember { mutableStateOf<ProfileLook?>(null) }
    var photoSheet by remember { mutableStateOf(false) }
    var customize by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val look = draft ?: saved ?: return
    fun change(l: ProfileLook) { draft = l; scope.launch { repo.settings.setLook(l) } }
    val open = { customize = true; scope.launch { scroll.animateScrollTo(0) }; Unit }

    Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding().navigationBarsPadding()) {
        TopBar("Perfil", onBack) { RoundButton(Icons.Rounded.Settings, "Ajustes", Modifier.padding(end = 8.dp)) { nav.navigate("settings") } }
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 18.dp).padding(bottom = 28.dp + LocalBarSpace.current), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.fillMaxWidth().clip(Rx.Card).background(Fx.Surface)) {
                Box {
                    Cover(look.color, look.cover, Modifier.fillMaxWidth().height(138.dp))
                    Row(Modifier.align(Alignment.TopEnd).padding(12.dp).pressable(open).clip(Rx.Round).background(Fx.Surface).heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Edit, null, Modifier.size(19.dp)); Spacer(Modifier.width(7.dp)); Text("Personalizar", style = MaterialTheme.typography.titleSmall)
                    }
                    Box(Modifier.padding(start = 18.dp, top = 86.dp).pressable({ photoSheet = true })) {
                        LookAvatar(profile.name, photo, look, 104.dp)
                        Box(Modifier.align(Alignment.BottomEnd).size(34.dp).clip(CircleShape).background(Fx.Surface).padding(3.dp).clip(CircleShape).background(Fx.Ink), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.PhotoCamera, "Cambiar foto", tint = Fx.OnInk, modifier = Modifier.size(15.dp)) }
                    }
                }
                Column(Modifier.padding(horizontal = 18.dp).padding(top = 8.dp, bottom = 18.dp)) {
                    Text(profile.name.ifBlank { "Tu nombre" }, style = MaterialTheme.typography.headlineMedium)
                    Text(profile.allGoals.joinToString(" y ") { it.label.lowercase() }.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
                    if (look.phrase.isNotBlank()) Text(look.phrase, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 6.dp))
                    val all = snap?.let { s -> remember(s, streak) { facts(s, streak) } }.orEmpty()
                    Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        look.stats.mapNotNull { id -> all.firstOrNull { it.id == id } }.forEach { f ->
                            Column(Modifier.weight(1f).clip(Rx.Small).background(Fx.Surface2).padding(vertical = 12.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(f.value, style = MaterialTheme.typography.titleLarge, maxLines = 1); Text(f.label, style = MaterialTheme.typography.bodySmall, color = Fx.Sub, textAlign = TextAlign.Center)
                            }
                        }
                    }
                    Text("Mejor racha: ${streak.bestTrain} días entrenando y ${streak.bestFood} sin chatarra. Tienes ${streak.shields} de 2 escudos.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub, modifier = Modifier.padding(top = 12.dp))
                }
            }
            snap?.let { s ->
                val earned = remember(s) { Achievements.all(s).filter { it.earned }.sortedByDescending { it.date ?: 0 } }
                val fav = earned.filter { it.id in look.medals }.ifEmpty { earned.take(ProfileLook.MAX) }
                if (fav.isNotEmpty()) ForjaCard(onClick = { nav.navigate("achievements") }) {
                    Text(if (earned.any { it.id in look.medals }) "Mis logros favoritos" else "Mis últimos logros", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        fav.forEach { a -> Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) { Medal(true, 56.dp); Text(a.title, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center) } }
                    }
                }
            }
            Group {
                Entry(Icons.Rounded.Person, "Mis datos", "Objetivo, días, nivel, deportes y salud", Fx.Ember) { nav.navigate("profile") }; Hair()
                Entry(Icons.Rounded.CloudUpload, if (google.email == null) "Iniciar sesión con Google" else "Respaldo con Google", google.email ?: "Para no perder nada si cambias de teléfono", Fx.Sky) { nav.navigate("backup") }; Hair()
                Entry(Icons.Rounded.Groups, "Equipo", "Tus amigos, sus rachas y ánimos", Fx.Blue) { nav.navigate("team") }; Hair()
                Entry(Icons.Rounded.Watch, "Salud y reloj", "Samsung Health, Garmin y otras", Fx.Lime) { nav.navigate("health") }; Hair()
                Entry(Icons.Rounded.Straighten, "Medidas", "Peso, contornos y fotos", Fx.Violet) { nav.navigate("measures") }; Hair()
                Entry(Icons.Rounded.Healing, "Dolor o lesión", "Marca la zona y ajusto tu rutina", Fx.Danger) { nav.navigate("injury") }; Hair()
                Entry(Icons.Rounded.Event, "Clases del gimnasio", "Horario y clases de tu semana", Fx.Pink) { nav.navigate("classes") }
            }
        }
    }
    if (photoSheet) PhotoSheet(photo.isNotBlank(), onDismiss = { photoSheet = false }) { ph -> if (ph.isNotBlank()) change(look.copy(avatar = "")); scope.launch { app.social.setPhoto(ph) } }
    if (customize) CustomizeSheet(look, profile.name, photo, snap, streak, onPhoto = { customize = false; photoSheet = true }, onChange = ::change) { customize = false }
}

/** Fila de un apartado, con su propio color. */
@Composable
internal fun Entry(icon: ImageVector, title: String, sub: String, color: Color, onClick: () -> Unit) {
    Row(Modifier.pressable(onClick).fillMaxWidth().heightIn(min = 68.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Badge(icon, color); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleSmall); Text(sub, style = MaterialTheme.typography.bodySmall, color = Fx.Sub) }
        Icon(Icons.Rounded.ChevronRight, null, tint = Fx.Sub)
    }
}

@Composable
internal fun Badge(icon: ImageVector, color: Color, size: Dp = 44.dp) = Box(Modifier.size(size).clip(CircleShape).background(color.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = color, modifier = Modifier.size(size * 0.53f)) }

@Composable
private fun LookAvatar(name: String, photo: String, look: ProfileLook, size: Dp) {
    val shape = if (look.soft) RoundedCornerShape(size * 0.29f) else CircleShape
    val img = rememberPhoto(photo).takeIf { look.avatar.isBlank() }
    val icon = avatarIcons.firstOrNull { it.first == look.avatar }?.third
    Box(Modifier.size(size).clip(shape).background(Fx.Surface).padding(5.dp).clip(shape).background(parseColor(look.color)), contentAlignment = Alignment.Center) {
        if (img != null) androidx.compose.foundation.Image(img, "Tu foto", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (icon != null) Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.5f))
        else Text(name.trim().firstOrNull()?.uppercase() ?: "?", style = MaterialTheme.typography.displayMedium.copy(fontSize = (size.value * 0.44f).sp), color = Color.White)
    }
}

/** Portada: tu color con un dibujo suave encima. */
@Composable
private fun Cover(color: String, kind: String, modifier: Modifier) {
    val c = parseColor(color)
    Canvas(modifier.clip(androidx.compose.ui.graphics.RectangleShape)) {
        drawRect(c)
        val k = size.height / 138f; val w = Color.White.copy(alpha = 0.18f)
        // El dibujo se ancla a la derecha: a la izquierda va tu foto.
        fun x(v: Float) = size.width - (354f - v) * k
        fun line(vararg v: Float, close: Boolean = false) = Path().apply { v.toList().chunked(2).forEachIndexed { i, (a, b) -> if (i == 0) moveTo(x(a), b * k) else lineTo(x(a), b * k) }; if (close) close() }
        val left = 354f - size.width / k - 30f
        when (kind) {
            "pulse" -> drawPath(line(left, 78f, 90f, 78f, 118f, 20f, 156f, 128f, 194f, 44f, 214f, 78f, 390f, 78f), w, style = Stroke(26f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
            "hills" -> {
                drawPath(line(left, 150f, left, 96f, 50f, 52f, 92f, 80f, 156f, 26f, 214f, 88f, 262f, 60f, 370f, 112f, 370f, 150f, close = true), w)
                drawPath(line(left, 150f, left, 118f, 70f, 86f, 130f, 108f, 210f, 74f, 290f, 112f, 370f, 88f, 370f, 150f, close = true), w)
            }
            "plates" -> listOf(44f, 80f, 118f).forEach { r -> drawCircle(w, r * k, Offset(x(250f), 114f * k), style = Stroke(16f * k)) }
        }
    }
}

@Composable
private fun CustomizeSheet(look: ProfileLook, name: String, photo: String, snap: Snapshot?, streak: StreakState, onPhoto: () -> Unit, onChange: (ProfileLook) -> Unit, onDismiss: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface, scrimColor = Color.Black.copy(alpha = 0.12f)) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 18.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Personalizar", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                Pill("Listo", true) { onDismiss() }
            }
            Box(Modifier.clip(Rx.Round).background(Fx.Surface2)) { SheetTabs(listOf("Portada", "Avatar", "Frase", "Datos"), tab) { tab = it } }
            Column(Modifier.heightIn(min = 250.dp, max = 330.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when (tab) {
                    0 -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            ProfileLook.colors.forEach { (hex, label) ->
                                Box(Modifier.size(48.dp).pressable({ onChange(look.copy(color = hex)) }).semantics { contentDescription = label; selected = look.color == hex }.border(3.dp, if (look.color == hex) Fx.Ink else Color.Transparent, CircleShape).padding(6.dp).clip(CircleShape).background(parseColor(hex)))
                            }
                        }
                        ProfileLook.covers.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { (id, label) ->
                                    Box(Modifier.weight(1f).height(84.dp).pressable({ onChange(look.copy(cover = id)) }).border(3.dp, if (look.cover == id) Fx.Ink else Color.Transparent, Rx.Control).padding(5.dp).clip(Rx.Small)) {
                                        Cover(look.color, id, Modifier.fillMaxSize())
                                        Text(label, style = MaterialTheme.typography.titleSmall, color = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(12.dp))
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val hasPhoto = photo.isNotBlank()
                            AvatarTile(look.avatar.isBlank(), if (hasPhoto) "Foto" else "Inicial", if (hasPhoto) Icons.Rounded.PhotoCamera else null, name, Modifier.weight(1f)) { onChange(look.copy(avatar = "")) }
                            avatarIcons.forEach { (id, label, icon) -> AvatarTile(look.avatar == id, label, icon, name, Modifier.weight(1f)) { onChange(look.copy(avatar = id)) } }
                        }
                        Box(Modifier.clip(Rx.Round).background(Fx.Surface2)) { SheetTabs(listOf("Círculo", "Cuadrado suave"), if (look.soft) 1 else 0) { onChange(look.copy(soft = it == 1)) } }
                        SoftRow(if (photo.isBlank()) "Poner una foto" else "Cambiar o quitar la foto", onPhoto)
                    }
                    2 -> {
                        BasicTextField(look.phrase, { onChange(look.copy(phrase = it.replace("\n", " ").take(60))) }, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = Fx.Text), cursorBrush = SolidColor(Fx.Ember),
                            modifier = Modifier.semantics { contentDescription = "Tu frase" }, decorationBox = { inner ->
                                Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(Rx.Round).background(Fx.Surface2).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) { if (look.phrase.isEmpty()) Text("Escribe tu frase", style = MaterialTheme.typography.bodyLarge, color = Fx.Sub); inner() }
                            })
                        Text("O usa una de estas", style = MaterialTheme.typography.titleSmall)
                        ProfileLook.phrases.forEach { SoftRow(it) { onChange(look.copy(phrase = it)) } }
                    }
                    else -> {
                        Text("Elige hasta 3 datos para tu tarjeta. Llevas ${look.stats.size}.", style = MaterialTheme.typography.bodyMedium)
                        val all = snap?.let { facts(it, streak) }.orEmpty()
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { all.forEach { f -> SoftPill(f.label, f.id in look.stats) { onChange(look.toggleStat(f.id)) } } }
                        val earned = snap?.let { Achievements.all(it).filter { a -> a.earned } }.orEmpty()
                        Text("Logros favoritos", style = MaterialTheme.typography.titleSmall)
                        if (earned.isEmpty()) Text("Cuando ganes un logro, podrás ponerlo aquí.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
                        else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { earned.forEach { a -> SoftPill(a.title, a.id in look.medals) { onChange(look.toggleMedal(a.id)) } } }
                        Text("Esta tarjeta la ves solo tú. Lo que ven tus amigos se cambia en Equipo.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SheetTabs(options: List<String>, selected: Int, onSelect: (Int) -> Unit) = Row(Modifier.fillMaxWidth().padding(4.dp)) {
    options.forEachIndexed { i, t ->
        Box(Modifier.weight(1f).heightIn(min = 46.dp).pressable({ onSelect(i) }).clip(Rx.Round).background(if (i == selected) Fx.Ink else Color.Transparent), contentAlignment = Alignment.Center) { Text(t, style = MaterialTheme.typography.labelMedium, color = if (i == selected) Fx.OnInk else Fx.Text, maxLines = 1) }
    }
}

@Composable
internal fun SoftPill(text: String, on: Boolean, onClick: () -> Unit) = Box(Modifier.pressable(onClick).semantics { selected = on }.clip(Rx.Round).background(if (on) Fx.Ink else Fx.Surface2).heightIn(min = 48.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { Text(text, style = MaterialTheme.typography.labelMedium, color = if (on) Fx.OnInk else Fx.Text) }

@Composable
private fun SoftRow(text: String, onClick: () -> Unit) = Box(Modifier.fillMaxWidth().pressable(onClick).clip(Rx.Round).background(Fx.Surface2).heightIn(min = 50.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) { Text(text, style = MaterialTheme.typography.titleSmall) }

@Composable
private fun AvatarTile(on: Boolean, label: String, icon: ImageVector?, name: String, modifier: Modifier, onClick: () -> Unit) {
    val fg = if (on) Fx.OnInk else Fx.Text
    Box(modifier.aspectRatio(1f).pressable(onClick).semantics { contentDescription = label; selected = on }.clip(Rx.Small).background(if (on) Fx.Ink else Fx.Surface2), contentAlignment = Alignment.Center) {
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(28.dp)) else Text(name.trim().firstOrNull()?.uppercase() ?: "?", style = MaterialTheme.typography.headlineSmall, color = fg)
    }
}
