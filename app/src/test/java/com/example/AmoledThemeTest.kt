package com.example

import androidx.compose.ui.graphics.Color
import com.example.quizapp.data.model.AppColorTheme
import com.example.ui.theme.appColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AmoledThemeTest {

    @Test
    fun `amoled makes only the background black`() {
        val scheme = appColorScheme(AppColorTheme.CUSTOM, "#3366FF", amoled = true)
        assertEquals(Color.Black, scheme.background)
        assertEquals(Color.Black, scheme.surface)
        assertNotEquals(Color.Black, scheme.surfaceContainer)
        assertNotEquals(Color.Black, appColorScheme(AppColorTheme.CUSTOM, "#3366FF", amoled = false).background)
    }
}
