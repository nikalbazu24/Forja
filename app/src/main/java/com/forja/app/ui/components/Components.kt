package com.forja.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forja.app.ui.theme.Display
import com.forja.app.ui.theme.Fx

/** Logo "Latido de brasa". Si [beating] es true, el pulso late. */
@Composable
fun LogoMark(size: Dp, beating: Boolean = false, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "logo")
    val beat by t.animateFloat(
        initialValue = 1f, targetValue = if (beating) 1.06f else 1f,
        animationSpec = infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "beat",
    )
    Canvas(modifier.size(size).scale(beat)) {
        val s = this.size.width / 64f
        drawRoundRect(Fx.Indigo, cornerRadius = CornerRadius(15f * s))
        val hex = Path().apply {
            moveTo(32f * s, 7f * s); lineTo(53f * s, 19f * s); lineTo(53f * s, 45f * s)
            lineTo(32f * s, 57f * s); lineTo(11f * s, 45f * s); lineTo(11f * s, 19f * s); close()
        }
        drawPath(hex, Brush.linearGradient(listOf(Fx.Gold, Fx.Coral, Fx.Magenta), Offset(11f * s, 7f * s), Offset(53f * s, 57f * s)))
        val pulse = Path().apply {
            moveTo(15f * s, 34f * s); lineTo(23f * s, 34f * s); lineTo(27f * s, 25f * s); lineTo(32f * s, 42f * s)
            lineTo(37f * s, 29f * s); lineTo(40f * s, 34f * s); lineTo(49f * s, 34f * s)
        }
        drawPath(pulse, Color.White, style = Stroke(width = 3.6f * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(Color(0xFFFFE38A), radius = 2.6f * s, center = Offset(49f * s, 34f * s))
    }
}

@Composable
fun Wordmark(fontSize: Int = 30, modifier: Modifier = Modifier) {
    Text(
        "FORJA", modifier = modifier,
        style = TextStyle(fontFamily = Display, fontWeight = FontWeight.Normal, fontSize = fontSize.sp, letterSpacing = (fontSize / 8f).sp, brush = Fx.brandH),
    )
}

/** Llama animada que "respira". */
@Composable
fun Flame(size: Dp, modifier: Modifier = Modifier, lit: Boolean = true) {
    val t = rememberInfiniteTransition(label = "flame")
    val sway by t.animateFloat(-3f, 3f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "sway")
    val grow by t.animateFloat(0.97f, 1.05f, infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse), label = "grow")
    Canvas(modifier.size(size)) {
        val w = this.size.width / 24f
        val h = this.size.height / 28f
        val pivot = Offset(this.size.width / 2f, this.size.height * 0.9f)
        rotate(if (lit) sway else 0f, pivot) {
            scale(if (lit) grow else 1f, pivot = pivot) {
                val outer = Path().apply {
                    moveTo(12f * w, 1f * h)
                    cubicTo(13.5f * w, 6f * h, 19f * w, 8.5f * h, 19f * w, 15f * h)
                    cubicTo(19f * w, 19f * h, 16f * w, 22f * h, 12f * w, 22f * h)
                    cubicTo(8f * w, 22f * h, 5f * w, 19f * h, 5f * w, 15f * h)
                    cubicTo(5f * w, 12f * h, 6.5f * w, 10.5f * h, 8f * w, 9f * h)
                    cubicTo(8f * w, 12f * h, 9.4f * w, 13.5f * h, 11f * w, 13.5f * h)
                    cubicTo(11f * w, 8f * h, 10f * w, 5f * h, 12f * w, 1f * h)
                    close()
                }
                drawPath(outer, if (lit) Brush.verticalGradient(listOf(Fx.Gold, Fx.Ember, Fx.Magenta)) else Brush.verticalGradient(listOf(Fx.Line, Fx.Line)))
                val inner = Path().apply {
                    moveTo(12f * w, 13f * h)
                    cubicTo(12.8f * w, 15f * h, 15f * w, 16f * h, 15f * w, 18.5f * h)
                    cubicTo(15f * w, 20.2f * h, 13.7f * w, 21.5f * h, 12f * w, 21.5f * h)
                    cubicTo(10.3f * w, 21.5f * h, 9f * w, 20.2f * h, 9f * w, 18.5f * h)
                    cubicTo(9f * w, 17f * h, 10f * w, 16f * h, 12f * w, 13f * h)
                    close()
                }
                drawPath(inner, if (lit) Color(0xFFFFE38A) else Fx.Surface2)
            }
        }
    }
}

/** Modificador: la tarjeta se hunde suavemente al presionarla. */
@Composable
fun Modifier.pressable(onClick: () -> Unit, enabled: Boolean = true): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.96f else 1f, spring(dampingRatio = 0.55f, stiffness = 600f), label = "press")
    return this.scale(s).clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick)
}

@Composable
fun ForjaCard(
    modifier: Modifier = Modifier.fillMaxWidth(),
    background: Brush? = null,
    color: Color = Fx.Surface,
    border: Color? = null,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    var m = modifier.clip(shape)
    m = if (background != null) m.background(background) else m.background(color)
    if (border != null) m = m.border(BorderStroke(1.dp, border), shape)
    if (onClick != null) m = Modifier.pressable(onClick).then(m)
    Column(m.padding(padding), content = content)
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) {
    val alpha by animateFloatAsState(if (enabled) 1f else 0.4f, label = "btn")
    Row(
        modifier
            .heightIn(min = 56.dp)
            .pressable(onClick, enabled)
            .clip(RoundedCornerShape(999.dp))
            .background(Brush.horizontalGradient(listOf(Fx.Gold.copy(alpha = alpha), Fx.Ember.copy(alpha = alpha), Fx.Magenta.copy(alpha = alpha))))
            .padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, tint = Fx.Bg, modifier = Modifier.size(20.dp)); Box(Modifier.size(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, color = Fx.Bg)
    }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        modifier
            .heightIn(min = 50.dp)
            .pressable(onClick)
            .clip(RoundedCornerShape(999.dp))
            .border(1.dp, Fx.Line, RoundedCornerShape(999.dp))
            .background(Fx.Surface)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, tint = Fx.Text, modifier = Modifier.size(18.dp)); Box(Modifier.size(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, color = Fx.Text)
    }
}

/** Opción seleccionable con animación de color. */
@Composable
fun ChoiceCard(
    title: String,
    subtitle: String? = null,
    selected: Boolean,
    modifier: Modifier = Modifier,
    accent: Color = Fx.Ember,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(if (selected) Fx.EmberDeep else Fx.Surface, tween(220), label = "bg")
    val bd by animateColorAsState(if (selected) accent else Fx.Line, tween(220), label = "bd")
    Column(
        modifier
            .pressable(onClick)
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .border(1.5.dp, bd, RoundedCornerShape(20.dp))
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = Fx.Text)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
    }
}

@Composable
fun Pill(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) Fx.Ember else Fx.Surface, tween(200), label = "pill")
    val fg by animateColorAsState(if (selected) Fx.Bg else Fx.Text, tween(200), label = "pillfg")
    Box(
        modifier
            .pressable(onClick)
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .border(1.dp, if (selected) Fx.Ember else Fx.Line, RoundedCornerShape(999.dp))
            .heightIn(min = 44.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelMedium, color = fg) }
}

@Composable
fun Tag(text: String, color: Color = Fx.Gold, modifier: Modifier = Modifier) {
    Text(
        text, style = MaterialTheme.typography.labelSmall, color = color,
        modifier = modifier.clip(RoundedCornerShape(999.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
fun TopBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = Fx.Text) }
        Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
        actions()
    }
}

/** Anillo de progreso animado (temporizadores y descansos). */
@Composable
fun ProgressRing(progress: Float, size: Dp, stroke: Dp = 12.dp, modifier: Modifier = Modifier, content: @Composable () -> Unit = {}) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(400), label = "ring")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val sw = stroke.toPx()
            val inset = sw / 2
            val arcSize = Size(this.size.width - sw, this.size.height - sw)
            drawArc(Fx.Surface2, 0f, 360f, false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(sw))
            drawArc(Fx.brand, -90f, 360f * p, false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(sw, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

@Composable
fun InfoBox(text: String, color: Color = Fx.Blue, title: String? = null, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(18.dp)).padding(14.dp),
    ) {
        if (title != null) Text(title, style = MaterialTheme.typography.titleSmall, color = color)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
    }
}


/** Consejo del coach con acción opcional (por ejemplo, sumar un día al plan). */
@Composable
fun AdviceCard(advice: com.forja.app.domain.Advice, onAddDay: ((Int) -> Unit)? = null) {
    val color = if (advice.important) Fx.Danger else if (advice.addDay != null) Fx.Ember else Fx.Gold
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(18.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(advice.title, style = MaterialTheme.typography.titleSmall, color = color)
        Text(advice.text, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
        val day = advice.addDay
        if (day != null && onAddDay != null) {
            val name = java.time.DayOfWeek.of(day).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale("es", "CL"))
            PrimaryButton("Sí, sumar el $name", Modifier.fillMaxWidth().padding(top = 4.dp)) { onAddDay(day) }
        }
    }
}
