package com.example

import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.StudyDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class StudyDirectionTest {

    private val cards = (1..50).map { Flashcard(id = "$it", moduleId = "m", term = "t$it", definition = "d$it") }

    @Test
    fun `both directions are stable for the same seed and use both sides`() {
        val first = cards.map { StudyDirection.BOTH.isTermAsked(it, 7) }
        assertEquals(first, cards.map { StudyDirection.BOTH.isTermAsked(it, 7) })
        assertEquals(setOf(true, false), first.toSet())
    }
}
