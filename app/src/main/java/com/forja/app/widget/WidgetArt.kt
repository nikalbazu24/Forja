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
import com.forja.app.data.FlameLevel
import kotlin.math.ceil

/**
 * Los widgets de Android no permiten fuentes propias ni degradados libres,
 * así que dibujamos esas piezas como imágenes: números en Saira Stencil, la llama, anillos y caras.
 */
object WidgetArt {
    private var stencil: Typeface? = null

    private fun font(ctx: Context): Typeface =
        stencil ?: (runCatching { ResourcesCompat.getFont(ctx, R.font.saira_stencil) }.getOrNull() ?: Typeface.DEFAULT_BOLD).also { stencil = it }

    private fun d(ctx: Context) = ctx.resources.displayMetrics.density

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

    fun flame(ctx: Context, sizeDp: Float, level: FlameLevel): Bitmap {
        val den = d(ctx)
        val w = (sizeDp * den).toInt(); val h = (sizeDp * 28f / 24f * den).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val sx = w / 24f; val sy = h / 28f
        val outer = Path().apply {
            moveTo(12 * sx, 1 * sy)
            cubicTo(13.5f * sx, 6 * sy, 19 * sx, 8.5f * sy, 19 * sx, 15 * sy)
            cubicTo(19 * sx, 19 * sy, 16 * sx, 22 * sy, 12 * sx, 22 * sy)
            cubicTo(8 * sx, 22 * sy, 5 * sx, 19 * sy, 5 * sx, 15 * sy)
            cubicTo(5 * sx, 12 * sy, 6.5f * sx, 10.5f * sy, 8 * sx, 9 * sy)
            cubicTo(8 * sx, 12 * sy, 9.4f * sx, 13.5f * sy, 11 * sx, 13.5f * sy)
            cubicTo(11 * sx, 8 * sy, 10 * sx, 5 * sy, 12 * sx, 1 * sy)
            close()
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, h.toFloat(), level.colors[0].toInt(), level.colors[1].toInt(), Shader.TileMode.CLAMP)
        }
        c.drawPath(outer, paint)
        if (level != FlameLevel.NONE) {
            val inner = Path().apply {
                moveTo(12 * sx, 13 * sy)
                cubicTo(12.8f * sx, 15 * sy, 15 * sx, 16 * sy, 15 * sx, 18.5f * sy)
                cubicTo(15 * sx, 20.2f * sy, 13.7f * sx, 21.5f * sy, 12 * sx, 21.5f * sy)
                cubicTo(10.3f * sx, 21.5f * sy, 9 * sx, 20.2f * sy, 9 * sx, 18.5f * sy)
                cubicTo(9 * sx, 17 * sy, 10 * sx, 16 * sy, 12 * sx, 13 * sy)
                close()
            }
            c.drawPath(inner, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFE38A.toInt() })
        }
        return bmp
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

    fun ring(ctx: Context, sizeDp: Float, progress: Float, color: Int, track: Int): Bitmap {
        val den = d(ctx)
        val s = (sizeDp * den).toInt()
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val sw = 4f * den
        val r = RectF(sw, sw, s - sw, s - sw)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = sw; strokeCap = Paint.Cap.ROUND }
        p.color = track; c.drawArc(r, 0f, 360f, false, p)
        p.color = color; if (progress > 0f) c.drawArc(r, -90f, 360f * progress.coerceIn(0f, 1f), false, p)
        return bmp
    }

    /** Cara de ánimo 1..5. */
    fun face(ctx: Context, sizeDp: Float, mood: Int, color: Int): Bitmap {
        val den = d(ctx)
        val s = (sizeDp * den).toInt()
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val k = s / 24f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = 1.8f * k; strokeCap = Paint.Cap.ROUND }
        c.drawCircle(12 * k, 12 * k, 9 * k, p)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        c.drawCircle(9 * k, 10 * k, 1.2f * k, fill); c.drawCircle(15 * k, 10 * k, 1.2f * k, fill)
        val m = Path()
        when (mood) {
            1 -> { m.moveTo(8.5f * k, 16.5f * k); m.quadTo(12 * k, 14.2f * k, 15.5f * k, 16.5f * k) }
            2 -> { m.moveTo(9 * k, 16 * k); m.quadTo(12 * k, 14.8f * k, 15 * k, 16 * k) }
            3 -> { m.moveTo(9 * k, 15.5f * k); m.lineTo(15 * k, 15.5f * k) }
            4 -> { m.moveTo(9 * k, 14.5f * k); m.quadTo(12 * k, 16.5f * k, 15 * k, 14.5f * k) }
            else -> { m.moveTo(8.5f * k, 14 * k); m.quadTo(12 * k, 18 * k, 15.5f * k, 14 * k) }
        }
        c.drawPath(m, p)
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

    /** Logo "Latido de brasa" con el color del tema. */
    fun logo(ctx: Context, sizeDp: Float, colors: List<Long>): Bitmap {
        val den = d(ctx)
        val s = (sizeDp * den).toInt()
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val k = s / 64f
        c.drawRoundRect(RectF(0f, 0f, s.toFloat(), s.toFloat()), 15 * k, 15 * k, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1B1442.toInt() })
        val hex = Path().apply {
            moveTo(32 * k, 7 * k); lineTo(53 * k, 19 * k); lineTo(53 * k, 45 * k); lineTo(32 * k, 57 * k); lineTo(11 * k, 45 * k); lineTo(11 * k, 19 * k); close()
        }
        val cols = colors.map { it.toInt() }.toIntArray().let { if (it.size == 1) intArrayOf(it[0], it[0]) else it }
        c.drawPath(hex, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(11 * k, 7 * k, 53 * k, 57 * k, cols, null, Shader.TileMode.CLAMP) })
        val pulse = Path().apply {
            moveTo(15 * k, 34 * k); lineTo(23 * k, 34 * k); lineTo(27 * k, 25 * k); lineTo(32 * k, 42 * k); lineTo(37 * k, 29 * k); lineTo(40 * k, 34 * k); lineTo(49 * k, 34 * k)
        }
        c.drawPath(pulse, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt(); style = Paint.Style.STROKE; strokeWidth = 3.6f * k; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        })
        return bmp
    }
}
