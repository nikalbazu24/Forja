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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
import com.forja.app.ui.theme.Rx

/** Logo «Latido de brasa» en papel recortado: tres capas de montaña y el pulso encima, con los colores de la paleta. */
@Composable
fun LogoMark(size: Dp, beating: Boolean = false, modifier: Modifier = Modifier, look: com.forja.app.domain.Look = Fx.look) {
    val mark = look.mark.map { Color(it) }; val dark = Color(com.forja.app.domain.Looks.shadow(look))
    val beat = if (beating) {
        val t = rememberInfiniteTransition(label = "logo")
        t.animateFloat(1f, 1.06f, infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "beat").value
    } else 1f
    Canvas(modifier.size(size).scale(beat).semantics { contentDescription = "Forja" }) {
        val s = this.size.width / 64f
        fun path(vararg v: Float) = Path().apply { v.toList().chunked(2).forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * s, y * s) else lineTo(x * s, y * s) }; close() }
        val hex = path(32f, 3f, 57f, 17f, 57f, 46f, 32f, 60f, 7f, 46f, 7f, 17f)
        drawPath(path(32f, 6f, 57f, 20f, 57f, 48f, 32f, 63f, 7f, 48f, 7f, 20f), Color(0x40102A33))
        drawPath(hex, mark[0])
        clipPath(hex) {
            fun layer(c: Color, vararg v: Float) {
                translate(top = -1.6f * s) { drawPath(path(*v, 64f, 64f, 0f, 64f), dark.copy(alpha = 0.2f)) }
                drawPath(path(*v, 64f, 64f, 0f, 64f), c)
            }
            layer(mark[1], 0f, 34f, 14f, 22f, 23f, 28f, 36f, 13f, 48f, 28f, 54f, 23f, 64f, 32f)
            layer(mark[2], 0f, 42f, 17f, 32f, 27f, 38f, 39f, 28f, 49f, 38f, 64f, 31f)
            layer(mark[3], 0f, 54f, 18f, 46f, 34f, 50f, 64f, 43f)
        }
        val pulse = Path().apply {
            moveTo(12f * s, 35f * s); lineTo(21f * s, 35f * s); lineTo(25f * s, 25f * s); lineTo(31f * s, 44f * s)
            lineTo(36f * s, 30f * s); lineTo(39f * s, 35f * s); lineTo(52f * s, 35f * s)
        }
        val st = Stroke(width = 4.6f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        translate(top = 1.7f * s) { drawPath(pulse, dark.copy(alpha = 0.4f), style = st) }
        drawPath(pulse, Color.White, style = st)
    }
}

@Composable
fun Wordmark(fontSize: Int = 30, modifier: Modifier = Modifier, color: Color = Fx.Text) {
    Text("FORJA", modifier = modifier, color = color, style = TextStyle(fontFamily = Display, fontWeight = FontWeight.Normal, fontSize = fontSize.sp, letterSpacing = (fontSize / 18f).sp))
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
                drawPath(outer, if (lit) Brush.verticalGradient(Fx.MuscleOn) else Brush.verticalGradient(listOf(Fx.Line, Fx.Line)))
                val inner = Path().apply {
                    moveTo(12f * w, 13f * h)
                    cubicTo(12.8f * w, 15f * h, 15f * w, 16f * h, 15f * w, 18.5f * h)
                    cubicTo(15f * w, 20.2f * h, 13.7f * w, 21.5f * h, 12f * w, 21.5f * h)
                    cubicTo(10.3f * w, 21.5f * h, 9f * w, 20.2f * h, 9f * w, 18.5f * h)
                    cubicTo(9f * w, 17f * h, 10f * w, 16f * h, 12f * w, 13f * h)
                    close()
                }
                drawPath(inner, if (lit) Fx.FireCore else Fx.Surface2)
            }
        }
    }
}

/** Modificador: la tarjeta se hunde suavemente al presionarla. */
@Composable
fun Modifier.pressable(onClick: () -> Unit, enabled: Boolean = true): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.98f else 1f, spring(dampingRatio = 0.55f, stiffness = 600f), label = "press")
    return this.scale(s).clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
}

/** Hoja de papel: superficie con una sombra corta. Es la única tarjeta de la app. */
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
    var m = modifier.sheet(color)
    if (background != null) m = m.background(background)
    if (border != null) m = m.border(BorderStroke(1.5.dp, border), Rx.Card)
    if (onClick != null) m = Modifier.pressable(onClick).then(m)
    Column(m.padding(padding), content = content)
}

/** Superficie del sistema: limpia, sin sombras. El contraste con el fondo basta. */
fun Modifier.sheet(color: Color, shape: androidx.compose.ui.graphics.Shape = Rx.Card, @Suppress("UNUSED_PARAMETER") elevation: Dp = 0.dp): Modifier = this.clip(shape).background(color)

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

/** Acción principal: una por pantalla. En tinta cuando la pantalla ya tiene color de sobra. */
@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, ink: Boolean = false, onClick: () -> Unit) {
    val fill = if (!enabled) Fx.Surface2 else if (ink) Fx.Ink else Fx.Action
    val on = if (!enabled) Fx.Sub else if (ink) Fx.OnInk else Fx.OnAction
    Row(
        modifier.pressable(onClick, enabled).clip(Rx.Round).background(fill).heightIn(min = 60.dp).padding(horizontal = 22.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, tint = on, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, color = on, textAlign = TextAlign.Center)
    }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        modifier.pressable(onClick).clip(Rx.Round).border(1.5.dp, Fx.Line, Rx.Round).background(Fx.Surface).heightIn(min = 52.dp).padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, tint = Fx.Text, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, color = Fx.Text, textAlign = TextAlign.Center)
    }
}

/** Botón redondo con ícono. */
@Composable
fun RoundButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, size: Dp = 48.dp, color: Color = Fx.Surface, tint: Color = Fx.Text, enabled: Boolean = true, onClick: () -> Unit) {
    Box(modifier.size(size).pressable(onClick, enabled).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = if (enabled) tint else Fx.Sub.copy(alpha = 0.5f), modifier = Modifier.size(22.dp))
    }
}

/** Anillo por tramos: cada tramo es algo que se puede contar (un día, una serie). */
@Composable
fun SegRing(total: Int, done: Int, size: Dp, stroke: Dp, label: String, modifier: Modifier = Modifier, disc: Color? = null, discGap: Dp = 0.dp, content: @Composable () -> Unit = {}) {
    val n = total.coerceAtLeast(1)
    val p by animateFloatAsState(done.coerceIn(0, n).toFloat(), tween(500, easing = FastOutSlowInEasing), label = "seg")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size).semantics { contentDescription = label }) {
            val sw = stroke.toPx(); val r = (this.size.width - sw) / 2f; val o = Offset(sw / 2, sw / 2); val sz = Size(r * 2, r * 2)
            if (disc != null) drawCircle(disc, r - sw / 2 - discGap.toPx())
            val gap = if (n == 1) 0f else (Math.toDegrees((sw / r).toDouble()).toFloat() + 5f)
            val each = 360f / n
            for (i in 0 until n) {
                val from = -90f + i * each + gap / 2; val sweep = each - gap
                drawArc(Fx.Track, from, sweep, false, o, sz, style = Stroke(sw, cap = StrokeCap.Round))
                val f = (p - i).coerceIn(0f, 1f)
                if (f > 0.02f) drawArc(Fx.Ring, from, sweep * f, false, o, sz, style = Stroke(sw, cap = StrokeCap.Round))
            }
        }
        content()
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
            .clip(Rx.Control)
            .background(bg)
            .border(1.5.dp, bd, Rx.Control)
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
    val bg by animateColorAsState(if (selected) Fx.Ink else Fx.Surface, tween(200), label = "pill")
    val fg by animateColorAsState(if (selected) Fx.OnInk else Fx.Text, tween(200), label = "pillfg")
    Box(
        modifier
            .pressable(onClick)
            .clip(Rx.Round)
            .background(bg)
            .heightIn(min = 44.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelMedium, color = fg) }
}

@Composable
fun Tag(text: String, color: Color = Fx.Gold, modifier: Modifier = Modifier) {
    Text(
        text, style = MaterialTheme.typography.labelSmall, color = color,
        modifier = modifier.clip(Rx.Control).background(color.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = if (onBack == null) 20.dp else 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) { RoundButton(Icons.AutoMirrored.Filled.ArrowBack, "Volver", onClick = onBack); Spacer(Modifier.width(14.dp)) }
        Text(title, style = if (onBack == null) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineLarge.copy(fontSize = 24.sp, lineHeight = 28.sp), modifier = Modifier.weight(1f))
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
            drawArc(Fx.Track, 0f, 360f, false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(sw))
            drawArc(Fx.Ring, -90f, 360f * p, false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(sw, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

@Composable
fun InfoBox(text: String, color: Color = Fx.Blue, title: String? = null, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().clip(Rx.Control).background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.35f), Rx.Control).padding(14.dp),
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
        Modifier.fillMaxWidth().clip(Rx.Control).background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.35f), Rx.Control).padding(14.dp),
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
