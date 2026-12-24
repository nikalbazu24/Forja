package com.forja.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forja.app.domain.WeekStat
import com.forja.app.ui.theme.Body
import com.forja.app.ui.theme.Fx

/** Estado de un día sobre la cordillera. */
enum class DayMark { DONE, TODAY, PLANNED, FREE }

private const val FULL = 75f   // minutos que dibujan una cumbre completa

/**
 * La firma visual de Forja: cada capa es una semana y cada cumbre, un día que te moviste. La altura son los minutos registrados.
 * Una semana sin registros se ve como un valle: nunca se dibuja un avance que no existe.
 */
@Composable
fun RidgeScene(weeks: List<WeekStat>, marks: List<DayMark>, todayIndex: Int, modifier: Modifier = Modifier, topSpace: Float = 0.42f) {
    val measurer = rememberTextMeasurer()
    val total = weeks.lastOrNull()?.total ?: 0
    val active = weeks.lastOrNull()?.minutes?.count { it > 0 } ?: 0
    Canvas(modifier.semantics { contentDescription = "Tus últimas ${weeks.size} semanas como montañas. Esta semana: $active ${if (active == 1) "día activo" else "días activos"} y $total minutos." }) {
        val w = size.width; val h = size.height
        drawRect(Brush.verticalGradient(listOf(Fx.SkyTop, Fx.SkyBottom)))
        // Sol de día, luna de noche: avanza con la semana.
        val sx = w * (0.14f + 0.72f * (todayIndex / 6f)); val sy = h * (topSpace - 0.02f)
        drawCircle(if (Fx.dark) Color(0xFFDCEBF2) else Color(0xFFFFD873), if (Fx.dark) 15.dp.toPx() else 22.dp.toPx(), Offset(sx, sy))
        if (Fx.dark) drawCircle(Fx.SkyTop.copy(alpha = 0.9f), 13.dp.toPx(), Offset(sx + 7.dp.toPx(), sy - 4.dp.toPx()))
        val n = weeks.size.coerceAtLeast(1)
        val colors = Fx.Ridges.takeLast(n)
        weeks.forEachIndexed { k, wk ->
            val front = k == weeks.lastIndex
            val base = h * (topSpace + 0.20f + (0.80f - topSpace - 0.20f) * (k + 1f) / n)
            val amp = h * if (front) 0.24f else 0.26f
            val pts = ridge(wk.minutes, w, base, amp)
            val path = Path().apply {
                moveTo(0f, pts.first().y); pts.forEach { lineTo(it.x, it.y) }; lineTo(w, h); lineTo(0f, h); close()
            }
            // Sombra corta de papel sobre la capa de atrás.
            listOf(7f to 0.05f, 4f to 0.08f, 2f to 0.10f).forEach { (d, a) -> translate(top = -d.dp.toPx() * 0.7f) { drawPath(path, Color(0xFF0B2A33).copy(alpha = if (Fx.dark) a * 2f else a)) } }
            drawPath(path, colors[k])
            wk.minutes.forEachIndexed { d, m -> if (!front && m >= 45) snow(pts[1 + d * 2], pts[d * 2], pts[2 + d * 2], colors[k]) }
            if (front) wk.minutes.forEachIndexed { d, _ ->
                val c = pts[1 + d * 2]; val mk = marks.getOrElse(d) { DayMark.FREE }
                val r = (if (mk == DayMark.TODAY) 15 else 12).dp.toPx()
                val at = Offset(c.x, c.y)
                val fill = when (mk) { DayMark.DONE -> Color(0xFF27694B); DayMark.TODAY -> Fx.Action; DayMark.PLANNED -> Color.White; DayMark.FREE -> colors[k] }
                drawCircle(Color(0x330B2A33), r, at + Offset(0f, 2.dp.toPx())); drawCircle(fill, r, at)
                drawCircle(if (mk == DayMark.FREE) Color(0x99FFFFFF) else Color.White, r, at, style = Stroke(2.dp.toPx()))
                val t = measurer.measure("LMXJVSD"[d].toString(), TextStyle(fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = if (mk == DayMark.TODAY) 14.sp else 12.sp))
                drawText(t, when (mk) { DayMark.PLANNED -> Color(0xFF12323B); DayMark.TODAY -> Fx.OnAction; else -> Color.White }, Offset(at.x - t.size.width / 2f, at.y - t.size.height / 2f))
            }
        }
    }
}

/** Puntos del perfil: valle, cumbre, valle… Una cumbre por día. */
private fun ridge(minutes: List<Int>, w: Float, base: Float, amp: Float): List<Offset> {
    val step = w / 7f
    fun up(m: Int) = if (m <= 0) 0.10f else 0.28f + 0.72f * (m / FULL).coerceAtMost(1f)
    val out = mutableListOf(Offset(0f, base - amp * up(minutes.first()) * 0.55f))
    minutes.forEachIndexed { i, m ->
        out += Offset(step * (i + 0.5f), base - amp * up(m))
        val nx = minutes.getOrElse(i + 1) { m }
        out += Offset(step * (i + 1f), base - amp * (up(m) + up(nx)) / 2f * 0.55f)
    }
    return out
}

private fun DrawScope.snow(peak: Offset, l: Offset, r: Offset, under: Color) {
    val t = 0.38f
    fun lerp(a: Offset, b: Offset, f: Float) = Offset(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)
    val a = lerp(peak, l, t); val b = lerp(peak, r, t); val low = maxOf(a.y, b.y)
    drawPath(Path().apply {
        moveTo(peak.x, peak.y); lineTo(b.x, b.y); lineTo(lerp(peak, b, 0.55f).x, low - (low - peak.y) * 0.22f); lineTo(peak.x, low + (low - peak.y) * 0.12f)
        lineTo(lerp(peak, a, 0.5f).x, low - (low - peak.y) * 0.25f); lineTo(a.x, a.y); close()
    }, if (Fx.dark) Color(0xFFBFD6DF) else Color.White)
}
