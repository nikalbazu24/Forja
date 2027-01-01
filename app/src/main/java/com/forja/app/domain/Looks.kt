package com.forja.app.domain

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Cuentas de color en OKLCH: claridad (0 a 1), intensidad y tono (0 a 360). Dos colores con la misma claridad se ven igual de claros. */
object Tone {
    private fun toLinear(v: Int): Double { val c = v / 255.0; return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4) }
    private fun fromLinear(v: Double): Double = if (v <= 0.0031308) v * 12.92 else 1.055 * v.pow(1 / 2.4) - 0.055
    fun rgb(r: Int, g: Int, b: Int): Int = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    fun r(c: Int) = c shr 16 and 255
    fun g(c: Int) = c shr 8 and 255
    fun b(c: Int) = c and 255

    fun lab(c: Int): DoubleArray {
        val r = toLinear(r(c)); val g = toLinear(g(c)); val b = toLinear(b(c))
        val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b); val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b); val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        return doubleArrayOf(0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s, 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s, 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s)
    }

    private fun raw(l: Double, a: Double, b: Double): DoubleArray {
        val x = (l + 0.3963377774 * a + 0.2158037573 * b).pow(3); val y = (l - 0.1055613458 * a - 0.0638541728 * b).pow(3); val z = (l - 0.0894841775 * a - 1.2914855480 * b).pow(3)
        return doubleArrayOf(4.0767416621 * x - 3.3077115913 * y + 0.2309699292 * z, -1.2684380046 * x + 2.6097574011 * y - 0.3413193965 * z, -0.0041960863 * x - 0.7034186147 * y + 1.7076147010 * z)
    }

    private fun fits(l: Double, c: Double, h: Double): Boolean { val t = Math.toRadians(h); return raw(l, c * cos(t), c * sin(t)).all { it in -0.0005..1.0005 } }
    private fun fromLab(l: Double, a: Double, b: Double): Int { val v = raw(l, a, b).map { (fromLinear(it.coerceIn(0.0, 1.0)) * 255).roundToInt().coerceIn(0, 255) }; return rgb(v[0], v[1], v[2]) }

    /** El color pedido; si la pantalla no llega a esa intensidad, la máxima que se puede sin cambiar de tono. */
    fun of(l: Double, c: Double, h: Double): Int {
        var k = c
        if (!fits(l, k, h)) { var lo = 0.0; var hi = k; repeat(18) { val m = (lo + hi) / 2; if (fits(l, m, h)) lo = m else hi = m }; k = lo }
        val t = Math.toRadians(h)
        return fromLab(l, k * cos(t), k * sin(t))
    }

    fun light(c: Int) = lab(c)[0]
    fun chroma(c: Int) = lab(c).let { hypot(it[1], it[2]) }
    fun hue(c: Int): Double = lab(c).let { (Math.toDegrees(atan2(it[2], it[1])) + 360) % 360 }

    /** Mezcla: [by] es cuánto queda de [a]. */
    fun mix(a: Int, b: Int, by: Double): Int { val x = lab(a); val y = lab(b); return fromLab(x[0] * by + y[0] * (1 - by), x[1] * by + y[1] * (1 - by), x[2] * by + y[2] * (1 - by)) }

    private fun shine(c: Int) = 0.2126 * toLinear(r(c)) + 0.7152 * toLinear(g(c)) + 0.0722 * toLinear(b(c))
    fun contrast(a: Int, b: Int): Double { val x = shine(a); val y = shine(b); return (max(x, y) + 0.05) / (min(x, y) + 0.05) }

    /** La versión más viva de un tono: la claridad donde la pantalla puede dar más intensidad. */
    fun vivid(h: Double): Int {
        var best = 0.0; var at = 0.6; var l = 0.45
        while (l <= 0.9) { var c = 0.0; while (c < 0.4 && fits(l, c + 0.004, h)) c += 0.004; if (c > best) { best = c; at = l }; l += 0.01 }
        return of(at, best, h)
    }

    /** Aclara u oscurece hasta que se lea bien sobre todos los [on]. */
    fun until(c: Int, ratio: Double, step: Double, vararg on: Int): Int {
        val h = hue(c); val k = chroma(c); var l = light(c); var out = c
        while (on.any { contrast(out, it) < ratio } && l in 0.05..0.985) { l += step; out = of(l, k, h) }
        return out
    }

    fun far(a: Double, b: Double): Double { val d = abs(a - b) % 360; return min(d, 360 - d) }
}

/** La llama y el cintillo de Pudo: abajo, arriba y franjas. */
@Serializable
data class FlameTone(val low: Int, val high: Int, val band: Int)

/** Todos los colores de una paleta en un modo, de día o de noche. */
data class Shade(
    val bg: Int, val surface: Int, val surface2: Int, val line: Int, val text: Int, val sub: Int, val soft: Int,
    val accent: Int, val accentDeep: Int, val action: Int, val onAction: Int, val ring: Int, val track: Int, val glow: Int,
    val ink: Int, val onInk: Int, val second: Int, val onSecond: Int,
    val fire: Int, val fireCore: Int, val hot: Int, val hotEnd: Int, val muscleSoft: Int,
    val muscle: Int, val body: Int, val bodyDeep: Int, val coach: List<Int>, val bar: Int, val food: Int?, val foodDeep: Int?,
)

/** Una paleta lista: cómo se llama, sus dos modos, los cuatro colores del ícono y la llama de Pudo (null = la de siempre). */
data class Look(val id: String, val name: String, val note: String, val day: Shade, val night: Shade, val mark: List<Int>, val flame: FlameTone?) {
    fun shade(dark: Boolean) = if (dark) night else day
}

/**
 * Lo que eligió la persona. [id] es una paleta de la lista o "mia".
 * Para la propia: el tono principal, si va suave, el color del fuego (-1 naranjo, -2 igual al principal, o un tono) y si de noche el fondo es negro puro.
 */
@Serializable
data class ColorPick(val id: String = Looks.DEFAULT, val hue: Int = 225, val soft: Boolean = false, val fire: Int = -1, val black: Boolean = true, val icon: Boolean = true)

object Looks {
    const val DEFAULT = "forja"
    const val MINE = "mia"

    private fun hex(s: String): Int = (0xFF shl 24) or s.toInt(16)

    /** Dos colores: de día y de noche. */
    private class Two(val day: Int, val night: Int)
    private fun two(day: String, night: String = day) = Two(hex(day), hex(night))

    /** Lo propio de cada paleta; los grises salen de su tono. [deep] = claridad del fondo de noche (0 = negro). */
    private class Seed(
        val id: String, val name: String, val note: String, val h: Double, val cDay: Double, val cNight: Double, val deep: Double,
        val accent: Two, val action: Two, val onAction: Two, val ring: Two, val fire: Two, val core: Two, val hot: Int, val hotEnd: Int, val soft: Two,
        val mark: List<Int>, val flame: FlameTone?, val second: Two? = null, val onSecond: Two? = null, val food: Two? = null, val foodDeep: Two? = null,
    )

    private val fire = two("E0532A", "FF7241"); private val core = two("FFC36B"); private val hot = hex("FF9A62"); private val hotEnd = hex("D8401A"); private val fireSoft = two("F9CDBB", "B9826C")
    private val olive = two("6A6400", "DBD867"); private val oliveDeep = two("F1EFCF", "37350F")
    private fun m(vararg c: String) = c.map(::hex)
    private fun rgb(r: Int, g: Int, b: Int) = Tone.rgb(r, g, b)

    private val seeds = listOf(
        Seed("celeste", "Celeste total", "Todo celeste, hasta la llama de Pudo", 225.0, .014, .012, .0, two("00628F", "74D2F8"), two("45BFF2", "55C8F7"), two("04161F"), two("169DDB", "55C8F7"),
            two("1B9FDF", "55C8F7"), two("C9F0FF", "E4F8FF"), hex("8ADCFA"), hex("0B7FC0"), two("C3E8F8", "4C7F97"), m("D4F3FF", "7DD3F8", "2BA6E4", "0A4C7A"), FlameTone(rgb(16, 118, 205), rgb(228, 250, 255), rgb(70, 176, 228))),
        Seed("celeste_fuego", "Celeste y fuego", "La app celeste y el fuego naranjo", 225.0, .014, .012, .0, two("00628F", "74D2F8"), two("45BFF2", "55C8F7"), two("04161F"), two("169DDB", "55C8F7"),
            fire, core, hot, hotEnd, fireSoft, m("D4F3FF", "7DD3F8", "2BA6E4", "FF6A2B"), null),
        Seed("bosque", "Bosque", "Verde con fuego naranjo, la casa del pudú", 150.0, .012, .018, .17, two("1C6B45", "7FE0A9"), two("1C6B45", "6FDC9F"), two("FFFFFF", "04170D"), two("2C9160", "6FDC9F"),
            fire, core, hot, hotEnd, fireSoft, m("C9F2D6", "6FCF97", "1F7A4D", "FF6A2B"), null, food = olive, foodDeep = oliveDeep),
        Seed("lima", "Lima", "Negro con lima eléctrica", 120.0, .004, .004, .0, two("4A6400", "CDF74A"), two("C5F52C"), two("10160A"), two("729A00", "C5F52C"),
            two("84B400", "C5F52C"), two("EFFFC0", "F8FFE0"), hex("D2F84A"), hex("7DA600"), two("E4F4B0", "71853F"), m("F1FFC2", "D5FA5A", "9FCC10", "1D2410"), FlameTone(rgb(110, 160, 0), rgb(244, 255, 180), rgb(150, 205, 20))),
        Seed("violeta", "Violeta", "Violeta con fuego rosado", 295.0, .014, .032, .16, two("5A2FD6", "BDA8FF"), two("6A3DF0", "B197FF"), two("FFFFFF", "140A33"), two("7D54F5", "A98BFF"),
            two("E0348A", "FF7AB8"), two("FFE0EE"), hex("FF9ACB"), hex("C22578"), two("FBD3E6", "A0698A"), m("EADFFF", "B9A0FF", "6A3DF0", "E0348A"), FlameTone(rgb(196, 30, 122), rgb(255, 225, 240), rgb(140, 100, 250))),
        Seed("mora", "Mora", "Frambuesa intensa con fondo rosado", 5.0, .011, .018, .15, two("A80F47", "FF94B6"), two("B8134F", "FF7AA5"), two("FFFFFF", "2B0413"), two("D6246A", "FF7AA5"),
            two("D6246A", "FF7AA5"), two("FFDBE6"), hex("FF93B5"), hex("B8134F"), two("FBD0DD", "9C6577"), m("FFD9E4", "FF8FB2", "DC2C6C", "6D0A30"), FlameTone(rgb(190, 20, 80), rgb(255, 214, 228), rgb(226, 60, 118))),
        Seed("oro", "Oro", "Negro y dorado, como medalla", 85.0, .006, .006, .0, two("765200", "FFD35C"), two("F6BD16"), two("1C1400"), two("BB8300", "F6BD16"),
            two("E08600", "FFB52E"), two("FFF0BD"), hex("FFD35C"), hex("D98A00"), two("FBE7B0", "8F7638"), m("FFF0BD", "FFD35C", "EEA90C", "3A2A05"), null),
        Seed("grafito", "Grafito", "Blanco y negro: el color es del fuego", 250.0, .002, .003, .13, two("16181A", "F3F4F5"), two("16181A", "F3F4F5"), two("FFFFFF", "16181A"), two("3A3D40", "F3F4F5"),
            fire, core, hot, hotEnd, fireSoft, m("F3F4F5", "A9ADB1", "4A4E52", "FF6A2B"), null, two("DCDEE0", "363A3E"), two("16181A", "F3F4F5")),
        Seed("cobalto", "Cobalto", "Azul fuerte con fuego amarillo", 268.0, .013, .04, .17, two("1F45E0", "A3B7FF"), two("1F45E0", "3F62FA"), two("FFFFFF"), two("2F55F0", "6B8AFF"),
            two("E39A00", "FFD23F"), two("FFF3B0"), hex("FFE27A"), hex("EEA900"), two("FBEBB0", "8B7B45"), m("DBE4FF", "7F9BFF", "2448E6", "FFC61A"), FlameTone(rgb(240, 150, 0), rgb(255, 250, 190), rgb(60, 98, 245))),
        // Las que se sumaron después del boceto.
        Seed("turquesa", "Turquesa y coral", "Mar con fuego coral", 195.0, .014, .022, .16, two("00686B", "62E2DC"), two("007A7D", "3FD6D0"), two("FFFFFF", "00201F"), two("0A9596", "3FD6D0"),
            two("E04F45", "FF8A78"), two("FFDCD3"), hex("FFAB9B"), hex("D9443A"), two("FBD3CB", "A9675D"), m("CFF5F1", "5FD3CD", "0A8C8E", "F2604F"), FlameTone(rgb(222, 62, 54), rgb(255, 222, 208), rgb(20, 160, 160))),
        Seed("rubi", "Rubí", "Negro y rojo, con fuego dorado", 22.0, .006, .006, .0, two("A80F1E", "FF8F8C"), two("C4141F", "DE2A35"), two("FFFFFF"), two("D3202C", "FF5A5F"),
            two("D98A00", "FFC83A"), two("FFF0BD"), hex("FFD35C"), hex("E08A00"), two("FBE7B0", "8F7638"), m("FFD9D6", "FF7B7B", "C4141F", "F6B21A"), null),
        Seed("menta", "Menta", "Suave y fresca, con fuego durazno", 168.0, .013, .018, .17, two("00634A", "9DF0CF"), two("8FE8C4"), two("06231A"), two("1F9571", "8FE8C4"),
            two("DD6136", "FFAB85"), two("FFE3CF"), hex("FFBE9E"), hex("E4683C"), two("FBD9C8", "A97C68"), m("DDFBEF", "A6EDD0", "4DBF98", "FF8A5C"), null, food = olive, foodDeep = oliveDeep),
        Seed("lavanda", "Lavanda", "Lila claro con fuego celeste", 302.0, .014, .026, .165, two("6044A8", "D9C9FF"), two("CDB8FF"), two("1E1236"), two("8D6FE0", "CDB8FF"),
            two("2585C4", "8FD8FF"), two("E0F5FF"), hex("A5DFFF"), hex("3D8FD6"), two("CDE6F7", "5F869E"), m("F2EAFF", "CDB8FF", "9473E0", "3FA6E8"), FlameTone(rgb(36, 112, 205), rgb(226, 247, 255), rgb(158, 128, 232))),
        Seed("chicle", "Chicle", "Rosado fuerte con fuego violeta", 348.0, .013, .022, .155, two("A3175F", "FFA9D4"), two("FF8FC7"), two("3A0620"), two("D94B92", "FF8FC7"),
            two("7B4DE0", "B79BFF"), two("EEE6FF"), hex("C6AEFF"), hex("7040DA"), two("E4DAFB", "7E6C9F"), m("FFE3F1", "FFA9D4", "EE5BA6", "7040DA"), FlameTone(rgb(102, 52, 212), rgb(238, 228, 255), rgb(238, 92, 166))),
        Seed("cafe", "Café", "Café y cobre, con fuego naranjo", 55.0, .010, .014, .165, two("7D421C", "F0B88C"), two("7D421C", "E2A06F"), two("FFFFFF", "241004"), two("A9643A", "E2A06F"),
            fire, core, hot, hotEnd, fireSoft, m("F7E1CF", "DDA57C", "8A4B22", "FF6A2B"), null),
    )

    private fun hx(s: String) = hex(s)
    /** La de siempre, con sus colores exactos. */
    private val forja = Look(
        DEFAULT, "Naranjo Forja", "El de siempre",
        Shade(hx("F0F0F2"), hx("FFFFFF"), hx("E9E9ED"), hx("D5D5DB"), hx("18181B"), hx("5A5B64"), hx("3B3C43"), hx("BE3A15"), hx("FDE3D9"), hx("D2431B"), hx("FFFFFF"), hx("E0532A"), hx("DADAE0"), hx("FFD9C6"),
            hx("18181B"), hx("FFFFFF"), hx("18181B"), hx("FFFFFF"), hx("E0532A"), hx("FFE08A"), hx("FF9A62"), hx("D8401A"), hx("F9CDBB"), hx("D0D1D9"), hx("A9AAB4"), hx("7B7D89"), m("FFE3B8", "FFD3C2", "F6CFDC"), hx("FFFFFF"), null, null),
        Shade(hx("131315"), hx("212125"), hx("323238"), hx("45454D"), hx("F6F5F5"), hx("ADADB6"), hx("D6D6DB"), hx("FF8E66"), hx("4A271A"), hx("D2431B"), hx("FFFFFF"), hx("FF7241"), hx("3B3B43"), hx("5A2614"),
            hx("F6F5F5"), hx("18181B"), hx("F6F5F5"), hx("18181B"), hx("FF7241"), hx("FFE08A"), hx("FF9A62"), hx("D8401A"), hx("B9826C"), hx("74757F"), hx("55565F"), hx("2B2C33"), m("54401F", "5B2C1E", "4E2836"), hx("2B2B30"), null, null),
        m("FFD27A", "FFA043", "FF6A45", "C92C5F"), null,
    )

    private fun shade(s: Seed, dark: Boolean): Shade {
        fun t(x: Two) = if (dark) x.night else x.day
        fun day(l: Double, k: Double = 1.0) = Tone.of(l, s.cDay * k, s.h)
        fun soft(l: Double, k: Double = 1.0) = Tone.of(l, s.cNight * k, s.h)
        // De noche todo se cuenta desde el fondo: si es negro puro, las tarjetas suben un poco más para separarse.
        val zero = s.deep == 0.0
        fun up(n: Double, k: Double = 1.0) = Tone.of((if (zero) 0.1 else s.deep) + n, s.cNight * k, s.h)
        val white = 0xFFFFFFFF.toInt(); val black = 0xFF000000.toInt()
        val ring = t(s.ring); val fire = t(s.fire); val base = if (dark) black else white
        val surface = if (dark) up(if (zero) 0.1 else 0.065) else white
        val surface2 = if (dark) up(if (zero) 0.18 else 0.14, 1.2) else day(0.925, 1.5)
        val ink = if (dark) soft(0.975, 0.4) else day(0.2, 1.2); val onInk = if (dark) day(0.2, 1.2) else white
        val c1 = Tone.mix(ring, base, if (dark) 0.32 else 0.20); val c2 = Tone.mix(fire, base, if (dark) 0.28 else 0.26)
        return Shade(
            bg = if (!dark) day(0.963) else if (zero) black else soft(s.deep), surface = surface, surface2 = surface2,
            line = if (dark) up(0.27, 1.3) else day(0.85, 1.7), text = ink, sub = if (dark) soft(0.765, 1.3) else day(0.47, 2.0), soft = if (dark) soft(0.88) else day(0.35, 1.6),
            accent = t(s.accent), accentDeep = Tone.mix(ring, surface, if (dark) 0.26 else 0.16), action = t(s.action), onAction = t(s.onAction), ring = ring,
            track = if (dark) up(if (zero) 0.2 else 0.17, 1.2) else day(0.885, 1.6), glow = Tone.mix(ring, base, if (dark) 0.30 else 0.26),
            ink = ink, onInk = onInk, second = s.second?.let(::t) ?: ink, onSecond = s.onSecond?.let(::t) ?: onInk,
            fire = fire, fireCore = t(s.core), hot = s.hot, hotEnd = s.hotEnd, muscleSoft = t(s.soft),
            muscle = if (dark) soft(0.55, 1.1) else day(0.875, 0.9), body = if (dark) soft(0.43, 1.2) else day(0.745, 1.3), bodyDeep = if (dark) soft(0.29, 1.2) else day(0.6, 1.4),
            coach = listOf(c1, Tone.mix(c1, c2, 0.5), c2), bar = if (dark) Tone.mix(surface2, surface, 0.45) else white, food = s.food?.let(::t), foodDeep = s.foodDeep?.let(::t),
        )
    }

    /** Degradado de celebración (racha, widget de Pudo): dorado si el fuego es naranjo o dorado, o el fuego de la paleta aclarado. */
    fun party(l: Look): List<Int> = if (l.flame == null) listOf(hex("FFE7A8"), hex("FFC25F")) else listOf(Tone.mix(l.day.hot, hex("FFFFFF"), 0.4), Tone.mix(l.day.hot, hex("FFFFFF"), 0.9))

    fun css(c: Int) = "#%06X".format(c and 0xFFFFFF)

    /** La sombra del pulso en el ícono. */
    fun shadow(l: Look): Int = if (l.id == DEFAULT) hex("7E1539") else Tone.mix(l.mark[3], 0xFF000000.toInt(), 0.5)
    /** El fondo del ícono: claro de día, negro de noche. El naranjo usa siempre el suyo. */
    fun plate(l: Look, dark: Boolean): Int = if (l.id == DEFAULT) hex("FFEDE3") else if (dark) 0xFF000000.toInt() else Tone.mix(l.mark[1], 0xFFFFFFFF.toInt(), 0.18)

    private fun look(s: Seed) = Look(s.id, s.name, s.note, shade(s, false), shade(s, true), s.mark, s.flame)

    val all: List<Look> by lazy { listOf(forja) + seeds.map(::look) }

    fun of(p: ColorPick): Look = if (p.id == MINE) mine(p) else all.firstOrNull { it.id == p.id } ?: forja

    /** Arma una paleta completa desde lo que eligió la persona. Los colores de texto se ajustan solos hasta que se lean bien. */
    fun mine(p: ColorPick): Look {
        val h = ((p.hue % 360) + 360) % 360.0
        fun strong(hue: Double) = Tone.vivid(hue).let { if (p.soft) Tone.of(Tone.light(it) * 0.4 + 0.8 * 0.6, Tone.chroma(it) * 0.5, hue) else it }
        val main = strong(h); val cDay = if (p.soft) .011 else .014; val cNight = if (p.black) .010 else .024; val deep = if (p.black) 0.0 else .16
        val white = hex("FFFFFF"); val dayBg = Tone.of(.925, cDay * 1.5, h); val nightBg = if (p.black) Tone.of(.28, cNight * 1.2, h) else Tone.of(.30, cNight * 1.2, h)
        val night = Tone.until(main, 4.0, 0.01, Tone.of((if (p.black) 0.2 else deep + .065), cNight, h))
        fun on(c: Int): Int { val dark = Tone.of(.17, .03, h); return if (Tone.contrast(dark, c) >= Tone.contrast(white, c) || Tone.contrast(white, c) < 4.5) dark else white }
        // Ni negro ni blanco calzan siempre a la primera: el botón se aclara hasta que su texto se lea.
        fun button(c: Int): Int { var x = c; var n = 0; while (Tone.contrast(on(x), x) < 4.6 && n++ < 40) x = Tone.of(Tone.light(x) + 0.01, Tone.chroma(x), Tone.hue(x)); return x }
        val day = button(main); val dark = button(night)
        val accent = Two(Tone.until(main, 4.7, -0.01, dayBg, white), Tone.until(main, 6.0, 0.01, nightBg))
        val ring = Two(Tone.until(main, 3.0, -0.01, white), night)
        val mark = Tone.chroma(main)
        val markOf = listOf(Tone.of(.94, mark * .3, h), Tone.of(.82, mark * .7, h), Tone.of(.62, mark, h))
        if (p.fire == -1) return look(Seed(MINE, "Mi paleta", "Hecha por ti", h, cDay, cNight, deep, accent, Two(day, dark), Two(on(day), on(dark)), ring, fire, core, hot, hotEnd, fireSoft, markOf + hex("FF6A2B"), null))
        val fh = if (p.fire == -2) h else ((p.fire % 360) + 360) % 360.0
        val f = strong(fh); val fc = Tone.chroma(f)
        return look(Seed(
            MINE, "Mi paleta", "Hecha por ti", h, cDay, cNight, deep, accent, Two(day, dark), Two(on(day), on(dark)), ring,
            Two(Tone.until(f, 3.0, -0.01, white), Tone.until(f, 5.0, 0.01, nightBg)), Two(Tone.of(.95, fc * .28, fh), Tone.of(.97, fc * .2, fh)),
            Tone.of(.84, fc * .75, fh), Tone.of(min(.62, Tone.light(f)), fc, fh), Two(Tone.of(.905, fc * .3, fh), Tone.of(.58, fc * .42, fh)),
            markOf + (if (p.fire == -2) Tone.of(.34, mark * .6, h) else f), FlameTone(Tone.of(.54, fc, fh), Tone.of(.965, fc * .2, fh), if (p.soft) Tone.of(.7, mark, h) else main),
        ))
    }

    /** El ícono que corresponde: el de la paleta o, si es propia, el del color más parecido. */
    fun icon(p: ColorPick): String {
        if (!p.icon) return DEFAULT
        if (p.id != MINE) return of(p).id
        val me = Tone.hue(mine(p).mark[2])
        val twin = if (p.fire == -2) listOf("celeste", "lima", "mora") else emptyList()
        return (all - all.first { it.id == "grafito" }).minBy { Tone.far(Tone.hue(it.mark[2]), me) + (if (p.fire == -1 && it.flame != null) 6.0 else 0.0) - (if (it.id in twin) 6.0 else 0.0) }.id
    }
}
