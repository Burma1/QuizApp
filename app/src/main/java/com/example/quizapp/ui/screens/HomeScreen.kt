package com.example.quizapp.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ImportExport
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.quizapp.data.locale.LocalStrings
import com.example.quizapp.data.model.AppLanguage
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.LaunchedEffect
import com.example.quizapp.data.model.CardMasteryStatus
import com.example.quizapp.data.algorithm.ReviewIntervalFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.example.quizapp.data.algorithm.DueModuleSummary
import com.example.quizapp.data.algorithm.ReviewSnapshot
import com.example.quizapp.data.model.StudyModule
import com.example.quizapp.data.model.UserStudyStats

/**
 * Главный экран. Поиск — отдельный полноэкранный режим: пока он открыт, главная страница
 * (список, нижняя панель, кнопка «Создать») скрыта целиком и видно только окно поиска.
 */
@Composable
fun HomeScreen(
    modules: List<StudyModule>,
    userStats: UserStudyStats,
    activeLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    onOpenModule: (StudyModule) -> Unit,
    onOpenCreateModule: () -> Unit,
    onOpenPhotoScanner: () -> Unit = {},
    onOpenImportExport: () -> Unit,
    onOpenAiTutor: () -> Unit,
    onOpenLibrary: (Int) -> Unit = {},
    onOpenSettings: () -> Unit,
    onDeleteModule: (String) -> Unit,
    /** Очередь интервальных повторений по всем модулям (единый источник — репозиторий). */
    reviewSnapshot: ReviewSnapshot = ReviewSnapshot(),
    /** Модули, убранные пользователем из повторений (до тех пор, пока он сам их не вернёт). */
    excludedReviewModuleIds: Set<String> = emptySet(),
    onExcludeReviewModule: (String) -> Unit = {},
    onRestoreReviewModule: (String) -> Unit = {},
    onRestoreAllReviewModules: () -> Unit = {},
    /** Старт сессии повторения: null — карточки из всех модулей, иначе — из одного модуля. */
    onStartReview: (String?) -> Unit = {}
) {
    var isSearchActive by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    // Состояние прокрутки живёт здесь, чтобы после закрытия поиска главная осталась на том же месте
    val homeListState = rememberLazyListState()

    if (isSearchActive) {
        val closeSearch = {
            isSearchActive = false
            searchQuery = ""
        }
        BackHandler(onBack = closeSearch)
        HomeSearchScreen(
            modules = modules,
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            onClose = closeSearch,
            onOpenModule = onOpenModule
        )
    } else {
        HomeContent(
            modules = modules,
            userStats = userStats,
            activeLanguage = activeLanguage,
            onSelectLanguage = onSelectLanguage,
            onOpenModule = onOpenModule,
            onOpenCreateModule = onOpenCreateModule,
            onOpenPhotoScanner = onOpenPhotoScanner,
            onOpenImportExport = onOpenImportExport,
            onOpenAiTutor = onOpenAiTutor,
            onOpenLibrary = onOpenLibrary,
            onOpenSettings = onOpenSettings,
            onDeleteModule = onDeleteModule,
            reviewSnapshot = reviewSnapshot,
            excludedReviewModuleIds = excludedReviewModuleIds,
            onExcludeReviewModule = onExcludeReviewModule,
            onRestoreReviewModule = onRestoreReviewModule,
            onRestoreAllReviewModules = onRestoreAllReviewModules,
            onStartReview = onStartReview,
            listState = homeListState,
            onOpenSearch = { isSearchActive = true }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeContent(
    modules: List<StudyModule>,
    userStats: UserStudyStats,
    activeLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    onOpenModule: (StudyModule) -> Unit,
    onOpenCreateModule: () -> Unit,
    onOpenPhotoScanner: () -> Unit,
    onOpenImportExport: () -> Unit,
    onOpenAiTutor: () -> Unit,
    onOpenLibrary: (Int) -> Unit,
    onOpenSettings: () -> Unit,
    onDeleteModule: (String) -> Unit,
    reviewSnapshot: ReviewSnapshot,
    excludedReviewModuleIds: Set<String>,
    onExcludeReviewModule: (String) -> Unit,
    onRestoreReviewModule: (String) -> Unit,
    onRestoreAllReviewModules: () -> Unit,
    onStartReview: (String?) -> Unit,
    listState: LazyListState,
    onOpenSearch: () -> Unit
) {
    val s = LocalStrings.current
    var showCreateBottomSheet by remember { mutableStateOf(false) }

    val jumpBackModules = remember(modules) {
        val withProgress = modules.filter { it.masteredCount > 0 || it.learningCount > 0 || it.needsReviewCount > 0 }
        (if (withProgress.isNotEmpty()) withProgress else modules).take(5)
    }

    val userModules = remember(modules) {
        modules.filter { !it.id.startsWith("seed_") }
    }

    val displayUserPages = remember(userModules) {
        userModules.take(3)
    }

    // Модули с наступившим сроком повторения приходят готовыми из ReviewSnapshot (без расчётов в UI);
    // убранные пользователем из повторений в снимок уже не попадают. Листаются страницами по 5 штук.
    val excludedModules = remember(modules, excludedReviewModuleIds) {
        modules.filter { it.id in excludedReviewModuleIds }
    }
    var showExcludedDialog by remember { mutableStateOf(false) }
    if (showExcludedDialog) {
        ExcludedReviewDialog(
            modules = excludedModules,
            language = activeLanguage,
            onRestore = { onRestoreReviewModule(it) },
            onRestoreAll = {
                onRestoreAllReviewModules()
                showExcludedDialog = false
            },
            onDismiss = { showExcludedDialog = false }
        )
    }
    // Список опустел (вернули последний модуль) — закрываем окно.
    LaunchedEffect(excludedModules.isEmpty()) {
        if (excludedModules.isEmpty()) showExcludedDialog = false
    }

    // «Недавние» — по последним открытым/изученным модулям, а не по порядку добавления
    val recentModules = remember(modules) {
        modules
            .filter { it.lastActivityTimestamp > 0L }
            .sortedByDescending { it.lastActivityTimestamp }
            .take(3)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_app_logo),
                            contentDescription = s.appName,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .testTag("home_app_logo")
                        )
                        Text(
                            text = s.appName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = s.settingsTitle,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateBottomSheet = true },
                icon = {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = s.createModule
                    )
                },
                text = {
                    Text(
                        text = s.createModule,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("bottom_nav_create_fab")
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 3.dp
            ) {
                NavigationBarItem(
                    selected = true,
                    onClick = { },
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.Home,
                            contentDescription = s.homeTab
                        )
                    },
                    label = {
                        Text(
                            text = s.homeTab,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    modifier = Modifier.testTag("bottom_nav_home")
                )

                NavigationBarItem(
                    selected = false,
                    onClick = { onOpenLibrary(0) },
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.Folder,
                            contentDescription = s.libraryTab
                        )
                    },
                    label = {
                        Text(text = s.libraryTab)
                    },
                    modifier = Modifier.testTag("bottom_nav_library")
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item(key = "home_search", contentType = "home_search") {
                Surface(
                    onClick = onOpenSearch,
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp)
                        .testTag("search_input")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = s.searchHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            item(key = "home_tutor", contentType = "home_tutor") {
                Card(
                    onClick = onOpenAiTutor,
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("home_ai_tutor_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Psychology,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Репетитор",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Задайте вопрос, создайте или измените карточки в диалоге",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            if (jumpBackModules.isNotEmpty()) {
                item(key = "home_jump_back", contentType = "home_jump_back") {
                    val pagerState = rememberPagerState(pageCount = { jumpBackModules.size })
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = s.jumpBackIn,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "${s.masteredLabel}: ${userStats.totalCardsLearned}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        HorizontalPager(
                            state = pagerState,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            pageSpacing = 12.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) { page ->
                            val mod = jumpBackModules[page]
                            JumpBackInCard(
                                module = mod,
                                onContinue = { onOpenModule(mod) },
                                onDelete = if (!mod.id.startsWith("seed_")) {
                                    { onDeleteModule(mod.id) }
                                } else null
                            )
                        }

                        if (jumpBackModules.size > 1) {
                            PagerDots(state = pagerState, count = jumpBackModules.size)
                        }
                    }
                }
            }

            item(key = "home_review", contentType = "home_review") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = s.needsReviewTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    if (reviewSnapshot.isEmpty) {
                        val nextDue = reviewSnapshot.nextDueTimestamp
                        OutlinedCard(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.outlinedCardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("review_empty_state")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = s.reviewEmptyTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (nextDue != null) {
                                            "${s.reviewNextDue} ${ReviewIntervalFormat.format(nextDue - reviewSnapshot.nowMs, activeLanguage)}"
                                        } else {
                                            s.reviewEmptySubtitle
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        val visibleCardsTotal = reviewSnapshot.dueModules.sumOf { it.dueCount }
                        ElevatedCard(
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("review_summary_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "${s.reviewCardsWord}: $visibleCardsTotal • ${s.reviewModulesWord}: ${reviewSnapshot.dueModules.size}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("review_total_text")
                                )
                                Button(
                                    onClick = { onStartReview(null) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("start_review_all_button"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${s.reviewStartAll} ($visibleCardsTotal)",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        // Модули листаются вправо-влево страницами по REVIEW_PAGE_SIZE: виден весь список, а не «+ N».
                        val reviewPages = remember(reviewSnapshot.dueModules) { reviewSnapshot.dueModules.chunked(REVIEW_PAGE_SIZE) }
                        val reviewPagerState = rememberPagerState(pageCount = { reviewPages.size })
                        val hideLabel = when (activeLanguage) {
                            AppLanguage.RU -> "Убрать из повторений"
                            AppLanguage.EN -> "Remove from reviews"
                            AppLanguage.ES -> "Quitar de los repasos"
                        }
                        HorizontalPager(
                            state = reviewPagerState,
                            // Справа выглядывает край следующей страницы — видно, что список можно листать.
                            contentPadding = PaddingValues(end = if (reviewPages.size > 1) 28.dp else 0.dp),
                            pageSpacing = 12.dp,
                            verticalAlignment = Alignment.Top,
                            key = { page -> reviewPages.getOrNull(page)?.firstOrNull()?.moduleId ?: page },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("review_modules_pager")
                        ) { page ->
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                reviewPages.getOrNull(page).orEmpty().forEach { summary ->
                                    DueModuleCard(
                                        summary = summary,
                                        reviewLabel = s.needsReviewLabel,
                                        hideLabel = hideLabel,
                                        onOpen = { onStartReview(summary.moduleId) },
                                        onHide = { onExcludeReviewModule(summary.moduleId) }
                                    )
                                }
                            }
                        }

                        if (reviewPages.size > 1) {
                            PagerDots(state = reviewPagerState, count = reviewPages.size)
                        }

                    }

                    // Убранные из повторений модули: строка видна всегда (даже когда повторять нечего),
                    // чтобы их можно было вернуть.
                    if (excludedModules.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when (activeLanguage) {
                                    AppLanguage.RU -> "Убрано из повторений: ${excludedModules.size}"
                                    AppLanguage.EN -> "Removed from reviews: ${excludedModules.size}"
                                    AppLanguage.ES -> "Quitados de repasos: ${excludedModules.size}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 4.dp)
                            )
                            TextButton(
                                onClick = { showExcludedDialog = true },
                                modifier = Modifier.testTag("review_manage_excluded_button")
                            ) {
                                Text(
                                    text = when (activeLanguage) {
                                        AppLanguage.RU -> "Управлять"
                                        AppLanguage.EN -> "Manage"
                                        AppLanguage.ES -> "Gestionar"
                                    },
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }

            if (recentModules.isNotEmpty()) item(key = "home_recents", contentType = "home_recents") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = s.recentsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    recentModules.forEach { mod ->
                        RecentModuleRow(
                            module = mod,
                            onClick = { onOpenModule(mod) }
                        )
                    }
                }
            }

            item(key = "home_user_cards", contentType = "home_user_cards") {
                val displayPages = displayUserPages
                val userCardsPagerState = rememberPagerState(pageCount = { displayPages.size.coerceAtLeast(1) })

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Ваши карточки",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        TextButton(
                            onClick = { onOpenLibrary(1) },
                            modifier = Modifier.testTag("user_cards_library_button")
                        ) {
                            Text(
                                text = "Библиотека →",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (displayPages.isNotEmpty()) {
                        HorizontalPager(
                            state = userCardsPagerState,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            pageSpacing = 12.dp,
                            key = { page -> displayPages.getOrNull(page)?.id ?: page },
                            modifier = Modifier.fillMaxWidth()
                        ) { page ->
                            val mod = displayPages[page]
                            UserModuleCard(
                                module = mod,
                                onOpen = { onOpenModule(mod) },
                                onDelete = { onDeleteModule(mod.id) }
                            )
                        }

                        if (displayPages.size > 1) {
                            PagerDots(state = userCardsPagerState, count = displayPages.size)
                        }
                    } else {
                        Card(
                            onClick = onOpenCreateModule,
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .testTag("empty_user_cards_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Создайте свои карточки",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Создайте модуль или попросите Репетитора сделать его",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "home_tail", contentType = "home_tail") {
                Text(
                    text = s.nextUpTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            items(modules, key = { it.id }) { mod ->
                ModuleOverviewCard(
                    module = mod,
                    onClick = { onOpenModule(mod) },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
    }

    if (showCreateBottomSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCreateBottomSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = s.createModule,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 4.dp)
                )

                CreateActionRow(
                    icon = Icons.Default.Style,
                    title = "Новый учебный модуль",
                    onClick = {
                        showCreateBottomSheet = false
                        onOpenCreateModule()
                    },
                    testTag = "sheet_create_module"
                )

                CreateActionRow(
                    icon = Icons.Default.ImportExport,
                    title = "Импорт карточек",
                    onClick = {
                        showCreateBottomSheet = false
                        onOpenImportExport()
                    },
                    testTag = "sheet_import_export"
                )
            }
        }
    }
}

@Composable
private fun JumpBackInCard(
    module: StudyModule,
    onContinue: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val s = LocalStrings.current
    var menuExpanded by remember { mutableStateOf(false) }
    val progressFraction = (module.completionPercent / 100f).coerceIn(0f, 1f)

    ElevatedCard(
        onClick = onContinue,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("jump_back_card_${module.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "${module.category} • ${module.cards.size} ${s.cardsCount}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                if (onDelete != null) {
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Удалить модуль") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                }
                            )
                        }
                    }
                }
            }

            Text(
                text = module.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LinearProgressIndicator(
                    progress = { progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${module.completionPercent}% ${s.questionsCompleted}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${s.masteredLabel}: ${module.masteredCount} • ${s.learningLabel}: ${module.learningCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = onContinue,
                shape = RoundedCornerShape(50),
                modifier = Modifier.testTag("continue_study_button_${module.id}")
            ) {
                Text(
                    text = s.continueBtn,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun UserModuleCard(
    module: StudyModule,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val s = LocalStrings.current
    var menuExpanded by remember { mutableStateOf(false) }

    OutlinedCard(
        onClick = onOpen,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("user_module_card_${module.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "Ваш модуль • ${module.cards.size} ${s.cardsCount}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "More",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Удалить модуль") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            Text(
                text = module.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${s.masteredLabel}: ${module.masteredCount} / ${module.cards.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "Открыть →",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun RecentModuleRow(
    module: StudyModule,
    onClick: () -> Unit
) {
    val s = LocalStrings.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recent_module_${module.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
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
                    maxLines = 1,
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

            Surface(
                shape = RoundedCornerShape(50),
                color = if (module.masteredCount > 0) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                }
            ) {
                Text(
                    text = "${module.masteredCount}/${module.cards.size}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (module.masteredCount > 0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun ModuleOverviewCard(
    module: StudyModule,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    OutlinedCard(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("module_card_${module.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Text(
                        text = module.category,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Text(
                    text = "${module.cards.size} ${s.cardsCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                text = module.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = module.author,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (module.isVerified) {
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = "Verified",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (module.masteredCount > 0) Icons.Default.CheckCircle else Icons.Default.Schedule,
                        contentDescription = null,
                        tint = if (module.masteredCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "${s.masteredLabel}: ${module.masteredCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (module.masteredCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateActionRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}


/** Сколько модулей «к повторению» на одной странице листаемого блока на главной. */
private const val REVIEW_PAGE_SIZE = 5

/**
 * Карточка модуля в блоке «Требуют повторения». Тап — начать повторение этого модуля;
 * долгое нажатие — меню с «Не показывать сейчас» (модуль скрывается из блока до завтра).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DueModuleCard(
    summary: DueModuleSummary,
    reviewLabel: String,
    hideLabel: String,
    onOpen: () -> Unit,
    onHide: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Box {
        OutlinedCard(
            shape = shape,
            colors = CardDefaults.outlinedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .combinedClickable(
                    onClick = onOpen,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuExpanded = true
                    }
                )
                .testTag("needs_review_module_${summary.moduleId}")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = summary.moduleTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$reviewLabel: ${summary.dueCount} / ${summary.totalCards}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            DropdownMenuItem(
                text = { Text(hideLabel) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.VisibilityOff,
                        contentDescription = null
                    )
                },
                onClick = {
                    menuExpanded = false
                    onHide()
                },
                modifier = Modifier.testTag("hide_review_module_${summary.moduleId}")
            )
        }
    }
}


/** Точки-индикаторы страниц. Текущая страница читается при рисовании, поэтому смена страницы не пересобирает блок. */
@Composable
private fun PagerDots(state: PagerState, count: Int, modifier: Modifier = Modifier) {
    val active = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.outlineVariant
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
    ) {
        val slot = 12.dp.toPx()
        val startX = (size.width - slot * count) / 2f + slot / 2f
        val page = state.currentPage
        for (i in 0 until count) {
            val selected = i == page
            drawCircle(
                color = if (selected) active else inactive,
                radius = (if (selected) 4.dp else 2.5.dp).toPx(),
                center = Offset(startX + i * slot, size.height / 2f)
            )
        }
    }
}

/** Модули, убранные из повторений: можно вернуть по одному или все сразу. */
@Composable
private fun ExcludedReviewDialog(
    modules: List<StudyModule>,
    language: AppLanguage,
    onRestore: (String) -> Unit,
    onRestoreAll: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when (language) {
                    AppLanguage.RU -> "Убрано из повторений"
                    AppLanguage.EN -> "Removed from reviews"
                    AppLanguage.ES -> "Quitados de los repasos"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = when (language) {
                        AppLanguage.RU -> "Эти модули не попадают в «Требуют повторения», «Повторить сейчас» и уведомления. Сами модули и их карточки остаются на месте."
                        AppLanguage.EN -> "These modules are left out of “Needs review”, “Review now” and notifications. The modules and their cards stay as they are."
                        AppLanguage.ES -> "Estos módulos no aparecen en «Requieren repaso», «Repasar ahora» ni en los avisos. Los módulos y sus tarjetas se conservan."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(
                    modifier = Modifier
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    modules.forEach { mod ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = mod.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { onRestore(mod.id) },
                                modifier = Modifier.testTag("review_restore_${mod.id}")
                            ) {
                                Text(
                                    when (language) {
                                        AppLanguage.RU -> "Вернуть"
                                        AppLanguage.EN -> "Restore"
                                        AppLanguage.ES -> "Devolver"
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onRestoreAll,
                modifier = Modifier.testTag("review_restore_all_button")
            ) {
                Text(
                    when (language) {
                        AppLanguage.RU -> "Вернуть все"
                        AppLanguage.EN -> "Restore all"
                        AppLanguage.ES -> "Devolver todos"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    when (language) {
                        AppLanguage.RU -> "Закрыть"
                        AppLanguage.EN -> "Close"
                        AppLanguage.ES -> "Cerrar"
                    }
                )
            }
        }
    )
}
