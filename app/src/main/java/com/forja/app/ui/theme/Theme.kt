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
 * Sistema de color «Cordillera»: papel recortado en capas. De día, nieve y cielo; de noche, la misma montaña con luz de luna.
 * Los nombres son semánticos: Ember = acción y marca, Lime = logrado y comida sana, Gold = atención, Blue = descanso, Danger = salud.
 */
class Palette(
    val bg: Color, val surface: Color, val surface2: Color, val line: Color,
    val text: Color, val sub: Color, val soft: Color,
    val ember: Color, val emberDeep: Color, val gold: Color, val magenta: Color, val lime: Color, val limeDeep: Color,
    val blue: Color, val sky: Color, val violet: Color, val pink: Color, val danger: Color,
    val skyTop: Color, val skyBottom: Color, val ridges: List<Color>, val body: Color, val bodyDeep: Color, val muscle: Color,
)

val Day = Palette(
    bg = Color(0xFFF1F6F8), surface = Color(0xFFFFFFFF), surface2 = Color(0xFFE2ECF0), line = Color(0xFFC6D6DD),
    text = Color(0xFF12323B), sub = Color(0xFF486671), soft = Color(0xFF294A55),
    ember = Color(0xFFC03B1B), emberDeep = Color(0xFFFCE5DD), gold = Color(0xFF855500), magenta = Color(0xFFA62458),
    lime = Color(0xFF27694B), limeDeep = Color(0xFFE0F0E7), blue = Color(0xFF2B6475), sky = Color(0xFF1B669F),
    violet = Color(0xFF6B4AA8), pink = Color(0xFFB02B5E), danger = Color(0xFFB3261E),
    skyTop = Color(0xFFA9D2E8), skyBottom = Color(0xFFE6F2F6),
    ridges = listOf(Color(0xFFB5D2DE), Color(0xFF86B1C2), Color(0xFF528CA1), Color(0xFF2B6475)),
    body = Color(0xFFB7C9D1), bodyDeep = Color(0xFF6F8B96), muscle = Color(0xFFB9635A),
)

val Night = Palette(
    bg = Color(0xFF0E2027), surface = Color(0xFF17303A), surface2 = Color(0xFF223F4A), line = Color(0xFF31535F),
    text = Color(0xFFEFF6F8), sub = Color(0xFFA5BEC7), soft = Color(0xFFCFDFE4),
    ember = Color(0xFFFF8B69), emberDeep = Color(0xFF4A2A21), gold = Color(0xFFF0C765), magenta = Color(0xFFF08BB0),
    lime = Color(0xFF8FD0A6), limeDeep = Color(0xFF1C3D30), blue = Color(0xFF93C7D8), sky = Color(0xFF83BDF0),
    violet = Color(0xFFC3A6F2), pink = Color(0xFFFF8FB4), danger = Color(0xFFFF9486),
    skyTop = Color(0xFF0B1B2B), skyBottom = Color(0xFF274B5C),
    ridges = listOf(Color(0xFF2C5160), Color(0xFF25495A), Color(0xFF1E3F4D), Color(0xFF17303A)),
    body = Color(0xFF2C4752), bodyDeep = Color(0xFF122A33), muscle = Color(0xFFA85A53),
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
    val SkyTop get() = p.skyTop
    val SkyBottom get() = p.skyBottom
    val Ridges get() = p.ridges
    val BodyFill get() = p.body
    val BodyDeep get() = p.bodyDeep
    val MuscleTone get() = p.muscle

    /** Botón principal: igual de día y de noche, para que siempre se reconozca. */
    val Action = Color(0xFFFF6A45)
    val ActionEdge = Color(0xFFB63B1C)
    val OnAction = Color(0xFF1A1210)

    /** Progreso: un solo color. Los degradados quedan solo para el logo. */
    val brandH: Brush get() = SolidColor(Action)
}

/** Formas: pocas y siempre las mismas. */
object Rx {
    val Card = RoundedCornerShape(androidx.compose.ui.unit.Dp(18f))
    val Control = RoundedCornerShape(androidx.compose.ui.unit.Dp(14f))
    val Small = RoundedCornerShape(androidx.compose.ui.unit.Dp(10f))
}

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
