package com.forja.app.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.forja.app.R

object Fx {
    val Bg = Color(0xFF0E0F12)
    val Surface = Color(0xFF16181C)
    val Surface2 = Color(0xFF1F2127)
    val Line = Color(0xFF2A2D33)
    val Text = Color(0xFFF4F1EC)
    val Sub = Color(0xFFA7A39C)
    val Soft = Color(0xFFD8D3CB)
    val Ember = Color(0xFFFF6A2B)
    val EmberDeep = Color(0xFF2A1A12)
    val Gold = Color(0xFFFFB23F)
    val Magenta = Color(0xFFE0307A)
    val Coral = Color(0xFFFF5A3C)
    val Lime = Color(0xFF9BE15D)
    val LimeDeep = Color(0xFF1B2612)
    val Indigo = Color(0xFF1B1442)
    val Blue = Color(0xFFA7C7FF)
    val Danger = Color(0xFFFF6B6B)

    val brand = Brush.linearGradient(listOf(Gold, Coral, Magenta))
    val brandH = Brush.horizontalGradient(listOf(Gold, Coral, Magenta))
    val heroBg = Brush.linearGradient(listOf(Color(0xFF2A160C), Color(0xFF1A1020), Color(0xFF16110E)))
}

/** Saira Stencil: letras troqueladas, como metal marcado. Tiene un solo peso. */
val Display = FontFamily(Font(R.font.saira_stencil, FontWeight.Normal))

val Body = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_bold, FontWeight.Bold),
)

private val typography = Typography(
    displayLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.Normal, fontSize = 64.sp, lineHeight = 66.sp),
    displayMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.Normal, fontSize = 38.sp, lineHeight = 42.sp, letterSpacing = 0.5.sp),
    headlineLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.Normal, fontSize = 31.sp, lineHeight = 35.sp, letterSpacing = 0.5.sp),
    headlineMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.Normal, fontSize = 25.sp, lineHeight = 29.sp, letterSpacing = 0.5.sp),
    headlineSmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.Normal, fontSize = 22.sp, lineHeight = 26.sp, letterSpacing = 0.5.sp),
    titleLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.Normal, fontSize = 20.sp, lineHeight = 24.sp, letterSpacing = 0.5.sp),
    titleMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Body, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Body, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 16.sp),
    labelMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
    labelSmall = TextStyle(fontFamily = Body, fontWeight = FontWeight.Medium, fontSize = 11.sp),
)

@Composable
fun ForjaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Fx.Ember, onPrimary = Fx.Bg,
            secondary = Fx.Gold, tertiary = Fx.Magenta,
            background = Fx.Bg, onBackground = Fx.Text,
            surface = Fx.Surface, onSurface = Fx.Text,
            surfaceVariant = Fx.Surface2, onSurfaceVariant = Fx.Sub,
            surfaceContainer = Fx.Surface, surfaceContainerHigh = Fx.Surface2, surfaceContainerLow = Fx.Surface,
            outline = Fx.Line, error = Fx.Danger,
        ),
        typography = typography,
    ) {
        CompositionLocalProvider(LocalContentColor provides Fx.Text, content = content)
    }
}
