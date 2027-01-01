@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forja.app.ui.components

import android.graphics.Matrix
import android.graphics.Region
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.forja.app.data.BodyAtlas
import com.forja.app.data.BodyZone
import com.forja.app.data.Muscle
import com.forja.app.ui.theme.Fx

private fun parse(d: String): Path = PathParser().parsePathString(d).toPath()

/** Trazados ya convertidos: se calculan una sola vez. */
private object AtlasPaths {
    val head: Path by lazy { parse(BodyAtlas.HEAD) }
    val body: Path by lazy { parse(BodyAtlas.BODY) }
    private val zones = HashMap<String, Path>()
    private val regions = HashMap<String, Region>()
    private val fibers = HashMap<String, Path>()

    fun zone(z: BodyZone): Path = zones.getOrPut(z.id) { parse(z.path) }

    /** Todas las zonas con la misma dirección de fibra, para dibujarlas de una vez. */
    fun fiber(view: String, dir: Int): Path = fibers.getOrPut("$view$dir") {
        Path().apply { BodyAtlas.view(view).filter { it.diagonal == dir }.forEach { addPath(zone(it)) } }
    }

    private fun region(z: BodyZone): Region = regions.getOrPut(z.id) {
        val p = android.graphics.Path(zone(z).asAndroidPath())
        p.transform(Matrix().apply { setScale(10f, 10f) })
        Region().apply { setPath(p, Region(0, 0, 2000, 4400)) }
    }

    /** Zona tocada; si cae justo al lado, la más cercana. Las articulaciones van encima de los huesos. */
    fun hit(view: String, x: Float, y: Float): String? {
        val list = BodyAtlas.view(view).asReversed()
        val ring = listOf(0f) + listOf(2f, 4f, 7f)
        for (r in ring) {
            val steps = if (r == 0f) 1 else 12
            for (k in 0 until steps) {
                val a = k * Math.PI * 2 / steps
                val px = ((x + r * Math.cos(a)) * 10).toInt(); val py = ((y + r * Math.sin(a)) * 10).toInt()
                list.firstOrNull { region(it).contains(px, py) }?.let { return it.id }
            }
        }
        return null
    }
}

private val MuscleIdle get() = Fx.MuscleTone
private val Bone = Color(0xFFD9D3C7)
private val Joint get() = Fx.Sky

private fun DrawScope.fibers(view: String) {
    for ((dir, slope) in listOf(0 to 0.06f, 1 to 0.4f, 2 to -0.4f)) {
        clipPath(AtlasPaths.fiber(view, dir)) {
            val c = Color.Black.copy(alpha = if (Fx.dark) 0.17f else 0.07f)
            if (dir == 0) {
                var x = 0f
                while (x < BodyAtlas.W) { drawLine(c, Offset(x, 40f), Offset(x + 400f * slope, 440f), 0.7f); x += 2.6f }
            } else {
                var y = 20f
                while (y < 300f) { drawLine(c, Offset(0f, y), Offset(BodyAtlas.W, y + BodyAtlas.W * slope), 0.7f); y += 2.6f }
            }
        }
    }
}

private fun DrawScope.atlas(view: String, detail: Boolean, color: (BodyZone) -> Color) {
    val bones = view[0] == 'b'
    drawPath(AtlasPaths.head, if (bones) Fx.BodyDeep else Fx.BodyFill)
    drawPath(AtlasPaths.body, if (bones) Fx.BodyDeep else Fx.BodyFill)
    BodyAtlas.view(view).forEach { z ->
        val p = AtlasPaths.zone(z)
        drawPath(p, color(z))
        drawPath(p, if (z.joint) Joint else if (bones) Fx.BodyDeep else Fx.MuscleLine, style = Stroke(if (z.joint) 1.2f else if (bones) 0.5f else 1f))
    }
    if (!bones && detail) fibers(view)
    if (view == "bf") listOf(93f, 107f).forEach { drawOval(Fx.BodyDeep, Offset(it - 4.2f, 25f), Size(8.4f, 7.5f)) }
}

/** Zonas de acercamiento: x, y, ancho, alto en la hoja del atlas. */
fun bodyZoom(index: Int, back: Boolean): Rect {
    val left = Rect(4f, 80f, 82f, 262f); val right = Rect(118f, 80f, 196f, 262f)
    return when (index) {
        1 -> Rect(42f, 50f, 158f, 222f)
        2 -> if (back) right else left
        3 -> if (back) left else right
        4 -> Rect(48f, 192f, 152f, 432f)
        else -> Rect(0f, 0f, BodyAtlas.W, BodyAtlas.H)
    }
}

/** Cuerpo interactivo: tocar una zona la marca. */
@Composable
fun BodyPicker(view: String, zoom: Rect, selected: Set<String>, modifier: Modifier = Modifier, onTap: (String) -> Unit) {
    val spec = tween<Float>(380, easing = FastOutSlowInEasing)
    val x by animateFloatAsState(zoom.left, spec, label = "zx"); val y by animateFloatAsState(zoom.top, spec, label = "zy")
    val w by animateFloatAsState(zoom.width, spec, label = "zw"); val h by animateFloatAsState(zoom.height, spec, label = "zh")
    val tap by rememberUpdatedState(onTap)
    Canvas(modifier.clipToBounds().pointerInput(view, zoom) {
        detectTapGestures { o ->
            val s = minOf(size.width / zoom.width, size.height / zoom.height)
            val ax = (o.x - (size.width - zoom.width * s) / 2f) / s + zoom.left
            val ay = (o.y - (size.height - zoom.height * s) / 2f) / s + zoom.top
            AtlasPaths.hit(view, ax, ay)?.let { tap(it) }
        }
    }) {
        val s = minOf(size.width / w, size.height / h)
        withTransform({
            translate((size.width - w * s) / 2f, (size.height - h * s) / 2f)
            scale(s, s, Offset.Zero)
            translate(-x, -y)
        }) {
            atlas(view, detail = true) { z ->
                when {
                    z.id in selected -> Fx.Danger
                    z.joint -> Joint.copy(alpha = 0.45f)
                    view[0] == 'b' -> Bone
                    else -> MuscleIdle
                }
            }
        }
    }
}

/** Silueta de un ejercicio: músculos principales en brasa y los de apoyo en dorado, de frente y de espalda. */
@Composable
fun BodyMap(primary: List<Muscle>, secondary: List<Muscle>, modifier: Modifier = Modifier, showLegend: Boolean = true) {
    val glow = if (showLegend) {
        val t = rememberInfiniteTransition(label = "muscle")
        val g by t.animateFloat(0.65f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow")
        g
    } else 1f
    val main = remember(primary) { primary.flatMap { BodyAtlas.zonesOf(it) }.toSet() }
    val help = remember(secondary) { secondary.flatMap { BodyAtlas.zonesOf(it) }.toSet() }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(0.91f)) {
            val s = minOf(size.width / (BodyAtlas.W * 2), size.height / BodyAtlas.H)
            listOf("mf", "mb").forEachIndexed { i, v ->
                withTransform({
                    translate(size.width / 2f * i + (size.width / 2f - BodyAtlas.W * s) / 2f, 0f)
                    scale(s, s, Offset.Zero)
                }) {
                    atlas(v, detail = showLegend) { z ->
                        when (z.id) {
                            in main -> Fx.Ring.copy(alpha = glow)
                            in help -> Fx.MuscleSoft
                            else -> Fx.MuscleTone
                        }
                    }
                    if (i == 0 && (Muscle.HEART in primary || Muscle.HEART in secondary)) {
                        val c = if (Muscle.HEART in primary) Color(0xFFFF4F6E).copy(alpha = glow) else Fx.Gold.copy(alpha = 0.8f)
                        drawCircle(c, 5.5f, Offset(103f, 108f)); drawCircle(c, 5.5f, Offset(112f, 108f))
                        drawPath(Path().apply { moveTo(98f, 110.5f); lineTo(117f, 110.5f); lineTo(107.5f, 122f); close() }, c)
                    }
                }
            }
        }
        if (showLegend) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                Text("Frente", style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
                Text("Espalda", style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
            }
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                primary.forEach { Tag(it.label, Fx.Ember) }
                secondary.forEach { Tag(it.label, Fx.Blue) }
            }
        }
    }
}

/** Nombre corto, para botones. */
val Muscle.short: String get() = when (this) { Muscle.BACK -> "Espalda"; Muscle.HAMSTRINGS -> "Isquios"; Muscle.CALVES -> "Gemelos"; Muscle.LOWER_BACK -> "Lumbar"; Muscle.HEART -> "Corazón"; else -> label }

/** ¿Desde qué lado se ve mejor lo que se trabaja? */
fun seenFromBack(muscles: Collection<Muscle>): Boolean {
    val real = muscles.filter { it != Muscle.HEART }
    return real.isNotEmpty() && real.count { m -> BodyAtlas.zonesOf(m).count { it.startsWith("mb") } > BodyAtlas.zonesOf(m).count { it.startsWith("mf") } } > real.size / 2
}

private fun DrawScope.figure(view: String, main: Set<String>, help: Set<String>, heart: Boolean) {
    drawPath(AtlasPaths.head, Fx.MuscleTone); drawPath(AtlasPaths.head, Fx.BodyFill, style = Stroke(1.5f)); drawPath(AtlasPaths.body, Fx.BodyFill)
    val fiber = androidx.compose.ui.graphics.lerp(Fx.MuscleOn.last(), Color.Black, 0.5f).copy(alpha = 0.26f)
    BodyAtlas.view(view).forEach { z ->
        val p = AtlasPaths.zone(z)
        if (z.id in main) {
            val b = p.getBounds()
            drawPath(p, Brush.linearGradient(Fx.MuscleOn, b.topLeft, Offset(b.left + b.width * 0.5f, b.bottom)))
            clipPath(p) { var x = b.left; while (x < b.right + 6f) { drawLine(fiber, Offset(x, b.top), Offset(x - 4f, b.bottom), 0.8f); x += 2.4f } }
        } else drawPath(p, if (z.id in help) Fx.MuscleSoft else Fx.MuscleTone)
        drawPath(p, Fx.MuscleLine, style = Stroke(0.9f))
    }
    if (heart && view == "mf") {
        val c = Fx.MuscleOn.last()
        drawCircle(c, 5.5f, Offset(103f, 108f)); drawCircle(c, 5.5f, Offset(112f, 108f))
        drawPath(Path().apply { moveTo(98f, 110.5f); lineTo(117f, 110.5f); lineTo(107.5f, 122f); close() }, c)
    }
}

/** El cuerpo con lo que se trabaja encendido. Lo de apoyo queda en un tono suave. */
@Composable
fun BodyFigure(main: Collection<Muscle>, help: Collection<Muscle>, back: Boolean, height: Dp, modifier: Modifier = Modifier) {
    val a = main.flatMap { BodyAtlas.zonesOf(it) }.toSet(); val b = help.flatMap { BodyAtlas.zonesOf(it) }.toSet()
    val label = "Cuerpo de ${if (back) "espalda" else "frente"}" + if (main.isEmpty()) "" else ", marcado: ${main.joinToString { it.label.lowercase() }}"
    Canvas(modifier.size(height * (BodyAtlas.W / BodyAtlas.H), height).semantics { contentDescription = label }) {
        scale(size.height / BodyAtlas.H, size.height / BodyAtlas.H, Offset.Zero) { figure(if (back) "mb" else "mf", a, b, Muscle.HEART in main) }
    }
}

/**
 * El cuerpo de Inicio: la cabeza sale por delante del anillo y las piernas se funden en el círculo.
 * [close] se acerca a la parte baja, que de otro modo quedaría fundida (por ejemplo, los gemelos).
 */
@Composable
fun BodyRelief(main: Collection<Muscle>, help: Collection<Muscle>, back: Boolean, close: Boolean, modifier: Modifier = Modifier) {
    val a = main.flatMap { BodyAtlas.zonesOf(it) }.toSet(); val b = help.flatMap { BodyAtlas.zonesOf(it) }.toSet()
    val label = "Cuerpo de ${if (back) "espalda" else "frente"}" + if (main.isEmpty()) "" else ", marcado: ${main.joinToString { it.label.lowercase() }}"
    val zoom by animateFloatAsState(if (close) 1f else 0f, tween(420, easing = FastOutSlowInEasing), label = "acercar")
    val ground = Fx.Surface
    Canvas(modifier.semantics { contentDescription = label }) {
        val u = 1.dp.toPx(); val c = Offset(size.width / 2, 196 * u); val r = 140 * u
        val lens = Path().apply { addOval(Rect(c.x - r, c.y - r, c.x + r, c.y + r)) }
        // Arriba del centro el cuerpo puede salir del círculo; abajo, no.
        val pop = Path().apply { moveTo(c.x - 157 * u, -20 * u); lineTo(c.x + 157 * u, -20 * u); lineTo(c.x + 157 * u, c.y); lineTo(c.x + r, c.y); arcTo(Rect(c.x - r, c.y - r, c.x + r, c.y + r), 0f, 180f, false); lineTo(c.x - 157 * u, c.y); close() }
        clipPath(if (zoom > 0.02f) lens else pop) {
            val s = (0.925f + 0.6f * zoom) * u; val top = -4 * u + (c.y - 335f * s + 4 * u) * zoom
            withTransform({ translate(c.x - BodyAtlas.W / 2 * s, top); scale(s, s, Offset.Zero) }) { figure(if (back) "mb" else "mf", a, b, Muscle.HEART in main) }
            if (zoom < 1f) drawCircle(Brush.verticalGradient(0.62f to ground.copy(alpha = 0f), 1f to ground, startY = c.y - r, endY = c.y + r, tileMode = androidx.compose.ui.graphics.TileMode.Clamp), r + u, c, alpha = 1f - zoom)
        }
    }
}

/** Miniatura de un ejercicio: se acerca al músculo que trabaja. */
@Composable
fun BodyThumb(primary: List<Muscle>, secondary: List<Muscle>, size: Dp = 72.dp, modifier: Modifier = Modifier) {
    val back = seenFromBack(primary); val view = if (back) "mb" else "mf"
    val main = remember(primary) { primary.flatMap { BodyAtlas.zonesOf(it) }.toSet() }
    val help = remember(secondary) { secondary.flatMap { BodyAtlas.zonesOf(it) }.toSet() }
    val frame = remember(primary) {
        val l = BodyAtlas.view(view).filter { it.id in main }.map { AtlasPaths.zone(it).getBounds() }
        val r = if (l.isEmpty()) Rect(50f, 60f, 150f, 160f) else Rect(l.minOf { it.left }, l.minOf { it.top }, l.maxOf { it.right }, l.maxOf { it.bottom })
        val side = (maxOf(r.width, r.height) * 1.25f).coerceIn(112f, 210f)
        Rect(Offset(r.center.x - side / 2, r.center.y - side / 2), Size(side, side))
    }
    val bg = Fx.EmberDeep
    Canvas(modifier.size(size).clip(com.forja.app.ui.theme.Rx.Small)) {
        drawRect(bg)
        val s = this.size.width / frame.width
        withTransform({ scale(s, s, Offset.Zero); translate(-frame.left, -frame.top) }) { figure(view, main, help, Muscle.HEART in primary) }
    }
}
