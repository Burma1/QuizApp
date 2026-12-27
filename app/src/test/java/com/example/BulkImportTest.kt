package com.example

import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.mergeCards
import org.junit.Assert.assertEquals
import org.junit.Test

class BulkImportTest {

    private fun card(term: String, definition: String, image: String? = null) =
        Flashcard(id = "$term$image", moduleId = "m", term = term, definition = definition, imagePath = image)

    @Test
    fun `repeated cards are skipped and a missing photo is kept`() {
        val merge = mergeCards(
            existing = listOf(card("cat", "кот")),
            incoming = listOf(card("Cat ", "Кот", "a.jpg"), card("dog", "пёс"), card("dog", "пёс"))
        )
        assertEquals(listOf("cat", "dog"), merge.cards.map { it.term })
        assertEquals("a.jpg", merge.cards.first().imagePath)
        assertEquals(1, merge.added)
        assertEquals(2, merge.duplicates)
        assertEquals(1, merge.photosAttached)
    }

    @Test
    fun `picture cards differ by picture`() {
        val merge = mergeCards(listOf(card("", "кот", "a.jpg")), listOf(card("", "кот", "b.jpg")))
        assertEquals(2, merge.cards.size)
    }
}
