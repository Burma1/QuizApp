package com.example

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.ui.theme.accentScheme
import com.example.ui.theme.parseHexColor
import com.example.ui.theme.toHex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccentSchemeTest {
    @Test
    fun hexRoundTrip() {
        assertEquals("#22C55E", parseHexColor("22c55e")?.toHex())
        assertNull(parseHexColor("#12"))
        assertNull(parseHexColor("zzzzzz"))
    }

    @Test
    fun extremeSeedsStayReadable() {
        listOf(Color.Black, Color.White, Color.Blue).forEach {
            val scheme = accentScheme(it, darkColorScheme())
            assertTrue(scheme.primary.luminance() - scheme.onPrimary.luminance() > 0.2f)
            assertTrue(scheme.primary.luminance() - scheme.surface.luminance() > 0.2f)
        }
    }
}
