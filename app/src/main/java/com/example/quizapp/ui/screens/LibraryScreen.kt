package com.example.quizapp.ui.screens

import com.example.quizapp.data.locale.L
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.quizapp.data.algorithm.ReviewSnapshot
import com.example.quizapp.data.locale.LocalStrings
import com.example.quizapp.data.model.AppLanguage
import com.example.quizapp.data.model.StudyModule
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import com.example.quizapp.ui.components.holdToDrag
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.derivedStateOf
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.key
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    modules: List<StudyModule>,
    activeLanguage: AppLanguage,
    customFolders: Set<String> = emptySet(),
    folderOrder: List<String> = emptyList(),
    initialTab: Int = 0,
    /** Очередь повторений: вкладка «Требуют повторения» показывает модули с наступившим сроком. */
    reviewSnapshot: ReviewSnapshot = ReviewSnapshot(),
    initialSortOrder: ModuleSortOrder = ModuleSortOrder.NAME_ASC,
    onSortOrderChange: (ModuleSortOrder) -> Unit = {},
    onSelectModule: (StudyModule) -> Unit,
    onCreateModule: () -> Unit,
    onDeleteModule: (String) -> Unit,
    onUpdateModuleCategory: (String, String) -> Unit = { _, _ -> },
    onCreateFolder: (String) -> Unit = {},
    onRenameFolder: (String, String) -> Unit = { _, _ -> },
    /** Новый порядок папок после переноса пальцем (удержание 1,5 с, затем перетаскивание). */
    onSetFolderOrder: (List<String>) -> Unit = {},
    onDeleteFolder: (String) -> Unit = {},
    onAddModulesToFolder: (String, Set<String>) -> Unit = { _, _ -> },
    onRemoveModulesFromFolder: (String, Set<String>) -> Unit = { _, _ -> },
    onNavigateHome: () -> Unit = {},
    /** Если задан, библиотека открыта для выбора модуля: свой заголовок, «назад», без нижней панели. */
    pickerTitle: String? = null,
    onPickerBack: () -> Unit = {}
) {
    val s = LocalStrings.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var sortOrder by rememberSaveable { mutableStateOf(initialSortOrder) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    // Локаль для сравнения названий: язык интерфейса приложения
    val sortLocale = remember(activeLanguage) { Locale.forLanguageTag(activeLanguage.code) }
    val filterTabs = remember(s) {
        listOf(s.allTermsTab, "Мои карточки", s.learningLabel, s.needsReviewTitle, s.masteredLabel, "⭐ Избранные")
    }

    // Состояние папок: по умолчанию все свёрнуты (при поиске раскрываются, пока пользователь не нажал сам)
    val expandedFolders = remember { mutableStateMapOf<String, Boolean>() }

    var folderManaging by remember { mutableStateOf<String?>(null) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var newFolderNameInput by remember { mutableStateOf("") }
    var moduleToMove by remember { mutableStateOf<StudyModule?>(null) }

    val filteredModules = remember(modules, searchQuery, selectedTab, reviewSnapshot) {
        val query = searchQuery.trim()
        modules.filter { mod ->
            val matchesQuery = query.isBlank() ||
                mod.title.contains(query, ignoreCase = true) ||
                mod.author.contains(query, ignoreCase = true) ||
                mod.category.contains(query, ignoreCase = true)
            val matchesTab = when (selectedTab) {
                1 -> !mod.id.startsWith("seed_")
                2 -> mod.learningCount > 0 || (mod.masteredCount > 0 && mod.masteredCount < mod.cards.size)
                3 -> reviewSnapshot.dueCountFor(mod.id) > 0
                4 -> mod.masteredCount > 0
                5 -> mod.starredCount > 0
                else -> true
            }
            matchesQuery && matchesTab
        }
    }

    val allFolderNames = remember(modules, customFolders, folderOrder) {
        val fromModules = modules.map { it.category.trim().ifBlank { "Общее" } }
        val customClean = customFolders.map { it.trim() }.filter { it.isNotBlank() }
        (folderOrder + fromModules + customClean + listOf("Общее"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
    }

    // Папки идут строго в сохранённом порядке (его меняет перенос пальцем);
    // в фильтрах и поиске показываются только папки с подходящими модулями, пустые свои папки — только во вкладке «Все».
    val groupedByCategory = remember(filteredModules, customFolders, allFolderNames, selectedTab, searchQuery, sortOrder, sortLocale) {
        val byLowerCat = filteredModules.groupBy { it.category.trim().ifBlank { "Общее" }.lowercase() }
        val customLowerSet = customFolders.map { it.trim().lowercase() }.toSet()
        val showEmptyCustomFolders = selectedTab == 0 && searchQuery.isBlank()

        val map = linkedMapOf<String, List<StudyModule>>()
        for (folderName in allFolderNames) {
            val key = folderName.lowercase()
            val list = byLowerCat[key].orEmpty()
            if (list.isNotEmpty()) {
                map[folderName] = sortModules(list, sortOrder, sortLocale)
            } else if (showEmptyCustomFolders && key in customLowerSet) {
                map[folderName] = emptyList()
            }
        }
        map
    }

    // ключи через equals, а у Map он не зависит от порядка ключей. Папки с тем же составом, но в новом порядке
    // считались «неизменёнными», remember отдавал старый порядок, и после переноса список откатывался.
    val visibleFolderKeys = remember(groupedByCategory, allFolderNames) {
        groupedByCategory.keys.toList()
    }

    // Перенос папок пальцем: удержать 1 с, затем вести вверх-вниз
    // Пока папку несут, поверх списка показывается «слой сортировки»: заголовки папок (свёрнутые), положение
    // которых считается по простой модели (порядок + измеренные высоты), как у профилей ИИ. Сам LazyColumn
    // под слоем не меняется, поэтому жест не обрывается, а строки не прыгают из-за пересчёта раскладки списка.
    // Новый порядок сохраняется сразу при отпускании.
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val dragScope = rememberCoroutineScope()
    var draggingFolder by remember { mutableStateOf<String?>(null) }
    // Где сейчас верх переносимой строки (px от верха списка). Меняется только пальцем.
    var dragTop by remember { mutableFloatStateOf(0f) }
    // Где начинается слой сортировки (px от верха списка): по первой папке, чтобы поиск и фильтры не пропадали.
    var overlayTop by remember { mutableFloatStateOf(0f) }
    var overlayScroll by remember { mutableFloatStateOf(0f) }
    var listViewportHeight by remember { mutableFloatStateOf(0f) }
    // Палец отпущен: папка плавно «садится» на своё место, новые жесты в это время игнорируются.
    var dragSettling by remember { mutableStateOf(false) }
    // После отпускания держим слой, пока репозиторий не отдаст новый порядок (чтобы список не мигал).
    var orderCommitting by remember { mutableStateOf(false) }
    val dragOrder = remember { mutableStateListOf<String>() }
    val folderRowHeights = remember { mutableStateMapOf<String, Int>() }
    // Переносить можно только в полном списке папок: без поиска и фильтров, если папок больше одной.
    val reorderEnabled = selectedTab == 0 && searchQuery.isBlank() && visibleFolderKeys.size > 1
    val showReorderLayer = draggingFolder != null || orderCommitting
    val rowGapPx = with(density) { 12.dp.toPx() }
    // Высота строки-заголовка в обычном списке: пока слой не измерил свои строки, берём её.
    var rowHeightHint by remember { mutableFloatStateOf(0f) }
    val defaultRowPx = with(density) { 44.dp.toPx() }

    fun rowHeightOf(name: String): Float =
        folderRowHeights[name]?.toFloat() ?: (if (rowHeightHint > 0f) rowHeightHint else defaultRowPx)

    // Верх каждой строки внутри слоя (px от начала колонки слоя) при текущем порядке. Считается один раз при
    // изменении порядка или высот (префиксные суммы), а не заново в каждой строке на каждом кадре.
    val layerSlots by remember {
        derivedStateOf {
            val result = HashMap<String, Float>(dragOrder.size * 2)
            var y = 0f
            for (other in dragOrder) {
                result[other] = y
                y += rowHeightOf(other) + rowGapPx
            }
            result
        }
    }

    fun layerSlotTop(name: String): Float = layerSlots[name] ?: 0f

    /**
     * Куда сейчас «попадает» переносимая строка: ближайшая к её середине строка слоя — туда и переставляем
     * (за один шаг можно перескочить сразу несколько папок, быстрый палец ничего не пропускает).
     * Чтобы порядок не дребезжал на границе двух строк, у собственной ячейки (строка + половины промежутков)
     * есть «липкая» зона: пока середина не вышла за ячейку больше чем на 15% шага, остаёмся на месте.
     * После перестановки граница оказывается ровно посередине между старым и новым положением, так что
     * для обратной перестановки палец должен пройти запас в обе стороны (≈30% шага), а не пару пикселей.
     */
    fun reorderStep(name: String) {
        val current = dragOrder.indexOf(name)
        if (current < 0) return
        val center = dragTop + rowHeightOf(name) / 2f
        val halfGap = rowGapPx / 2f
        var pos = overlayTop - overlayScroll
        var bestIndex = current
        var bestDistance = Float.MAX_VALUE
        for ((i, other) in dragOrder.withIndex()) {
            val h = rowHeightOf(other)
            if (i == current) {
                val stick = (h + rowGapPx) * 0.15f
                if (center >= pos - halfGap - stick && center <= pos + h + halfGap + stick) return
            }
            val distance = kotlin.math.abs(center - (pos + h / 2f))
            if (distance < bestDistance) {
                bestDistance = distance
                bestIndex = i
            }
            pos += h + rowGapPx
        }
        if (bestIndex != current) {
            dragOrder.add(bestIndex, dragOrder.removeAt(current))
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val startFolderDrag: (String) -> Unit = start@{ name ->
        if (draggingFolder != null || dragSettling) return@start
        val info = listState.layoutInfo
        val headers = info.visibleItemsInfo.filter { (it.key as? String)?.startsWith("folder_header_") == true }
        val dragged = headers.firstOrNull { it.key == "folder_header_$name" } ?: return@start
        val firstName = (headers.first().key as String).removePrefix("folder_header_")
        // Слой начинается там, где стоит первая папка: всё, что выше (поиск, фильтры), остаётся на месте.
        overlayTop = if (firstName == visibleFolderKeys.firstOrNull()) {
            (headers.first().offset - info.viewportStartOffset).coerceAtLeast(0).toFloat()
        } else {
            0f
        }
        overlayScroll = 0f
        rowHeightHint = dragged.size.toFloat()
        dragOrder.clear()
        dragOrder.addAll(visibleFolderKeys)
        // Слой рисует папки плотно, друг под другом (развёрнутые папки в обычном списке занимают больше места),
        // поэтому начинаем со СВОЕГО места в слое, а не с положения в списке: иначе при развёрнутой папке выше
        // строка сразу «улетала» бы в чужой слот. Дальше она идёт за пальцем с тем же смещением.
        val slot = layerSlotTop(name)
        // Папок много, и переносимая может лежать далеко от начала списка: прокручиваем слой так, чтобы её строка
        // оказалась там же, где заголовок был на экране (под пальцем), и осталась видимой. Если так не выходит
        // (папка у самого начала), строка стоит на своём месте в слое.
        val headerTop = (dragged.offset - info.viewportStartOffset).toFloat()
        val contentHeight = visibleFolderKeys.size * rowHeightHint + rowGapPx * (visibleFolderKeys.size - 1).coerceAtLeast(0)
        val maxScroll = (contentHeight - (listViewportHeight - overlayTop)).coerceAtLeast(0f)
        overlayScroll = (overlayTop + slot - headerTop).coerceIn(0f, maxScroll)
        dragTop = overlayTop - overlayScroll + slot
        orderCommitting = false
        draggingFolder = name
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    val dragFolderBy: (String, Float) -> Unit = drag@{ name, dy ->
        if (draggingFolder != name || dragSettling) return@drag
        // Строка не уходит за края слоя: не «улетает» под шапку или за нижнюю панель.
        val maxTop = (listViewportHeight - rowHeightOf(name)).coerceAtLeast(overlayTop)
        dragTop = (dragTop + dy).coerceIn(overlayTop, maxTop)
    }

    // Порядок сохраняется сразу в момент отпускания (и если жест прервался — тоже: то, что пользователь
    // уже видит на экране, не должно пропадать). Затем папка плавно садится на место.
    val endFolderDrag: (Boolean) -> Unit = { _ ->
        val name = draggingFolder
        if (name != null && !dragSettling) {
            // Последнее движение пальца могло не дойти до покадровой проверки — учитываем его перед сохранением.
            reorderStep(name)
            dragSettling = true
            val current = dragOrder.toList()
            if (current != visibleFolderKeys) {
                val newOrder = current +
                    allFolderNames.filter { n -> current.none { it.equals(n, ignoreCase = true) } }
                orderCommitting = true
                onSetFolderOrder(newOrder)
            }
            dragScope.launch {
                val target = overlayTop - overlayScroll + layerSlotTop(name)
                if (kotlin.math.abs(target - dragTop) > 0.5f) {
                    animate(
                        initialValue = dragTop,
                        targetValue = target,
                        animationSpec = tween(durationMillis = 140)
                    ) { value, _ -> dragTop = value }
                }
                draggingFolder = null
                dragSettling = false
            }
        }
    }

    // Репозиторий отдал новый порядок (или прошла секунда) — убираем слой, под ним уже обычный список в новом порядке.
    LaunchedEffect(orderCommitting, visibleFolderKeys) {
        if (orderCommitting) {
            if (visibleFolderKeys == dragOrder.toList()) {
                orderCommitting = false
            } else {
                delay(1_000)
                orderCommitting = false
            }
        }
    }

    // Пока папку несут: каждый кадр проверяем перестановку (палец может стоять, пока слой прокручивается)
    // и плавно прокручиваем слой, если палец у верхнего или нижнего края. Скорость зависит от времени кадра
    // (одинаково на 60 и 120 Гц) и растёт по мере приближения к краю, а не включается рывком.
    LaunchedEffect(draggingFolder) {
        val name = draggingFolder ?: return@LaunchedEffect
        val edge = with(density) { 72.dp.toPx() }
        val maxSpeed = with(density) { 800.dp.toPx() } // px в секунду у самого края
        var lastNanos = 0L
        while (true) {
            val now = withFrameNanos { it }
            val dt = if (lastNanos == 0L) 0f else ((now - lastNanos) / 1_000_000_000f).coerceAtMost(0.05f)
            lastNanos = now
            if (dragSettling) continue
            reorderStep(name)
            val h = rowHeightOf(name)
            val contentHeight = dragOrder.sumOf { rowHeightOf(it).toDouble() }.toFloat() +
                rowGapPx * (dragOrder.size - 1).coerceAtLeast(0)
            val maxScroll = (contentHeight - (listViewportHeight - overlayTop)).coerceAtLeast(0f)
            val toTop = dragTop - overlayTop
            val toBottom = listViewportHeight - (dragTop + h)
            val speed = when {
                toTop < edge -> -maxSpeed * (0.15f + 0.85f * ((edge - toTop) / edge).coerceIn(0f, 1f))
                toBottom < edge -> maxSpeed * (0.15f + 0.85f * ((edge - toBottom) / edge).coerceIn(0f, 1f))
                else -> 0f
            }
            if (speed != 0f && dt > 0f) overlayScroll = (overlayScroll + speed * dt).coerceIn(0f, maxScroll)
        }
    }

    // Обычный список всегда в сохранённом порядке; во время переноса его заслоняет слой сортировки.
    val displayedFolders: List<Pair<String, List<StudyModule>>> = remember(groupedByCategory, allFolderNames) {
        groupedByCategory.toList()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = pickerTitle ?: s.libraryTab,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                },
                navigationIcon = {
                    if (pickerTitle != null) {
                        IconButton(onClick = onPickerBack, modifier = Modifier.testTag("import_picker_back")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            newFolderNameInput = ""
                            showCreateFolderDialog = true
                        },
                        modifier = Modifier.testTag("library_add_folder_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CreateNewFolder,
                            contentDescription = L("Создать папку", "Create folder", "Crear carpeta"),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = onCreateModule,
                        modifier = Modifier.testTag("library_add_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = s.createModule,
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            if (pickerTitle == null) {
                com.example.quizapp.ui.components.AppBottomBar(
                    selected = 1,
                    homeLabel = s.homeTab,
                    libraryLabel = s.libraryTab,
                    onHome = onNavigateHome,
                    onLibrary = {},
                    homeTag = "library_bottom_nav_home",
                    libraryTag = "library_bottom_nav_library"
                )
            }
        }
    ) { innerPadding ->
        val bottomPadding = innerPadding.calculateBottomPadding()
        val bottomPx = with(androidx.compose.ui.platform.LocalDensity.current) { bottomPadding.toPx() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .onSizeChanged { listViewportHeight = it.height - bottomPx }
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 88.dp + bottomPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "search_bar") {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("library_search_input"),
                        placeholder = {
                            Text(
                                text = s.searchHint,
                                style = MaterialTheme.typography.bodyLarge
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
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Clear"
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(28.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = Color.Transparent
                        ),
                        singleLine = true
                    )
                }
            }

            item(key = "filter_chips") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(start = 16.dp, end = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filterTabs.size) { index ->
                            FilterChip(
                                selected = selectedTab == index,
                                onClick = { selectedTab = index },
                                label = {
                                    Text(
                                        text = filterTabs[index],
                                        fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                modifier = Modifier.testTag("library_filter_tab_$index")
                            )
                        }
                    }
                    Box(modifier = Modifier.padding(end = 12.dp)) {
                        Surface(
                            onClick = { sortMenuExpanded = true },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("library_sort_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Sort,
                                    contentDescription = s.sortTitle,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false }
                        ) {
                            ModuleSortOrder.entries.forEach { option ->
                                if (option == ModuleSortOrder.CREATED_ASC ||
                                    option == ModuleSortOrder.MODIFIED_ASC
                                ) {
                                    HorizontalDivider()
                                }
                                val isSelected = option == sortOrder
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option.label(s),
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    leadingIcon = {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        } else {
                                            Spacer(modifier = Modifier.size(24.dp))
                                        }
                                    },
                                    onClick = {
                                        sortOrder = option
                                        onSortOrderChange(option)
                                        sortMenuExpanded = false
                                    },
                                    modifier = Modifier.testTag("library_sort_option_${option.name}")
                                )
                            }
                        }
                    }
                }
            }

            if (filteredModules.isEmpty() && groupedByCategory.isEmpty()) {
                item(key = "empty_state") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 48.dp, start = 24.dp, end = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = when (selectedTab) {
                                1 -> L("У вас пока нет созданных модулей", "You have no modules yet", "Aún no tienes módulos")
                                2 -> L("Нет изучаемых модулей", "No modules in progress", "Sin módulos en estudio")
                                3 -> L("Нет модулей, требующих повторения", "No modules need review", "Nada que repasar")
                                4 -> L("Пока нет полностью усвоенных модулей", "No mastered modules yet", "Aún sin módulos dominados")
                                5 -> L("Нет отмеченных карточек", "No starred cards", "Sin tarjetas marcadas")
                                else -> L("Модули не найдены", "No modules found", "No hay resultados")
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = when (selectedTab) {
                                1 -> L("Создайте свой первый учебный модуль или попросите Репетитора", "Create your first module or ask the Tutor", "Crea tu primer módulo o pídeselo al Tutor")
                                5 -> L("Отмечайте сложные термины звёздочкой ⭐ в модуле или карточках, чтобы быстро повторять их", "Star hard terms ⭐ to review them quickly", "Marca con ⭐ los términos difíciles")
                                else -> L("Попробуйте изменить поисковый запрос или фильтр", "Try another search or filter", "Prueba otra búsqueda o filtro")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (selectedTab == 1) {
                            Spacer(modifier = Modifier.height(20.dp))
                            Button(
                                onClick = onCreateModule,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(L("Создать модуль", "Create module", "Crear módulo"))
                            }
                        }
                    }
                }
            }

            displayedFolders.forEach { (categoryName, categoryModules) ->
                val isExpanded = expandedFolders[categoryName] ?: searchQuery.isNotBlank()

                item(key = "folder_header_$categoryName") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .clickable { expandedFolders[categoryName] = !isExpanded }
                            .holdToDrag(
                                key = categoryName,
                                enabled = reorderEnabled,
                                onHoldStart = { startFolderDrag(categoryName) },
                                onDrag = { dy -> dragFolderBy(categoryName, dy) },
                                onDragEnd = { cancelled -> endFolderDrag(cancelled) }
                            )
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .testTag("folder_header_$categoryName"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FolderHeaderRowContent(
                            name = categoryName,
                            count = categoryModules.size,
                            isExpanded = isExpanded,
                            onManage = { folderManaging = categoryName },
                            onToggle = { expandedFolders[categoryName] = !isExpanded }
                        )
                    }
                }

                if (isExpanded) {
                    if (categoryModules.isEmpty()) {
                        item(key = "empty_folder_$categoryName") {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = L("Папка пуста. Нажмите на иконку карандаша, чтобы добавить модули.", "The folder is empty. Tap the pencil to add modules.", "Carpeta vacía. Toca el lápiz para añadir módulos."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { folderManaging = categoryName }) {
                                        Text(L("Добавить", "Add", "Añadir"), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    } else {
                        items(categoryModules, key = { "mod_${categoryName}_${it.id}" }) { mod ->
                            LibraryModuleMd3Row(
                                module = mod,
                                dateLabel = moduleDateLabel(mod, sortOrder, s, sortLocale),
                                onClick = { onSelectModule(mod) },
                                onMoveToFolder = { moduleToMove = mod },
                                onRemoveFromFolder = if (!mod.category.equals("Общее", ignoreCase = true)) {
                                    { onUpdateModuleCategory(mod.id, "Общее") }
                                } else null,
                                onDelete = if (!mod.id.startsWith("seed_")) {
                                    { onDeleteModule(mod.id) }
                                } else null
                            )
                        }
                    }
                }
            }
        }

        // Слой сортировки папок: показывается только пока папку несут (и мгновение после отпускания).
        if (showReorderLayer) {
            Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(0, overlayTop.roundToInt()) }
                        .fillMaxSize()
                        .clipToBounds()
                        .background(MaterialTheme.colorScheme.background)
                        .testTag("folder_reorder_layer")
                ) {
                    Column(
                        modifier = Modifier.graphicsLayer { translationY = -overlayScroll },
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val layerReady = dragOrder.all { folderRowHeights[it] != null }
                        dragOrder.forEach { name ->
                            key(name) {
                                ReorderFolderRow(
                                    name = name,
                                    count = groupedByCategory[name]?.size ?: 0,
                                    isDragged = draggingFolder == name,
                                    dragging = draggingFolder != null,
                                    ready = layerReady,
                                    settling = dragSettling,
                                    slot = layerSlotTop(name),
                                    restTop = { overlayTop - overlayScroll + layerSlotTop(name) },
                                    dragTop = { dragTop },
                                    onHeight = { folderRowHeights[name] = it }
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }

    folderManaging?.let { folderName ->
        ManageFolderDialog(
            folderName = folderName,
            allModules = modules,
            isCustomFolder = customFolders.any { it.equals(folderName, ignoreCase = true) } || !folderName.equals("Общее", ignoreCase = true),
            onDismiss = { folderManaging = null },
            onApply = { newName, checkedIds ->
                val cleanNewName = newName.trim().ifBlank { folderName }
                val targetFolder = if (!cleanNewName.equals(folderName, ignoreCase = true)) {
                    onRenameFolder(folderName, cleanNewName)
                    cleanNewName
                } else {
                    folderName
                }
                val currentInFolder = modules.filter {
                    it.category.equals(folderName, ignoreCase = true) || it.category.equals(targetFolder, ignoreCase = true)
                }.map { it.id }.toSet()
                val newlyAdded = checkedIds - currentInFolder
                val newlyRemoved = currentInFolder - checkedIds
                if (newlyAdded.isNotEmpty()) {
                    onAddModulesToFolder(targetFolder, newlyAdded)
                }
                if (newlyRemoved.isNotEmpty()) {
                    onRemoveModulesFromFolder(targetFolder, newlyRemoved)
                }
                folderManaging = null
            },
            onDeleteFolder = {
                onDeleteFolder(folderName)
                folderManaging = null
            }
        )
    }

    if (showCreateFolderDialog) {
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text(L("Новая папка", "New folder", "Nueva carpeta"), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        text = L("Введите название для новой папки:", "Name the new folder:", "Nombre de la carpeta:"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = newFolderNameInput,
                        onValueChange = { newFolderNameInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(L("Например: Английский, Экзамен 2026", "E.g. English, Exam 2026", "Ej.: Inglés, Examen 2026")) },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = newFolderNameInput.trim()
                        if (clean.isNotBlank()) {
                            onCreateFolder(clean)
                            showCreateFolderDialog = false
                            folderManaging = clean
                        }
                    },
                    enabled = newFolderNameInput.isNotBlank()
                ) {
                    Text(L("Создать", "Create", "Crear"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }

    moduleToMove?.let { mod ->
        MoveModuleDialog(
            module = mod,
            availableFolders = allFolderNames,
            onDismiss = { moduleToMove = null },
            onSelectFolder = { chosenFolder ->
                onUpdateModuleCategory(mod.id, chosenFolder)
                moduleToMove = null
            },
            onCreateNewFolder = { newName ->
                onCreateFolder(newName)
                onUpdateModuleCategory(mod.id, newName)
                moduleToMove = null
            }
        )
    }
}

@Composable
private fun ManageFolderDialog(
    folderName: String,
    allModules: List<StudyModule>,
    isCustomFolder: Boolean,
    onDismiss: () -> Unit,
    onApply: (String, Set<String>) -> Unit,
    onDeleteFolder: () -> Unit
) {
    var editedName by remember(folderName) { mutableStateOf(folderName) }
    var searchQuery by remember { mutableStateOf("") }
    val initialChecked = remember(folderName, allModules) {
        allModules.filter { it.category.equals(folderName, ignoreCase = true) }.map { it.id }.toSet()
    }
    var checkedIds by remember { mutableStateOf(initialChecked) }

    val filtered = remember(allModules, searchQuery) {
        if (searchQuery.isBlank()) allModules
        else allModules.filter { it.title.contains(searchQuery.trim(), ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = L("Настройка папки", "Folder settings", "Ajustes de carpeta"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = L("Выбрано модулей: ${checkedIds.size}", "Modules selected: ${checkedIds.size}", "Módulos elegidos: ${checkedIds.size}"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    label = { Text(L("Название папки", "Folder name", "Nombre de la carpeta")) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    singleLine = true
                )

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(L("Поиск модулей...", "Search modules...", "Buscar módulos...")) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    singleLine = true,
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filtered, key = { it.id }) { mod ->
                        val isChecked = mod.id in checkedIds
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isChecked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    checkedIds = if (isChecked) checkedIds - mod.id else checkedIds + mod.id
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        checkedIds = if (checked) checkedIds + mod.id else checkedIds - mod.id
                                    }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mod.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = L("${mod.cards.size} карточек • папка: ${mod.category}", "${mod.cards.size} cards • folder: ${mod.category}", "${mod.cards.size} tarjetas • carpeta: ${mod.category}"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                if (isCustomFolder) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(
                        onClick = onDeleteFolder,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(L("Удалить папку (перенести модули в «Общее»)", "Delete folder (move modules to «Общее»)", "Eliminar carpeta (mover a «Общее»)"))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(editedName, checkedIds) },
                enabled = editedName.isNotBlank()
            ) {
                Text(L("Сохранить", "Save", "Guardar"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

@Composable
private fun MoveModuleDialog(
    module: StudyModule,
    availableFolders: List<String>,
    onDismiss: () -> Unit,
    onSelectFolder: (String) -> Unit,
    onCreateNewFolder: (String) -> Unit
) {
    var showCreateSubDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }

    if (showCreateSubDialog) {
        AlertDialog(
            onDismissRequest = { showCreateSubDialog = false },
            title = { Text(L("Новая папка", "New folder", "Nueva carpeta"), fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    placeholder = { Text(L("Название папки", "Folder name", "Nombre de la carpeta")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = newFolderName.trim()
                        if (clean.isNotBlank()) {
                            onCreateNewFolder(clean)
                            showCreateSubDialog = false
                        }
                    },
                    enabled = newFolderName.isNotBlank()
                ) {
                    Text(L("Создать и переместить", "Create and move", "Crear y mover"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateSubDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Text(
                    text = L("Переместить «${module.title}» в папку", "Move «${module.title}» to folder", "Mover «${module.title}» a carpeta"),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = L("Текущая папка: ${module.category}", "Current folder: ${module.category}", "Carpeta actual: ${module.category}"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(availableFolders) { folder ->
                            val isCurrent = folder.equals(module.category, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectFolder(folder) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Folder,
                                        contentDescription = null,
                                        tint = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = folder,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { showCreateSubDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(L("Создать другую папку", "Create another folder", "Crear otra carpeta"))
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
private fun LibraryModuleMd3Row(
    module: StudyModule,
    dateLabel: String? = null,
    onClick: () -> Unit,
    onMoveToFolder: () -> Unit,
    onRemoveFromFolder: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    val s = LocalStrings.current
    var showMenu by remember { mutableStateOf(false) }

    OutlinedCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("library_row_${module.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Style,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = module.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val starredSuffix = if (module.starredCount > 0) " • ⭐ ${module.starredCount}" else ""
                Text(
                    text = "${module.cards.size} ${s.cardsCount} • ${s.masteredLabel}: ${module.masteredCount} • ${s.learningLabel}: ${module.learningCount}$starredSuffix",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (dateLabel != null) {
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .testTag("library_row_date_${module.id}")
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Menu",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(L("Переместить в папку...", "Move to folder...", "Mover a carpeta...")) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.DriveFileMove,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        onClick = {
                            showMenu = false
                            onMoveToFolder()
                        }
                    )
                    if (onRemoveFromFolder != null) {
                        DropdownMenuItem(
                            text = { Text(L("Убрать из этой папки", "Remove from this folder", "Quitar de la carpeta")) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = {
                                showMenu = false
                                onRemoveFromFolder()
                            }
                        )
                    }
                    if (onDelete != null) {
                        DropdownMenuItem(
                            text = { Text(L("Удалить модуль", "Delete module", "Eliminar módulo"), color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                showMenu = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
    }
}


/** Содержимое строки-заголовка папки: название, число модулей, «изменить состав» и «свернуть/развернуть». */
@Composable
private fun RowScope.FolderHeaderRowContent(
    name: String,
    count: Int,
    isExpanded: Boolean,
    onManage: () -> Unit,
    onToggle: () -> Unit,
    tagSuffix: String = ""
) {
    Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
    }

    IconButton(
        onClick = onManage,
        modifier = Modifier
            .size(36.dp)
            .testTag("manage_folder_$name$tagSuffix")
    ) {
        Icon(
            imageVector = Icons.Default.Edit,
            contentDescription = L("Изменить состав папки", "Edit folder contents", "Editar contenido"),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
    }

    Spacer(modifier = Modifier.width(2.dp))

    IconButton(
        onClick = onToggle,
        modifier = Modifier
            .size(36.dp)
            .testTag("toggle_folder_$name$tagSuffix")
    ) {
        Icon(
            imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = if (isExpanded) L("Свернуть", "Collapse", "Contraer") else L("Развернуть", "Expand", "Expandir"),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
    }
}

/**
 * Строка слоя сортировки. Переносимая следует за пальцем ([dragTop] − [restTop]); остальные плавно
 * «расступаются»: при смене места стартуют со старой позиции и едут на новую.
 */
@Composable
private fun ReorderFolderRow(
    name: String,
    count: Int,
    isDragged: Boolean,
    dragging: Boolean,
    ready: Boolean,
    settling: Boolean,
    slot: Float,
    restTop: () -> Float,
    dragTop: () -> Float,
    onHeight: (Int) -> Unit
) {
    val shift = remember { Animatable(0f) }
    var lastSlot by remember { mutableFloatStateOf(slot) }
    var lastReady by remember { mutableStateOf(ready) }
    // «Подъём» строки при захвате и «посадка» при отпускании — плавно, а не скачком.
    val lift by animateFloatAsState(
        targetValue = if (isDragged && !settling) 1f else 0f,
        animationSpec = tween(120),
        label = "folder_lift"
    )
    LaunchedEffect(slot, ready) {
        val delta = lastSlot - slot
        val animateShift = ready && lastReady && dragging && !isDragged && delta != 0f
        lastSlot = slot
        lastReady = ready
        if (animateShift) {
            // Начинаем с ТЕКУЩЕГО смещения (а не с нуля), иначе при быстрых перестановках строка дёргается;
            // пружина без отскока подхватывает скорость предыдущего движения.
            shift.snapTo(shift.value + delta)
            shift.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow))
        } else {
            shift.snapTo(0f)
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { onHeight(it.height) }
            .zIndex(if (isDragged) 1f else 0f)
            .graphicsLayer {
                if (isDragged) {
                    translationY = dragTop() - restTop()
                    val scale = 1f + 0.02f * lift
                    scaleX = scale
                    scaleY = scale
                    shadowElevation = 12.dp.toPx() * lift
                    shape = RoundedCornerShape(14.dp)
                    clip = true
                } else {
                    translationY = shift.value
                }
            }
            .background(
                if (isDragged) MaterialTheme.colorScheme.surfaceContainerHigh
                else Color.Transparent
            )
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("folder_reorder_row_$name"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FolderHeaderRowContent(
            name = name,
            count = count,
            isExpanded = false,
            onManage = {},
            onToggle = {},
            tagSuffix = "_reorder"
        )
    }
}
