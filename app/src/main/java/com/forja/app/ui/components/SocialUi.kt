package com.forja.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forja.app.data.FlameLevel
import com.forja.app.data.FriendProfile
import com.forja.app.data.badgesFor
import com.forja.app.ui.theme.Fx
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.io.ByteArrayOutputStream

val ProfileColors = listOf("#FF6A2B", "#9BE15D", "#5DA9FF", "#B78CFF", "#FF4F9A", "#FFB23F", "#2EC4B6")

fun parseColor(hex: String): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Fx.Ember)

/** Foto elegida → cuadrado de 256 px en JPEG, codificado para guardarlo en el perfil. */
fun encodePhoto(context: Context, uri: Uri): String? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= 512 && bounds.outHeight / (sample * 2) >= 512) sample *= 2
    val src = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
    val rotation = context.contentResolver.openInputStream(uri)?.use {
        when (androidx.exifinterface.media.ExifInterface(it).getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, 1)) {
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    } ?: 0f
    val upright = if (rotation == 0f) src else Bitmap.createBitmap(src, 0, 0, src.width, src.height, android.graphics.Matrix().apply { postRotate(rotation) }, true)
    com.forja.app.ui.components.encodeBitmap(upright)
}.getOrNull()

@Composable
private fun rememberPhoto(photo: String) = remember(photo) {
    if (photo.isBlank()) null else runCatching {
        val bytes = Base64.decode(photo, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()
}

/** Avatar con anillo según el nivel de la racha (o apagado si hoy aún no entrena). */
@Composable
fun Avatar(name: String, photo: String, color: String, size: Dp, streak: Int = 0, lit: Boolean = true, modifier: Modifier = Modifier) {
    val level = FlameLevel.of(streak)
    val ring = if (!lit || level == FlameLevel.NONE) Brush.linearGradient(listOf(Fx.Line, Fx.Line))
    else Brush.sweepGradient(level.colors.map { Color(it) } + Color(level.colors.first()))
    val img = rememberPhoto(photo)
    Box(modifier.size(size).clip(CircleShape).background(ring).padding(size * 0.06f), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().clip(CircleShape).background(Fx.Surface).padding(size * 0.04f), contentAlignment = Alignment.Center) {
            if (img != null) {
                Image(img, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(CircleShape))
            } else {
                Box(Modifier.fillMaxSize().clip(CircleShape).background(parseColor(color)), contentAlignment = Alignment.Center) {
                    Text(name.trim().firstOrNull()?.uppercase() ?: "?", style = MaterialTheme.typography.headlineLarge.copy(fontSize = (size.value * 0.38f).sp), color = Fx.Bg)
                }
            }
        }
    }
}

/**
 * La Barra del equipo: una barra olímpica que se carga con un disco por cada
 * miembro que entrenó hoy, del color de su perfil.
 */
@Composable
fun Barbell(members: List<Pair<String, Boolean>>, modifier: Modifier = Modifier) {
    val loaded = members.filter { it.second }
    Canvas(modifier.fillMaxWidth().height(130.dp)) {
        val cy = size.height / 2
        val barH = 10.dp.toPx()
        // Barra
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF8A9099), Color(0xFFD9DDE2), Color(0xFF8A9099))),
            topLeft = Offset(0f, cy - barH / 2), size = Size(size.width, barH), cornerRadius = CornerRadius(barH / 2))
        // Agarre central
        drawRoundRect(Color(0xFF5A5F66), topLeft = Offset(size.width * 0.38f, cy - barH / 2), size = Size(size.width * 0.24f, barH))
        // Topes
        val collarW = 8.dp.toPx(); val collarH = 34.dp.toPx()
        val leftStop = size.width * 0.34f; val rightStop = size.width * 0.66f
        drawRoundRect(Color(0xFFB8BEC6), Offset(leftStop - collarW, cy - collarH / 2), Size(collarW, collarH), CornerRadius(3.dp.toPx()))
        drawRoundRect(Color(0xFFB8BEC6), Offset(rightStop, cy - collarH / 2), Size(collarW, collarH), CornerRadius(3.dp.toPx()))
        // Discos: se alternan izquierda/derecha, cada vez más chicos hacia afuera
        val plateW = 13.dp.toPx(); val gap = 3.dp.toPx()
        val slots = members.size.coerceAtLeast(1)
        for (i in 0 until slots) {
            val side = if (i % 2 == 0) -1 else 1
            val idx = i / 2
            val h = (110.dp.toPx() - idx * 14.dp.toPx()).coerceAtLeast(46.dp.toPx())
            val x = if (side < 0) leftStop - collarW - gap - (idx + 1) * (plateW + gap) else rightStop + collarW + gap + idx * (plateW + gap)
            val member = loaded.getOrNull(i)
            val r = CornerRadius(4.dp.toPx())
            if (member != null) {
                val c = parseColor(member.first)
                drawRoundRect(c, Offset(x, cy - h / 2), Size(plateW, h), r)
                drawRoundRect(Color.White.copy(alpha = 0.25f), Offset(x + plateW * 0.2f, cy - h / 2 + 4.dp.toPx()), Size(plateW * 0.18f, h - 8.dp.toPx()), r)
            } else {
                drawRoundRect(Fx.Line, Offset(x, cy - h / 2), Size(plateW, h), r, style = Stroke(1.5.dp.toPx()))
            }
        }
    }
}

private val hexShape = GenericShape { s, _ ->
    moveTo(s.width / 2, 0f); lineTo(s.width, s.height * 0.25f); lineTo(s.width, s.height * 0.75f)
    lineTo(s.width / 2, s.height); lineTo(0f, s.height * 0.75f); lineTo(0f, s.height * 0.25f); close()
}

/** Ficha de perfil: foto, nivel, lema, deportes, estadísticas, gustos e insignias. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileCard(p: FriendProfile, header: (@Composable () -> Unit)? = null) {
    val accent = parseColor(p.color)
    val level = FlameLevel.of(p.streak)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.35f), Fx.Surface))),
        ) {
            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                header?.invoke()
                Box {
                    Avatar(p.name, p.photo, p.color, 116.dp, p.streak)
                    Text(
                        level.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Fx.Bg,
                        modifier = Modifier.align(Alignment.TopStart).clip(RoundedCornerShape(999.dp)).background(Color(level.colors.last())).padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                Text(p.name, style = MaterialTheme.typography.headlineLarge)
                if (p.motto.isNotBlank()) Text("“${p.motto}”", style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic), color = Color(0xFFFFE3C8), textAlign = TextAlign.Center)
                if (p.sports.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    p.sports.forEach { Tag(it, accent) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatBox("${p.streak}", "racha", Fx.Ember, Modifier.weight(1f))
            StatBox("${p.best}", "mejor racha", Fx.Gold, Modifier.weight(1f))
            StatBox("${p.activeTotal}", "días activos", Fx.Lime, Modifier.weight(1f))
        }
        val likes = listOf("Horario favorito" to p.likes.schedule, "Entrena con" to p.likes.music, "Ejercicio favorito" to p.likes.exercise, "Comida sana preferida" to p.likes.food)
            .filter { it.second.isNotBlank() }
        if (likes.isNotEmpty()) ForjaCard {
            Text("Gustos", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            likes.forEach { (k, v) ->
                Column(Modifier.padding(vertical = 4.dp)) {
                    Text(k, style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
                    Text(v, style = MaterialTheme.typography.titleSmall)
                }
            }
        }
        ForjaCard {
            Text("Insignias", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                badgesFor(p).forEach { b ->
                    Column(Modifier.width(72.dp).alpha(if (b.earned) 1f else 0.3f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(52.dp).clip(hexShape).background(Color(b.color)), contentAlignment = Alignment.Center) {
                            Icon(
                                when (b.icon) { "check" -> Icons.Rounded.Check; "flame" -> Icons.Rounded.LocalFireDepartment; "star" -> Icons.Rounded.Star; else -> Icons.Rounded.Bolt },
                                null, tint = Fx.Bg, modifier = Modifier.size(24.dp),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(b.name, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, color = Fx.Soft)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBox(value: String, label: String, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Fx.Surface).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
    }
}

@Composable
fun QrCode(text: String, size: Dp, modifier: Modifier = Modifier) {
    val bmp = remember(text) {
        runCatching {
            val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 400, 400)
            val b = Bitmap.createBitmap(m.width, m.height, Bitmap.Config.RGB_565)
            for (x in 0 until m.width) for (y in 0 until m.height) b.setPixel(x, y, if (m[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
            b.asImageBitmap()
        }.getOrNull()
    }
    if (bmp != null) Image(bmp, contentDescription = "Código QR", modifier = modifier.size(size).clip(RoundedCornerShape(16.dp)).border(6.dp, Color.White, RoundedCornerShape(16.dp)))
}

