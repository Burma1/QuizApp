package com.example.quizapp.notifications

import com.example.quizapp.data.algorithm.ReviewQueue
import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.StudyModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Модуль, убранный из повторений, не попадает в очередь, но его собственная статистика считается как обычно. */
class ReviewQueueExclusionTest {

    private val now = 1_800_000_000_000L
    private val hour = 60L * 60L * 1000L

    private fun module(id: String, dueAt: Long) = StudyModule(
        id = id,
        title = "Модуль $id",
        description = "",
        category = "Тест",
        cards = listOf(Flashcard(id = "$id-c", moduleId = id, term = "t", definition = "d", nextReviewTimestamp = dueAt))
    )

    @Test
    fun `excluded module is left out of the queue but keeps its own stats`() {
        val mods = listOf(module("a", now - hour), module("b", now - hour))
        val snapshot = ReviewQueue.build(mods, now, excludedModuleIds = setOf("a"))

        assertEquals(listOf("b"), snapshot.dueModules.map { it.moduleId })
        assertEquals(listOf("b-c"), snapshot.dueCards.map { it.card.id })
        // Экран самого модуля по-прежнему видит свои карточки к повторению.
        assertEquals(1, snapshot.moduleStats.getValue("a").dueCount)
    }

    @Test
    fun `excluded module does not set the next wake-up time`() {
        val mods = listOf(module("a", now + hour))
        assertNull(ReviewQueue.build(mods, now, excludedModuleIds = setOf("a")).nextDueTimestamp)
        assertEquals(now + hour, ReviewQueue.build(mods, now).nextDueTimestamp)
    }

    @Test
    fun `restoring brings the module back`() {
        val mods = listOf(module("a", now - hour))
        assertTrue(ReviewQueue.build(mods, now, setOf("a")).isEmpty)
        assertEquals(1, ReviewQueue.build(mods, now, emptySet()).dueModules.size)
    }
}
