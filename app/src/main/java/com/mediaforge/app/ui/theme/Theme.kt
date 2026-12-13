package com.mediaforge.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.mediaforge.app.settings.ColorPalette
import com.mediaforge.app.settings.ThemeMode
import com.mediaforge.app.settings.UserThemePreferences

private val NeutralGraphiteDarkScheme = darkColorScheme(
    primary = Color(0xFFB8C4D0),
    onPrimary = Color(0xFF1D252C),
    primaryContainer = Color(0xFF323B43),
    onPrimaryContainer = Color(0xFFDCE4EC),
    secondary = Color(0xFFA7B1BC),
    onSecondary = Color(0xFF212931),
    secondaryContainer = Color(0xFF2D343B),
    onSecondaryContainer = Color(0xFFD2DBE3),
    tertiary = Color(0xFF99A4AF),
    onTertiary = Color(0xFF1D242B),
    background = Color(0xFF111315),
    onBackground = Color(0xFFE2E2E6),
    surface = Color(0xFF111315),
    onSurface = Color(0xFFE2E2E6),
    surfaceVariant = Color(0xFF25282D),
    onSurfaceVariant = Color(0xFFA1A7B0),
    surfaceContainerLowest = Color(0xFF0C0E10),
    surfaceContainerLow = Color(0xFF17191C),
    surfaceContainer = Color(0xFF1C1F23),
    surfaceContainerHigh = Color(0xFF25292E),
    surfaceContainerHighest = Color(0xFF2F343A),
    outline = Color(0xFF42474E),
    outlineVariant = Color(0xFF2B2F36),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC)
)

private val NeutralGraphiteLightScheme = lightColorScheme(
    primary = Color(0xFF43505C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6E0EA),
    onPrimaryContainer = Color(0xFF18242E),
    secondary = Color(0xFF56606A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCE2E8),
    onSecondaryContainer = Color(0xFF1A2229),
    tertiary = Color(0xFF4E5B68),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF7F8FA),
    onBackground = Color(0xFF1B1D1F),
    surface = Color(0xFFF7F8FA),
    onSurface = Color(0xFF1B1D1F),
    surfaceVariant = Color(0xFFE1E4E9),
    onSurfaceVariant = Color(0xFF454950),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F2F5),
    surfaceContainer = Color(0xFFEAECEF),
    surfaceContainerHigh = Color(0xFFE2E5EA),
    surfaceContainerHighest = Color(0xFFDCE0E6),
    outline = Color(0xFF74787F),
    outlineVariant = Color(0xFFC4C7CE),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B)
)

private val WarmSandDarkScheme = darkColorScheme(
    primary = Color(0xFFD6C0B0),
    onPrimary = Color(0xFF392B21),
    primaryContainer = Color(0xFF504035),
    onPrimaryContainer = Color(0xFFF3E2D6),
    secondary = Color(0xFFC4B3A6),
    onSecondary = Color(0xFF2F251E),
    secondaryContainer = Color(0xFF42372F),
    onSecondaryContainer = Color(0xFFE4D6CB),
    tertiary = Color(0xFFB4A999),
    onTertiary = Color(0xFF28221A),
    background = Color(0xFF151311),
    onBackground = Color(0xFFEAE2DC),
    surface = Color(0xFF151311),
    onSurface = Color(0xFFEAE2DC),
    surfaceVariant = Color(0xFF2A2622),
    onSurfaceVariant = Color(0xFFB0A69E),
    surfaceContainerLowest = Color(0xFF100E0C),
    surfaceContainerLow = Color(0xFF1B1916),
    surfaceContainer = Color(0xFF211E1B),
    surfaceContainerHigh = Color(0xFF2B2723),
    surfaceContainerHighest = Color(0xFF35302C),
    outline = Color(0xFF4D453E),
    outlineVariant = Color(0xFF332E29),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC)
)

private val WarmSandLightScheme = lightColorScheme(
    primary = Color(0xFF785A46),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF2DFD1),
    onPrimaryContainer = Color(0xFF2D1B0F),
    secondary = Color(0xFF6B5C52),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE9DDD5),
    onSecondaryContainer = Color(0xFF251B14),
    tertiary = Color(0xFF645E4E),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFAF8F5),
    onBackground = Color(0xFF1F1B18),
    surface = Color(0xFFFAF8F5),
    onSurface = Color(0xFF1F1B18),
    surfaceVariant = Color(0xFFE9E2DB),
    onSurfaceVariant = Color(0xFF4E463F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3EFEA),
    surfaceContainer = Color(0xFFECE7E1),
    surfaceContainerHigh = Color(0xFFE5DFD8),
    surfaceContainerHighest = Color(0xFFDED8D0),
    outline = Color(0xFF7F756D),
    outlineVariant = Color(0xFFCFC6BE),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B)
)

private val MediaForgeTypography = Typography(
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp
    )
)

@Composable
fun isDarkThemeActive(preferences: UserThemePreferences): Boolean {
    val systemDark = isSystemInDarkTheme()
    return when (preferences.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
}

@Composable
fun MediaForgeTheme(
    preferences: UserThemePreferences = UserThemePreferences(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = isDarkThemeActive(preferences)

    val baseScheme: ColorScheme = when (preferences.colorPalette) {
        ColorPalette.DYNAMIC -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (darkTheme) NeutralGraphiteDarkScheme else NeutralGraphiteLightScheme
            }
        }
        ColorPalette.NEUTRAL_GRAPHITE -> {
            if (darkTheme) NeutralGraphiteDarkScheme else NeutralGraphiteLightScheme
        }
        ColorPalette.WARM_SAND -> {
            if (darkTheme) WarmSandDarkScheme else WarmSandLightScheme
        }
    }

    val colorScheme = if (darkTheme && preferences.pureBlackOled) {
        baseScheme.copy(
            background = Color(0xFF000000),
            surface = Color(0xFF000000),
            surfaceContainerLowest = Color(0xFF000000),
            surfaceContainerLow = Color(0xFF121212),
            surfaceContainer = Color(0xFF171717),
            surfaceContainerHigh = Color(0xFF1E1E1E),
            surfaceContainerHighest = Color(0xFF262626)
        )
    } else {
        baseScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MediaForgeTypography,
        content = content
    )
}
