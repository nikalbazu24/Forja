package com.forja.app.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Fondo celeste de los dibujos, para que el marco no se note. */
val AnimBg = Color(0xFFD8F1FD)

/** Los dibujos de un ejercicio: posición inicial y final (o una sola si es una postura). */
@Composable
private fun frames(id: String): List<androidx.compose.ui.graphics.ImageBitmap> {
    val context = LocalContext.current
    return remember(id) {
        (0..1).mapNotNull { n -> runCatching { context.assets.open("anim/${id}_$n.webp").use { BitmapFactory.decodeStream(it) }.asImageBitmap() }.getOrNull() }
    }
}

/** Muestra cómo se hace, alternando las dos posiciones. Se puede pausar o ver más lento. */
@Composable
fun ExerciseAnim(id: String, name: String, modifier: Modifier = Modifier, paused: Boolean = false, slow: Boolean = false, inset: Dp = 0.dp, end: Boolean = false) {
    val f = frames(id)
    Box(modifier.background(AnimBg).padding(inset).semantics { contentDescription = "Cómo se hace: $name" }, contentAlignment = Alignment.Center) {
        if (f.isEmpty()) return@Box
        Image(if (end) f.last() else f[0], null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        if (f.size > 1 && !paused) {
            val period = if (slow) 4400 else 2200
            key(period) {
                val a by rememberInfiniteTransition(label = "anim").animateFloat(
                    0f, 1f, infiniteRepeatable(keyframes {
                        durationMillis = period
                        0f at 0; 0f at period * 35 / 100; 1f at period / 2; 1f at period * 85 / 100; 0f at period
                    }), label = "frame",
                )
                Image(f[1], null, Modifier.fillMaxSize().alpha(a), contentScale = ContentScale.Fit)
            }
        }
    }
}
