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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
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

private val MuscleIdle = Color(0xFF9C5650)
private val Bone = Color(0xFFD9D3C7)
private val Joint = Color(0xFF5DA9FF)

private fun DrawScope.fibers(view: String) {
    for ((dir, slope) in listOf(0 to 0.06f, 1 to 0.4f, 2 to -0.4f)) {
        clipPath(AtlasPaths.fiber(view, dir)) {
            val c = Color.Black.copy(alpha = 0.17f)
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
    drawPath(AtlasPaths.head, Color(0xFF2B2F37))
    drawPath(AtlasPaths.body, if (bones) Color(0xFF1F2228) else Color(0xFF23262D))
    BodyAtlas.view(view).forEach { z ->
        val p = AtlasPaths.zone(z)
        drawPath(p, color(z))
        drawPath(p, if (z.joint) Joint else if (bones) Color(0xFF1F2228) else Color(0xFF16181C), style = Stroke(if (z.joint) 1.2f else if (bones) 0.5f else 1f))
    }
    if (!bones && detail) fibers(view)
    if (view == "bf") listOf(93f, 107f).forEach { drawOval(Color(0xFF15171B), Offset(it - 4.2f, 25f), Size(8.4f, 7.5f)) }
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
                    z.id in selected -> Color(0xFFFF4B38)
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
                            in main -> Fx.Ember.copy(alpha = glow)
                            in help -> Fx.Gold.copy(alpha = 0.6f)
                            else -> Color(0xFF3A3E46)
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
                secondary.forEach { Tag(it.label, Fx.Gold) }
            }
        }
    }
}
