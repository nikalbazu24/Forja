package com.forja.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.forja.app.R

/** Automático sigue al teléfono. */
enum class ThemeMode(val label: String) { SYSTEM("Automático"), LIGHT("Claro"), DARK("Oscuro") }

/**
 * Sistema de color «Aire»: fondo claro y neutro, tarjetas blancas y un solo color de acción, el naranjo de Forja.
 * Los nombres son semánticos: Ember = marca y avance, Lime = comida sana, Gold = atención, Blue = neutro, Danger = salud.
 */
class Palette(
    val bg: Color, val surface: Color, val surface2: Color, val line: Color,
    val text: Color, val sub: Color, val soft: Color,
    val ember: Color, val emberDeep: Color, val gold: Color, val magenta: Color, val lime: Color, val limeDeep: Color,
    val blue: Color, val sky: Color, val violet: Color, val pink: Color, val danger: Color,
    val ink: Color, val onInk: Color, val ring: Color, val track: Color, val glow: Color, val coach: List<Color>,
    val body: Color, val bodyDeep: Color, val muscle: Color, val muscleSoft: Color, val muscleLine: Color, val bar: Color,
)

val Day = Palette(
    bg = Color(0xFFF0F0F2), surface = Color(0xFFFFFFFF), surface2 = Color(0xFFE9E9ED), line = Color(0xFFD5D5DB),
    text = Color(0xFF18181B), sub = Color(0xFF5A5B64), soft = Color(0xFF3B3C43),
    ember = Color(0xFFBE3A15), emberDeep = Color(0xFFFDE3D9), gold = Color(0xFF855500), magenta = Color(0xFFA62458),
    lime = Color(0xFF27694B), limeDeep = Color(0xFFE0F0E7), blue = Color(0xFF454A57), sky = Color(0xFF1B669F),
    violet = Color(0xFF6B4AA8), pink = Color(0xFFB02B5E), danger = Color(0xFFB3261E),
    ink = Color(0xFF18181B), onInk = Color(0xFFFFFFFF), ring = Color(0xFFE0532A), track = Color(0xFFDADAE0), glow = Color(0xFFFFD9C6),
    coach = listOf(Color(0xFFFFE3B8), Color(0xFFFFD3C2), Color(0xFFF6CFDC)),
    body = Color(0xFFA9AAB4), bodyDeep = Color(0xFF7B7D89), muscle = Color(0xFFD0D1D9), muscleSoft = Color(0xFFF9CDBB), muscleLine = Color(0xFFFFFFFF), bar = Color(0xFFFFFFFF),
)

val Night = Palette(
    bg = Color(0xFF131315), surface = Color(0xFF212125), surface2 = Color(0xFF323238), line = Color(0xFF45454D),
    text = Color(0xFFF6F5F5), sub = Color(0xFFADADB6), soft = Color(0xFFD6D6DB),
    ember = Color(0xFFFF8E66), emberDeep = Color(0xFF4A271A), gold = Color(0xFFF7BC5C), magenta = Color(0xFFF08BB0),
    lime = Color(0xFF8FD0A6), limeDeep = Color(0xFF1C3D30), blue = Color(0xFFC9CCD6), sky = Color(0xFF83BDF0),
    violet = Color(0xFFC3A6F2), pink = Color(0xFFFF8FB4), danger = Color(0xFFFF9486),
    ink = Color(0xFFF6F5F5), onInk = Color(0xFF18181B), ring = Color(0xFFFF7241), track = Color(0xFF3B3B43), glow = Color(0xFF5A2614),
    coach = listOf(Color(0xFF54401F), Color(0xFF5B2C1E), Color(0xFF4E2836)),
    body = Color(0xFF55565F), bodyDeep = Color(0xFF2B2C33), muscle = Color(0xFF74757F), muscleSoft = Color(0xFFB9826C), muscleLine = Color(0xFF1E1E22), bar = Color(0xFF2B2B30),
)

object Fx {
    var dark by mutableStateOf(false)
    private val p get() = if (dark) Night else Day

    val Bg get() = p.bg
    val Surface get() = p.surface
    val Surface2 get() = p.surface2
    val Line get() = p.line
    val Text get() = p.text
    val Sub get() = p.sub
    val Soft get() = p.soft
    val Ember get() = p.ember
    val EmberDeep get() = p.emberDeep
    val Gold get() = p.gold
    val Magenta get() = p.magenta
    val Lime get() = p.lime
    val LimeDeep get() = p.limeDeep
    val Blue get() = p.blue
    val Sky get() = p.sky
    val Violet get() = p.violet
    val Pink get() = p.pink
    val Danger get() = p.danger
    /** Botones y selección en tinta: negro de día, blanco de noche. */
    val Ink get() = p.ink
    val OnInk get() = p.onInk
    val Ring get() = p.ring
    val Track get() = p.track
    val Glow get() = p.glow
    val Coach get() = p.coach
    val Bar get() = p.bar
    val BodyFill get() = p.body
    val BodyDeep get() = p.bodyDeep
    val MuscleTone get() = p.muscle
    val MuscleSoft get() = p.muscleSoft
    val MuscleLine get() = p.muscleLine

    /** Acción principal: el mismo naranjo de día y de noche, para que siempre se reconozca. */
    val Action = Color(0xFFD2431B)
    val OnAction = Color(0xFFFFFFFF)
    /** Músculo que trabaja. */
    val MuscleOn = listOf(Color(0xFFFF9A62), Color(0xFFD8401A))

    val brandH: Brush get() = SolidColor(p.ring)
}

/** Formas: pocas y siempre las mismas. Los botones son píldoras. */
object Rx {
    val Card = RoundedCornerShape(androidx.compose.ui.unit.Dp(28f))
    val Control = RoundedCornerShape(androidx.compose.ui.unit.Dp(22f))
    val Small = RoundedCornerShape(androidx.compose.ui.unit.Dp(18f))
    val Round = RoundedCornerShape(50)
}

/** Espacio que ocupa la barra flotante, para que nada quede tapado al final de cada pestaña. */
val LocalBarSpace = androidx.compose.runtime.staticCompositionLocalOf { androidx.compose.ui.unit.Dp(0f) }

/** Saira Stencil: solo para el logo y el título de cada pantalla. */
val Display = FontFamily(Font(R.font.saira_stencil, FontWeight.Normal))

/** Figtree: letra simple y abierta, para todo lo demás. */
val Body = FontFamily(
    Font(R.font.figtree_regular, FontWeight.Normal),
    Font(R.font.figtree_medium, FontWeight.Medium),
    Font(R.font.figtree_semibold, FontWeight.SemiBold),
    Font(R.font.figtree_bold, FontWeight.Bold),
)

private fun t(size: Double, line: Double, w: FontWeight = FontWeight.Normal) = TextStyle(fontFamily = Body, fontWeight = w, fontSize = size.sp, lineHeight = line.sp)

private val typography = Typography(
    displayLarge = t(60.0, 64.0, FontWeight.Bold),
    displayMedium = t(36.0, 41.0, FontWeight.Bold),
    headlineLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.Normal, fontSize = 29.sp, lineHeight = 34.sp, letterSpacing = 0.3.sp),
    headlineMedium = t(25.0, 30.0, FontWeight.Bold),
    headlineSmall = t(22.0, 27.0, FontWeight.Bold),
    titleLarge = t(20.0, 25.0, FontWeight.Bold),
    titleMedium = t(18.0, 23.0, FontWeight.SemiBold),
    titleSmall = t(16.0, 21.0, FontWeight.SemiBold),
    bodyLarge = t(17.0, 24.0),
    bodyMedium = t(15.5, 22.0),
    bodySmall = t(14.0, 19.5),
    labelLarge = t(16.5, 21.0, FontWeight.Bold),
    labelMedium = t(14.0, 18.0, FontWeight.SemiBold),
    labelSmall = t(12.5, 16.0, FontWeight.Medium),
)

@Composable
fun ForjaTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    if (Fx.dark != dark) Fx.dark = dark
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        (view.context as? Activity)?.window?.let { w ->
            WindowCompat.getInsetsController(w, view).apply { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
        }
    }
    val base = if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        colorScheme = base.copy(
            primary = Fx.Ember, onPrimary = Fx.Bg, primaryContainer = Fx.EmberDeep, onPrimaryContainer = Fx.Text,
            secondary = Fx.Blue, onSecondary = Fx.Bg, secondaryContainer = Fx.Surface2, onSecondaryContainer = Fx.Text, tertiary = Fx.Lime,
            background = Fx.Bg, onBackground = Fx.Text, surface = Fx.Surface, onSurface = Fx.Text,
            surfaceVariant = Fx.Surface2, onSurfaceVariant = Fx.Sub, surfaceTint = Fx.Surface,
            surfaceContainerLowest = Fx.Surface, surfaceContainerLow = Fx.Surface, surfaceContainer = Fx.Surface, surfaceContainerHigh = Fx.Surface, surfaceContainerHighest = Fx.Surface2,
            outline = Fx.Sub, outlineVariant = Fx.Line, error = Fx.Danger, onError = Fx.Bg,
        ),
        typography = typography,
    ) { CompositionLocalProvider(LocalContentColor provides Fx.Text, content = content) }
}
