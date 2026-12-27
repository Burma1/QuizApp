package com.example

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.StudyModule
import com.example.quizapp.ui.screens.FlashcardsScreen
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FlashcardsOrderButtonTest {

    @get:Rule
    val compose = createComposeRule()

    private val module = StudyModule(
        id = "order", title = "Order", description = "", category = "",
        cards = (1..10).map { Flashcard(id = "$it", moduleId = "order", term = "t$it", definition = "d$it") }
    )

    @Before
    fun setup() {
        ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("study_sessions", Context.MODE_PRIVATE).edit().clear().commit()
        ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("study_settings", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun checkToggle(classic: Boolean) {
        compose.setContent {
            FlashcardsScreen(module = module, onBack = {}, onUpdateMastery = { _, _ -> }, classicMode = classic)
        }
        compose.onNodeWithContentDescription("Порядок: по порядку").assertExists()
        compose.onNodeWithTag("shuffle_button").performClick()
        compose.onNodeWithContentDescription("Порядок: вперемешку").assertExists()
        compose.onNodeWithTag("shuffle_button").performClick()
        compose.onNodeWithContentDescription("Порядок: по порядку").assertExists()
    }

    @Test
    fun `direction menu swaps card sides`() {
        compose.setContent {
            FlashcardsScreen(module = module, onBack = {}, onUpdateMastery = { _, _ -> }, classicMode = true)
        }
        compose.onNodeWithText("t1").assertExists()
        compose.onNodeWithTag("study_menu_button").performClick()
        compose.onNodeWithTag("menu_direction_DEFINITION_TO_TERM").performClick()
        compose.onNodeWithText("d1").assertExists()
    }

    @Test
    fun `order button toggles in blocks mode`() = checkToggle(classic = false)

    @Test
    fun `order button toggles in classic mode`() = checkToggle(classic = true)
}
