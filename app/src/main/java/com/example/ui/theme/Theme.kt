package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.quizapp.data.model.AppColorTheme

private val DarkGreenScheme = darkColorScheme(
    primary = AppPrimaryGreen,
    onPrimary = AppOnPrimaryGreen,
    primaryContainer = AppPrimaryContainerGreen,
    onPrimaryContainer = AppOnPrimaryContainerGreen,
    secondary = AppSecondaryGreen,
    onSecondary = AppOnPrimaryGreen,
    secondaryContainer = AppSecondaryContainerGreen,
    onSecondaryContainer = AppOnSecondaryContainerGreen,
    tertiary = Color(0xFF86EFAC),
    onTertiary = Color(0xFF052E16),
    tertiaryContainer = Color(0xFF14532D),
    onTertiaryContainer = Color(0xFFDCFCE7),
    background = AppBackgroundDark,
    onBackground = AppTextPrimary,
    surface = AppSurfaceDark,
    onSurface = AppTextPrimary,
    surfaceVariant = AppSurfaceContainerHighDark,
    onSurfaceVariant = AppTextSecondary,
    surfaceContainerLowest = AppBackgroundDark,
    surfaceContainerLow = AppSurfaceContainerLowDark,
    surfaceContainer = AppSurfaceContainerDark,
    surfaceContainerHigh = AppSurfaceContainerHighDark,
    surfaceContainerHighest = AppSurfaceContainerHighestDark,
    outline = AppOutlineDark,
    outlineVariant = AppOutlineVariantDark
)

fun appColorScheme(colorTheme: AppColorTheme, customColor: String, amoled: Boolean): ColorScheme {
    val seed = when (colorTheme) {
        AppColorTheme.SYSTEM -> null
        AppColorTheme.CUSTOM -> parseHexColor(customColor)
        else -> Color(colorTheme.previewHex)
    }
    val scheme = seed?.let { accentScheme(it, DarkGreenScheme) } ?: DarkGreenScheme
    // Чёрными делаем только фон: карточки и панели остаются различимыми
    return if (amoled) {
        scheme.copy(background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color.Black)
    } else scheme
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    colorTheme: AppColorTheme = AppColorTheme.SYSTEM,
    customColor: String = "",
    amoled: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = appColorScheme(colorTheme, customColor, amoled),
        typography = Typography,
        content = content
    )
}
