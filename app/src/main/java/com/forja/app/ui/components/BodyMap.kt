package com.forja.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.forja.app.data.Muscle
import com.forja.app.ui.theme.Fx

/**
 * Silueta de frente y espalda con los músculos que trabaja el ejercicio iluminados:
 * principales en brasa (laten), secundarios en dorado.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BodyMap(primary: List<Muscle>, secondary: List<Muscle>, modifier: Modifier = Modifier, showLegend: Boolean = true) {
    val t = rememberInfiniteTransition(label = "muscle")
    val glow by t.animateFloat(0.65f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(1.05f)) {
            val figW = size.width / 2f
            val scale = minOf(figW / 100f, size.height / 200f)
            val offX = (figW - 100f * scale) / 2f
            fun colorFor(m: Muscle): Color = when (m) {
                in primary -> Fx.Ember.copy(alpha = glow)
                in secondary -> Fx.Gold.copy(alpha = 0.55f)
                else -> Fx.Line
            }
            // Frente
            drawFigure(offX, scale) { r, o -> base(r, o) }
            drawFigure(offX, scale) { r, o -> front(r, o, ::colorFor) }
            if (Muscle.HEART in primary || Muscle.HEART in secondary) {
                drawFigure(offX, scale) { r, o -> heart(r, o, if (Muscle.HEART in primary) Color(0xFFFF4F6E).copy(alpha = glow) else Fx.Gold.copy(alpha = 0.6f)) }
            }
            // Espalda
            drawFigure(figW + offX, scale) { r, o -> base(r, o) }
            drawFigure(figW + offX, scale) { r, o -> back(r, o, ::colorFor) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            Text("Frente", style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
            Text("Espalda", style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
        }
        if (showLegend) {
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                primary.forEach { Tag(it.label, Fx.Ember) }
                secondary.forEach { Tag(it.label, Fx.Gold) }
            }
        }
    }
}

private typealias Rr = (x1: Float, y1: Float, x2: Float, y2: Float, Color, Float) -> Unit
private typealias Ov = (cx: Float, cy: Float, rx: Float, ry: Float, Color) -> Unit

private fun DrawScope.drawFigure(dx: Float, s: Float, block: DrawScope.(Rr, Ov) -> Unit) {
    val rr: Rr = { x1, y1, x2, y2, c, rad ->
        drawRoundRect(c, topLeft = Offset(dx + x1 * s, y1 * s), size = Size((x2 - x1) * s, (y2 - y1) * s), cornerRadius = CornerRadius(rad * s))
    }
    val ov: Ov = { cx, cy, rx, ry, c ->
        drawOval(c, topLeft = Offset(dx + (cx - rx) * s, (cy - ry) * s), size = Size(rx * 2 * s, ry * 2 * s))
    }
    block(rr, ov)
}

private val BASE = Color(0xFF24262C)

private fun base(r: Rr, o: Ov) {
    o(50f, 14f, 10f, 11f, BASE)                  // cabeza
    r(45f, 22f, 55f, 32f, BASE, 3f)              // cuello
    r(29f, 31f, 71f, 104f, BASE, 14f)            // torso
    r(13f, 35f, 28f, 104f, BASE, 7f)             // brazo izq
    r(72f, 35f, 87f, 104f, BASE, 7f)             // brazo der
    r(32f, 100f, 49f, 194f, BASE, 8f)            // pierna izq
    r(51f, 100f, 68f, 194f, BASE, 8f)            // pierna der
}

private fun front(r: Rr, o: Ov, c: (Muscle) -> Color) {
    o(25f, 41f, 9f, 7f, c(Muscle.SHOULDERS)); o(75f, 41f, 9f, 7f, c(Muscle.SHOULDERS))
    r(33f, 38f, 49f, 56f, c(Muscle.CHEST), 6f); r(51f, 38f, 67f, 56f, c(Muscle.CHEST), 6f)
    r(15f, 50f, 26f, 72f, c(Muscle.BICEPS), 5f); r(74f, 50f, 85f, 72f, c(Muscle.BICEPS), 5f)
    r(14f, 76f, 25f, 100f, c(Muscle.FOREARMS), 5f); r(75f, 76f, 86f, 100f, c(Muscle.FOREARMS), 5f)
    r(41f, 60f, 59f, 97f, c(Muscle.ABS), 6f)
    r(33f, 62f, 39f, 94f, c(Muscle.OBLIQUES), 3f); r(61f, 62f, 67f, 94f, c(Muscle.OBLIQUES), 3f)
    r(34f, 108f, 47f, 152f, c(Muscle.QUADS), 6f); r(53f, 108f, 66f, 152f, c(Muscle.QUADS), 6f)
    r(47f, 106f, 49.5f, 132f, c(Muscle.ADDUCTORS), 1f); r(50.5f, 106f, 53f, 132f, c(Muscle.ADDUCTORS), 1f)
    r(36f, 160f, 46f, 186f, c(Muscle.CALVES).copy(alpha = 0.5f), 5f); r(54f, 160f, 64f, 186f, c(Muscle.CALVES).copy(alpha = 0.5f), 5f)
}

private fun back(r: Rr, o: Ov, c: (Muscle) -> Color) {
    r(38f, 30f, 62f, 46f, c(Muscle.TRAPS), 8f)
    o(25f, 41f, 9f, 7f, c(Muscle.SHOULDERS)); o(75f, 41f, 9f, 7f, c(Muscle.SHOULDERS))
    r(32f, 47f, 48f, 80f, c(Muscle.BACK), 8f); r(52f, 47f, 68f, 80f, c(Muscle.BACK), 8f)
    r(15f, 50f, 26f, 72f, c(Muscle.TRICEPS), 5f); r(74f, 50f, 85f, 72f, c(Muscle.TRICEPS), 5f)
    r(14f, 76f, 25f, 100f, c(Muscle.FOREARMS), 5f); r(75f, 76f, 86f, 100f, c(Muscle.FOREARMS), 5f)
    r(41f, 82f, 59f, 98f, c(Muscle.LOWER_BACK), 5f)
    o(41f, 111f, 9f, 9f, c(Muscle.GLUTES)); o(59f, 111f, 9f, 9f, c(Muscle.GLUTES))
    r(34f, 123f, 47f, 153f, c(Muscle.HAMSTRINGS), 6f); r(53f, 123f, 66f, 153f, c(Muscle.HAMSTRINGS), 6f)
    r(35f, 158f, 47f, 186f, c(Muscle.CALVES), 6f); r(53f, 158f, 65f, 186f, c(Muscle.CALVES), 6f)
}

private fun heart(r: Rr, o: Ov, color: Color) {
    o(55f, 45f, 4f, 4f, color); o(61f, 45f, 4f, 4f, color)
    r(53.5f, 45f, 62.5f, 52f, color, 4f)
}

