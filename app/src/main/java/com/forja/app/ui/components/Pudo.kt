package com.forja.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.LruCache
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.forja.app.R
import com.forja.app.domain.FlameTint
import com.forja.app.domain.FlameTone
import com.forja.app.domain.PudoMood
import com.forja.app.ui.theme.Fx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Las imágenes de Pudo: chica para widgets, avisos y lugares pequeños; grande cuando va quieto y en primer plano. */
object PudoArt {
    /** Las pruebas lo apagan: una animación sin fin nunca deja quieta la pantalla. */
    var moving = true

    fun small(m: PudoMood): Int = when (m) {
        PudoMood.READY -> R.drawable.pudo_s_listo; PudoMood.STRONG -> R.drawable.pudo_s_fuerte; PudoMood.PROUD -> R.drawable.pudo_s_orgullo; PudoMood.WATCH -> R.drawable.pudo_s_ojo
        PudoMood.MISS -> R.drawable.pudo_s_pena; PudoMood.REST -> R.drawable.pudo_s_sueno; PudoMood.FOOD -> R.drawable.pudo_s_comida; PudoMood.CARE -> R.drawable.pudo_s_cuidado
    }

    fun big(m: PudoMood): Int = when (m) {
        PudoMood.READY -> R.drawable.pudo_listo; PudoMood.STRONG -> R.drawable.pudo_fuerte; PudoMood.PROUD -> R.drawable.pudo_orgullo; PudoMood.WATCH -> R.drawable.pudo_ojo
        PudoMood.MISS -> R.drawable.pudo_pena; PudoMood.REST -> R.drawable.pudo_sueno; PudoMood.FOOD -> R.drawable.pudo_comida; PudoMood.CARE -> R.drawable.pudo_cuidado
    }

    /** Retrato redondo para las notificaciones: la cara, sobre el color suave de la paleta. */
    fun portrait(ctx: Context, m: PudoMood, px: Int = 256): Bitmap? = runCatching {
        val src = picture(ctx, small(m)) ?: return null
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(out); val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        c.clipPath(Path().apply { addOval(RectF(0f, 0f, px.toFloat(), px.toFloat()), Path.Direction.CW) })
        c.drawColor(Fx.look.day.accentDeep)
        val s = px * 1.34f
        c.drawBitmap(src, null, RectF((px - s) / 2, -px * 0.05f, (px + s) / 2, -px * 0.05f + s), p)
        out
    }.getOrNull()

    /** Ya teñidas, hasta 12 MB: cambiar de pestaña no las vuelve a pintar. */
    private val ready = object : LruCache<String, Bitmap>(12 * 1024 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount }

    /** La imagen de Pudo con la llama y el cintillo de la paleta. [px] la achica (los widgets tienen un tope de tamaño). */
    fun picture(ctx: Context, res: Int, px: Int = 0, tone: FlameTone? = Fx.look.flame): Bitmap? = runCatching {
        val key = "$res|$px|$tone"
        ready.get(key) ?: run {
            val raw = BitmapFactory.decodeResource(ctx.resources, res, BitmapFactory.Options().apply { inScaled = false }) ?: return null
            val src = if (px in 1 until raw.width) Bitmap.createScaledBitmap(raw, px, px, true) else raw
            val out = if (tone == null) src else src.copy(Bitmap.Config.ARGB_8888, true).also { tint(it, tone) }
            ready.put(key, out); out
        }
    }.getOrNull()

    /** Tiñe la parte de arriba de la imagen, donde están los cachitos y el cintillo. [room] evita pedir memoria en cada cuadro. */
    fun tint(b: Bitmap, tone: FlameTone, room: IntArray = IntArray(b.width * (b.height * 45 / 100))) {
        val rows = b.height * 45 / 100
        b.getPixels(room, 0, b.width, 0, 0, b.width, rows)
        val last = FlameTint.paint(room, b.width, rows, tone)
        if (last > 0) b.setPixels(room, 0, b.width, 0, 0, b.width, last)
    }

    /** Si el teléfono tiene las animaciones apagadas, Pudo se queda quieto. */
    fun canMove(ctx: Context): Boolean = moving && Build.VERSION.SDK_INT >= 28 &&
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f

    @RequiresApi(28)
    fun load(ctx: Context, m: PudoMood): AnimatedImageDrawable? = runCatching {
        ImageDecoder.decodeDrawable(ImageDecoder.createSource(ctx.assets, "pudo/${m.key}.webp")) as? AnimatedImageDrawable
    }.getOrNull()
}

/** Pudo, siempre cuadrado. Con [moving] se mueve; si no, o si el teléfono no puede, queda su foto. */
@Composable
fun Pudo(mood: PudoMood, modifier: Modifier = Modifier, moving: Boolean = false, small: Boolean = !moving) {
    val ctx = LocalContext.current
    val can = remember(moving) { moving && PudoArt.canMove(ctx) }
    var film by remember(mood, can) { mutableStateOf<Drawable?>(null) }
    var failed by remember(mood, can) { mutableStateOf(false) }
    if (can) LaunchedEffect(mood) {
        val d = withContext(Dispatchers.IO) { if (Build.VERSION.SDK_INT >= 28) PudoArt.load(ctx, mood) else null }
        if (d == null) failed = true else film = d
    }
    Box(modifier.aspectRatio(1f).semantics { contentDescription = "Pudo ${mood.label}" }) {
        val d = film
        if (d != null && Build.VERSION.SDK_INT >= 28) Film(d as AnimatedImageDrawable)
        // Mientras carga la animación se ve la foto chica: es liviana y dura un instante.
        else {
            val res = if (small || (can && !failed)) PudoArt.small(mood) else PudoArt.big(mood)
            val tone = Fx.look.flame
            val own = if (tone == null) null else remember(res, tone) { PudoArt.picture(ctx, res, tone = tone)?.asImageBitmap() }
            if (own != null) Image(own, null, Modifier.fillMaxSize()) else Image(painterResource(res), null, Modifier.fillMaxSize())
        }
    }
}

/** Dibuja al tamaño pedido estirando el lienzo: antes de Android 12 las animaciones no hacen caso de sus bordes. */
private fun Drawable.fit(c: Canvas, w: Int, h: Int) {
    val iw = intrinsicWidth.coerceAtLeast(1); val ih = intrinsicHeight.coerceAtLeast(1)
    setBounds(0, 0, iw, ih)
    c.save(); c.scale(w / iw.toFloat(), h / ih.toFloat()); draw(c); c.restore()
}

/** Un cuadro de la animación con la llama teñida. Reutiliza la misma memoria en todos. */
private class Frame {
    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var bmp: Bitmap? = null
    private var room = IntArray(0)

    fun draw(d: Drawable, side: Int, tone: FlameTone): Bitmap {
        val b = bmp?.takeIf { it.width == side } ?: Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).also { bmp = it; room = IntArray(side * (side * 45 / 100)) }
        b.eraseColor(0); d.fit(Canvas(b), side, side)
        PudoArt.tint(b, tone, room)
        return b
    }
}

@RequiresApi(28)
@Composable
private fun Film(d: AnimatedImageDrawable) {
    var tick by remember { mutableIntStateOf(0) }
    val tone = Fx.look.flame
    val own by rememberUpdatedState(tone != null)
    val main = remember { Handler(Looper.getMainLooper()) }
    DisposableEffect(d) {
        d.callback = object : Drawable.Callback {
            override fun invalidateDrawable(who: Drawable) { if (!own) tick++ }
            override fun scheduleDrawable(who: Drawable, what: Runnable, at: Long) { main.postAtTime(what, at) }
            override fun unscheduleDrawable(who: Drawable, what: Runnable) { main.removeCallbacks(what) }
        }
        d.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
        onDispose { d.stop(); d.callback = null }
    }
    // Fuera de la vista no gasta batería.
    var awake by remember { mutableStateOf(false) }
    LifecycleResumeEffect(d) { d.start(); tick++; awake = true; onPauseOrDispose { awake = false; d.stop() } }
    // Dibujada en memoria para teñirla, la animación no pide sola el cuadro siguiente: se lo pedimos a su ritmo (24 cuadros en 1,56 s).
    if (awake && tone != null) LaunchedEffect(d) { while (true) { delay(65); tick++ } }
    val frame = remember(d) { Frame() }
    Canvas(Modifier.fillMaxSize()) {
        tick
        val w = size.width.roundToInt(); val h = size.height.roundToInt()
        drawIntoCanvas { c ->
            val b = if (tone == null || w < 8 || h < 8) null else runCatching { frame.draw(d, minOf(w, h, 640), tone) }.getOrNull()
            if (b == null) d.fit(c.nativeCanvas, w, h) else c.nativeCanvas.drawBitmap(b, null, RectF(0f, 0f, size.width, size.height), frame.paint)
        }
    }
}

/** Pudo con su globo: una frase y, debajo, el dato que la explica. */
@Composable
fun PudoSays(mood: PudoMood, line: String, sub: String? = null, modifier: Modifier = Modifier, size: Dp = 116.dp, moving: Boolean = true, onClick: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().then(if (onClick != null) Modifier.pressable(onClick) else Modifier), verticalAlignment = Alignment.Bottom) {
        Pudo(mood, Modifier.size(size), moving = moving)
        Column(Modifier.weight(1f, fill = false).padding(bottom = size * 0.26f).clip(RoundedCornerShape(20.dp, 20.dp, 20.dp, 5.dp)).background(Fx.Surface).padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(line, style = MaterialTheme.typography.titleSmall)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        }
    }
}
