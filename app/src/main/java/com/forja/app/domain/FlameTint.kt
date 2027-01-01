package com.forja.app.domain

import kotlin.math.max
import kotlin.math.min

/**
 * Cambia el color de la llama y de las franjas del cintillo de Pudo, y no toca nada más.
 * Sirve para la foto quieta y para cada cuadro de la animación: busca lo amarillo encendido de los cachitos y tiñe solo lo que tiene al lado.
 */
object FlameTint {
    /** [px] en ARGB sin premultiplicar. Trabaja en el mismo arreglo y devuelve la última fila que pudo cambiar. */
    fun paint(px: IntArray, w: Int, h: Int, t: FlameTone): Int {
        val k = w / 420f                                   // las medidas se afinaron con a Pudo de 420 puntos
        var top = -1
        var y = 0
        while (y < h && top < 0) { var x = 0; while (x < w) { if (px[y * w + x] ushr 24 > 128) { top = y; break }; x += 2 }; y++ }
        if (top < 0) return 0
        val cell = max(2, (8 * k).toInt()); val cw = w / cell + 1
        val bottom = min(h, top + (100 * k).toInt()); val ch = bottom / cell + 1
        val hot = BooleanArray(cw * ch); val whites = IntArray(cw * ch)
        val left = (w * .15f).toInt(); val right = (w * .85f).toInt()
        val lows = IntArray(cw) { -1 }                     // hasta dónde baja lo amarillo en cada columna: los cachitos van inclinados
        for (yy in 0 until bottom) for (xx in left until right) {
            val c = px[yy * w + xx]; if (c ushr 24 < 150) continue
            val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255
            // Amarillo encendido: mucho rojo, bastante verde y poco azul.
            if (r > 229 && g * 100 > r * 72 && b * 100 < r * 40 && xx > w * .28f && xx < w * .72f && yy < top + 62 * k) { hot[yy / cell * cw + xx / cell] = true; lows[xx / cell] = yy }
            if (r > 184 && min(g, b) * 100 > r * 84) whites[yy / cell * cw + xx / cell]++
        }
        // El cintillo es un trazo ancho; un brillo de la llama apenas ocupa unos puntos del cuadro.
        val white = BooleanArray(cw * ch) { whites[it] * 100 > cell * cell * 30 }
        val rest = top + (30 * k).toInt()                  // con Pudo apagado no hay llama que teñir, solo el cintillo
        val lowAt = IntArray(cw) { x -> var m = -1; for (q in max(0, x - 4)..min(cw - 1, x + 4)) m = max(m, lows[q]); if (m < 0) rest else m }
        val near = spread(hot, cw, ch, 3, 4); val wide = spread(hot, cw, ch, 6, 6); val line = spread(white, cw, ch, 1, 1)
        val mask = FloatArray(w * bottom)
        for (yy in 0 until bottom) for (xx in left until right) {
            val i = yy * w + xx; val c = px[i]; val a = c ushr 24; if (a < 3) continue
            val at = yy / cell * cw + xx / cell; val low = lowAt[xx / cell]; val end = low + 34 * k
            val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255
            val v = max(r, max(g, b)); val m = min(r, min(g, b)); if (v == 0) continue
            val sat = (v - m) / v.toFloat()
            // Lo muy intenso es llama aunque quede al borde o pegado al cintillo; lo demás, solo junto a lo amarillo.
            val full = sat > .74f && (a < 200 || r > 238)
            if (yy < end && (full && wide[at] || near[at] && !(line[at] && yy > low) && (sat > .3f || yy < low))) {
                // La llama brilla: su rojo está al tope. El pelo nunca llega ahí.
                mask[i] = max(((r - 234) / 10f).coerceIn(0f, 1f), if (a < 200) ((sat - .74f) / .08f).coerceIn(0f, 1f) else 0f)
            } else if (line[at] && v > 140 && sat > .22f && yy > low) {
                val hue = hue(r, g, b, v, m)
                val red = if (hue > 340) 1f else ((13.5f - hue) / 2.5f).coerceIn(0f, 1f)
                if (red > 0f) mask[i] = -red * min(1f, (sat - .22f) / .14f)
            }
        }
        val lr = t.low shr 16 and 255; val lg = t.low shr 8 and 255; val lb = t.low and 255
        val hr = t.high shr 16 and 255; val hg = t.high shr 8 and 255; val hb = t.high and 255
        val br = t.band shr 16 and 255; val bg = t.band shr 8 and 255; val bb = t.band and 255
        for (yy in 1 until bottom - 1) for (xx in left + 1 until right - 1) {
            val i = yy * w + xx; val c = px[i]; if (c ushr 24 == 0) continue
            val k0 = (mask[i] * 4 + mask[i - 1] + mask[i + 1] + mask[i - w] + mask[i + w]) / 8f
            if (k0 > -.02f && k0 < .02f) continue
            val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255; val v = max(r, max(g, b)); val mn = min(r, min(g, b))
            val m = min(1f, if (k0 < 0) -k0 else k0)
            val nr: Float; val ng: Float; val nb: Float
            if (k0 > 0) {
                val sat = if (v == 0) 0f else (v - mn) / v.toFloat()
                val hh = hue(r, g, b, v, mn)
                val q = max(if (hh > 340) 0f else (hh / 58f).coerceIn(0f, 1f), ((.45f - sat) / .35f).coerceIn(0f, 1f)); val l = .3f + .7f * v / 255f
                nr = (lr + (hr - lr) * q) * l; ng = (lg + (hg - lg) * q) * l; nb = (lb + (hb - lb) * q) * l
            } else { val l = .35f + .65f * v / 255f; nr = br * l; ng = bg * l; nb = bb * l }
            px[i] = (c and 0xFF000000.toInt()) or ((r + (nr - r) * m).toInt().coerceIn(0, 255) shl 16) or ((g + (ng - g) * m).toInt().coerceIn(0, 255) shl 8) or (b + (nb - b) * m).toInt().coerceIn(0, 255)
        }
        return bottom
    }

    private fun hue(r: Int, g: Int, b: Int, v: Int, m: Int): Float {
        val d = (v - m).toFloat(); if (d == 0f) return 0f
        val h = when (v) { r -> (g - b) / d; g -> 2 + (b - r) / d; else -> 4 + (r - g) / d } * 60
        return if (h < 0) h + 360 else h
    }

    /** Agranda lo marcado [by] cuadros hacia los lados y arriba, y [down] hacia abajo. */
    private fun spread(a: BooleanArray, w: Int, h: Int, by: Int, down: Int): BooleanArray {
        val o = BooleanArray(a.size)
        for (y in 0 until h) for (x in 0 until w) if (a[y * w + x]) for (yy in max(0, y - by)..min(h - 1, y + down)) for (xx in max(0, x - by)..min(w - 1, x + by)) o[yy * w + xx] = true
        return o
    }
}
