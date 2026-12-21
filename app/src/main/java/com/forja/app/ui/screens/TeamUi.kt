@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forja.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.forja.app.data.FlameLevel
import com.forja.app.data.FriendProfile
import com.forja.app.data.Sport
import com.forja.app.ui.components.Avatar
import com.forja.app.ui.components.PrimaryButton
import com.forja.app.ui.components.SecondaryButton
import com.forja.app.ui.components.parseColor
import com.forja.app.ui.components.pressable
import com.forja.app.ui.theme.Fx
import java.time.LocalDate
import java.time.temporal.IsoFields

private data class Station(val id: String, val name: String, val color: Color, val icon: ImageVector)

private val stations = listOf(
    Station("rack", "Rack de pesas", Fx.Ember, Icons.Rounded.FitnessCenter),
    Station("court", "Cancha", Color(0xFF5DA9FF), Icons.Rounded.SportsBasketball),
    Station("cardio", "Pista de cardio", Color(0xFFB78CFF), Icons.Rounded.DirectionsRun),
    Station("mat", "Colchonetas", Fx.Lime, Icons.Rounded.SelfImprovement),
)

/** Nivel de la ficha según la racha. */
fun tierOf(streak: Int): Pair<String, Color> = when (FlameLevel.of(streak)) {
    FlameLevel.NONE -> "NUEVO" to Fx.Sub
    FlameLevel.SPARK -> "CHISPA" to Fx.Gold
    FlameLevel.FIRE -> "BRASA" to Fx.Ember
    FlameLevel.LEGEND -> "LEYENDA" to Fx.Magenta
}

/** Apodo según lo que más hace. */
fun roleOf(f: FriendProfile): String {
    val sport = f.sports.firstNotNullOfOrNull { runCatching { Sport.valueOf(it) }.getOrNull() }
    return when {
        f.streak >= 30 -> "Máquina de constancia"
        f.activeTotal >= 10 && f.perfectTotal * 2 >= f.activeTotal -> "Maestro del día perfecto"
        f.food >= 14 -> "Cero chatarra"
        sport != null -> "Fan del ${sport.label.lowercase()}"
        f.activeTotal < 7 -> "Empezando fuerte"
        f.streak == 0 && f.best >= 7 -> "Volviendo al ruedo"
        else -> "Forjando su camino"
    }
}

private fun statusOf(f: FriendProfile): String = when {
    f.perfectToday -> "Hoy cerró un día perfecto."
    f.trainedToday -> when (f.station) {
        "court" -> "Hoy jugó su deporte."
        "cardio" -> "Hoy hizo cardio."
        "mat" -> "Hoy hizo movilidad o descanso activo."
        else -> "Hoy entrenó en el gimnasio."
    }
    f.streak > 0 -> "Aún no entrena hoy. Su racha de ${f.streak} días está en juego."
    else -> "Aún no entrena hoy. Un empujón le vendría bien."
}

/** El Gimnasio de hoy: cada uno en la estación de lo que hizo; los que faltan, en La Banca. */
@Composable
fun GymCard(team: List<FriendProfile>, meId: String?, onOpen: (FriendProfile) -> Unit, onCheerBench: () -> Unit) {
    var cheered by remember { mutableStateOf(false) }
    val inGym = team.filter { it.trainedToday }
    val bench = team.filter { !it.trainedToday }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Fx.Surface).border(1.5.dp, Fx.Line, RoundedCornerShape(26.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("El Gimnasio, hoy", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Text("${inGym.size} de ${team.size} entrenaron", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        }
        stations.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { st ->
                    val people = inGym.filter { (it.station.ifBlank { "rack" }) == st.id }
                    Column(
                        Modifier.weight(1f).heightIn(min = 96.dp).clip(RoundedCornerShape(18.dp)).background(st.color.copy(alpha = 0.09f)).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(st.icon, null, tint = st.color, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                            Text(st.name, style = MaterialTheme.typography.labelMedium, color = st.color, maxLines = 1)
                        }
                        if (people.isEmpty()) Text("Libre", style = MaterialTheme.typography.bodySmall, color = Fx.Sub.copy(alpha = 0.6f))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            people.forEach { f ->
                                Box(Modifier.pressable({ onOpen(f) })) { Avatar(f.name, f.photo, f.color, 40.dp, f.streak) }
                            }
                        }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Fx.Bg).border(1.5.dp, Fx.Line, RoundedCornerShape(18.dp)).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("LA BANCA", style = MaterialTheme.typography.labelMedium, color = Fx.Sub)
            Spacer(Modifier.width(10.dp))
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (bench.isEmpty()) Text("¡Vacía! Todos entrenaron 💪", style = MaterialTheme.typography.bodySmall, color = Fx.Lime)
                bench.forEach { f -> Box(Modifier.alpha(0.55f).pressable({ onOpen(f) })) { Avatar(f.name, f.photo, f.color, 36.dp, f.streak, lit = false) } }
            }
            val others = bench.filter { it.id != meId }
            if (others.isNotEmpty()) Text(
                if (cheered) "¡Enviado!" else "Dar ánimo", style = MaterialTheme.typography.labelMedium, color = Fx.Bg,
                modifier = Modifier.heightIn(min = 36.dp).pressable({ if (!cheered) { cheered = true; onCheerBench() } }).clip(RoundedCornerShape(999.dp))
                    .background(if (cheered) Fx.Lime else Fx.Gold).padding(horizontal = 12.dp, vertical = 9.dp),
            )
        }
    }
}

/** Spotter de la semana: un compañero fijo por semana, elegido igual en ambos teléfonos. */
fun spotterFor(me: FriendProfile?, friends: List<FriendProfile>): FriendProfile? {
    if (me == null || friends.isEmpty()) return null
    val today = LocalDate.now()
    val wk = today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) + today.get(IsoFields.WEEK_BASED_YEAR) * 100
    return friends.minByOrNull { f -> listOf(me.id, f.id).sorted().joinToString("|").plus(wk).hashCode() }
}

@Composable
fun SpotterCard(me: FriendProfile, spotter: FriendProfile, onOpen: () -> Unit) {
    val blue = Color(0xFF5DA9FF)
    val duo = (0 until 7).map { me.week.getOrElse(it) { false } && spotter.week.getOrElse(it) { false } }
    val todayIdx = LocalDate.now().dayOfWeek.value - 1
    Column(
        Modifier.fillMaxWidth().pressable(onOpen).clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(blue.copy(alpha = 0.16f), Fx.Surface)))
            .border(1.5.dp, blue.copy(alpha = 0.4f), RoundedCornerShape(26.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("TU SPOTTER DE LA SEMANA", style = MaterialTheme.typography.labelMedium, color = blue)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(80.dp)) {
                Avatar(me.name, me.photo, me.color, 46.dp, me.streak)
                Box(Modifier.offset(x = 32.dp)) { Avatar(spotter.name, spotter.photo, spotter.color, 46.dp, spotter.streak) }
            }
            Column(Modifier.weight(1f)) {
                Text("Tú + ${spotter.name}", style = MaterialTheme.typography.titleMedium)
                Text("Racha en dupla: suma cuando entrenan los dos el mismo día", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${duo.count { it }}", style = MaterialTheme.typography.headlineLarge, color = blue)
                Text("días", style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            "LMXJVSD".forEachIndexed { i, l ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(
                        when { duo[i] -> blue; i == todayIdx -> blue.copy(alpha = 0.3f); else -> Fx.Line }))
                    Text(l.toString(), style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
                }
            }
        }
    }
}

private data class Pact(val name: String, val done: Int, val goal: Int, val unit: String)

private fun pactsFor(team: List<FriendProfile>): List<Pact> {
    val n = team.size.coerceAtLeast(1)
    return listOf(
        Pact("Entre todos: ${maxOf(6, n * 3)} entrenamientos esta semana", team.sumOf { it.weekActive }, maxOf(6, n * 3), "entrenamientos"),
        Pact("Hoy entrena todo el equipo", team.count { it.trainedToday }, n, "personas"),
        Pact("Días perfectos hoy: entrenar y comer sano", team.count { it.perfectToday }, n, "personas"),
        Pact("Sumar ${n * 15} días de racha entre todos", team.sumOf { it.streak }, n * 15, "días"),
    )
}

@Composable
fun PactCard(team: List<FriendProfile>, index: Int, onNext: () -> Unit) {
    val all = pactsFor(team)
    val p = all[index.mod(all.size)]
    val pct = (p.done / p.goal.toFloat()).coerceIn(0f, 1f)
    val daysLeft = 7 - LocalDate.now().dayOfWeek.value
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Fx.Surface).border(1.5.dp, Fx.Line, RoundedCornerShape(26.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Pacto del equipo", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Text(if (daysLeft == 0) "último día" else "quedan $daysLeft días", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        }
        Text(p.name, style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
        Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(Fx.Bg)) {
            Box(Modifier.fillMaxWidth(pct).height(14.dp).clip(RoundedCornerShape(7.dp)).background(Brush.horizontalGradient(listOf(Fx.Gold, Fx.Ember, Fx.Magenta))))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (p.done >= p.goal) "¡Pacto cumplido! 🔥" else "${p.done} / ${p.goal} ${p.unit}", style = MaterialTheme.typography.titleSmall,
                color = if (p.done >= p.goal) Fx.Lime else Fx.Text, modifier = Modifier.weight(1f))
            Text("Cambiar pacto", style = MaterialTheme.typography.labelLarge, color = Fx.Ember, modifier = Modifier.pressable(onNext).padding(8.dp))
        }
    }
}

@Composable
fun TeamCards(team: List<FriendProfile>, meId: String?, onOpen: (FriendProfile) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        team.sortedByDescending { it.streak }.forEach { f ->
            val (tier, tc) = tierOf(f.streak)
            val accent = parseColor(f.color)
            Column(
                Modifier.width(152.dp).pressable({ onOpen(f) }).clip(RoundedCornerShape(22.dp))
                    .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.25f), Fx.Surface)))
                    .border(2.dp, tc, RoundedCornerShape(22.dp)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tier, style = MaterialTheme.typography.labelSmall, color = tc, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.LocalFireDepartment, null, tint = tc, modifier = Modifier.size(14.dp))
                    Text("${f.streak}", style = MaterialTheme.typography.titleLarge)
                }
                Box(Modifier.align(Alignment.CenterHorizontally)) { Avatar(f.name, f.photo, f.color, 66.dp, f.streak) }
                Text(if (f.id == meId) "Tú" else f.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 1)
                Text(roleOf(f), style = MaterialTheme.typography.labelSmall, color = Fx.Sub, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 2)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    Text("${f.activeTotal} días", style = MaterialTheme.typography.labelSmall, color = Fx.Soft)
                    Text("${f.perfectTotal} perfectos", style = MaterialTheme.typography.labelSmall, color = Fx.Soft)
                }
            }
        }
    }
}

/** Vista rápida de un compañero, al tocarlo en El Gimnasio o en las fichas. */
@Composable
fun QuickFriendSheet(f: FriendProfile, isMe: Boolean, onDismiss: () -> Unit, onCheer: () -> Unit, onProfile: () -> Unit) {
    val (tier, tc) = tierOf(f.streak)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Fx.Surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Avatar(f.name, f.photo, f.color, 80.dp, f.streak, lit = f.trainedToday)
            Text(if (isMe) "Tú" else f.name, style = MaterialTheme.typography.headlineSmall)
            Text("$tier · ${roleOf(f)}", style = MaterialTheme.typography.labelMedium, color = tc)
            if (f.motto.isNotBlank()) Text("“${f.motto}”", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub, textAlign = TextAlign.Center)
            Text(statusOf(f), style = MaterialTheme.typography.bodyMedium, color = Fx.Soft, textAlign = TextAlign.Center)
            if (!isMe) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(if (f.trainedToday) "¡Pump! 🔥" else "¡Una más! 💪", Modifier.weight(1f), onClick = onCheer)
                PrimaryButton("Ver ficha", Modifier.weight(1f), onClick = onProfile)
            }
        }
    }
}
