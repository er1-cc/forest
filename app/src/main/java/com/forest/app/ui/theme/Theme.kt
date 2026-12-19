package com.forest.app.ui.theme

import android.graphics.Typeface
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forest.app.data.AppSettings

data class AccentTone(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color
)

data class ForestAccent(
    val light: AccentTone,
    val dark: AccentTone,
    val widgetEventDark: Int,
    val widgetTodayTextDark: Int,
    val widgetEventLight: Int,
    val widgetTodayTextLight: Int
)

/** Accent palettes for the app and widgets when wallpaper colours are off. */
object ForestAccents {
    private fun c(hex: String): Color = Color(android.graphics.Color.parseColor(hex))
    private fun i(hex: String): Int = android.graphics.Color.parseColor(hex)

    private val forest = ForestAccent(
        light = AccentTone(c("#1F7A4A"), c("#FFFFFF"), c("#D2F0DF"), c("#062B17")),
        dark = AccentTone(c("#7FD9A6"), c("#00391E"), c("#1E7A4B"), c("#FFFFFF")),
        widgetEventDark = i("#8FD5AF"),
        widgetTodayTextDark = i("#CDEBDB"),
        widgetEventLight = i("#2F6B4F"),
        widgetTodayTextLight = i("#234D3A")
    )
    private val ocean = ForestAccent(
        light = AccentTone(c("#1F5F9E"), c("#FFFFFF"), c("#D3E4FF"), c("#001D36")),
        dark = AccentTone(c("#9CC8FF"), c("#00325A"), c("#1D4F85"), c("#D3E4FF")),
        widgetEventDark = i("#9CC8FF"),
        widgetTodayTextDark = i("#D6E8FF"),
        widgetEventLight = i("#1F5F9E"),
        widgetTodayTextLight = i("#0D3A66")
    )
    private val sunset = ForestAccent(
        light = AccentTone(c("#A8551A"), c("#FFFFFF"), c("#FFDCC2"), c("#351000")),
        dark = AccentTone(c("#FFB77E"), c("#4A2000"), c("#7A3E0C"), c("#FFDCC2")),
        widgetEventDark = i("#FFC08A"),
        widgetTodayTextDark = i("#FFE2CB"),
        widgetEventLight = i("#A8551A"),
        widgetTodayTextLight = i("#6B3208")
    )
    private val berry = ForestAccent(
        light = AccentTone(c("#A23B6B"), c("#FFFFFF"), c("#FFD8E6"), c("#3D0020")),
        dark = AccentTone(c("#FFB0CF"), c("#5E1139"), c("#8A2E59"), c("#FFD8E6")),
        widgetEventDark = i("#FFB0CF"),
        widgetTodayTextDark = i("#FFDCEA"),
        widgetEventLight = i("#A23B6B"),
        widgetTodayTextLight = i("#6B1E43")
    )

    fun get(key: String): ForestAccent = when (key) {
        AppSettings.ACCENT_OCEAN -> ocean
        AppSettings.ACCENT_SUNSET -> sunset
        AppSettings.ACCENT_BERRY -> berry
        else -> forest
    }
}

private fun forestScheme(accent: String, dark: Boolean): ColorScheme {
    val base = if (dark) ForestDarkColors else ForestLightColors
    val spec = ForestAccents.get(accent)
    val tone = if (dark) spec.dark else spec.light
    return base.copy(
        primary = tone.primary,
        onPrimary = tone.onPrimary,
        primaryContainer = tone.primaryContainer,
        onPrimaryContainer = tone.onPrimaryContainer,
        inversePrimary = if (dark) spec.light.primary else spec.dark.primary
    )
}

private val ForestLightColors = lightColorScheme(
    primary = Color(0xFF1F7A4A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD2F0DF),
    onPrimaryContainer = Color(0xFF062B17),
    secondary = Color(0xFF4F6355),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD7E7D9),
    onSecondaryContainer = Color(0xFF132117),
    tertiary = Color(0xFF7A5738),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDCC1),
    onTertiaryContainer = Color(0xFF2D1704),
    error = Color(0xFFD93025),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF111111),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111111),
    surfaceVariant = Color(0xFFECECEE),
    onSurfaceVariant = Color(0xFF5C5C60),
    outline = Color(0xFF8A8A8E),
    outlineVariant = Color(0xFFDCDCE0),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F3F5),
    surfaceContainer = Color(0xFFECECEE),
    surfaceContainerHigh = Color(0xFFE5E5E7),
    surfaceContainerHighest = Color(0xFFDEDEE0),
    inverseSurface = Color(0xFF2C2C2E),
    inverseOnSurface = Color(0xFFF5F5F7),
    inversePrimary = Color(0xFF7FD9A6),
    scrim = Color(0xFF000000)
)

private val ForestDarkColors = darkColorScheme(
    primary = Color(0xFF7FD9A6),
    onPrimary = Color(0xFF00391E),
    primaryContainer = Color(0xFF1E7A4B),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFB7CCB3),
    onSecondary = Color(0xFF233423),
    secondaryContainer = Color(0xFF2C2C2E),
    onSecondaryContainer = Color(0xFFE5E5EA),
    tertiary = Color(0xFFEBBE98),
    onTertiary = Color(0xFF452B12),
    tertiaryContainer = Color(0xFF5E4127),
    onTertiaryContainer = Color(0xFFFFDCC1),
    error = Color(0xFFFF453A),
    onError = Color(0xFF410002),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF1C1C1E),
    onSurfaceVariant = Color(0xFFA1A1A6),
    outline = Color(0xFF5A5A5E),
    outlineVariant = Color(0xFF2C2C2E),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF1C1C1E),
    surfaceContainer = Color(0xFF1C1C1E),
    surfaceContainerHigh = Color(0xFF2C2C2E),
    surfaceContainerHighest = Color(0xFF3A3A3C),
    inverseSurface = Color(0xFFE5E5EA),
    inverseOnSurface = Color(0xFF1C1C1E),
    inversePrimary = Color(0xFF1F7A4A),
    scrim = Color(0xFF000000)
)

private val ForestTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 42.sp,
        lineHeight = 48.sp,
        letterSpacing = (-0.5).sp
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.4).sp
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.2).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 25.sp,
        lineHeight = 31.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp
    )
)

private fun typographyFor(font: String): Typography {
    val family = when (font) {
        AppSettings.FONT_ROUNDED -> runCatching {
            FontFamily(Typeface.create("sans-serif-rounded", Typeface.NORMAL))
        }.getOrElse { FontFamily.SansSerif }
        AppSettings.FONT_SERIF -> FontFamily.Serif
        else -> FontFamily.SansSerif
    }
    val base = ForestTypography
    return Typography(
        displayLarge = base.displayLarge.copy(fontFamily = family),
        displayMedium = base.displayMedium.copy(fontFamily = family),
        displaySmall = base.displaySmall.copy(fontFamily = family),
        headlineLarge = base.headlineLarge.copy(fontFamily = family),
        headlineMedium = base.headlineMedium.copy(fontFamily = family),
        headlineSmall = base.headlineSmall.copy(fontFamily = family),
        titleLarge = base.titleLarge.copy(fontFamily = family),
        titleMedium = base.titleMedium.copy(fontFamily = family),
        titleSmall = base.titleSmall.copy(fontFamily = family),
        bodyLarge = base.bodyLarge.copy(fontFamily = family),
        bodyMedium = base.bodyMedium.copy(fontFamily = family),
        bodySmall = base.bodySmall.copy(fontFamily = family),
        labelLarge = base.labelLarge.copy(fontFamily = family),
        labelMedium = base.labelMedium.copy(fontFamily = family),
        labelSmall = base.labelSmall.copy(fontFamily = family)
    )
}

private val ForestShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

@Composable
fun ForestTheme(
    themeMode: String = AppSettings.THEME_DARK,
    dynamicColor: Boolean = false,
    accent: String = AppSettings.ACCENT_FOREST,
    font: String = AppSettings.FONT_DEFAULT,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        AppSettings.THEME_LIGHT -> false
        AppSettings.THEME_DARK -> true
        else -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val scheme = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        forestScheme(accent, dark)
    }
    val typography = remember(font) { typographyFor(font) }
    MaterialTheme(
        colorScheme = scheme,
        typography = typography,
        shapes = ForestShapes,
        content = content
    )
}
