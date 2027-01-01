package com.forja.app.ui.screens

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forja.app.ui.theme.Display
import com.forja.app.ui.theme.Fx
import kotlinx.coroutines.delay

/** Estado de la entrada: se ve una vez al abrir la app, o cuando la pides en Ajustes. */
object IntroState {
    var pending by mutableStateOf(false)
    var replay by mutableStateOf(false)
}

private const val INTRO_MS = 2900f

/** La entrada: un latido cruza la pantalla, arma el hexágono del ícono, late y aparece el nombre. Un toque la salta. */
@Composable
fun IntroScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val done by rememberUpdatedState(onDone)
    val still = remember { runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f) == 0f }
    val t = remember { Animatable(if (still) INTRO_MS else 0f) }
    LaunchedEffect(Unit) {
        if (still) delay(700) else t.animateTo(INTRO_MS, tween(INTRO_MS.toInt(), easing = LinearEasing))
        done()
    }
    IntroFrame({ t.value }, Modifier.clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Saltar la animación") { done() })
}

private val Pop = CubicBezierEasing(0.2f, 1.5f, 0.4f, 1f)
private val Rise = CubicBezierEasing(0.2f, 1.2f, 0.4f, 1f)

/** Un instante de la entrada, en milisegundos. */
@Composable
fun IntroFrame(time: () -> Float, modifier: Modifier = Modifier) {
    fun part(from: Float, len: Float, e: Easing = FastOutSlowInEasing) = e.transform(((time() - from) / len).coerceIn(0f, 1f))
    val glow = Fx.Glow; val ring = Fx.Ring; val ink = Fx.Text
    val mark = Fx.look.mark.map { Color(it) }; val shade = Color(com.forja.app.domain.Looks.shadow(Fx.look))
    Box(modifier.fillMaxSize().background(Fx.Bg).clearAndSetSemantics { contentDescription = "Forja" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val u = 2.8.dp.toPx()                                       // una unidad del ícono (de 64)
            val c = Offset(size.width / 2, size.height / 2 - 40.dp.toPx())
            drawRect(Brush.radialGradient(listOf(glow, glow.copy(alpha = 0f)), c, 280.dp.toPx()))

            // El latido que cruza la pantalla.
            val gone = part(750f, 300f)
            if (gone < 1f) {
                fun x(v: Float) = c.x + (v - 195f).dp.toPx()
                fun y(v: Float) = c.y + (v - 370f).dp.toPx()
                val line = Path().apply { moveTo(-20f, y(372f)); listOf(130f to 372f, 148f to 326f, 176f to 424f, 200f to 346f, 214f to 372f).forEach { (a, b) -> lineTo(x(a), y(b)) }; lineTo(size.width + 20f, y(372f)) }
                drawPath(cut(line, part(0f, 750f)), Fx.Action.copy(alpha = 1f - gone), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            // La onda que deja el golpe.
            val wave = part(1800f, 800f, LinearOutSlowInEasing)
            if (wave > 0f && wave < 1f) drawCircle(ring.copy(alpha = 0.8f * (1f - wave)), 92.dp.toPx() * (0.55f + 2.05f * wave), c, style = Stroke(5.dp.toPx()))

            val pop = part(600f, 600f, Pop)
            if (pop > 0f) {
                val b = ((time() - 1700f) / 500f).coerceIn(0f, 1f)
                val beat = 1f + 0.09f * (if (b < 0.35f) b / 0.35f else (1f - b) / 0.65f)
                scale(pop * beat, c) {
                    translate(c.x - 32f * u, c.y - 31.5f * u) {
                        fun poly(dy: Float, vararg v: Float) = Path().apply { v.toList().chunked(2).forEachIndexed { i, (a, d) -> if (i == 0) moveTo(a * u, (d + dy) * u) else lineTo(a * u, (d + dy) * u) }; close() }
                        val hex = floatArrayOf(32f, 3f, 57f, 17f, 57f, 46f, 32f, 60f, 7f, 46f, 7f, 17f)
                        drawPath(poly(3.4f, *hex), shade.copy(alpha = 0.22f))
                        clipPath(poly(0f, *hex)) {
                            drawRect(mark[0], Offset.Zero, androidx.compose.ui.geometry.Size(64f * u, 64f * u))
                            fun layer(at: Float, color: Color, vararg v: Float) {
                                val dy = 64f * (1f - part(at, 500f, Rise))
                                val pts = v + floatArrayOf(64f, 80f, 0f, 80f)
                                drawPath(poly(dy - 1.6f, *pts), shade.copy(alpha = 0.2f)); drawPath(poly(dy, *pts), color)
                            }
                            layer(850f, mark[1], 0f, 34f, 14f, 22f, 23f, 28f, 36f, 13f, 48f, 28f, 54f, 23f, 64f, 32f)
                            layer(970f, mark[2], 0f, 42f, 17f, 32f, 27f, 38f, 39f, 28f, 49f, 38f, 64f, 31f)
                            layer(1090f, mark[3], 0f, 54f, 18f, 46f, 34f, 50f, 64f, 43f)
                        }
                        val drawn = part(1300f, 450f, LinearOutSlowInEasing)
                        if (drawn > 0f) {
                            val pulse = Path().apply { moveTo(12f * u, 35f * u); listOf(21f to 35f, 25f to 25f, 31f to 44f, 36f to 30f, 39f to 35f, 52f to 35f).forEach { (a, d) -> lineTo(a * u, d * u) } }
                            val st = Stroke(4.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round); val p = cut(pulse, drawn)
                            translate(top = 1.7f * u) { drawPath(p, shade.copy(alpha = 0.4f), style = st) }
                            drawPath(p, Color.White, style = st)
                        }
                    }
                }
            }
        }
        Row(Modifier.offset(y = 92.dp)) {
            "FORJA".forEachIndexed { i, ch ->
                Text(ch.toString(), style = TextStyle(fontFamily = Display, fontSize = 52.sp, letterSpacing = 3.sp, color = ink), modifier = Modifier.graphicsLayer {
                    val k = part(1450f + i * 70f, 400f, Rise); alpha = k.coerceIn(0f, 1f); translationY = 34.dp.toPx() * (1f - k)
                })
            }
        }
    }
}

private fun cut(p: Path, f: Float): Path {
    if (f >= 1f) return p
    val m = PathMeasure().apply { setPath(p, false) }
    return Path().also { m.getSegment(0f, m.length * f, it, true) }
}
