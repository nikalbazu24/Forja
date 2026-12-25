package com.forja.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx

/** Cómo está la racha hoy: decide el color de la llama y la frase de abajo. */
enum class StreakMood { LIT, WAITING, RESTING, PAUSED }

/**
 * La llama de la racha. Encendida tiembla suave y va en naranjo;
 * en espera (todavía no entrenas hoy) queda gris, para invitarte a encenderla.
 */
@Composable
fun StreakFlame(lit: Boolean, modifier: Modifier = Modifier, height: Dp = 64.dp, still: Boolean = false) {
    val top by animateColorAsState(if (lit) Color(0xFFFFB36B) else Color(0xFFD7D8DE), tween(500), label = "llama1")
    val bottom by animateColorAsState(if (lit) Color(0xFFD2431B) else Color(0xFF9C9DA6), tween(500), label = "llama2")
    val core by animateColorAsState(if (lit) Color(0xFFFFE08A) else Fx.Surface2, tween(500), label = "llama3")
    val t = rememberInfiniteTransition(label = "tiembla")
    val k by t.animateFloat(0f, 1f, infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "k")
    val move = if (lit && !still) k else 0.5f
    Canvas(
        modifier.size(height * 0.8f, height).graphicsLayer {
            transformOrigin = TransformOrigin(0.5f, 0.92f)
            scaleX = 0.98f + 0.06f * move; scaleY = 1.02f - 0.05f * move; rotationZ = -1.5f + 3f * move
        },
    ) {
        val sx = size.width / 64f; val sy = size.height / 80f
        fun p(vararg n: Float) = Path().apply {
            moveTo(n[0] * sx, n[1] * sy)
            var i = 2
            while (i + 5 < n.size) { cubicTo(n[i] * sx, n[i + 1] * sy, n[i + 2] * sx, n[i + 3] * sy, n[i + 4] * sx, n[i + 5] * sy); i += 6 }
            close()
        }
        drawPath(p(32f, 2f, 37f, 16f, 53f, 26f, 53f, 47f, 53f, 64f, 44f, 77f, 32f, 77f, 20f, 77f, 11f, 64f, 11f, 47f, 11f, 35f, 19f, 27f, 23f, 18f, 25f, 28f, 29f, 31f, 32f, 31f, 31f, 21f, 29f, 11f, 32f, 2f), Brush.verticalGradient(listOf(top, bottom)))
        drawPath(p(32f, 40f, 37f, 48f, 43f, 53f, 43f, 61f, 43f, 69f, 38f, 75f, 32f, 75f, 26f, 75f, 21f, 69f, 21f, 61f, 21f, 55f, 26f, 51f, 27f, 45f, 29f, 49f, 31f, 49f, 32f, 40f), core)
    }
}

/**
 * Insignia de racha que va encima del anillo del Inicio: la llama y tus días seguidos, grandes.
 * Cuando entrenas hoy, el número salta y la insignia brilla.
 */
@Composable
fun StreakBadge(days: Int, mood: StreakMood, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    val lit = mood != StreakMood.WAITING
    val jump = remember { Animatable(1f) }
    var seen by remember { mutableStateOf(mood) }
    LaunchedEffect(mood, days) {
        if (seen == StreakMood.WAITING && mood == StreakMood.LIT) { jump.snapTo(0.55f); jump.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = 380f)) }
        seen = mood
    }
    val t = rememberInfiniteTransition(label = "brillo")
    val g by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "g")
    val glow = if (mood == StreakMood.LIT) 10f + 12f * g else 4f
    val say = (if (days == 1) "1 día" else "$days días") + " de racha" + when (mood) { StreakMood.LIT -> ", encendida hoy"; StreakMood.WAITING -> ", entrena hoy para seguirla"; else -> "" }
    Row(
        modifier.clearAndSetSemantics { contentDescription = say }
            .shadow(glow.dp, Rx.Round, ambientColor = Fx.Action, spotColor = Fx.Action)
            .clip(Rx.Round).background(Fx.Surface).pressable(onClick)
            .padding(start = 10.dp, end = 20.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        StreakFlame(lit, height = 52.dp, still = mood != StreakMood.LIT)
        Column {
            Text("$days", modifier = Modifier.graphicsLayer { scaleX = jump.value; scaleY = jump.value; transformOrigin = TransformOrigin(0f, 0.5f) },
                style = MaterialTheme.typography.displayMedium.copy(fontSize = 40.sp, lineHeight = 40.sp, letterSpacing = (-1.4).sp), color = if (mood == StreakMood.LIT) Fx.Ember else Fx.Text)
            Text(if (days == 1) "día de racha" else "días de racha", style = MaterialTheme.typography.labelMedium, color = Fx.Soft)
        }
    }
}

/** Racha de comida sana, chica, al lado del anillo. */
@Composable
fun FoodStreakChip(days: Int, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    Column(
        modifier.clearAndSetSemantics { contentDescription = "Comida sana: ${if (days == 1) "1 día" else "$days días"} seguidos" }
            .clip(Rx.Small).background(Fx.LimeDeep).pressable(onClick).widthIn(min = 52.dp).padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.Eco, null, tint = Fx.Lime, modifier = Modifier.size(20.dp))
        Text("$days", style = MaterialTheme.typography.titleLarge, color = Fx.Lime)
        Text("sano", style = MaterialTheme.typography.labelSmall, color = Fx.Lime)
    }
}

/** Frase de estado bajo el anillo: celebra o invita, nunca reprocha. */
@Composable
fun StreakLine(text: String, mood: StreakMood, modifier: Modifier = Modifier) {
    val (bg, fg) = when (mood) {
        StreakMood.LIT -> Fx.LimeDeep to Fx.Lime
        StreakMood.WAITING -> Fx.EmberDeep to Fx.Ember
        else -> Fx.Surface2 to Fx.Soft
    }
    Text(text, style = MaterialTheme.typography.labelMedium, color = fg, modifier = modifier.clip(Rx.Round).background(bg).padding(horizontal = 14.dp, vertical = 8.dp))
}
