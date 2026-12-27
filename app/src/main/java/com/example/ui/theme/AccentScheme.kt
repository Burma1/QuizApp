package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

fun parseHexColor(text: String): Color? {
    val hex = text.trim().removePrefix("#")
    if (hex.length != 6) return null
    return hex.toLongOrNull(16)?.takeIf { it >= 0 }?.let { Color(0xFF000000 or it) }
}

fun Color.toHex(): String = listOf(red, green, blue)
    .joinToString("", "#") { "%02X".format((it * 255 + 0.5f).toInt()) }

fun Color.toHsv(): FloatArray {
    val max = maxOf(red, green, blue)
    val delta = max - minOf(red, green, blue)
    val hue = when {
        delta == 0f -> 0f
        max == red -> 60f * ((green - blue) / delta)
        max == green -> 60f * ((blue - red) / delta + 2f)
        else -> 60f * ((red - green) / delta + 4f)
    }
    return floatArrayOf((hue + 360f) % 360f, if (max == 0f) 0f else delta / max, max)
}

fun accentScheme(seed: Color, base: ColorScheme): ColorScheme {
    val (h, s) = seed.toHsv()
    var primary = seed
    // Тёмный базовый цвет не читается на тёмном фоне, поэтому осветляем его
    while (primary.luminance() < 0.25f) {
        primary = Color(
            primary.red + (1f - primary.red) * 0.1f,
            primary.green + (1f - primary.green) * 0.1f,
            primary.blue + (1f - primary.blue) * 0.1f
        )
    }
    fun tone(sat: Float, value: Float) = Color.hsv(h, s * sat, value)
    val onPrimary = tone(0.9f, 0.12f)
    val container = tone(0.8f, 0.32f)
    val onContainer = tone(0.12f, 1f)
    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = container,
        onPrimaryContainer = onContainer,
        secondary = primary,
        onSecondary = onPrimary,
        secondaryContainer = container,
        onSecondaryContainer = onContainer,
        tertiary = tone(0.5f, 0.95f),
        onTertiary = onPrimary,
        tertiaryContainer = container,
        onTertiaryContainer = onContainer,
        background = tone(0.5f, 0.07f),
        surface = tone(0.5f, 0.11f),
        surfaceVariant = tone(0.45f, 0.20f),
        surfaceContainerLowest = tone(0.5f, 0.07f),
        surfaceContainerLow = tone(0.45f, 0.13f),
        surfaceContainer = tone(0.45f, 0.16f),
        surfaceContainerHigh = tone(0.45f, 0.20f),
        surfaceContainerHighest = tone(0.45f, 0.25f),
        outline = tone(0.45f, 0.29f),
        outlineVariant = tone(0.45f, 0.22f),
        surfaceTint = primary
    )
}
