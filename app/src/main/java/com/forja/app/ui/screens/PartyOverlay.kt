package com.forja.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forja.app.data.Party
import com.forja.app.domain.PudoMood
import com.forja.app.ui.components.Pudo
import com.forja.app.ui.components.pressable
import com.forja.app.ui.theme.Rx

private val ink = Color(0xFF18181B)

/** Primera vez del día que entrenas: Pudo salta y muestra tu racha. Aparece después de la encuesta. */
@Composable
internal fun PartyScreen(p: Party, onClose: () -> Unit) {
    BackHandler { onClose() }
    val pop = remember { Animatable(0.7f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 320f)) }
    Column(
        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFFFFE7A8), Color(0xFFFFC25F))))
            .clickable(remember { MutableInteractionSource() }, null) {}.systemBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Pudo(PudoMood.PROUD, Modifier.widthIn(max = 340.dp).fillMaxWidth().graphicsLayer { scaleX = pop.value; scaleY = pop.value }, moving = true)
            Text(if (p.streak <= 1) "¡Primer día de racha!" else "¡Racha de ${p.streak} días!", style = MaterialTheme.typography.displayMedium.copy(fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.8).sp), color = ink, textAlign = TextAlign.Center)
            Text("${p.title}, ${p.minutes} ${if (p.minutes == 1) "minuto" else "minutos"}", style = MaterialTheme.typography.titleMedium, color = ink, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            if (p.best) Text("Es tu mejor racha hasta ahora", style = MaterialTheme.typography.bodyLarge, color = ink, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
        }
        Box(Modifier.fillMaxWidth().pressable(onClose).clip(Rx.Round).background(ink).heightIn(min = 60.dp), contentAlignment = Alignment.Center) { Text("Seguir", style = MaterialTheme.typography.titleMedium, color = Color.White) }
    }
}
