package com.example.quizapp.ui.screens

import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.StudyModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class LibrarySortAndSearchTest {

    private val ru = Locale.forLanguageTag("ru")

    private fun module(
        id: String,
        title: String,
        description: String = "",
        category: String = "Общее",
        created: Long = 0L,
        modified: Long = created,
        cards: List<Flashcard> = emptyList()
    ) = StudyModule(
        id = id,
        title = title,
        description = description,
        category = category,
        cards = cards,
        createdTimestamp = created,
        lastModifiedTimestamp = modified
    )

    private fun card(id: String, moduleId: String, term: String, definition: String) =
        Flashcard(id = id, moduleId = moduleId, term = term, definition = definition)

    private fun titles(list: List<StudyModule>) = list.map { it.title }

    @Test
    fun `name sort goes from first letter to last and back for Cyrillic`() {
        val src = listOf(
            module("1", "Яблоко"),
            module("2", "арбуз"),
            module("3", "Ёлка"),
            module("4", "Еда"),
            module("5", "Бананы")
        )
        assertEquals(
            listOf("арбуз", "Бананы", "Еда", "Ёлка", "Яблоко"),
            titles(sortModules(src, ModuleSortOrder.NAME_ASC, ru))
        )
        assertEquals(
            listOf("Яблоко", "Ёлка", "Еда", "Бананы", "арбуз"),
            titles(sortModules(src, ModuleSortOrder.NAME_DESC, ru))
        )
    }

    @Test
    fun `name sort ignores case and leading emoji or punctuation`() {
        val src = listOf(
            module("1", "📚 Физика"),
            module("2", "\"Химия\""),
            module("3", "биология"),
            module("4", "  Алгебра")
        )
        assertEquals(
            listOf("  Алгебра", "биология", "📚 Физика", "\"Химия\""),
            titles(sortModules(src, ModuleSortOrder.NAME_ASC, ru))
        )
    }

    @Test
    fun `name sort puts digits before letters and orders Latin with accents`() {
        val src = listOf(
            module("1", "Zebra"),
            module("2", "Éclair"),
            module("3", "apple"),
            module("4", "10 тем"),
            module("5", "Eagle")
        )
        assertEquals(
            listOf("10 тем", "apple", "Eagle", "Éclair", "Zebra"),
            titles(sortModules(src, ModuleSortOrder.NAME_ASC, Locale.ENGLISH))
        )
    }

    @Test
    fun `creation date sort works in both directions`() {
        val src = listOf(
            module("a", "A", created = 300L),
            module("b", "B", created = 100L),
            module("c", "C", created = 200L)
        )
        assertEquals(listOf("B", "C", "A"), titles(sortModules(src, ModuleSortOrder.CREATED_ASC, ru)))
        assertEquals(listOf("A", "C", "B"), titles(sortModules(src, ModuleSortOrder.CREATED_DESC, ru)))
    }

    @Test
    fun `modification date sort is independent from creation date`() {
        val src = listOf(
            module("a", "A", created = 100L, modified = 900L),
            module("b", "B", created = 200L, modified = 300L),
            module("c", "C", created = 300L, modified = 600L)
        )
        assertEquals(listOf("B", "C", "A"), titles(sortModules(src, ModuleSortOrder.MODIFIED_ASC, ru)))
        assertEquals(listOf("A", "C", "B"), titles(sortModules(src, ModuleSortOrder.MODIFIED_DESC, ru)))
        // а по дате создания порядок другой
        assertEquals(listOf("A", "B", "C"), titles(sortModules(src, ModuleSortOrder.CREATED_ASC, ru)))
    }

    @Test
    fun `equal dates fall back to name so the order is stable`() {
        val src = listOf(
            module("1", "Вторник", created = 5L),
            module("2", "Август", created = 5L)
        )
        assertEquals(listOf("Август", "Вторник"), titles(sortModules(src, ModuleSortOrder.CREATED_ASC, ru)))
    }

    @Test
    fun `single module list is returned untouched`() {
        val src = listOf(module("1", "Б"))
        assertSame(src, sortModules(src, ModuleSortOrder.NAME_ASC, ru))
    }

    @Test
    fun `modified defaults to created for modules without edits`() {
        val m = StudyModule(id = "x", title = "t", description = "", category = "c", cards = emptyList(), createdTimestamp = 42L)
        assertEquals(42L, m.lastModifiedTimestamp)
    }

    @Test
    fun `fold treats yo as ye strips accents but keeps Cyrillic short i distinct`() {
        assertEquals(foldForSearch("Елка"), foldForSearch("Ёлка"))
        assertEquals("cafe", foldForSearch("Café"))
        assertNotEquals(foldForSearch("Йод"), foldForSearch("иод"))
    }

    @Test
    fun `blank query gives no results`() {
        val index = SearchIndex(listOf(module("1", "Физика")))
        assertTrue(index.search("   ").isEmpty)
    }

    @Test
    fun `search finds modules by title description and category`() {
        val index = SearchIndex(
            listOf(
                module("1", "Физика", description = "Механика и оптика"),
                module("2", "Химия", category = "Естественные науки"),
                module("3", "История")
            )
        )
        assertEquals(listOf("1"), index.search("оптика").modules.map { it.id })
        assertEquals(listOf("2"), index.search("естественные").modules.map { it.id })
        assertEquals(listOf("3"), index.search("ИСТОРИЯ").modules.map { it.id })
    }

    @Test
    fun `search requires all words but in any order`() {
        val index = SearchIndex(
            listOf(
                module("1", "English phrasal verbs"),
                module("2", "English idioms")
            )
        )
        assertEquals(listOf("1"), index.search("verbs english").modules.map { it.id })
    }

    @Test
    fun `search finds cards by term and definition and ranks term prefix first`() {
        val m = module(
            "1", "Биология",
            cards = listOf(
                card("c1", "1", "Митохондрия", "Органоид клетки, энергетическая станция"),
                card("c2", "1", "Клетка", "Основная единица, содержит митохондрия"),
                card("c3", "1", "Ядро", "Хранит ДНК")
            )
        )
        val res = SearchIndex(listOf(m)).search("митохондрия")
        assertEquals(listOf("c1", "c2"), res.cards.map { it.card.id })
        assertEquals(2, res.totalCardHits)
        assertTrue(res.cards.all { it.module.id == "1" })
    }

    @Test
    fun `search matches yo and ye interchangeably`() {
        val index = SearchIndex(listOf(module("1", "Ёлки и сосны")))
        assertEquals(listOf("1"), index.search("елки").modules.map { it.id })
    }

    @Test
    fun `card hits are capped but total is reported`() {
        val cards = (1..60).map { card("c$it", "1", "term $it", "common definition") }
        val res = SearchIndex(listOf(module("1", "Many", cards = cards))).search("common", cardLimit = 40)
        assertEquals(40, res.cards.size)
        assertEquals(60, res.totalCardHits)
    }

    @Test
    fun `nothing found gives empty result`() {
        val res = SearchIndex(listOf(module("1", "Физика"))).search("квантовая")
        assertTrue(res.isEmpty)
    }
}
