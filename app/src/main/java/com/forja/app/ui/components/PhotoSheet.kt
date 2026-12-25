@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.forja.app.ui.components

import android.graphics.Bitmap
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import java.io.ByteArrayOutputStream

/** Foto de la cámara → cuadrado de 256 px en JPEG. */
fun encodeBitmap(src: Bitmap): String? = runCatching {
    val side = minOf(src.width, src.height)
    val square = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
    val small = Bitmap.createScaledBitmap(square, 256, 256, true)
    val out = ByteArrayOutputStream()
    small.compress(Bitmap.CompressFormat.JPEG, 72, out)
    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}.getOrNull()

/** Hoja para elegir, tomar o quitar la foto de perfil. Devuelve "" al quitarla. */
@Composable
fun PhotoSheet(hasPhoto: Boolean, onDismiss: () -> Unit, onPhoto: (String) -> Unit) {
    val context = LocalContext.current
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) encodePhoto(context, uri)?.let(onPhoto)
        onDismiss()
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) encodeBitmap(bmp)?.let(onPhoto)
        onDismiss()
    }
    // La app declara el permiso de cámara (por Comida), así que Android lo exige también para esta foto.
    var denied by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> denied = !ok; if (ok) runCatching { camera.launch(null) } }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Fx.Surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Tu foto de perfil", style = MaterialTheme.typography.headlineSmall)
            Text("Se ve en Inicio, en tu ficha y en El Gimnasio de tus amigos.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
            SheetRow(Icons.Rounded.PhotoLibrary, "Elegir de la galería", Fx.Text) { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            SheetRow(Icons.Rounded.PhotoCamera, "Tomar una foto", Fx.Text) { permission.launch(android.Manifest.permission.CAMERA) }
            if (denied) Text("Falta el permiso de cámara. Puedes darlo en los ajustes de tu teléfono o elegir una foto de la galería.", style = MaterialTheme.typography.bodyMedium, color = Fx.Gold)
            if (hasPhoto) SheetRow(Icons.Rounded.Delete, "Quitar foto", Fx.Danger) { onPhoto(""); onDismiss() }
        }
    }
}

@Composable
private fun SheetRow(icon: ImageVector, text: String, color: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).pressable(onClick).clip(Rx.Control).background(Fx.Bg)
            .border(1.5.dp, Fx.Line, Rx.Control).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.titleSmall, color = color)
    }
}

/** Tu foto en Inicio: anillo de brasa y botoncito de cámara. */
@Composable
fun MyPhotoButton(name: String, photo: String, size: Dp, onClick: () -> Unit) {
    Box(Modifier.size(size).pressable(onClick)) {
        Box(Modifier.size(size).clip(CircleShape).background(Brush.sweepGradient(listOf(Fx.Gold, Fx.Ember, Fx.Magenta, Fx.Gold))).padding(3.dp)) {
            Avatar(name.ifBlank { "Tú" }, photo, "#FF6A2B", size - 6.dp, lit = false)
        }
        Box(
            Modifier.align(Alignment.BottomEnd).size(size * 0.36f).clip(CircleShape).background(Fx.Bg).padding(3.dp).clip(CircleShape).background(Fx.Ember),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.PhotoCamera, "Cambiar foto", tint = Fx.Bg, modifier = Modifier.size(size * 0.2f)) }
    }
}
