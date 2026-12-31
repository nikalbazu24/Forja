package com.forja.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.forja.app.R
import kotlin.math.ceil

/**
 * Los widgets de Android no permiten fuentes propias ni degradados libres,
 * así que dibujamos esas piezas como imágenes: números con la letra de Forja, degradados y la gota de agua.
 */
object WidgetArt {
    private var stencil: Typeface? = null

    private fun font(ctx: Context): Typeface =
        stencil ?: (runCatching { ResourcesCompat.getFont(ctx, R.font.figtree_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD).also { stencil = it }

    private fun d(ctx: Context) = ctx.resources.displayMetrics.density

    /** Degradado suave en diagonal, chico: el widget lo estira. */
    fun blend(from: Int, to: Int): Bitmap = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).also {
        Canvas(it).drawPaint(Paint(Paint.DITHER_FLAG).apply { shader = LinearGradient(8f, 0f, 40f, 48f, from, to, Shader.TileMode.CLAMP) })
    }

    fun lighten(c: Int, by: Float): Int {
        fun m(v: Int) = (v + (255 - v) * by).toInt()
        return android.graphics.Color.rgb(m(android.graphics.Color.red(c)), m(android.graphics.Color.green(c)), m(android.graphics.Color.blue(c)))
    }

    /** Texto con la tipografía de Forja. Devuelve la imagen y su tamaño en dp. */
    fun text(ctx: Context, text: String, sizeDp: Float, color: Int, stencilFont: Boolean = true): Pair<Bitmap, Pair<Float, Float>> {
        val den = d(ctx)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = if (stencilFont) font(ctx) else Typeface.DEFAULT_BOLD
            textSize = sizeDp * den
            this.color = color
        }
        val fm = p.fontMetrics
        val w = ceil(p.measureText(text) + 4 * den).toInt().coerceAtLeast(1)
        val h = ceil(fm.descent - fm.ascent).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawText(text, 2 * den, -fm.ascent, p)
        return bmp to ((w / den) to (h / den))
    }

    /** Fondo con degradado del tema (para el modo "Degradado"). */
    fun gradientBg(ctx: Context, accent: Int): Bitmap {
        val bmp = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        val p = Paint().apply {
            shader = LinearGradient(0f, 0f, 200f, 200f, intArrayOf((accent and 0x00FFFFFF) or 0x66000000, 0xFF121317.toInt(), 0xFF121317.toInt()), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
        }
        Canvas(bmp).drawRect(0f, 0f, 200f, 200f, p)
        return bmp
    }

    /** Gota de agua que se llena según el progreso. */
    fun drop(ctx: Context, sizeDp: Float, fill: Float): Bitmap {
        val den = d(ctx)
        val w = (sizeDp * den).toInt(); val h = (sizeDp * 28f / 24f * den).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val sx = w / 24f; val sy = h / 28f
        val path = Path().apply {
            moveTo(12 * sx, 2 * sy)
            cubicTo(9 * sx, 7 * sy, 5 * sx, 11 * sy, 5 * sx, 16 * sy)
            cubicTo(5 * sx, 20 * sy, 8 * sx, 23 * sy, 12 * sx, 23 * sy)
            cubicTo(16 * sx, 23 * sy, 19 * sx, 20 * sy, 19 * sx, 16 * sy)
            cubicTo(19 * sx, 11 * sy, 15 * sx, 7 * sy, 12 * sx, 2 * sy)
            close()
        }
        c.save(); c.clipPath(path)
        val top = 23 * sy - (21 * sy) * fill.coerceIn(0f, 1f)
        c.drawRect(0f, top, w.toFloat(), h.toFloat(), Paint().apply { color = 0xFF5DA9FF.toInt() })
        c.restore()
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF5DA9FF.toInt(); style = Paint.Style.STROKE; strokeWidth = 1.6f * sx })
        return bmp
    }
}
