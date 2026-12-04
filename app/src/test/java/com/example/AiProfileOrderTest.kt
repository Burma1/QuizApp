package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.quizapp.data.model.AiProvider
import com.example.quizapp.data.repository.QuizRepository
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Профили ИИ: номера идут подряд 1, 2, 3… и после удаления, и после переноса пальцем. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiProfileOrderTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("quizapp_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun QuizRepository.numbers(): List<Int> = aiProfiles.value.map { it.orderNumber }

    @Test
    fun `numbers stay consecutive after deleting a profile`() {
        val repo = QuizRepository(context)
        val a = repo.addAiProfile("A", AiProvider.GOOGLE_GEMINI, "k", "")
        repo.addAiProfile("B", AiProvider.GOOGLE_GEMINI, "k", "")
        repo.addAiProfile("C", AiProvider.GOOGLE_GEMINI, "k", "")
        repo.deleteAiProfile(a.id)
        assertEquals((1..repo.aiProfiles.value.size).toList(), repo.numbers())
    }

    @Test
    fun `reorder changes order, renumbers and survives restart`() {
        val repo = QuizRepository(context)
        repo.addAiProfile("A", AiProvider.GOOGLE_GEMINI, "k", "")
        repo.addAiProfile("B", AiProvider.GOOGLE_GEMINI, "k", "")
        val before = repo.aiProfiles.value.map { it.id }
        val reversed = before.reversed()

        repo.reorderAiProfiles(reversed)

        assertEquals(reversed, repo.aiProfiles.value.map { it.id })
        assertEquals((1..before.size).toList(), repo.numbers())

        val restarted = QuizRepository(context)
        assertEquals(reversed, restarted.aiProfiles.value.map { it.id })
        assertEquals((1..before.size).toList(), restarted.numbers())
    }

    @Test
    fun `reorder keeps profiles missing from the list at the end`() {
        val repo = QuizRepository(context)
        repo.addAiProfile("A", AiProvider.GOOGLE_GEMINI, "k", "")
        repo.addAiProfile("B", AiProvider.GOOGLE_GEMINI, "k", "")
        val ids = repo.aiProfiles.value.map { it.id }

        repo.reorderAiProfiles(listOf(ids.last()))

        assertEquals(listOf(ids.last()) + ids.dropLast(1), repo.aiProfiles.value.map { it.id })
    }
}
