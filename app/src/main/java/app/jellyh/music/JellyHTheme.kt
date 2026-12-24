package app.jellyh.music

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Palette "Obsidian Pulse" inspirée directement du logo JellyH Music :
 * noir obsidienne profond + dégradé cyan électrique → indigo → violet néon.
 */
object JellyColors {
    val Obsidian = Color(0xFF070911)
    val Surface = Color(0xFF101422)
    val SurfaceRaised = Color(0xFF171D31)
    val SurfaceGlass = Color(0xCC151B2E)
    val Border = Color(0xFF262F4A)
    val BorderSubtle = Color(0x18FFFFFF)

    val Cyan = Color(0xFF00D8F5)
    val Indigo = Color(0xFF5B7CFA)
    val Violet = Color(0xFF8B5CF6)
    val SoftViolet = Color(0xFFC6B4FF)
    val HeartPink = Color(0xFFFF4D8D)
    val DangerRed = Color(0xFFF87171)
    val DangerContainer = Color(0xFF3B131B)
    val WarningAmber = Color(0xFFFBBF24)

    val TextPrimary = Color(0xFFF6F7FF)
    val TextSecondary = Color(0xFFA6B0CC)
    val TextMuted = Color(0xFF6B7594)
    val InkOnAccent = Color(0xFF050B16)

    val BrandGradient = Brush.linearGradient(
        colors = listOf(Cyan, Indigo, Violet),
    )

    val BrandHorizontalGradient = Brush.horizontalGradient(
        colors = listOf(Cyan, Indigo, Violet),
    )

    val PlaceholderGradient = Brush.linearGradient(
        colors = listOf(Color(0xFF172742), Color(0xFF221A42)),
    )
}

private val JellyDarkScheme = darkColorScheme(
    primary = JellyColors.Cyan,
    onPrimary = JellyColors.InkOnAccent,
    primaryContainer = Color(0xFF132C44),
    onPrimaryContainer = Color(0xFFC8F6FF),
    secondary = JellyColors.Violet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF231D42),
    onSecondaryContainer = JellyColors.SoftViolet,
    tertiary = JellyColors.Indigo,
    onTertiary = Color.White,
    background = JellyColors.Obsidian,
    onBackground = JellyColors.TextPrimary,
    surface = JellyColors.Surface,
    onSurface = JellyColors.TextPrimary,
    surfaceVariant = JellyColors.SurfaceRaised,
    onSurfaceVariant = JellyColors.TextSecondary,
    outline = JellyColors.Border,
    outlineVariant = JellyColors.BorderSubtle,
    error = JellyColors.DangerRed,
    onError = Color(0xFF3E0A0A),
    errorContainer = JellyColors.DangerContainer,
    onErrorContainer = Color(0xFFFECACA),
)

private val JellyTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.6).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        lineHeight = 21.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.8.sp,
    ),
)

@Composable
fun JellyHTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JellyDarkScheme,
        typography = JellyTypography,
        content = content,
    )
}
