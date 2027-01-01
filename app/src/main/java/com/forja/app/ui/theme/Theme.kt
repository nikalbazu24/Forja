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
import com.forja.app.domain.Look
import com.forja.app.domain.Looks
import com.forja.app.domain.Shade

/** Automático sigue al teléfono. */
enum class ThemeMode(val label: String) { SYSTEM("Automático"), LIGHT("Claro"), DARK("Oscuro") }

/**
 * Sistema de color «Aire»: fondo neutro, tarjetas claras y un solo color de acción. Cada persona elige su paleta ([Looks]).
 * Los nombres son semánticos: Ember = marca y avance, Fire = racha, Lime = comida sana, Gold = atención, Blue = neutro, Danger = salud.
 */
class Palette(
    val bg: Color, val surface: Color, val surface2: Color, val line: Color,
    val text: Color, val sub: Color, val soft: Color,
    val ember: Color, val emberDeep: Color, val gold: Color, val magenta: Color, val lime: Color, val limeDeep: Color,
    val blue: Color, val sky: Color, val violet: Color, val pink: Color, val danger: Color,
    val ink: Color, val onInk: Color, val second: Color, val onSecond: Color, val action: Color, val onAction: Color,
    val ring: Color, val track: Color, val glow: Color, val coach: List<Color>,
    val fire: Color, val fireCore: Color, val muscleOn: List<Color>,
    val body: Color, val bodyDeep: Color, val muscle: Color, val muscleSoft: Color, val muscleLine: Color, val bar: Color,
)

/** Lo que cambia con la paleta sale de [Shade]; los colores con significado propio (atención, salud, comida) son siempre los mismos. */
private fun palette(s: Shade, dark: Boolean) = Palette(
    bg = Color(s.bg), surface = Color(s.surface), surface2 = Color(s.surface2), line = Color(s.line), text = Color(s.text), sub = Color(s.sub), soft = Color(s.soft),
    ember = Color(s.accent), emberDeep = Color(s.accentDeep),
    gold = if (dark) Color(0xFFF7BC5C) else Color(0xFF855500), magenta = if (dark) Color(0xFFF08BB0) else Color(0xFFA62458),
    lime = s.food?.let { Color(it) } ?: if (dark) Color(0xFF8FD0A6) else Color(0xFF27694B), limeDeep = s.foodDeep?.let { Color(it) } ?: if (dark) Color(0xFF1C3D30) else Color(0xFFE0F0E7),
    blue = if (dark) Color(0xFFC9CCD6) else Color(0xFF454A57), sky = if (dark) Color(0xFF83BDF0) else Color(0xFF1B669F),
    violet = if (dark) Color(0xFFC3A6F2) else Color(0xFF6B4AA8), pink = if (dark) Color(0xFFFF8FB4) else Color(0xFFB02B5E), danger = if (dark) Color(0xFFFF9486) else Color(0xFFB3261E),
    ink = Color(s.ink), onInk = Color(s.onInk), second = Color(s.second), onSecond = Color(s.onSecond), action = Color(s.action), onAction = Color(s.onAction),
    ring = Color(s.ring), track = Color(s.track), glow = Color(s.glow), coach = s.coach.map { Color(it) },
    fire = Color(s.fire), fireCore = Color(s.fireCore), muscleOn = listOf(Color(s.hot), Color(s.hotEnd)),
    body = Color(s.body), bodyDeep = Color(s.bodyDeep), muscle = Color(s.muscle), muscleSoft = Color(s.muscleSoft), muscleLine = if (dark) Color(s.surface) else Color.White, bar = Color(s.bar),
)

object Fx {
    var dark by mutableStateOf(false)
    /** La paleta elegida. Se cambia con [use]; también la leen los widgets y los avisos. */
    var look by mutableStateOf(Looks.all.first())
        private set
    private var day by mutableStateOf(palette(look.day, false))
    private var night by mutableStateOf(palette(look.night, true))
    fun use(l: Look) { if (l != look) { look = l; day = palette(l.day, false); night = palette(l.night, true) } }
    private val p get() = if (dark) night else day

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
    /** El botón que acompaña al principal. Casi siempre es tinta; cambia si la acción ya es negra. */
    val Second get() = p.second
    val OnSecond get() = p.onSecond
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

    /** Acción principal de cada pantalla. */
    val Action get() = p.action
    val OnAction get() = p.onAction
    /** Fuego: la racha encendida. */
    val Fire get() = p.fire
    val FireCore get() = p.fireCore
    /** Músculo que trabaja. */
    val MuscleOn get() = p.muscleOn
    /** Fondo de celebración: siempre claro, para que se lea en negro. */
    val Party: List<Color> get() = Looks.party(look).map { Color(it) }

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
