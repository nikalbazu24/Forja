package com.forja.app.domain

import kotlin.math.abs

/**
 * Sabe cuándo la cámara está quieta mirando algo. Recibe una versión diminuta de cada cuadro (solo brillo) y avanza de 0 a 1.
 * No reconoce comida: eso lo hace la IA. Solo evita sacar fotos movidas, a oscuras o a una superficie lisa.
 */
class Steady(private val holdMs: Long = 1200, private val settleMs: Long = 900) {
    private var last: IntArray? = null
    private var opened = -1L
    private var since = -1L

    fun reset() { last = null; opened = -1; since = -1 }

    fun feed(frame: IntArray, now: Long): Float {
        if (opened < 0) opened = now
        val prev = last; last = frame
        if (prev == null || prev.size != frame.size || frame.isEmpty()) { since = -1; return 0f }
        val moved = frame.indices.sumOf { abs(frame[it] - prev[it]) } / frame.size.toFloat()
        val mean = frame.average(); val detail = frame.sumOf { abs(it - mean) } / frame.size
        // Al abrir se espera un poco, para alcanzar a apuntar.
        if (moved > 5f || mean < 28 || detail < 9 || now - opened < settleMs) { since = -1; return 0f }
        if (since < 0) since = now
        return ((now - since) / holdMs.toFloat()).coerceIn(0f, 1f)
    }
}
