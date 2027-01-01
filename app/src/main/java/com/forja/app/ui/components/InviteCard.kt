package com.forja.app.ui.components

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.forja.app.Invite
import com.forja.app.R
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** La invitación como imagen: Pudo, tu QR y tu código. El QR lleva el enlace, así lo lee cualquier cámara. */
object InviteCard {
    private const val W = 1080
    private const val H = 1350

    fun draw(context: Context, code: String, name: String, group: String? = null): Bitmap {
        val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val c = Canvas(out)
        val stencil = ResourcesCompat.getFont(context, R.font.saira_stencil); val semi = ResourcesCompat.getFont(context, R.font.figtree_semibold)
        c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, W * 0.6f, H.toFloat(), intArrayOf(0xFFFFE3B8.toInt(), 0xFFFFD3C2.toInt(), 0xFFF6CFDC.toInt()), null, Shader.TileMode.CLAMP) })
        fun text(s: String, x: Float, y: Float, size: Float, face: Typeface?, color: Int, room: Float, align: Paint.Align = Paint.Align.LEFT) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; typeface = face; this.color = color; textAlign = align }
            while (p.measureText(s) > room && p.textSize > 24f) p.textSize -= 2f
            c.drawText(s, x, y, p)
        }
        val ink = 0xFF18181B.toInt(); val soft = 0xFF3B3C43.toInt(); val ember = 0xFFBE3A15.toInt()
        text(if (group != null) "Únete a «$group»" else if (name.isBlank()) "Te invito a Forja" else "$name te invita a Forja", 72f, 132f, 40f, semi, soft, 560f)
        text("Entrena", 72f, 232f, 96f, stencil, ink, 560f); text(if (group != null) "en grupo" else "conmigo", 72f, 326f, 96f, stencil, ink, 560f)
        // Pudo se asoma por detrás de la tarjeta.
        BitmapFactory.decodeResource(context.resources, R.drawable.pudo_listo)?.let { b ->
            val h = 520f; val w = h * b.width / b.height
            c.drawBitmap(b, null, RectF(W - w - 6f, 28f, W - 6f, 28f + h), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        c.drawRoundRect(RectF(72f, 404f, W - 72f, H - 72f), 72f, 72f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() })
        val hints = mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M)
        val m = QRCodeWriter().encode(if (group != null) Invite.groupLink(code) else Invite.link(code), BarcodeFormat.QR_CODE, 0, 0, hints)
        val cell = 560 / m.width; val side = cell * m.width; val left = (W - side) / 2; val top = 468
        val dot = Paint().apply { color = ink }
        for (x in 0 until m.width) for (y in 0 until m.height) if (m[x, y]) c.drawRect((left + x * cell).toFloat(), (top + y * cell).toFloat(), (left + (x + 1) * cell).toFloat(), (top + (y + 1) * cell).toFloat(), dot)
        text(code, W / 2f, 1140f, 92f, stencil, ember, 800f, Paint.Align.CENTER)
        text(if (group != null) "Escanéalo o escribe el código en Amigos, Grupo" else "Escanéalo o escribe el código en Amigos", W / 2f, 1212f, 36f, semi, soft, 820f, Paint.Align.CENTER)
        return out
    }

    /** Abre el menú de compartir con la imagen y, debajo, el código y el enlace escritos. */
    suspend fun share(context: Context, code: String, name: String, group: String? = null) {
        val uri = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "invite").apply { mkdirs() }
            val file = File(dir, "Forja $code.png")
            file.outputStream().use { draw(context, code, name, group).compress(Bitmap.CompressFormat.PNG, 100, it) }
            FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        }
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TEXT, if (group != null) Invite.groupText(code, group) else Invite.shareText(code)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri("Invitación", uri)
        context.startActivity(Intent.createChooser(send, "Invitar amigos"))
    }
}
