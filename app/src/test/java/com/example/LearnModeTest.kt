package com.example

import com.example.quizapp.data.algorithm.LearnQuestionType
import com.example.quizapp.data.algorithm.LearnStepItem
import com.example.quizapp.data.algorithm.SpacedRepetitionEngine
import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.isWrittenAnswerCorrect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LearnModeTest {

    private fun card(id: String) = Flashcard(id = id, moduleId = "m", term = "t$id", definition = "d$id")

    @Test
    fun `answer check ignores case spaces final punctuation and yo`() {
        assertTrue(isWrittenAnswerCorrect("  ещё   раз ", "Еще раз!"))
        assertTrue(isWrittenAnswerCorrect("Get up.", "get up"))
        assertFalse(isWrittenAnswerCorrect("get on", "get up"))
        assertFalse(isWrittenAnswerCorrect("", "?"))
    }

    @Test
    fun `mode switch keeps answered steps`() {
        val done = listOf(
            LearnStepItem(card("1"), LearnQuestionType.MULTIPLE_CHOICE),
            LearnStepItem(card("2"), LearnQuestionType.WRITTEN)
        )
        val written = listOf("1", "2", "3").map { LearnStepItem(card(it), LearnQuestionType.WRITTEN) }
        val rest = SpacedRepetitionEngine.remainingSteps(done, written)
        assertEquals(listOf("1", "3"), rest.map { it.card.id })
    }
}
