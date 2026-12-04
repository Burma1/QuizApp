package com.example.quizapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class Code(val language: String, val code: String) : MdBlock
    data class Quote(val markdown: String) : MdBlock
    data object Rule : MdBlock
    data class ListBlock(val items: List<MdListItem>) : MdBlock
    data class Table(
        val header: List<String>,
        val alignments: List<TextAlign>,
        val rows: List<List<String>>
    ) : MdBlock
}

internal data class MdListItem(
    val level: Int,
    /** «•», «◦», «1.», «☐» и т.п. — то, что рисуется слева от текста. */
    val marker: String,
    val isOrdered: Boolean,
    val text: String
)

private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.*?)(?:\\s+#+)?\\s*$")
private val LIST_REGEX = Regex("^(\\s*)([-*+•]|\\d{1,9}[.)])\\s+(.*)$")
private val TABLE_SEPARATOR_REGEX = Regex("^\\s*\\|?\\s*:?-{1,}:?\\s*(\\|\\s*:?-{1,}:?\\s*)*\\|?\\s*$")
private val TASK_REGEX = Regex("^\\[([ xX])]\\s+(.*)$")

private fun isFence(trimmed: String) = trimmed.startsWith("```") || trimmed.startsWith("~~~")

private fun isRule(trimmed: String): Boolean {
    val compact = trimmed.replace(" ", "")
    if (compact.length < 3) return false
    return compact.all { it == '-' } || compact.all { it == '*' } || compact.all { it == '_' }
}

private fun isTableStart(lines: List<String>, i: Int): Boolean {
    if (i + 1 >= lines.size) return false
    val header = lines[i]
    val separator = lines[i + 1]
    if (!header.contains('|')) return false
    if (!separator.contains('-') || !separator.contains('|')) return false
    return TABLE_SEPARATOR_REGEX.matches(separator)
}

private fun splitTableRow(line: String): List<String> {
    var s = line.trim()
    if (s.startsWith("|")) s = s.substring(1)
    if (s.endsWith("|") && !s.endsWith("\\|")) s = s.dropLast(1)
    val cells = ArrayList<String>()
    val current = StringBuilder()
    var idx = 0
    var inCode = false
    while (idx < s.length) {
        val c = s[idx]
        when {
            c == '\\' && idx + 1 < s.length && s[idx + 1] == '|' -> {
                current.append('|')
                idx += 2
                continue
            }
            c == '`' -> {
                inCode = !inCode
                current.append(c)
            }
            c == '|' && !inCode -> {
                cells.add(current.toString().trim())
                current.setLength(0)
            }
            else -> current.append(c)
        }
        idx++
    }
    cells.add(current.toString().trim())
    return cells
}

private fun parseAlignment(separatorCell: String): TextAlign {
    val c = separatorCell.trim()
    val left = c.startsWith(":")
    val right = c.endsWith(":")
    return when {
        left && right -> TextAlign.Center
        right -> TextAlign.End
        else -> TextAlign.Start
    }
}

private fun startsNewBlock(lines: List<String>, i: Int): Boolean {
    val trimmed = lines[i].trim()
    return trimmed.isEmpty() ||
        isFence(trimmed) ||
        HEADING_REGEX.matches(trimmed) ||
        trimmed.startsWith(">") ||
        isRule(trimmed) ||
        LIST_REGEX.matches(lines[i]) ||
        isTableStart(lines, i)
}

internal fun parseMarkdownBlocks(markdown: String): List<MdBlock> {
    val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').replace("\t", "    ").split("\n")
    val blocks = ArrayList<MdBlock>()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()
        when {
            trimmed.isEmpty() -> i++

            isFence(trimmed) -> {
                val marker = trimmed.take(3)
                val language = trimmed.drop(3).trim()
                val code = ArrayList<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith(marker)) {
                    code.add(lines[i])
                    i++
                }
                if (i < lines.size) i++ // закрывающий ```
                blocks.add(MdBlock.Code(language, code.joinToString("\n")))
            }

            HEADING_REGEX.matches(trimmed) -> {
                val m = HEADING_REGEX.find(trimmed)!!
                blocks.add(MdBlock.Heading(m.groupValues[1].length, m.groupValues[2]))
                i++
            }

            isRule(trimmed) && !LIST_REGEX.matches(line) -> {
                blocks.add(MdBlock.Rule)
                i++
            }

            isTableStart(lines, i) -> {
                val header = splitTableRow(lines[i])
                val alignments = splitTableRow(lines[i + 1]).map { parseAlignment(it) }
                i += 2
                val rows = ArrayList<List<String>>()
                while (i < lines.size && lines[i].isNotBlank() && lines[i].contains('|')) {
                    rows.add(splitTableRow(lines[i]))
                    i++
                }
                val columns = maxOf(header.size, rows.maxOfOrNull { it.size } ?: 0)
                fun List<String>.padded() = this + List((columns - size).coerceAtLeast(0)) { "" }
                blocks.add(
                    MdBlock.Table(
                        header = header.padded(),
                        alignments = List(columns) { alignments.getOrElse(it) { TextAlign.Start } },
                        rows = rows.map { it.padded() }
                    )
                )
            }

            trimmed.startsWith(">") -> {
                val quoted = ArrayList<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    quoted.add(lines[i].trim().removePrefix(">").removePrefix(" "))
                    i++
                }
                blocks.add(MdBlock.Quote(quoted.joinToString("\n")))
            }

            LIST_REGEX.matches(line) -> {
                val items = ArrayList<MdListItem>()
                val indentStack = ArrayList<Int>()
                while (i < lines.size) {
                    val cur = lines[i]
                    val m = LIST_REGEX.find(cur)
                    if (m != null) {
                        val indent = m.groupValues[1].length
                        while (indentStack.isNotEmpty() && indent < indentStack.last()) {
                            indentStack.removeAt(indentStack.lastIndex)
                        }
                        if (indentStack.isEmpty() || indent > indentStack.last()) indentStack.add(indent)
                        val level = (indentStack.size - 1).coerceAtMost(5)
                        val rawMarker = m.groupValues[2]
                        val isOrdered = rawMarker.first().isDigit()
                        var body = m.groupValues[3]
                        var marker = if (isOrdered) rawMarker.replace(')', '.') else when (level) {
                            0 -> "•"
                            1 -> "◦"
                            else -> "▪"
                        }
                        val task = TASK_REGEX.find(body)
                        if (task != null && !isOrdered) {
                            marker = if (task.groupValues[1] == " ") "☐" else "☑"
                            body = task.groupValues[2]
                        }
                        items.add(MdListItem(level, marker, isOrdered, body))
                        i++
                    } else if (cur.isNotBlank() && cur.startsWith(" ") && items.isNotEmpty() &&
                        !startsNewBlock(lines, i)
                    ) {
                        // Продолжение текста предыдущего пункта (с отступом)
                        val last = items.removeAt(items.lastIndex)
                        items.add(last.copy(text = last.text + "\n" + cur.trim()))
                        i++
                    } else if (cur.isBlank() && i + 1 < lines.size && LIST_REGEX.matches(lines[i + 1])) {
                        // Пустая строка между пунктами одного списка
                        i++
                    } else {
                        break
                    }
                }
                blocks.add(MdBlock.ListBlock(items))
            }

            else -> {
                val para = ArrayList<String>()
                para.add(trimmed)
                i++
                while (i < lines.size && !startsNewBlock(lines, i)) {
                    para.add(lines[i].trim())
                    i++
                }
                blocks.add(MdBlock.Paragraph(para.joinToString("\n")))
            }
        }
    }
    return blocks
}

private val LINK_REGEX = Regex("^\\[([^\\]]+)]\\(\\s*<?([^)\\s>]+)>?(?:\\s+\"[^\"]*\")?\\s*\\)")
private const val ESCAPABLE = "\\`*_{}[]()#+-.!|~>"

private class InlineStyle(
    val codeBg: Color,
    val codeColor: Color,
    val linkColor: Color
)

private fun String.isWordChar(index: Int): Boolean =
    index in indices && this[index].isLetterOrDigit()

private fun AnnotatedString.Builder.appendInline(text: String, st: InlineStyle) {
    var idx = 0
    val len = text.length
    while (idx < len) {
        val c = text[idx]
        when {
            c == '\\' && idx + 1 < len && text[idx + 1] in ESCAPABLE -> {
                append(text[idx + 1])
                idx += 2
            }

            c == '`' -> {
                var run = 0
                while (idx + run < len && text[idx + run] == '`') run++
                val fence = "`".repeat(run)
                val end = text.indexOf(fence, idx + run)
                if (end != -1 && end > idx + run) {
                    var code = text.substring(idx + run, end)
                    if (code.length > 1 && code.startsWith(" ") && code.endsWith(" ")) code = code.substring(1, code.length - 1)
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = st.codeBg,
                            color = st.codeColor,
                            fontSize = 13.sp
                        )
                    ) { append("\u00A0$code\u00A0") }
                    idx = end + run
                } else {
                    append(fence)
                    idx += run
                }
            }

            c == '[' -> {
                val m = LINK_REGEX.find(text.substring(idx))
                if (m != null) {
                    val label = m.groupValues[1]
                    val url = m.groupValues[2]
                    withLink(
                        LinkAnnotation.Url(
                            url = url,
                            styles = TextLinkStyles(
                                style = SpanStyle(color = st.linkColor, textDecoration = TextDecoration.Underline)
                            )
                        )
                    ) { appendInline(label, st) }
                    idx += m.value.length
                } else {
                    append(c)
                    idx++
                }
            }

            text.startsWith("***", idx) -> {
                val end = text.indexOf("***", idx + 3)
                if (end != -1 && end > idx + 3) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)) {
                        appendInline(text.substring(idx + 3, end), st)
                    }
                    idx = end + 3
                } else {
                    append("***")
                    idx += 3
                }
            }

            text.startsWith("**", idx) || (text.startsWith("__", idx) && !text.isWordChar(idx - 1)) -> {
                val marker = text.substring(idx, idx + 2)
                var end = text.indexOf(marker, idx + 2)
                // закрывающий маркер не должен быть частью «***» внутри
                while (end != -1 && end > idx + 2 && text[end - 1].isWhitespace()) {
                    end = text.indexOf(marker, end + 2)
                }
                if (end != -1 && end > idx + 2 && (marker == "**" || !text.isWordChar(end + 2))) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        appendInline(text.substring(idx + 2, end), st)
                    }
                    idx = end + 2
                } else {
                    append(marker)
                    idx += 2
                }
            }

            text.startsWith("~~", idx) -> {
                val end = text.indexOf("~~", idx + 2)
                if (end != -1 && end > idx + 2) {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        appendInline(text.substring(idx + 2, end), st)
                    }
                    idx = end + 2
                } else {
                    append("~~")
                    idx += 2
                }
            }

            (c == '*' && idx + 1 < len && !text[idx + 1].isWhitespace()) ||
                (c == '_' && idx + 1 < len && !text[idx + 1].isWhitespace() && !text.isWordChar(idx - 1)) -> {
                var end = -1
                var j = idx + 1
                while (j < len) {
                    if (text[j] == c && !text[j - 1].isWhitespace() && text[j - 1] != c &&
                        !(j + 1 < len && text[j + 1] == c) &&
                        (c == '*' || !text.isWordChar(j + 1))
                    ) {
                        end = j
                        break
                    }
                    j++
                }
                if (end != -1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        appendInline(text.substring(idx + 1, end), st)
                    }
                    idx = end + 1
                } else {
                    append(c)
                    idx++
                }
            }

            else -> {
                append(c)
                idx++
            }
        }
    }
}

internal fun parseInlineMarkdown(
    text: String,
    codeBg: Color,
    codeColor: Color,
    linkColor: Color = codeColor
): AnnotatedString {
    val prepared = text
        .replace("<br>", "\n", ignoreCase = true)
        .replace("<br/>", "\n", ignoreCase = true)
        .replace("<br />", "\n", ignoreCase = true)
    return buildAnnotatedString { appendInline(prepared, InlineStyle(codeBg, codeColor, linkColor)) }
}

/**
 * Markdown в сообщениях чата:
 * заголовки (#…######), абзацы, **жирный**, *курсив*, ~~зачёркнутый~~, `код`, ссылки,
 * блоки кода (```), цитаты, вложенные маркированные/нумерованные/задачи-списки, разделители
 * и таблицы (при нехватке ширины таблица листается по горизонтали).
 */
@Composable
fun MarkdownMessageContent(
    markdown: String,
    textColor: Color,
    codeBackgroundColor: Color,
    codeTextColor: Color,
    accentColor: Color
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            MarkdownBlockView(block, textColor, codeBackgroundColor, codeTextColor, accentColor)
        }
    }
}

@Composable
private fun MarkdownBlockView(
    block: MdBlock,
    textColor: Color,
    codeBg: Color,
    codeColor: Color,
    accent: Color
) {
    fun md(text: String) = parseInlineMarkdown(text, codeBg, codeColor, accent)

    when (block) {
        is MdBlock.Heading -> {
            val (size, height) = when (block.level) {
                1 -> 20.sp to 26.sp
                2 -> 18.sp to 24.sp
                3 -> 16.sp to 22.sp
                else -> 15.sp to 21.sp
            }
            Text(
                text = remember(block.text, textColor, accent) { md(block.text) },
                fontSize = size,
                lineHeight = height,
                fontWeight = if (block.level <= 2) FontWeight.ExtraBold else FontWeight.Bold,
                color = textColor
            )
        }

        is MdBlock.Paragraph -> Text(
            text = remember(block.text, textColor, accent) { md(block.text) },
            fontSize = 15.sp,
            lineHeight = 22.sp,
            color = textColor
        )

        is MdBlock.Code -> Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = codeBg,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.25f))
        ) {
            Column {
                if (block.language.isNotBlank()) {
                    Text(
                        text = block.language,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = codeColor.copy(alpha = 0.7f),
                        modifier = Modifier.padding(start = 10.dp, top = 6.dp, end = 10.dp)
                    )
                }
                Text(
                    text = block.code,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = codeColor,
                    softWrap = false,
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(10.dp)
                )
            }
        }

        is MdBlock.Quote -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(accent.copy(alpha = 0.08f))
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(accent)
            )
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                MarkdownMessageContent(
                    markdown = block.markdown,
                    textColor = textColor.copy(alpha = 0.9f),
                    codeBackgroundColor = codeBg,
                    codeTextColor = codeColor,
                    accentColor = accent
                )
            }
        }

        is MdBlock.Rule -> HorizontalDivider(color = textColor.copy(alpha = 0.15f))

        is MdBlock.ListBlock -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            block.items.forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = (item.level * 18).dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = item.marker,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                        color = accent,
                        modifier = Modifier
                            .width(if (item.isOrdered) 26.dp else 18.dp)
                    )
                    Text(
                        text = remember(item.text, textColor, accent) { md(item.text) },
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                        color = textColor,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        is MdBlock.Table -> MarkdownTable(block, textColor, codeBg, codeColor, accent)
    }
}

private val TABLE_MIN_COLUMN_WIDTH = 64.dp
private val TABLE_MAX_COLUMN_WIDTH = 260.dp

/**
 * Таблица, которую можно листать влево-вправо. Ширина колонок считается по содержимому
 * (с ограничением сверху, длинный текст переносится), высота строки — по самой высокой ячейке.
 */
@Composable
private fun MarkdownTable(
    table: MdBlock.Table,
    textColor: Color,
    codeBg: Color,
    codeColor: Color,
    accent: Color
) {
    val columns = table.header.size
    if (columns == 0) return
    val borderColor = textColor.copy(alpha = 0.25f)
    val headerBg = accent.copy(alpha = 0.14f)
    val zebraBg = textColor.copy(alpha = 0.04f)
    val allRows = remember(table) { listOf(table.header) + table.rows }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .horizontalScroll(rememberScrollState())
    ) {
        Layout(
            content = {
                allRows.forEachIndexed { rowIndex, row ->
                    for (col in 0 until columns) {
                        val isHeader = rowIndex == 0
                        Box(
                            modifier = Modifier
                                .background(
                                    when {
                                        isHeader -> headerBg
                                        rowIndex % 2 == 0 -> zebraBg
                                        else -> Color.Transparent
                                    }
                                )
                                .border(0.5.dp, borderColor)
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = remember(row[col], textColor, accent) {
                                    parseInlineMarkdown(row[col], codeBg, codeColor, accent)
                                },
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
                                color = textColor,
                                textAlign = table.alignments[col],
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        ) { measurables, constraints ->
            val rowCount = allRows.size
            val minW = TABLE_MIN_COLUMN_WIDTH.roundToPx()
            val maxW = TABLE_MAX_COLUMN_WIDTH.roundToPx()

            // 1) Ширина колонок — по самой широкой ячейке (в пределах min..max)
            val colWidths = IntArray(columns) { minW }
            for (r in 0 until rowCount) {
                for (c in 0 until columns) {
                    val w = measurables[r * columns + c].maxIntrinsicWidth(Constraints.Infinity)
                    colWidths[c] = maxOf(colWidths[c], w.coerceAtMost(maxW))
                }
            }
            // 2) Высота строки — по самой высокой ячейке при этой ширине
            val rowHeights = IntArray(rowCount)
            for (r in 0 until rowCount) {
                for (c in 0 until columns) {
                    val h = measurables[r * columns + c].minIntrinsicHeight(colWidths[c])
                    rowHeights[r] = maxOf(rowHeights[r], h)
                }
            }
            // 3) Единственное измерение с точными размерами
            val placeables = ArrayList<Placeable>(rowCount * columns)
            for (r in 0 until rowCount) {
                for (c in 0 until columns) {
                    placeables.add(
                        measurables[r * columns + c].measure(
                            Constraints.fixed(colWidths[c], rowHeights[r])
                        )
                    )
                }
            }
            val totalW = colWidths.sum()
            val totalH = rowHeights.sum()
            layout(totalW, totalH) {
                var y = 0
                for (r in 0 until rowCount) {
                    var x = 0
                    for (c in 0 until columns) {
                        placeables[r * columns + c].placeRelative(x, y)
                        x += colWidths[c]
                    }
                    y += rowHeights[r]
                }
            }
        }
    }
}
