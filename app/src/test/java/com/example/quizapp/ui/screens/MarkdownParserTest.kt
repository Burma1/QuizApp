package com.example.quizapp.ui.screens

import androidx.compose.ui.text.style.TextAlign
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun `table is parsed with header alignments and rows`() {
        val blocks = parseMarkdownBlocks("| A | B |\n|:--|--:|\n| 1 | 2 |\n| 3 | 4 |")
        assertEquals(1, blocks.size)
        val table = blocks[0] as MdBlock.Table
        assertEquals(listOf("A", "B"), table.header)
        assertEquals(listOf(TextAlign.Start, TextAlign.End), table.alignments)
        assertEquals(listOf(listOf("1", "2"), listOf("3", "4")), table.rows)
    }

    @Test
    fun `table rows are padded to header width`() {
        val table = parseMarkdownBlocks("a | b | c\n--|--|--\n1 | 2").first() as MdBlock.Table
        assertEquals(listOf("1", "2", ""), table.rows[0])
    }

    @Test
    fun `nested list levels follow indentation`() {
        val list = parseMarkdownBlocks("- a\n  - b\n    - c\n- d").first() as MdBlock.ListBlock
        assertEquals(listOf(0, 1, 2, 0), list.items.map { it.level })
    }

    @Test
    fun `ordered list keeps numbers`() {
        val list = parseMarkdownBlocks("1. one\n2. two").first() as MdBlock.ListBlock
        assertEquals(listOf("1.", "2."), list.items.map { it.marker })
        assertTrue(list.items.all { it.isOrdered })
    }

    @Test
    fun `fenced code block splits surrounding paragraphs`() {
        val blocks = parseMarkdownBlocks("text\n```kotlin\nval a = 1\n```\nafter")
        assertEquals(3, blocks.size)
        val code = blocks[1] as MdBlock.Code
        assertEquals("kotlin", code.language)
        assertEquals("val a = 1", code.code)
    }

    @Test
    fun `heading and rule`() {
        val blocks = parseMarkdownBlocks("## Title\n\n---\n\ntext")
        assertEquals(MdBlock.Heading(2, "Title"), blocks[0])
        assertEquals(MdBlock.Rule, blocks[1])
    }
}
