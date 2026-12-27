package com.example

import androidx.compose.foundation.layout.Box
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.quizapp.ui.screens.ImportIntoDialogs
import com.example.quizapp.data.locale.LocalStrings
import com.example.quizapp.data.locale.QuizStrings
import com.example.quizapp.data.model.AppThemeMode
import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.StudyModule
import com.example.quizapp.data.repository.QuizRepository
import com.example.quizapp.ui.screens.AiChatScreen
import com.example.quizapp.ui.screens.CreateModuleScreen
import com.example.quizapp.ui.screens.FlashcardsScreen
import com.example.quizapp.ui.screens.HomeScreen
import com.example.quizapp.ui.screens.ImportExportScreen
import com.example.quizapp.ui.screens.LearnScreen
import com.example.quizapp.ui.screens.LibraryScreen
import com.example.quizapp.ui.screens.ModuleSortOrder
import com.example.quizapp.ui.screens.ModuleDetailScreen
import com.example.quizapp.ui.screens.PhotoToCardsScreen
import com.example.quizapp.ui.screens.SettingsScreen
import com.example.quizapp.ui.screens.SettingsStartPage
import com.example.quizapp.notifications.ReviewNotificationStore
import com.example.quizapp.notifications.ReviewReminderEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.quizapp.ui.screens.TestScreen
import com.example.ui.theme.MyApplicationTheme

sealed class Screen {
    data object Home : Screen()
    data class Library(val initialTab: Int = 0) : Screen()
    data class ModuleDetail(val moduleId: String) : Screen()
    data class Flashcards(val moduleId: String, val customCards: List<Flashcard>? = null) : Screen()
    data class Learn(val moduleId: String, val customCards: List<Flashcard>? = null) : Screen()
    data class Test(val moduleId: String, val customCards: List<Flashcard>? = null) : Screen()
    /**
     * Сессия интервального повторения: карточки (уже упорядочены по приоритету и заморожены на момент старта)
     * могут быть из разных модулей; у каждой [Flashcard.moduleId] — исходный модуль.
     * [moduleId] — если повторяем только один модуль; [returnToModule] — вернуться на его экран по «Назад».
     */
    data class Review(
        val cards: List<Flashcard>,
        val moduleId: String? = null,
        val returnToModule: Boolean = false
    ) : Screen()
    data object AiChat : Screen()
    /**
     * [startPage] — какой раздел настроек открыть сразу (например, «Режим ИИ» из чата с репетитором).
     * [returnToAiChat] — «Назад» возвращает в чат, откуда пришли, а не на главную.
     */
    data class Settings(
        val startPage: SettingsStartPage = SettingsStartPage.ROOT,
        val returnToAiChat: Boolean = false
    ) : Screen()
    data object CreateModule : Screen()
    data object PhotoScan : Screen()
    data class ImportExport(val initialTab: Int = 0, val initialModuleId: String? = null) : Screen()
    /** Библиотека в режиме выбора модуля, в который импортировать [cards]. */
    data class ImportInto(
        val cards: List<Flashcard>,
        val returnTo: Screen,
        val sourceModuleId: String? = null
    ) : Screen()
}

class MainActivity : ComponentActivity() {
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* результат учтёт система */ }

    override fun onStart() {
        super.onStart()
        // Возврат в приложение: срок повторения мог наступить, пока оно было закрыто или свёрнуто.
        QuizRepository.shared(applicationContext).refreshReviewClock()
        // Пользователь в приложении: уведомления о повторении в шторке больше не нужны.
        ReviewReminderEngine.appInForeground = true
        runReminderEngine(ReviewReminderEngine.Mode.FOREGROUND)
    }

    override fun onStop() {
        super.onStop()
        // Вышли из приложения: считаем увиденное просмотренным и ставим будильник на следующее напоминание.
        ReviewReminderEngine.appInForeground = false
        runReminderEngine(ReviewReminderEngine.Mode.BACKGROUND)
    }

    private fun runReminderEngine(mode: ReviewReminderEngine.Mode) {
        val app = applicationContext
        Thread {
            try {
                ReviewReminderEngine.run(app, mode)
            } catch (_: Throwable) {
                // Напоминания не должны ронять приложение.
            }
        }.start()
    }

    /** Android 13+: один раз при первом запуске просим разрешение показывать уведомления. */
    private fun askNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT < 33) return
        val store = ReviewNotificationStore.shared(applicationContext)
        if (store.permissionAsked) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) return
        store.permissionAsked = true
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = QuizRepository.shared(applicationContext)
        askNotificationPermissionOnce()
        setContent {
            val themeMode by repository.themeMode.collectAsState()
            val colorTheme by repository.colorTheme.collectAsState()
            val customColor by repository.customColor.collectAsState()
            val activeLanguage by repository.activeLanguage.collectAsState()
            val amoled by repository.amoled.collectAsState()

            val isDark = when (themeMode) {
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            com.example.quizapp.data.locale.AppLang.current = activeLanguage

            CompositionLocalProvider(LocalStrings provides QuizStrings.get(activeLanguage)) {
                MyApplicationTheme(
                    darkTheme = isDark,
                    colorTheme = colorTheme,
                    customColor = customColor,
                    amoled = amoled
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        QuizAppNavHost(repository = repository)
                    }
                }
            }
        }
    }
}

private fun screenDepth(screen: Screen): Int = when (screen) {
    is Screen.Home -> 0
    is Screen.Flashcards, is Screen.Learn, is Screen.Test -> 3
    is Screen.ModuleDetail -> 2
    is Screen.ImportInto -> 4
    else -> 1
}

@Composable
fun QuizAppNavHost(repository: QuizRepository) {
    var currentScreen by remember { mutableStateOf<Screen>(Screen.Home) }
    val modules by repository.modules.collectAsState()
    val userStats by repository.userStats.collectAsState()
    val activeLanguage by repository.activeLanguage.collectAsState()
    val themeMode by repository.themeMode.collectAsState()
    val colorTheme by repository.colorTheme.collectAsState()
            val customColor by repository.customColor.collectAsState()
    val classicFlashcards by repository.classicFlashcards.collectAsState()
    val showTutor by repository.showTutor.collectAsState()
    val amoled by repository.amoled.collectAsState()
    val aiProfiles by repository.aiProfiles.collectAsState()
    val activeProfile by repository.activeProfile.collectAsState()
    val chatMessages by repository.chatMessages.collectAsState()
    val agentRunning by repository.agentRunning.collectAsState()
    val customFolders by repository.customFolders.collectAsState()
    val folderOrder by repository.folderOrder.collectAsState()
    val recentTtsLanguages by repository.recentTtsLanguages.collectAsState()
    val reviewSnapshot by repository.reviewSnapshot.collectAsState()
    val context = LocalContext.current
    val notificationStore = remember { ReviewNotificationStore.shared(context.applicationContext) }
    val notificationSettings by notificationStore.settings.collectAsState()

    // Любая смена экрана (в т.ч. возврат на главную) освежает «часы» очереди повторений.
    LaunchedEffect(currentScreen) {
        repository.refreshReviewClock()
    }

    val resolveModule: (String) -> StudyModule? = { modId ->
        modules.find { it.id == modId } ?: modules.firstOrNull()
    }

    if (currentScreen !is Screen.Home) {
        BackHandler {
            currentScreen = when (val s = currentScreen) {
                is Screen.Flashcards -> Screen.ModuleDetail(s.moduleId)
                is Screen.Learn -> Screen.ModuleDetail(s.moduleId)
                is Screen.Test -> Screen.ModuleDetail(s.moduleId)
                is Screen.Review -> if (s.returnToModule && s.moduleId != null) Screen.ModuleDetail(s.moduleId) else Screen.Home
                is Screen.ImportInto -> s.returnTo
                is Screen.ImportExport -> if (s.initialModuleId != null) Screen.ModuleDetail(s.initialModuleId) else Screen.Home
                is Screen.Settings -> if (s.returnToAiChat) Screen.AiChat else Screen.Home
                else -> Screen.Home
            }
        }
    }

    val liquidGlass by repository.liquidGlass.collectAsState()
    val onTab = currentScreen is Screen.Home || currentScreen is Screen.Library
    var tab by remember { mutableStateOf(0) }
    if (onTab) tab = if (currentScreen is Screen.Library) 1 else 0

    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(
            com.example.quizapp.ui.components.LocalBarHosted provides true,
            com.example.quizapp.ui.components.LocalLiquidGlass provides liquidGlass
        ) {
            AnimatedContent(
                targetState = currentScreen,
                transitionSpec = {
                    // Библиотека наезжает справа на главную, а назад уезжает вправо
                    if (initialState is Screen.Home && targetState is Screen.Library) {
                        return@AnimatedContent slideInHorizontally(tween(160)) { it }
                            .togetherWith(slideOutHorizontally(tween(160)) { -it / 4 })
                    }
                    if (initialState is Screen.Library && targetState is Screen.Home) {
                        return@AnimatedContent slideInHorizontally(tween(160)) { -it / 4 }
                            .togetherWith(slideOutHorizontally(tween(160)) { it })
                            .apply { targetContentZIndex = -1f }
                    }
                    // Вглубь экран въезжает справа, назад — слева, между соседними — проявляется
                    val direction = screenDepth(targetState).compareTo(screenDepth(initialState))
                    (slideInHorizontally(tween(260)) { direction * it / 4 } + fadeIn(tween(220)))
                        .togetherWith(slideOutHorizontally(tween(260)) { -direction * it / 4 } + fadeOut(tween(150)))
                },
                label = "screen_nav"
            ) { screen ->
                when (screen) {
                    is Screen.Home -> {
                        HomeScreen(
                            modules = modules,
                            userStats = userStats,
                            activeLanguage = activeLanguage,
                            onSelectLanguage = { repository.setLanguage(it) },
                            onOpenModule = {
                                repository.markModuleOpened(it.id)
                                currentScreen = Screen.ModuleDetail(it.id)
                            },
                            onOpenCreateModule = { currentScreen = Screen.CreateModule },
                            onOpenPhotoScanner = { currentScreen = Screen.CreateModule },
                            onOpenImportExport = { currentScreen = Screen.ImportExport() },
                            showTutor = showTutor,
                            onOpenAiTutor = { currentScreen = Screen.AiChat },
                            onOpenLibrary = { tab -> currentScreen = Screen.Library(tab) },
                            onOpenSettings = { currentScreen = Screen.Settings() },
                            onDeleteModule = { repository.deleteModule(it) },
                            reviewSnapshot = reviewSnapshot,
                            onRemoveModuleFromReview = { repository.removeModuleFromReview(it) },
                            onStartReview = { moduleId ->
                                val cards = repository.startReviewSession(moduleId)
                                if (cards.isNotEmpty()) {
                                    currentScreen = Screen.Review(cards, moduleId)
                                }
                            }
                        )
                    }
                    is Screen.Library -> {
                        LibraryScreen(
                            modules = modules,
                            activeLanguage = activeLanguage,
                            customFolders = customFolders,
                            folderOrder = folderOrder,
                            initialTab = screen.initialTab,
                            reviewSnapshot = reviewSnapshot,
                            initialSortOrder = remember {
                                ModuleSortOrder.entries.find { it.name == repository.getLibrarySortOrderKey() }
                                    ?: ModuleSortOrder.NAME_ASC
                            },
                            onSortOrderChange = { repository.setLibrarySortOrderKey(it.name) },
                            onSelectModule = {
                                repository.markModuleOpened(it.id)
                                currentScreen = Screen.ModuleDetail(it.id)
                            },
                            onCreateModule = { currentScreen = Screen.CreateModule },
                            onDeleteModule = { repository.deleteModule(it) },
                            onUpdateModuleCategory = { modId, cat -> repository.updateModuleCategory(modId, cat) },
                            onCreateFolder = { folderName -> repository.createFolder(folderName) },
                            onDeleteFolder = { folderName -> repository.deleteFolder(folderName) },
                            onRenameFolder = { oldName, newName -> repository.renameFolder(oldName, newName) },
                            onSetFolderOrder = { order -> repository.setFolderOrder(order) },
                            onAddModulesToFolder = { folderName, moduleIds -> repository.addModulesToFolder(folderName, moduleIds) },
                            onRemoveModulesFromFolder = { folderName, moduleIds -> repository.removeModulesFromFolder(folderName, moduleIds) },
                            onNavigateHome = { currentScreen = Screen.Home }
                        )
                    }
                    is Screen.ImportInto -> {
                        var target by remember { mutableStateOf<StudyModule?>(null) }
                        LibraryScreen(
                            modules = modules.filter { it.id != screen.sourceModuleId },
                            activeLanguage = activeLanguage,
                            customFolders = customFolders,
                            folderOrder = folderOrder,
                            pickerTitle = QuizStrings.get(activeLanguage).importIntoTitle,
                            onPickerBack = { currentScreen = screen.returnTo },
                            reviewSnapshot = reviewSnapshot,
                            initialSortOrder = remember {
                                ModuleSortOrder.entries.find { it.name == repository.getLibrarySortOrderKey() }
                                    ?: ModuleSortOrder.NAME_ASC
                            },
                            onSortOrderChange = { repository.setLibrarySortOrderKey(it.name) },
                            onSelectModule = { target = it },
                            onCreateModule = { currentScreen = Screen.CreateModule },
                            onDeleteModule = { repository.deleteModule(it) },
                            onUpdateModuleCategory = { modId, cat -> repository.updateModuleCategory(modId, cat) },
                            onCreateFolder = { folderName -> repository.createFolder(folderName) },
                            onDeleteFolder = { folderName -> repository.deleteFolder(folderName) },
                            onRenameFolder = { oldName, newName -> repository.renameFolder(oldName, newName) },
                            onSetFolderOrder = { order -> repository.setFolderOrder(order) },
                            onAddModulesToFolder = { folderName, moduleIds -> repository.addModulesToFolder(folderName, moduleIds) },
                            onRemoveModulesFromFolder = { folderName, moduleIds -> repository.removeModulesFromFolder(folderName, moduleIds) }
                        )
                        target?.let { chosen ->
                            ImportIntoDialogs(
                                chosen = chosen,
                                cardCount = screen.cards.size,
                                onImport = { repository.importCardsInto(it.id, screen.cards) },
                                onCancel = { target = null },
                                onDone = { currentScreen = screen.returnTo }
                            )
                        }
                    }
                    is Screen.ModuleDetail -> {
                        val mod = resolveModule(screen.moduleId)
                        if (mod != null) {
                            ModuleDetailScreen(
                                module = mod,
                                reviewStats = reviewSnapshot.statsFor(mod.id),
                                onResetProgress = { repository.resetModuleProgress(mod.id) },
                                onImportIntoOther = {
                                    currentScreen = Screen.ImportInto(mod.cards, Screen.ModuleDetail(mod.id), mod.id)
                                },
                                onStartReview = {
                                    val cards = repository.startReviewSession(mod.id)
                                    if (cards.isNotEmpty()) {
                                        currentScreen = Screen.Review(cards, mod.id, returnToModule = true)
                                    }
                                },
                                onBack = { currentScreen = Screen.Home },
                                onOpenFlashcards = { customCards ->
                                    repository.markModuleOpened(mod.id)
                                    currentScreen = Screen.Flashcards(mod.id, customCards)
                                },
                                onOpenLearn = { customCards ->
                                    repository.markModuleOpened(mod.id)
                                    currentScreen = Screen.Learn(mod.id, customCards)
                                },
                                onOpenTest = { customCards ->
                                    repository.markModuleOpened(mod.id)
                                    currentScreen = Screen.Test(mod.id, customCards)
                                },
                                onOpenExport = {
                                    currentScreen = Screen.ImportExport(initialTab = 1, initialModuleId = mod.id)
                                },
                                onToggleStar = { cardId ->
                                    repository.toggleCardStarred(mod.id, cardId)
                                },
                                onDeleteModule = {
                                    repository.deleteModule(mod.id)
                                    currentScreen = Screen.Home
                                },
                                onAddCard = { term, definition, example, image ->
                                    repository.addCardToModule(mod.id, term, definition, example, image)
                                },
                                onUpdateCard = { cardId, term, definition, example, image ->
                                    repository.updateCardInModule(mod.id, cardId, term, definition, example, image)
                                },
                                onDeleteCard = { cardId ->
                                    repository.deleteCardFromModule(mod.id, cardId)
                                },
                                onUpdateModuleInfo = { title, description, category ->
                                    repository.updateModuleMetadata(mod.id, title, description, category)
                                },
                                recentTtsLanguages = recentTtsLanguages,
                                onAddRecentTtsLanguage = { tag -> repository.addRecentTtsLanguage(tag) },
                                onClearRecentTtsLanguages = { repository.clearRecentTtsLanguages() }
                            )
                        } else {
                            currentScreen = Screen.Home
                        }
                    }
                    is Screen.Flashcards -> {
                        val mod = resolveModule(screen.moduleId)
                        if (mod != null) {
                            FlashcardsScreen(
                                module = mod,
                                customCards = screen.customCards,
                                onBack = { currentScreen = Screen.ModuleDetail(mod.id) },
                                onUpdateMastery = { cardId, isKnown ->
                                    repository.updateCardMastery(mod.id, cardId, isKnown)
                                },
                                onGradeCard = { cardId, isKnown, classic ->
                                    repository.updateCardReview(
                                        mod.id,
                                        cardId,
                                        if (isKnown) com.example.quizapp.data.model.AnkiGrade.GOOD else com.example.quizapp.data.model.AnkiGrade.AGAIN,
                                        scheduleReview = !classic
                                    )
                                },
                                classicMode = classicFlashcards,
                                onRestoreCard = { repository.restoreCardProgress(mod.id, it) },
                                onToggleStar = { cardId ->
                                    repository.toggleCardStarred(mod.id, cardId)
                                },
                                recentTtsLanguages = recentTtsLanguages,
                                onAddRecentTtsLanguage = { tag -> repository.addRecentTtsLanguage(tag) },
                                onClearRecentTtsLanguages = { repository.clearRecentTtsLanguages() }
                            )
                        } else {
                            currentScreen = Screen.Home
                        }
                    }
                    is Screen.Learn -> {
                        val mod = resolveModule(screen.moduleId)
                        if (mod != null) {
                            LearnScreen(
                                module = mod,
                                customCards = screen.customCards,
                                onBack = { currentScreen = Screen.ModuleDetail(mod.id) },
                                onUpdateMastery = { cardId, isKnown ->
                                    repository.updateCardMastery(mod.id, cardId, isKnown)
                                },
                                onReviewCard = { card, grade, baseline, scheduleReview ->
                                    repository.updateCardReview(mod.id, card.id, grade, baseline, scheduleReview = scheduleReview)
                                },
                                activeLanguage = activeLanguage,
                                classicByDefault = classicFlashcards,
                                recentTtsLanguages = recentTtsLanguages,
                                onAddRecentTtsLanguage = { tag -> repository.addRecentTtsLanguage(tag) },
                                onClearRecentTtsLanguages = { repository.clearRecentTtsLanguages() }
                            )
                        } else {
                            currentScreen = Screen.Home
                        }
                    }
                    is Screen.Review -> {
                        val sessionTitle = LocalStrings.current.reviewSessionTitle
                        // Карточки берём «живыми» из модулей (прогресс обновляется после каждого ответа),
                        // но состав и порядок сессии заморожены в screen.cards.
                        val reviewModule = remember(modules, screen) {
                            val byId = modules.associateBy { it.id }
                            val liveCards = screen.cards.mapNotNull { ref ->
                                val src = byId[ref.moduleId] ?: return@mapNotNull null
                                val live = src.cards.find { it.id == ref.id } ?: return@mapNotNull null
                                if (live.moduleId == src.id) live else live.copy(moduleId = src.id)
                            }
                            StudyModule(
                                id = "__review_session__",
                                title = sessionTitle,
                                description = "",
                                category = "",
                                cards = liveCards
                            )
                        }
                        val distractorPool = remember(modules) {
                            modules.flatMap { m -> m.cards.map { if (it.moduleId == m.id) it else it.copy(moduleId = m.id) } }
                        }
                        LearnScreen(
                            module = reviewModule,
                            onBack = {
                                currentScreen = if (screen.returnToModule && screen.moduleId != null) {
                                    Screen.ModuleDetail(screen.moduleId)
                                } else {
                                    Screen.Home
                                }
                            },
                            onUpdateMastery = { cardId, isKnown ->
                                // Запасной путь (в сессии всегда задан onReviewCard): без однозначного модуля ничего не меняем.
                                val matches = screen.cards.filter { it.id == cardId }
                                if (matches.size == 1) repository.updateCardMastery(matches.first().moduleId, cardId, isKnown)
                            },
                            onReviewCard = { card, grade, baseline, scheduleReview ->
                                repository.updateCardReview(card.moduleId, card.id, grade, baseline, scheduleReview = scheduleReview)
                            },
                            isDailyReview = true,
                            distractorPool = distractorPool,
                            activeLanguage = activeLanguage,
                            recentTtsLanguages = recentTtsLanguages,
                            onAddRecentTtsLanguage = { tag -> repository.addRecentTtsLanguage(tag) },
                            onClearRecentTtsLanguages = { repository.clearRecentTtsLanguages() }
                        )
                    }
                    is Screen.Test -> {
                        val mod = resolveModule(screen.moduleId)
                        if (mod != null) {
                            TestScreen(
                                module = mod,
                                customCards = screen.customCards,
                                onBack = { currentScreen = Screen.ModuleDetail(mod.id) },
                                onUpdateMastery = { cardId, isKnown ->
                                    repository.updateCardMastery(mod.id, cardId, isKnown)
                                }
                            )
                        } else {
                            currentScreen = Screen.Home
                        }
                    }
                    is Screen.AiChat -> {
                        AiChatScreen(
                            messages = chatMessages,
                            activeLanguage = activeLanguage,
                            aiProfiles = aiProfiles,
                            activeProfile = activeProfile,
                            isAgentRunning = agentRunning,
                            onSelectProfile = { profileId -> repository.selectAiProfile(profileId) },
                            onBack = { currentScreen = Screen.Home },
                            onSendMessage = { userText, attachments -> repository.sendToAgent(userText, attachments) },
                            onRegenerate = { repository.regenerateLastReply() },
                            onEditMessage = { messageId, text, attachments ->
                                repository.editUserMessage(messageId, text, attachments)
                            },
                            onStop = { repository.stopAgent() },
                            onResolveApproval = { approvalId, approved -> repository.resolveAgentApproval(approvalId, approved) },
                            onUndo = { messageId -> repository.undoAgentChanges(messageId) },
                            onOpenSettings = { currentScreen = Screen.Settings(returnToAiChat = true) },
                            // «Управление профилями ИИ…» ведёт сразу в раздел «Режим ИИ», а не в общие настройки.
                            onOpenAiProfileSettings = {
                                currentScreen = Screen.Settings(SettingsStartPage.AI_MODE, returnToAiChat = true)
                            },
                            onClearHistory = { repository.clearChatHistory() },
                            onOpenModule = { modId ->
                                // Модуль мог быть удалён или отменён после ответа агента.
                                if (modules.any { it.id == modId }) {
                                    repository.markModuleOpened(modId)
                                    currentScreen = Screen.ModuleDetail(modId)
                                }
                            }
                        )
                    }
                    is Screen.Settings -> {
                        val dbSummary = remember(modules, customFolders, folderOrder) {
                            repository.buildCurrentDatabaseSummary()
                        }
                        // Выключили тип уведомлений или всё сразу — убираем показанное и пересчитываем будильник.
                        LaunchedEffect(notificationSettings) {
                            withContext(Dispatchers.Default) {
                                try {
                                    ReviewReminderEngine.run(context.applicationContext, ReviewReminderEngine.Mode.FOREGROUND)
                                } catch (_: Throwable) {
                                }
                            }
                        }
                        SettingsScreen(
                            startPage = screen.startPage,
                            activeLanguage = activeLanguage,
                            onLanguageChange = { repository.setLanguage(it) },
                            themeMode = themeMode,
                            onThemeChange = { repository.setThemeMode(it) },
                            classicFlashcards = classicFlashcards,
                            onClassicFlashcardsChange = { repository.setClassicFlashcards(it) },
                            askResume = repository.askResume.collectAsState().value,
                            onAskResumeChange = { repository.setAskResume(it) },
                            showTutor = showTutor,
                            onShowTutorChange = { repository.setShowTutor(it) },
                            amoled = amoled,
                    liquidGlass = liquidGlass,
                    onLiquidGlassChange = { repository.setLiquidGlass(it) },
                            onAmoledChange = { repository.setAmoled(it) },
                            colorTheme = colorTheme,
                            onColorThemeChange = { repository.setColorTheme(it) },
                            customColor = customColor,
                            onCustomColorChange = { repository.setCustomColor(it) },
                            aiProfiles = aiProfiles,
                            activeProfile = activeProfile,
                            onSelectProfile = { profileId -> repository.selectAiProfile(profileId) },
                            onAddProfile = { name, provider, apiKey, modelId, fetchedModels, baseUrl, extraPrompt ->
                                repository.addAiProfile(name, provider, apiKey, modelId, fetchedModels, baseUrl, extraPrompt)
                            },
                            onSaveFetchedModels = { profileId, provider, models ->
                                repository.saveFetchedModels(profileId, provider, models)
                            },
                            onUpdateProfile = { updated -> repository.updateAiProfile(updated) },
                            onDeleteProfile = { id -> repository.deleteAiProfile(id) },
                            onReorderProfiles = { ids -> repository.reorderAiProfiles(ids) },
                            notificationSettings = notificationSettings,
                            onNotificationSettingsChange = { updated -> notificationStore.update { updated } },
                            onFetchModels = { provider, apiKey, baseUrl -> repository.fetchModelsForProviderResult(provider, apiKey, baseUrl) },
                            databaseSummary = dbSummary,
                            // В текстовую копию (поделиться / буфер обмена) картинки не входят — они только в файле.
                            onExportFullDatabase = { repository.exportFullDatabaseToJson(includeImages = false) },
                            onWriteFullBackup = { out -> repository.writeFullDatabaseBackup(out) },
                            onImportFullDatabase = { jsonStr, replace ->
                                repository.importFullDatabaseFromJson(jsonStr, replace)
                            },
                            onOpenImportExport = { currentScreen = Screen.ImportExport() },
                            onBack = { currentScreen = if (screen.returnToAiChat) Screen.AiChat else Screen.Home }
                        )
                    }
                    is Screen.CreateModule -> {
                        CreateModuleScreen(
                            activeLanguage = activeLanguage,
                            onBack = { currentScreen = Screen.Home },
                            onSaveModule = { newMod ->
                                repository.saveModule(newMod)
                                currentScreen = Screen.ModuleDetail(newMod.id)
                            },
                            onGenerateWithAi = { topic, attachments ->
                                repository.generateFlashcardsForTopic(topic, attachments)
                            }
                        )
                    }
                    is Screen.PhotoScan -> {
                        PhotoToCardsScreen(
                            activeLanguage = activeLanguage,
                            onBack = { currentScreen = Screen.Home },
                            onGenerateFromImage = { base64, mime ->
                                repository.generateCardsFromImage(base64, mime)
                            },
                            onSaveModule = { newMod ->
                                repository.saveModule(newMod)
                                currentScreen = Screen.ModuleDetail(newMod.id)
                            }
                        )
                    }
                    is Screen.ImportExport -> {
                        ImportExportScreen(
                            modules = modules,
                            activeLanguage = activeLanguage,
                            repository = repository,
                            initialTab = screen.initialTab,
                            initialModuleId = screen.initialModuleId,
                            onBack = {
                                currentScreen = if (screen.initialModuleId != null) {
                                    Screen.ModuleDetail(screen.initialModuleId)
                                } else {
                                    Screen.Home
                                }
                            },
                            onImportIntoExisting = { cards -> currentScreen = Screen.ImportInto(cards, screen) },
                            onModuleImported = { importedMod ->
                                currentScreen = Screen.ModuleDetail(importedMod.id)
                            }
                        )
                    }
                }
            }
        }
        // Панель одна на обе вкладки и стоит на месте, пока экраны под ней меняются
        androidx.compose.animation.AnimatedVisibility(
            visible = onTab && !com.example.quizapp.ui.components.BottomBarState.hidden,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(120)),
            modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
        ) {
            CompositionLocalProvider(com.example.quizapp.ui.components.LocalLiquidGlass provides liquidGlass) {
                val s = com.example.quizapp.data.locale.LocalStrings.current
                com.example.quizapp.ui.components.BottomTabs(
                    selected = tab,
                    homeLabel = s.homeTab,
                    libraryLabel = s.libraryTab,
                    onHome = { currentScreen = Screen.Home },
                    onLibrary = { currentScreen = Screen.Library(0) },
                    homeTag = if (tab == 0) "bottom_nav_home" else "library_bottom_nav_home",
                    libraryTag = if (tab == 0) "bottom_nav_library" else "library_bottom_nav_library"
                )
            }
        }
    }
}
