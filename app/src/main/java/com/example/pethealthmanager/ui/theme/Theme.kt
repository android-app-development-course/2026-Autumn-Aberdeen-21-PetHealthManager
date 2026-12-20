package com.example.pethealthmanager.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Brand colours that stay the same in light and dark mode.
val Coral = Color(0xFFFF6B4A)
val CoralDeep = Color(0xFFE8502F)
val Mango = Color(0xFFFFB020)
val Mint = Color(0xFF2FAE72)
val Blush = Color(0xFFFF8FA3)
val FurTan = Color(0xFFF3B87E)
val FurTanDeep = Color(0xFFD08A4B)
val Sky = Color(0xFF4E9FD1)
val Lavender = Color(0xFF8B7FD4)
val Berry = Color(0xFFD4678A)

/**
 * Surface and text colours that change with the theme. Screens read them
 * through the composable properties below, so no screen hard-codes a
 * light-only background or text colour.
 */
data class PetPalette(
    val isDark: Boolean,
    val cream: Color,
    val creamDeep: Color,
    val creamWarm: Color,
    val paper: Color,
    val ink: Color,
    val inkSoft: Color,
    val apricot: Color,
    val mintSoft: Color,
    val mintInk: Color,
    val errorSoft: Color,
    val errorInk: Color
)

private val LightPalette = PetPalette(
    isDark = false,
    cream = Color(0xFFFFF7EE),
    creamDeep = Color(0xFFFFEEDC),
    creamWarm = Color(0xFFFFE7CE),
    paper = Color(0xFFFFFFFF),
    ink = Color(0xFF3B2A22),
    inkSoft = Color(0xFF8C6F61),
    apricot = Color(0xFFFFD9AE),
    mintSoft = Color(0xFFDEF5E9),
    mintInk = Color(0xFF1E7D52),
    errorSoft = Color(0xFFFFE7E0),
    errorInk = Color(0xFFC0392B)
)

private val DarkPalette = PetPalette(
    isDark = true,
    cream = Color(0xFF1C1512),
    creamDeep = Color(0xFF2D221D),
    creamWarm = Color(0xFF33241C),
    paper = Color(0xFF281F1B),
    ink = Color(0xFFF5E9E0),
    inkSoft = Color(0xFFBFA89B),
    apricot = Color(0xFF5C4033),
    mintSoft = Color(0xFF1E3A2E),
    mintInk = Color(0xFF7FE0B0),
    errorSoft = Color(0xFF3F2320),
    errorInk = Color(0xFFFF8A78)
)

val LocalPetPalette = staticCompositionLocalOf { LightPalette }

val Cream: Color
    @Composable @ReadOnlyComposable get() = LocalPetPalette.current.cream
val CreamDeep: Color
    @Composable @ReadOnlyComposable get() = LocalPetPalette.current.creamDeep
val CreamWarm: Color
    @Composable @ReadOnlyComposable get() = LocalPetPalette.current.creamWarm
val Paper: Color
    @Composable @ReadOnlyComposable get() = LocalPetPalette.current.paper
val Ink: Color
    @Composable @ReadOnlyComposable get() = LocalPetPalette.current.ink
val InkSoft: Color
    @Composable @ReadOnlyComposable get() = LocalPetPalette.current.inkSoft
val Apricot: Color
    @Composable @ReadOnlyComposable get() = LocalPetPalette.current.apricot
val MintSoft: Color
    @Composable @ReadOnlyComposable get() = LocalPetPalette.current.mintSoft
val MintInk: Color
    @Composable @ReadOnlyComposable get() = LocalPetPalette.current.mintInk
val ErrorSoft: Color
    @Composable @ReadOnlyComposable get() = LocalPetPalette.current.errorSoft
val ErrorInk: Color
    @Composable @ReadOnlyComposable get() = LocalPetPalette.current.errorInk

private val LightColorScheme = lightColorScheme(
    primary = Coral,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9AE),
    onPrimaryContainer = Color(0xFF3B2A22),
    secondary = Mango,
    onSecondary = Color(0xFF3B2A22),
    background = Color(0xFFFFF7EE),
    onBackground = Color(0xFF3B2A22),
    surface = Color.White,
    onSurface = Color(0xFF3B2A22),
    surfaceVariant = Color(0xFFFFEEDC),
    onSurfaceVariant = Color(0xFF8C6F61),
    error = Color(0xFFC0392B),
    onError = Color.White,
    outline = Color(0xFFFFD9AE)
)

private val DarkColorScheme = darkColorScheme(
    primary = Coral,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF5C4033),
    onPrimaryContainer = Color(0xFFFFE3D0),
    secondary = Mango,
    onSecondary = Color(0xFF3B2A22),
    background = Color(0xFF1C1512),
    onBackground = Color(0xFFF5E9E0),
    surface = Color(0xFF281F1B),
    onSurface = Color(0xFFF5E9E0),
    surfaceVariant = Color(0xFF2D221D),
    onSurfaceVariant = Color(0xFFBFA89B),
    error = Color(0xFFFF8A78),
    onError = Color(0xFF2A1210),
    outline = Color(0xFF5C4033)
)

private val PetTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Black,
        fontSize = 30.sp,
        lineHeight = 34.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Black,
        fontSize = 26.sp,
        lineHeight = 30.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 19.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        letterSpacing = 1.2.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 10.5.sp,
        letterSpacing = 1.4.sp
    )
)

private val PetShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(30.dp)
)

/**
 * @param darkTheme follows the stored appearance setting.
 * @param textScale in-app text size multiplier on top of the system font scale.
 */
@Composable
fun PetHealthTheme(
    darkTheme: Boolean = false,
    textScale: Float = 1f,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkPalette else LightPalette
    val scheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val density = LocalDensity.current

    CompositionLocalProvider(
        LocalPetPalette provides palette,
        LocalDensity provides Density(
            density = density.density,
            fontScale = density.fontScale * textScale
        )
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = PetTypography,
            shapes = PetShapes,
            content = content
        )
    }
}
