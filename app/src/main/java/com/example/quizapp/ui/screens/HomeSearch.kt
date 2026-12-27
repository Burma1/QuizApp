package com.example.quizapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.quizapp.data.locale.LocalStrings
import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.StudyModule
import java.text.Normalizer

internal data class SearchCardHit(val module: StudyModule, val card: Flashcard)

internal data class SearchResults(
    val modules: List<StudyModule>,
    val cards: List<SearchCardHit>,
    /** Сколько всего карточек найдено (в [cards] попадает не больше лимита). */
    val totalCardHits: Int
) {
    val isEmpty: Boolean get() = modules.isEmpty() && cards.isEmpty()

    companion object {
        val EMPTY = SearchResults(emptyList(), emptyList(), 0)
    }
}

/**
 * Приводит текст к виду для сравнения: нижний регистр, «ё» = «е», без диакритики
 * (café = cafe). Для кириллицы знаки типа «й» сохраняются, чтобы «й» и «и» не смешивались.
 */
internal fun foldForSearch(text: String): String {
    if (text.isEmpty()) return text
    val prepared = text.lowercase().replace('ё', 'е')
    val decomposed = Normalizer.normalize(prepared, Normalizer.Form.NFD)
    val sb = StringBuilder(decomposed.length)
    for (ch in decomposed) {
        if (Character.getType(ch) == Character.NON_SPACING_MARK.toInt()) {
            val prev = sb.lastOrNull()
            val afterCyrillic = prev != null &&
                Character.UnicodeBlock.of(prev) == Character.UnicodeBlock.CYRILLIC
            if (!afterCyrillic) continue
        }
        sb.append(ch)
    }
    return sb.toString()
}

/**
 * Индекс для быстрого поиска: тексты нормализуются один раз при изменении списка модулей,
 * а на каждый ввод символа остаётся только проверка вхождений.
 */
internal class SearchIndex(modules: List<StudyModule>) {

    private class CardEntry(val card: Flashcard, val term: String, val full: String)

    private class ModuleEntry(
        val module: StudyModule,
        val title: String,
        val meta: String,
        val cards: List<CardEntry>
    )

    private class RankedModule(val rank: Int, val title: String, val module: StudyModule)

    private class RankedCard(val rank: Int, val hit: SearchCardHit)

    private val entries: List<ModuleEntry> = modules.map { m ->
        ModuleEntry(
            module = m,
            title = foldForSearch(m.title),
            meta = foldForSearch("${m.title} ${m.description} ${m.category}"),
            cards = m.cards.map { c ->
                CardEntry(
                    card = c,
                    term = foldForSearch(c.term),
                    full = foldForSearch("${c.term} ${c.definition} ${c.exampleSentence.orEmpty()}")
                )
            }
        )
    }

    /** Все слова запроса должны встретиться (в любом порядке). */
    fun search(rawQuery: String, cardLimit: Int = 40): SearchResults {
        val query = foldForSearch(rawQuery.trim())
        if (query.isBlank()) return SearchResults.EMPTY
        val tokens = query.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return SearchResults.EMPTY

        val moduleHits = ArrayList<RankedModule>()
        val cardHits = ArrayList<RankedCard>()

        for (entry in entries) {
            if (tokens.all { it in entry.meta }) {
                val rank = when {
                    entry.title.startsWith(query) -> 0
                    tokens.all { it in entry.title } -> 1
                    else -> 2
                }
                moduleHits.add(RankedModule(rank, entry.title, entry.module))
            }
            for (c in entry.cards) {
                if (!tokens.all { it in c.full }) continue
                val rank = when {
                    c.term.startsWith(query) -> 0
                    tokens.all { it in c.term } -> 1
                    else -> 2
                }
                cardHits.add(RankedCard(rank, SearchCardHit(entry.module, c.card)))
            }
        }

        val sortedModules = moduleHits
            .sortedWith(compareBy<RankedModule> { it.rank }.thenBy { it.title })
            .map { it.module }
        // sortedBy стабилен: внутри одного ранга сохраняется порядок модулей и карточек
        val sortedCards = cardHits.sortedBy { it.rank }

        return SearchResults(
            modules = sortedModules,
            cards = sortedCards.take(cardLimit).map { it.hit },
            totalCardHits = sortedCards.size
        )
    }
}

/**
 * Полноэкранный поиск: полностью закрывает главную страницу (нет ни нижней панели, ни кнопки «Создать»).
 * Закрывается стрелкой «назад» или системной кнопкой «назад».
 */
@Composable
internal fun HomeSearchScreen(
    modules: List<StudyModule>,
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    onOpenModule: (StudyModule) -> Unit
) {
    val s = LocalStrings.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    val index = remember(modules) { SearchIndex(modules) }
    val results = remember(index, query) { index.search(query) }

    LaunchedEffect(Unit) {
        // Фокус сразу в поле — клавиатура открывается вместе с экраном поиска
        runCatching { focusRequester.requestFocus() }
    }
    LaunchedEffect(query) {
        listState.scrollToItem(0)
    }

    val openModule: (StudyModule) -> Unit = { mod ->
        focusManager.clearFocus()
        onOpenModule(mod)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("search_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = s.searchBack,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = {
                        Text(
                            text = s.searchHint,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    onQueryChange("")
                                    runCatching { focusRequester.requestFocus() }
                                },
                                modifier = Modifier.testTag("search_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = s.searchClear
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .testTag("search_input")
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("search_results_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when {
                query.isBlank() -> item(key = "search_prompt") {
                    SearchMessage(
                        title = s.searchPromptTitle,
                        hint = s.searchPromptHint
                    )
                }

                results.isEmpty -> item(key = "search_nothing") {
                    SearchMessage(
                        title = s.searchNothingFound,
                        hint = s.searchNothingFoundHint
                    )
                }

                else -> {
                    if (results.modules.isNotEmpty()) {
                        item(key = "search_modules_header") {
                            SearchSectionHeader("${s.searchModulesSection} · ${results.modules.size}")
                        }
                        items(results.modules, key = { "search_module_${it.id}" }) { mod ->
                            SearchModuleRow(module = mod, onClick = { openModule(mod) })
                        }
                    }
                    if (results.cards.isNotEmpty()) {
                        item(key = "search_cards_header") {
                            SearchSectionHeader("${s.searchCardsSection} · ${results.totalCardHits}")
                        }
                        // Индекс в ключе — защита от повторяющихся id карточек после импорта
                        itemsIndexed(
                            results.cards,
                            key = { i, hit -> "search_card_${hit.module.id}_${hit.card.id}_$i" }
                        ) { _, hit ->
                            SearchCardRow(hit = hit, onClick = { openModule(hit.module) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp)
    )
}

@Composable
private fun SearchMessage(title: String, hint: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 56.dp, start = 16.dp, end = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Text(
            text = hint,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SearchModuleRow(module: StudyModule, onClick: () -> Unit) {
    val s = LocalStrings.current
    OutlinedCard(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search_result_module_${module.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Style,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = module.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${module.cards.size} ${s.cardsCount} • ${module.category}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SearchCardRow(hit: SearchCardHit, onClick: () -> Unit) {
    OutlinedCard(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search_result_card_${hit.card.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = hit.card.termText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = hit.card.definitionText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Style,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = hit.module.title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
