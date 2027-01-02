package com.forja.app.ui.components

import android.view.ViewTreeObserver
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Cuánto tapa el teclado, medido directo en la ventana antes de cada dibujo. Es cero si está cerrado.
 * Aplicar y quitar imePadding() según el caso no sirve: al aparecer a mitad de camino queda sin espacio y el teclado tapa el campo.
 */
@Composable
fun keyboardHeight(): Dp {
    val view = LocalView.current
    fun read() = ViewCompat.getRootWindowInsets(view)?.let { if (it.isVisible(WindowInsetsCompat.Type.ime())) it.getInsets(WindowInsetsCompat.Type.ime()).bottom else 0 } ?: 0
    var px by remember(view) { mutableIntStateOf(read()) }
    DisposableEffect(view) {
        val look = ViewTreeObserver.OnPreDrawListener { val now = read(); if (now != px) px = now; true }
        val layout = ViewTreeObserver.OnGlobalLayoutListener { val now = read(); if (now != px) px = now }
        val o = view.viewTreeObserver; o.addOnPreDrawListener(look); o.addOnGlobalLayoutListener(layout)
        onDispose { view.viewTreeObserver.let { if (it.isAlive) { it.removeOnPreDrawListener(look); it.removeOnGlobalLayoutListener(layout) } } }
    }
    return with(LocalDensity.current) { px.toDp() }
}
