package com.example.quizapp.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.example.quizapp.data.ai.AiChatTurn
import com.example.quizapp.data.ai.AiClient
import com.example.quizapp.data.model.AiProfile
import com.example.quizapp.data.model.AiProvider
import com.example.quizapp.notifications.ReviewNotificationStore
import com.example.quizapp.data.model.AppColorTheme
import com.example.quizapp.data.model.AppLanguage
import com.example.quizapp.data.model.AppThemeMode
import com.example.quizapp.data.model.CardImageUpdate
import com.example.quizapp.data.images.CardImageStore
import com.example.quizapp.data.agent.AgentImageBank
import android.util.Base64
import java.io.OutputStream
import com.example.quizapp.data.algorithm.ReviewQueue
import com.example.quizapp.data.algorithm.ReviewSnapshot
import com.example.quizapp.data.algorithm.SpacedRepetitionEngine
import com.example.quizapp.data.model.AnkiGrade
import com.example.quizapp.data.model.CardMasteryStatus
import com.example.quizapp.data.model.ChatAttachment
import com.example.quizapp.data.model.ChatAttachmentType
import com.example.quizapp.data.model.ChatMessage
import com.example.quizapp.data.model.DatabaseRestoreResult
import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.CardMerge
import com.example.quizapp.data.model.mergeCards
import com.example.quizapp.data.model.MagicNotesResult
import com.example.quizapp.data.model.StudyModule
import com.example.quizapp.data.model.UserStudyStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.example.quizapp.data.agent.AgentApprovalRequest
import com.example.quizapp.data.agent.AgentJournal
import com.example.quizapp.data.agent.AgentLibrary
import com.example.quizapp.data.agent.AgentListener
import com.example.quizapp.data.agent.AgentLlm
import com.example.quizapp.data.agent.AgentLlmException
import com.example.quizapp.data.agent.AgentMessage
import com.example.quizapp.data.agent.AgentPrompt
import com.example.quizapp.data.agent.AgentRole
import com.example.quizapp.data.agent.AgentToolbox
import com.example.quizapp.data.agent.HttpAgentLlm
import com.example.quizapp.data.agent.TutorAgent
import com.example.quizapp.data.ai.AiRetryPolicy
import com.example.quizapp.data.model.AgentApproval
import com.example.quizapp.data.model.AgentStep
import com.example.quizapp.data.model.AgentStepStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class QuizRepository(private val context: Context) {
    companion object {
        /** Как часто (мс) живой текст стриминга ответа ИИ обновляется в чате. */
        private const val STREAM_UI_INTERVAL_MS = 60L

        private const val REVIEW_CLOCK_MIN_WAIT_MS = 1_000L
        private const val REVIEW_CLOCK_MAX_WAIT_MS = 30_000L

        /** Ключ прежнего списка «убранных из повторений» модулей (раздел удалён; список переносится при запуске). */
        private const val LEGACY_REVIEW_EXCLUDED_KEY = "review_excluded_ids_json"

        @Volatile
        private var sharedInstance: QuizRepository? = null

        /**
         * Общий экземпляр на процесс. Нужен, чтобы агент, работающий в фоне, и состояние чата
         * переживали пересоздание Activity (поворот экрана, смена темы/языка).
         */
        fun shared(context: Context): QuizRepository =
            sharedInstance ?: synchronized(this) {
                sharedInstance ?: QuizRepository(context.applicationContext).also { sharedInstance = it }
            }
    }

    private val prefs: SharedPreferences = context.getSharedPreferences("quizapp_prefs", Context.MODE_PRIVATE)
    private val aiClient = AiClient()

    private fun clientFor(baseUrl: String): AiClient = if (baseUrl.isBlank()) aiClient else AiClient(baseUrl)

    /** Хранилище картинок карточек: одна папка filesDir/card_images, в данных карточек — относительные пути. */
    val imageStore = CardImageStore(context)

    private val _modules = MutableStateFlow<List<StudyModule>>(emptyList())
    val modules: StateFlow<List<StudyModule>> = _modules.asStateFlow()

    private val _activeLanguage = MutableStateFlow(AppLanguage.RU)
    val activeLanguage: StateFlow<AppLanguage> = _activeLanguage.asStateFlow()

    private val _themeMode = MutableStateFlow(AppThemeMode.SYSTEM)
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _classicFlashcards = MutableStateFlow(prefs.getBoolean("flashcards_classic", false))
    val classicFlashcards: StateFlow<Boolean> = _classicFlashcards.asStateFlow()

    fun setClassicFlashcards(enabled: Boolean) {
        _classicFlashcards.value = enabled
        prefs.edit().putBoolean("flashcards_classic", enabled).apply()
    }

    private val _showTutor = MutableStateFlow(prefs.getBoolean("home_show_tutor", true))
    val showTutor: StateFlow<Boolean> = _showTutor.asStateFlow()

    fun setShowTutor(enabled: Boolean) {
        _showTutor.value = enabled
        prefs.edit().putBoolean("home_show_tutor", enabled).apply()
    }

    private val _amoled = MutableStateFlow(prefs.getBoolean("app_amoled", false))
    val amoled: StateFlow<Boolean> = _amoled.asStateFlow()

    fun setAmoled(enabled: Boolean) {
        _amoled.value = enabled
        prefs.edit().putBoolean("app_amoled", enabled).apply()
    }

    private val studyPrefs get() = context.getSharedPreferences("study_settings", Context.MODE_PRIVATE)

    private val _askResume = MutableStateFlow(studyPrefs.getBoolean("ask_resume", true))
    val askResume: StateFlow<Boolean> = _askResume.asStateFlow()

    fun setAskResume(enabled: Boolean) {
        _askResume.value = enabled
        studyPrefs.edit().putBoolean("ask_resume", enabled).apply()
    }

    /** Настройки приложения для бэкапа. Ключи ИИ сюда не входят. */
    private fun appSettingsJson(): JSONObject {
        val n = ReviewNotificationStore.shared(context).settings.value
        return JSONObject()
            .put("classicCards", _classicFlashcards.value)
            .put("study", JSONObject(studyPrefs.all))
            .put("notifications", JSONObject()
                .put("enabled", n.enabled).put("today", n.todayEnabled).put("backlog", n.backlogEnabled)
                .put("threshold", n.backlogThreshold).put("hour", n.backlogHour).put("quiet", n.quietEnabled)
                .put("quietStart", n.quietStartHour).put("quietEnd", n.quietEndHour))
    }

    private fun restoreAppSettings(json: JSONObject) {
        if (json.has("classicCards")) setClassicFlashcards(json.optBoolean("classicCards"))
        json.optJSONObject("study")?.let { study ->
            val editor = studyPrefs.edit()
            study.keys().forEach { key ->
                when (val value = study.get(key)) {
                    is Boolean -> editor.putBoolean(key, value)
                    is String -> editor.putString(key, value)
                }
            }
            editor.apply()
            _askResume.value = study.optBoolean("ask_resume", _askResume.value)
        }
        json.optJSONObject("notifications")?.let { n ->
            ReviewNotificationStore.shared(context).update {
                it.copy(
                    enabled = n.optBoolean("enabled", it.enabled),
                    todayEnabled = n.optBoolean("today", it.todayEnabled),
                    backlogEnabled = n.optBoolean("backlog", it.backlogEnabled),
                    backlogThreshold = n.optInt("threshold", it.backlogThreshold),
                    backlogHour = n.optInt("hour", it.backlogHour),
                    quietEnabled = n.optBoolean("quiet", it.quietEnabled),
                    quietStartHour = n.optInt("quietStart", it.quietStartHour),
                    quietEndHour = n.optInt("quietEnd", it.quietEndHour)
                )
            }
        }
    }

    private val _liquidGlass = MutableStateFlow(prefs.getBoolean("app_liquid_glass", true))
    val liquidGlass: StateFlow<Boolean> = _liquidGlass.asStateFlow()

    fun setLiquidGlass(enabled: Boolean) {
        _liquidGlass.value = enabled
        prefs.edit().putBoolean("app_liquid_glass", enabled).apply()
    }

    fun restoreCardProgress(moduleId: String, snapshot: Flashcard) {
        val current = _modules.value.map { mod ->
            if (mod.id != moduleId) mod else mod.copy(cards = mod.cards.map { card ->
                if (card.id != snapshot.id) card else card.copy(
                    masteryScore = snapshot.masteryScore,
                    isMastered = snapshot.isMastered,
                    needsReview = snapshot.needsReview,
                    reviewCount = snapshot.reviewCount,
                    lastStudiedTimestamp = snapshot.lastStudiedTimestamp,
                    easeFactor = snapshot.easeFactor,
                    intervalDays = snapshot.intervalDays,
                    repetitions = snapshot.repetitions,
                    lapses = snapshot.lapses,
                    nextReviewTimestamp = snapshot.nextReviewTimestamp
                )
            })
        }
        _modules.value = current
        persistCardProgress(current)
        persistCustomModules(current.filter { !it.id.startsWith("seed_") })
        persistModifiedSeedModules(current.filter { it.id.startsWith("seed_") })
        val stats = _userStats.value.copy(
            todayStudied = (_userStats.value.todayStudied - 1).coerceAtLeast(0),
            totalCardsLearned = current.sumOf { m -> m.cards.count { it.status == CardMasteryStatus.MASTERED } }
        )
        _userStats.value = stats
        persistUserStats(stats)
    }

    private val _colorTheme = MutableStateFlow(AppColorTheme.SYSTEM)
    val colorTheme: StateFlow<AppColorTheme> = _colorTheme.asStateFlow()

    private val _customColor = MutableStateFlow("")
    val customColor: StateFlow<String> = _customColor.asStateFlow()

    private val _userStats = MutableStateFlow(loadUserStats())
    val userStats: StateFlow<UserStudyStats> = _userStats.asStateFlow()

    private val defaultInitialProfile = AiProfile(
        id = "profile_default_1",
        orderNumber = 1,
        name = "Основной профиль",
        provider = AiProvider.GOOGLE_GEMINI,
        apiKey = "",
        modelId = AiProvider.GOOGLE_GEMINI.defaultModel
    )

    private val _aiProfiles = MutableStateFlow<List<AiProfile>>(listOf(defaultInitialProfile))
    val aiProfiles: StateFlow<List<AiProfile>> = _aiProfiles.asStateFlow()

    private val _activeProfile = MutableStateFlow(defaultInitialProfile)
    val activeProfile: StateFlow<AiProfile> = _activeProfile.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _customFolders = MutableStateFlow<Set<String>>(emptySet())
    val customFolders: StateFlow<Set<String>> = _customFolders.asStateFlow()

    private val _folderOrder = MutableStateFlow<List<String>>(emptyList())
    val folderOrder: StateFlow<List<String>> = _folderOrder.asStateFlow()

    private val _recentTtsLanguages = MutableStateFlow<List<String>>(emptyList())
    val recentTtsLanguages: StateFlow<List<String>> = _recentTtsLanguages.asStateFlow()

    private val agentScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var agentJob: Job? = null
    private val _agentRunning = MutableStateFlow(false)
    val agentRunning: StateFlow<Boolean> = _agentRunning.asStateFlow()
    private val pendingApprovals = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private val undoJournals = ConcurrentHashMap<String, AgentJournal>()

    /** Подмена LLM для тестов; в приложении всегда null. */
    internal var agentLlmOverride: AgentLlm? = null

    /** Подмена генератора картинок для тестов; в приложении всегда null. */
    internal var imageGeneratorOverride: (suspend (String) -> Result<ByteArray>)? = null

    /** «Часы» очереди повторений: меняются по таймеру, при возврате в приложение и на главную. */
    private val _reviewClockMs = MutableStateFlow(System.currentTimeMillis())

    private val _reviewSnapshot = MutableStateFlow(ReviewSnapshot())

    /**
     * Актуальная очередь повторений по ВСЕМ модулям. Пересчитывается при любом изменении
     * модулей/прогресса и при наступлении срока повторения (по сохранённым временным меткам,
     * без фоновой службы). Сравнение со временем делает только [ReviewQueue].
     */
    val reviewSnapshot: StateFlow<ReviewSnapshot> = _reviewSnapshot.asStateFlow()

    init {
        loadSettings()
        initDefaultModules()
        migrateLegacyReviewExclusions()
        initInitialChat()
        cleanupOrphanImagesAsync()
        _reviewSnapshot.value = ReviewQueue.build(_modules.value, _reviewClockMs.value)
        startReviewQueue()
    }

    /** Пересобирает очередь при каждом изменении модулей или «часов» и сама двигает «часы» к ближайшему сроку. */
    private fun startReviewQueue() {
        combine(_modules, _reviewClockMs) { mods, now ->
            ReviewQueue.build(mods, now)
        }
            .onEach { _reviewSnapshot.value = it }
            .launchIn(agentScope)
        agentScope.launch {
            while (true) {
                _reviewClockMs.value = System.currentTimeMillis()
                val now = _reviewClockMs.value
                val next = _reviewSnapshot.value.nextDueTimestamp
                val untilNext = if (next != null) next - now else REVIEW_CLOCK_MAX_WAIT_MS
                // Спим до ближайшего срока, но просыпаемся раньше, если ближайший срок изменился
                // (например, карточке только что назначен короткий шаг повторного изучения).
                withTimeoutOrNull(untilNext.coerceIn(REVIEW_CLOCK_MIN_WAIT_MS, REVIEW_CLOCK_MAX_WAIT_MS)) {
                    _reviewSnapshot.first { it.nextDueTimestamp != next }
                }
            }
        }
    }

    /**
     * Принудительно обновляет «часы» очереди: вызывать при запуске/возврате в приложение
     * и при входе на главный экран (таймер мог не сработать, пока устройство спало).
     */
    fun refreshReviewClock() {
        _reviewClockMs.value = System.currentTimeMillis()
    }

    /** Синхронный расчёт очереди «прямо сейчас» (для старта сессии и тестов; не зависит от фонового сбора). */
    fun currentReviewSnapshot(nowMs: Long = System.currentTimeMillis()): ReviewSnapshot =
        ReviewQueue.build(_modules.value, nowMs)

    /**
     * Карточки для сессии повторения: из всех модулей (moduleId == null) или из одного.
     * У каждой карточки [Flashcard.moduleId] — id модуля, где она реально лежит.
     * Список фиксируется в момент вызова.
     */
    fun startReviewSession(moduleId: String? = null, nowMs: Long = System.currentTimeMillis()): List<Flashcard> =
        ReviewQueue.sessionCards(currentReviewSnapshot(nowMs), moduleId)

    /**
     * «Убрать из повторений»: снимает у всех карточек модуля назначенные повторения (даты и пометку
     * «повторить»), так что модуль пропадает из «Требуют повторения» и уведомлений. Прогресс изучения
     * (статусы «изучено/усвоено», счётчики, коэффициенты SM-2) остаётся — его видно в приложении.
     * Если пользователь снова откроет «Заучивание» и начнёт отвечать, повторения назначатся заново.
     *
     * @return false, если модуль не найден.
     */
    fun removeModuleFromReview(moduleId: String): Boolean {
        val current = _modules.value.toMutableList()
        val mIdx = current.indexOfFirst { it.id == moduleId }
        if (mIdx < 0) return false
        val mod = current[mIdx]
        current[mIdx] = mod.copy(cards = mod.cards.map { clearCardReviewSchedule(it) })
        _modules.value = current
        persistCardProgress(current)
        persistCustomModules(current.filter { !it.id.startsWith("seed_") })
        persistModifiedSeedModules(current.filter { it.id.startsWith("seed_") })
        return true
    }

    /** Убирает только расписание повторений карточки; прогресс изучения не трогает. */
    private fun clearCardReviewSchedule(card: Flashcard): Flashcard = card.copy(
        nextReviewTimestamp = 0L,
        needsReview = false
    )

    /**
     * Раньше «Убрать из повторений» лишь прятало модуль из очереди (список id хранился отдельно),
     * а расписание карточек оставалось. Теперь такого раздела нет: для модулей из старого списка
     * снимаем у них расписание так же, как это делает новая кнопка, и удаляем сам список.
     */
    private fun migrateLegacyReviewExclusions() {
        val raw = prefs.getString(LEGACY_REVIEW_EXCLUDED_KEY, null) ?: return
        val ids = try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getString(it) }
        } catch (_: Exception) {
            emptyList()
        }
        ids.forEach { removeModuleFromReview(it) }
        prefs.edit().remove(LEGACY_REVIEW_EXCLUDED_KEY).apply()
    }

    /** Пути всех картинок, на которые сейчас ссылаются карточки. */
    private fun referencedImagePaths(): List<String> =
        _modules.value
            .flatMap { m -> m.cards.mapNotNull { it.imagePath } }
            .filter { CardImageStore.isValidPath(it) }
            .distinct()

    /** Фоновая уборка файлов, на которые не ссылается ни одна карточка (старше суток). */
    private fun cleanupOrphanImagesAsync() {
        val referenced = referencedImagePaths().toSet()
        agentScope.launch(Dispatchers.IO) {
            try {
                imageStore.deleteOrphans(referenced)
            } catch (_: Exception) {
            }
        }
    }

    private fun loadUserStats(): UserStudyStats {
        val streak = prefs.getInt("stats_streak_days", 1)
        val goal = prefs.getInt("stats_daily_goal", 20)
        val today = prefs.getInt("stats_today_studied", 0)
        val total = prefs.getInt("stats_total_learned", 0)
        return UserStudyStats(
            streakDays = streak,
            dailyGoal = goal,
            todayStudied = today,
            totalCardsLearned = total
        )
    }

    private fun persistUserStats(stats: UserStudyStats) {
        prefs.edit()
            .putInt("stats_streak_days", stats.streakDays)
            .putInt("stats_daily_goal", stats.dailyGoal)
            .putInt("stats_today_studied", stats.todayStudied)
            .putInt("stats_total_learned", stats.totalCardsLearned)
            .apply()
    }

    private fun loadSettings() {
        val langCode = prefs.getString("app_lang", AppLanguage.RU.code) ?: AppLanguage.RU.code
        _activeLanguage.value = AppLanguage.entries.find { it.code == langCode } ?: AppLanguage.RU

        val themeKey = prefs.getString("app_theme_mode", AppThemeMode.SYSTEM.key) ?: AppThemeMode.SYSTEM.key
        _themeMode.value = AppThemeMode.entries.find { it.key == themeKey } ?: AppThemeMode.SYSTEM

        _customColor.value = prefs.getString("app_custom_color", "") ?: ""
        val colorKey = prefs.getString("app_color_theme", AppColorTheme.SYSTEM.key) ?: AppColorTheme.SYSTEM.key
        _colorTheme.value = AppColorTheme.entries.find { it.key == colorKey } ?: AppColorTheme.SYSTEM

        val profilesJson = prefs.getString("ai_profiles_json", null)
        val loadedProfiles = if (!profilesJson.isNullOrBlank()) {
            parseAiProfilesJson(profilesJson)
        } else {
            emptyList()
        }

        val finalProfiles = if (loadedProfiles.isNotEmpty()) {
            // Номера всегда идут подряд 1, 2, 3… по текущему порядку (раньше после удалений оставались «дыры»).
            loadedProfiles.sortedBy { it.orderNumber }.renumbered()
        } else {
            listOf(defaultInitialProfile)
        }
        _aiProfiles.value = finalProfiles

        val activeId = prefs.getString("active_ai_profile_id", null)
        val chosen = finalProfiles.find { it.id == activeId } ?: finalProfiles.first()
        _activeProfile.value = chosen

        if (loadedProfiles.isEmpty() || finalProfiles != loadedProfiles) {
            // Сохраняем и «выровненную» нумерацию, чтобы в файле данных не оставались старые номера.
            persistAiProfiles(finalProfiles, chosen.id)
        }

        val foldersSet = (prefs.getStringSet("user_custom_folders", emptySet()) ?: emptySet())
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .toSet()
        _customFolders.value = foldersSet
        _folderOrder.value = loadFolderOrder()
        _recentTtsLanguages.value = loadRecentTtsLanguages()
    }

    private fun loadRecentTtsLanguages(): List<String> {
        val raw = prefs.getString("recent_tts_languages_json", null) ?: return emptyList()
        val result = mutableListOf<String>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val tag = arr.optString(i).trim()
                if (tag.isNotBlank() && result.none { it.equals(tag, ignoreCase = true) }) {
                    result.add(tag)
                }
            }
        } catch (_: Exception) {}
        return result.take(8)
    }

    private fun persistRecentTtsLanguages(tags: List<String>) {
        val clean = tags.map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }.take(8)
        _recentTtsLanguages.value = clean
        val arr = JSONArray()
        clean.forEach { arr.put(it) }
        prefs.edit().putString("recent_tts_languages_json", arr.toString()).apply()
    }

    fun addRecentTtsLanguage(languageTag: String) {
        val cleanTag = languageTag.trim()
        if (cleanTag.isBlank()) return
        val updated = listOf(cleanTag) + _recentTtsLanguages.value.filterNot { it.equals(cleanTag, ignoreCase = true) }
        persistRecentTtsLanguages(updated)
    }

    fun clearRecentTtsLanguages() {
        persistRecentTtsLanguages(emptyList())
    }

    /** Выбранная сортировка модулей в библиотеке (ключ enum, хранится как строка). */
    fun getLibrarySortOrderKey(): String = prefs.getString("library_sort_order", "").orEmpty()

    fun setLibrarySortOrderKey(key: String) {
        prefs.edit().putString("library_sort_order", key).apply()
    }

    private fun loadFolderOrder(): List<String> {
        val raw = prefs.getString("folder_order_json", null) ?: return emptyList()
        val result = mutableListOf<String>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotBlank() && result.none { it.equals(item, ignoreCase = true) }) {
                    result.add(item)
                }
            }
        } catch (_: Exception) {}
        return result
    }

    private fun persistFolderOrder(order: List<String>) {
        val clean = order.map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
        _folderOrder.value = clean
        val arr = JSONArray()
        clean.forEach { arr.put(it) }
        prefs.edit().putString("folder_order_json", arr.toString()).apply()
    }

    fun setLanguage(language: AppLanguage) {
        _activeLanguage.value = language
        prefs.edit().putString("app_lang", language.code).apply()
    }

    fun setThemeMode(mode: AppThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString("app_theme_mode", mode.key).apply()
    }

    fun setColorTheme(theme: AppColorTheme) {
        _colorTheme.value = theme
        prefs.edit().putString("app_color_theme", theme.key).apply()
    }

    fun setCustomColor(hex: String) {
        _customColor.value = hex
        prefs.edit().putString("app_custom_color", hex).apply()
    }

    fun addAiProfile(
        name: String,
        provider: AiProvider,
        apiKey: String,
        modelId: String,
        fetchedModels: List<String> = emptyList(),
        baseUrl: String = "",
        extraPrompt: String = ""
    ): AiProfile {
        val current = _aiProfiles.value
        val nextOrderNumber = current.size + 1
        val cleanName = name.trim().ifBlank { "Профиль #${nextOrderNumber}" }
        val cleanModel = modelId.trim().ifBlank { provider.defaultModel }

        val newProfile = AiProfile(
            id = "profile_" + UUID.randomUUID().toString(),
            orderNumber = nextOrderNumber,
            name = cleanName,
            provider = provider,
            apiKey = apiKey.trim(),
            modelId = cleanModel,
            fetchedModels = fetchedModels.map { it.trim() }.filter { it.isNotBlank() }.distinct(),
            baseUrl = baseUrl.trim(),
            extraPrompt = extraPrompt.trim()
        )
        val updatedList = (current + newProfile).renumbered()
        _aiProfiles.value = updatedList
        _activeProfile.value = updatedList.first { it.id == newProfile.id }
        persistAiProfiles(updatedList, newProfile.id)
        return updatedList.first { it.id == newProfile.id }
    }

    fun updateAiProfile(updated: AiProfile) {
        val current = _aiProfiles.value.toMutableList()
        val idx = current.indexOfFirst { it.id == updated.id }
        if (idx >= 0) {
            // Позицию и номер профиля определяет список, а не копия из диалога редактирования (она могла устареть).
            val position = current[idx].orderNumber
            val sanitized = updated.copy(
                orderNumber = position,
                name = updated.name.trim().ifBlank { "Профиль #$position" },
                apiKey = updated.apiKey.trim(),
                baseUrl = updated.baseUrl.trim(),
                extraPrompt = updated.extraPrompt.trim(),
                modelId = updated.modelId.trim().ifBlank { updated.provider.defaultModel },
                fetchedModels = updated.fetchedModels.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            )
            current[idx] = sanitized
            val sorted: List<AiProfile> = current
            _aiProfiles.value = sorted
            if (_activeProfile.value.id == sanitized.id) {
                _activeProfile.value = sanitized
            }
            persistAiProfiles(sorted, _activeProfile.value.id)
        }
    }

    /**
     * Сразу сохраняет список моделей, загруженный с сервера, в данные приложения для профиля.
     * Если провайдер профиля уже другой (его меняют в открытом диалоге), список не пишем:
     * он запишется вместе с профилем при нажатии «Сохранить».
     */
    fun saveFetchedModels(profileId: String, provider: AiProvider, models: List<String>) {
        val current = _aiProfiles.value
        val target = current.find { it.id == profileId } ?: return
        if (target.provider != provider) return
        val clean = models.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (clean == target.fetchedModels) return
        val updatedProfile = target.copy(fetchedModels = clean)
        val updatedList = current.map { if (it.id == profileId) updatedProfile else it }
        _aiProfiles.value = updatedList
        if (_activeProfile.value.id == profileId) {
            _activeProfile.value = updatedProfile
        }
        persistAiProfiles(updatedList, _activeProfile.value.id)
    }

    fun deleteAiProfile(profileId: String) {
        val remaining = _aiProfiles.value.filter { it.id != profileId }
        val finalProfiles = if (remaining.isNotEmpty()) {
            remaining.renumbered()
        } else {
            listOf(defaultInitialProfile)
        }
        _aiProfiles.value = finalProfiles
        val newActive = if (_activeProfile.value.id == profileId) {
            finalProfiles.first()
        } else {
            finalProfiles.find { it.id == _activeProfile.value.id } ?: finalProfiles.first()
        }
        _activeProfile.value = newActive
        persistAiProfiles(finalProfiles, newActive.id)
    }

    /**
     * Новый порядок профилей ИИ (перенос пальцем в настройках). [orderedIds] — id в желаемом порядке;
     * профили, которых в нём нет, остаются в конце в прежнем порядке. Номера пересчитываются: 1, 2, 3…
     */
    fun reorderAiProfiles(orderedIds: List<String>) {
        val current = _aiProfiles.value
        val byId = current.associateBy { it.id }
        val head = orderedIds.distinct().mapNotNull { byId[it] }
        val tail = current.filter { p -> head.none { it.id == p.id } }
        val reordered = (head + tail).renumbered()
        if (reordered == current) return
        _aiProfiles.value = reordered
        val active = reordered.find { it.id == _activeProfile.value.id } ?: reordered.first()
        _activeProfile.value = active
        persistAiProfiles(reordered, active.id)
    }

    /** Номера профилей = позиция в списке + 1. */
    private fun List<AiProfile>.renumbered(): List<AiProfile> =
        mapIndexed { i, p -> if (p.orderNumber == i + 1) p else p.copy(orderNumber = i + 1) }

    fun selectAiProfile(profileId: String) {
        val target = _aiProfiles.value.find { it.id == profileId } ?: return
        _activeProfile.value = target
        prefs.edit().putString("active_ai_profile_id", target.id).apply()
    }

    suspend fun fetchModelsForProviderResult(provider: AiProvider, apiKey: String = "", baseUrl: String = ""): com.example.quizapp.data.ai.FetchModelsResult {
        val key = apiKey.trim().ifEmpty { if (baseUrl.isBlank()) "" else com.example.quizapp.data.ai.AiEndpoint.NO_KEY }
        return clientFor(baseUrl.trim()).fetchAvailableModelsWithResult(provider, key)
    }

    private fun persistAiProfiles(profiles: List<AiProfile>, activeProfileId: String) {
        val arr = JSONArray()
        profiles.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("orderNumber", p.orderNumber)
                    put("name", p.name)
                    put("provider", p.provider.name)
                    put("apiKey", p.apiKey)
                    put("baseUrl", p.baseUrl)
                    put("extraPrompt", p.extraPrompt)
                    put("modelId", p.modelId)
                    put("fetchedModels", JSONArray().also { a -> p.fetchedModels.forEach { m -> a.put(m) } })
                }
            )
        }
        prefs.edit()
            .putString("ai_profiles_json", arr.toString())
            .putString("active_ai_profile_id", activeProfileId)
            .apply()
    }

    private fun parseAiProfilesJson(jsonStr: String): List<AiProfile> {
        val list = mutableListOf<AiProfile>()
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val providerName = obj.optString("provider", AiProvider.GOOGLE_GEMINI.name)
                val provider = try {
                    AiProvider.valueOf(providerName)
                } catch (_: Exception) {
                    AiProvider.GOOGLE_GEMINI
                }
                val orderNumber = obj.optInt("orderNumber", i + 1).coerceAtLeast(1)
                val id = obj.optString("id").ifBlank { "profile_${orderNumber}_${UUID.randomUUID()}" }
                val name = obj.optString("name").ifBlank { "Профиль #$orderNumber" }
                val apiKey = obj.optString("apiKey", "")
                val modelId = obj.optString("modelId", provider.defaultModel).ifBlank { provider.defaultModel }
                val fetchedModels = mutableListOf<String>()
                obj.optJSONArray("fetchedModels")?.let { a ->
                    for (j in 0 until a.length()) {
                        val m = a.optString(j).trim()
                        if (m.isNotBlank() && m !in fetchedModels) fetchedModels.add(m)
                    }
                }

                list.add(
                    AiProfile(
                        id = id,
                        orderNumber = orderNumber,
                        name = name,
                        provider = provider,
                        apiKey = apiKey,
                        modelId = modelId,
                        fetchedModels = fetchedModels,
                        baseUrl = obj.optString("baseUrl", ""),
                        extraPrompt = obj.optString("extraPrompt", "")
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    private fun initDefaultModules() {
        val deletedIds = prefs.getString("deleted_module_ids", "")
            .orEmpty()
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toSet()
        val savedCustomJson = prefs.getString("custom_modules_json", null)
        val customList = if (!savedCustomJson.isNullOrBlank()) {
            parseModulesJson(savedCustomJson).filter { mod ->
                mod.id !in deletedIds &&
                    !mod.title.lowercase().startsWith("какие модули у меня") &&
                    !mod.title.lowercase().startsWith("какие карточки у меня")
            }
        } else {
            emptyList()
        }
        val modifiedSeedJson = prefs.getString("modified_seed_modules_json", null)
        val modifiedSeedsById = if (!modifiedSeedJson.isNullOrBlank()) {
            parseModulesJson(modifiedSeedJson).associateBy { it.id }
        } else {
            emptyMap()
        }
        val seedList = createSeedModules()
            .filter { it.id !in deletedIds }
            .map { modifiedSeedsById[it.id] ?: it }
        val categoryOverrides = loadCategoryOverrides()
        val lastOpenedMap = loadLastOpenedMap()
        val combinedRaw = applySavedCardProgress(customList + seedList).map { it.withSanitizedSchedules() }.map { mod ->
            val override = categoryOverrides[mod.id]
            val withCategory = if (!override.isNullOrBlank()) mod.copy(category = override) else mod
            val openedAt = lastOpenedMap[mod.id]
            if (openedAt != null) withCategory.copy(lastOpenedTimestamp = openedAt) else withCategory
        }
        val stabilizedRaw = stabilizeSeedTimestamps(combinedRaw, modifiedSeedsById.keys)
        val savedModuleOrder = loadModuleOrderIds()
        val combined = if (savedModuleOrder.isNotEmpty()) {
            val byId = stabilizedRaw.associateBy { it.id }
            val ordered = savedModuleOrder.mapNotNull { byId[it] }
            val remaining = stabilizedRaw.filter { it.id !in savedModuleOrder.toSet() }
            ordered + remaining
        } else {
            stabilizedRaw
        }
        _modules.value = combined
        syncFolderOrderWithModules(combined, _customFolders.value)
    }

    /**
     * Приводит SM-2-поля всех карточек модуля к допустимым значениям. Прогресс не сбрасывается,
     * нулевое расписание (старые данные) остаётся нулевым — «выдуманных» сроков повторения нет.
     */
    private fun StudyModule.withSanitizedSchedules(): StudyModule {
        val fixed = cards.map { SpacedRepetitionEngine.sanitize(it) }
        return if (fixed == cards) this else copy(cards = fixed)
    }

    private fun loadModuleOrderIds(): List<String> {
        val raw = prefs.getString("module_order_ids_json", null) ?: return emptyList()
        val result = mutableListOf<String>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val id = arr.optString(i).trim()
                if (id.isNotBlank()) result.add(id)
            }
        } catch (_: Exception) {}
        return result
    }

    private fun persistModuleOrderIds(modulesList: List<StudyModule>) {
        val arr = JSONArray()
        modulesList.forEach { arr.put(it.id) }
        prefs.edit().putString("module_order_ids_json", arr.toString()).apply()
    }

    private fun syncFolderOrderWithModules(modulesList: List<StudyModule>, customFoldersSet: Set<String>) {
        val currentOrder = _folderOrder.value
        val moduleCategories = modulesList.map { it.category.trim().ifBlank { "Общее" } }
        val allKnown = (currentOrder + moduleCategories + customFoldersSet)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
        if (allKnown != currentOrder) {
            persistFolderOrder(allKnown)
        }
    }

    private fun applySavedCardProgress(modulesList: List<StudyModule>): List<StudyModule> {
        val progressJsonStr = prefs.getString("card_progress_json", null) ?: return modulesList
        return try {
            val root = JSONObject(progressJsonStr)
            modulesList.map { mod ->
                val updatedCards = mod.cards.map { card ->
                    val key = "${mod.id}:${card.id}"
                    val cObj = root.optJSONObject(key)
                    if (cObj != null) {
                        val score = cObj.optInt("masteryScore", card.masteryScore).coerceIn(0, 2)
                        card.copy(
                            masteryScore = score,
                            isMastered = score >= 2 || cObj.optBoolean("isMastered", card.isMastered),
                            needsReview = cObj.optBoolean("needsReview", card.needsReview),
                            isStarred = cObj.optBoolean("isStarred", card.isStarred),
                            reviewCount = cObj.optInt("reviewCount", card.reviewCount),
                            lastStudiedTimestamp = cObj.optLong("lastStudiedTimestamp", card.lastStudiedTimestamp),
                            easeFactor = cObj.optDouble("easeFactor", card.easeFactor.toDouble()).toFloat(),
                            intervalDays = cObj.optInt("intervalDays", card.intervalDays),
                            repetitions = cObj.optInt("repetitions", card.repetitions),
                            lapses = cObj.optInt("lapses", card.lapses),
                            nextReviewTimestamp = cObj.optLong("nextReviewTimestamp", card.nextReviewTimestamp)
                        )
                    } else {
                        card
                    }
                }
                mod.copy(cards = updatedCards)
            }
        } catch (_: Exception) {
            modulesList
        }
    }

    private fun buildCardProgressJson(modulesList: List<StudyModule>): JSONObject {
        val root = JSONObject()
        modulesList.forEach { mod ->
            mod.cards.forEach { c ->
                if (c.masteryScore > 0 || c.isMastered || c.needsReview || c.isStarred || c.reviewCount > 0 || c.lastStudiedTimestamp > 0L || c.repetitions > 0 || c.lapses > 0 || c.nextReviewTimestamp > 0L || c.intervalDays > 0) {
                    val key = "${mod.id}:${c.id}"
                    root.put(
                        key,
                        JSONObject().apply {
                            put("masteryScore", c.masteryScore)
                            put("isMastered", c.isMastered)
                            put("needsReview", c.needsReview)
                            put("isStarred", c.isStarred)
                            put("reviewCount", c.reviewCount)
                            put("lastStudiedTimestamp", c.lastStudiedTimestamp)
                            put("easeFactor", c.easeFactor.toDouble())
                            put("intervalDays", c.intervalDays)
                            put("repetitions", c.repetitions)
                            put("lapses", c.lapses)
                            put("nextReviewTimestamp", c.nextReviewTimestamp)
                        }
                    )
                }
            }
        }
        return root
    }

    private fun persistCardProgress(modulesList: List<StudyModule>) {
        val root = buildCardProgressJson(modulesList)
        prefs.edit().putString("card_progress_json", root.toString()).apply()
    }

    private fun greetingMessage(id: String, text: String) = ChatMessage(
        id = id,
        text = text,
        isUser = false,
        timestamp = System.currentTimeMillis()
    )

    private fun initInitialChat() {
        _chatMessages.value = listOf(
            greetingMessage(
                "msg_0",
                "### Привет! Я твой ИИ-репетитор в **QuizApp**\n\n" +
                    "Я не только отвечаю на вопросы — я умею работать с твоей библиотекой:\n\n" +
                    "- покажу папки и модули, найду нужные карточки\n" +
                    "- создам модули из темы, текста, фото или файла\n" +
                    "- исправлю и дополню карточки сразу в нескольких модулях\n" +
                    "- наведу порядок: переименую, перенесу по папкам\n\n" +
                    "Все изменения можно отменить, а удаление я делаю только после твоего подтверждения."
            )
        )
    }

    fun addChatMessage(
        text: String,
        isUser: Boolean,
        attachments: List<ChatAttachment> = emptyList()
    ): ChatMessage {
        val msg = ChatMessage(
            id = UUID.randomUUID().toString(),
            text = text,
            isUser = isUser,
            timestamp = System.currentTimeMillis(),
            attachments = attachments
        )
        _chatMessages.update { it + msg }
        return msg
    }

    private fun updateChatMessage(id: String, transform: (ChatMessage) -> ChatMessage) {
        _chatMessages.update { list -> list.map { if (it.id == id) transform(it) else it } }
    }

    fun clearChatHistory() {
        stopAgent()
        undoJournals.clear()
        _chatMessages.value = listOf(
            greetingMessage(
                "msg_" + UUID.randomUUID().toString(),
                "### Диалог очищен 🔄\n\nЯ готов ответить на вопросы или поработать с твоей библиотекой карточек."
            )
        )
    }

    /** Запускает агента в фоне: работа продолжается, даже если пользователь ушёл с экрана чата. */
    fun sendToAgent(userText: String, attachments: List<ChatAttachment> = emptyList()) {
        if (!_agentRunning.compareAndSet(false, true)) return
        agentJob = agentScope.launch {
            try {
                askAiTutor(userText, attachments)
            } finally {
                _agentRunning.value = false
            }
        }
    }

    /**
     * Обрезает историю чата до [keepCount] первых сообщений. Если в удаляемой части есть ответ агента
     * с изменениями библиотеки (доступен откат), эти изменения откатываются, чтобы повторный запуск
     * не продублировал уже созданные модули и карточки.
     */
    private fun truncateChatTo(keepCount: Int) {
        val current = _chatMessages.value
        if (keepCount >= current.size) return
        current.drop(keepCount).forEach { removed ->
            undoJournals.remove(removed.id)?.undoAll()
        }
        _chatMessages.value = current.take(keepCount)
    }

    /**
     * Генерирует новый ответ на последний запрос пользователя: последний ответ ИИ заменяется новым.
     * Работает только для последнего ответа (иначе пришлось бы стирать более новые реплики).
     */
    fun regenerateLastReply() {
        if (_agentRunning.value) return
        val list = _chatMessages.value
        val aiIdx = list.lastIndex
        if (aiIdx < 1) return
        val ai = list[aiIdx]
        val user = list[aiIdx - 1]
        if (ai.isUser || ai.isGenerating || ai.id.startsWith("msg_") || !user.isUser) return
        truncateChatTo(aiIdx - 1)
        sendToAgent(user.text, user.attachments)
    }

    /**
     * Меняет сообщение пользователя: оно и всё, что после него, удаляются из диалога,
     * после чего исправленный запрос отправляется заново.
     */
    fun editUserMessage(messageId: String, newText: String, newAttachments: List<ChatAttachment>) {
        if (_agentRunning.value) return
        val idx = _chatMessages.value.indexOfFirst { it.id == messageId }
        if (idx < 0 || !_chatMessages.value[idx].isUser) return
        if (newText.isBlank() && newAttachments.isEmpty()) return
        truncateChatTo(idx)
        sendToAgent(newText, newAttachments)
    }

    /** Останавливает агента. Уже сделанные изменения остаются и могут быть отменены кнопкой «Отменить». */
    fun stopAgent() {
        agentJob?.cancel()
        pendingApprovals.values.forEach { it.complete(false) }
        pendingApprovals.clear()
    }

    fun resolveAgentApproval(approvalId: String, approved: Boolean) {
        pendingApprovals.remove(approvalId)?.complete(approved)
    }

    /** Откатывает все изменения библиотеки, сделанные агентом в сообщении [messageId] (только последний запуск). */
    fun undoAgentChanges(messageId: String) {
        val journal = undoJournals.remove(messageId) ?: return
        journal.undoAll()
        updateChatMessage(messageId) { it.copy(canUndo = false, isUndone = true) }
    }

    private inner class RepoLibrary : AgentLibrary {
        override fun modules(): List<StudyModule> = _modules.value

        override fun folders(): List<String> = getOrderedLibraryFolders()

        override fun applyBatch(upserts: List<StudyModule>, deleteIds: Set<String>, undeleteIds: Set<String>) {
            applyLibraryBatch(upserts, deleteIds, undeleteIds)
        }

        override fun createFolder(name: String) {
            this@QuizRepository.createFolder(name)
        }

        override fun renameFolder(oldName: String, newName: String) {
            this@QuizRepository.renameFolder(oldName, newName)
        }
    }

    /**
     * Атомарно применяет пакет изменений библиотеки одним проходом сохранения
     * (в отличие от серии вызовов [saveModule], которые пишут всё на каждый модуль).
     */
    internal fun applyLibraryBatch(
        upserts: List<StudyModule>,
        deleteIds: Set<String>,
        undeleteIds: Set<String> = emptySet()
    ) {
        if (upserts.isEmpty() && deleteIds.isEmpty() && undeleteIds.isEmpty()) return

        if (deleteIds.isNotEmpty() || undeleteIds.isNotEmpty()) {
            val deleted = prefs.getString("deleted_module_ids", "")
                .orEmpty()
                .split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toMutableSet()
            deleted.removeAll(undeleteIds)
            deleted.addAll(deleteIds)
            prefs.edit().putString("deleted_module_ids", deleted.joinToString(",")).apply()
        }

        val overrides = loadCategoryOverrides().toMutableMap()
        deleteIds.forEach { overrides.remove(it) }
        val remaining = _modules.value.filter { it.id !in deleteIds }
        val existingIds = remaining.map { it.id }.toSet()

        val replacements = HashMap<String, StudyModule>()
        val created = mutableListOf<StudyModule>()
        val existingById = remaining.associateBy { it.id }
        val batchNow = System.currentTimeMillis()
        for (m in upserts) {
            val category = m.category.trim().ifBlank { "Общее" }
            val normalized = m.copy(category = category)
                .withModifiedStamp(existingById[m.id], batchNow)
            overrides[normalized.id] = category
            if (normalized.id in existingIds) replacements[normalized.id] = normalized else created.add(normalized)
        }
        val current = created + remaining.map { replacements[it.id] ?: it }

        _modules.value = current
        persistCategoryOverrides(overrides)
        if (deleteIds.isNotEmpty()) {
            persistLastOpenedMap(loadLastOpenedMap().filterKeys { it !in deleteIds })
        }
        persistCustomModules(current.filter { !it.id.startsWith("seed_") })
        persistModifiedSeedModules(current.filter { it.id.startsWith("seed_") })
        persistCardProgress(current)
        persistModuleOrderIds(current)
        syncFolderOrderWithModules(current, _customFolders.value)
    }

    /** Прошлые реплики диалога в формате агента (только текст + краткий журнал действий). */
    private fun imageAttachments(attachments: List<ChatAttachment>): List<ChatAttachment> =
        attachments.filter { it.type == ChatAttachmentType.IMAGE && !it.base64Data.isNullOrBlank() }

    /** Выдаёт фото из вложений ссылки photo_N, по которым агент сможет привязать их к карточкам. */
    private fun registerImages(bank: AgentImageBank, attachments: List<ChatAttachment>) {
        imageAttachments(attachments).forEach { bank.registerUserImage(it.id, it.name, it.base64Data.orEmpty()) }
    }

    /** Добавляет к тексту сообщения пометку со ссылками на прикреплённые фото. */
    private fun withImageRefs(text: String, bank: AgentImageBank, attachments: List<ChatAttachment>): String {
        val refs = imageAttachments(attachments).mapNotNull { att -> bank.refFor(att.id)?.let { it to att.name } }
        if (refs.isEmpty()) return text
        val list = refs.joinToString(", ") { "${it.first} («${it.second}»)" }
        return text + "\n\n[Пометка приложения: фото в этом сообщении — $list. Ссылку photo_N можно указать в image_ref карточки, " +
            "но ТОЛЬКО если пользователь просит добавить эти фото/картинки на карточки. " +
            "Если фото — лишь источник материала (конспект, страница учебника, скан), создавай обычные карточки без картинок.]"
    }

    private fun buildAgentHistory(bank: AgentImageBank): List<AgentMessage> {
        val valid = _chatMessages.value
            .filter {
                !it.isGenerating &&
                    !it.id.startsWith("msg_") &&
                    (it.text.isNotBlank() || it.attachments.isNotEmpty()) &&
                    !it.text.startsWith("⚠️")
            }
            .takeLast(20)
        val mediaFromIndex = (valid.size - 2).coerceAtLeast(0)
        val result = ArrayList<AgentMessage>()
        valid.forEachIndexed { idx, m ->
            if (m.isUser) {
                registerImages(bank, m.attachments)
                result.add(
                    AgentMessage.user(
                        withImageRefs(m.text, bank, m.attachments),
                        m.attachments,
                        includeMedia = idx >= mediaFromIndex,
                        isHistorical = true
                    )
                )
            } else {
                result.add(AgentMessage.assistant(assistantHistoryText(m)))
            }
        }
        // Диалог для Gemini и Anthropic должен начинаться с реплики пользователя.
        return result.dropWhile { it.role != AgentRole.USER }
    }

    private fun assistantHistoryText(m: ChatMessage): String {
        val actions = m.steps
            .filter { it.tool != "note" && it.status == AgentStepStatus.DONE && !it.detail.isNullOrBlank() }
            .take(8)
        if (actions.isEmpty()) return m.text
        val log = actions.joinToString("; ") { "${it.title}: ${it.detail}" }
        return m.text + "\n\n[Действия агента в этом ответе: $log]"
    }

    /** Буфер стриминга: накапливает текст и решает, когда пора обновить UI (не чаще раза в [STREAM_UI_INTERVAL_MS]). */
    private class StreamBuffer {
        private val sb = StringBuilder()
        private var lastPublishedAt = 0L

        /** Возвращает текст для публикации в UI или null, если рано (первая порция публикуется сразу). */
        @Synchronized
        fun append(delta: String): String? {
            sb.append(delta)
            val now = System.currentTimeMillis()
            if (now - lastPublishedAt < STREAM_UI_INTERVAL_MS) return null
            lastPublishedAt = now
            return sb.toString()
        }

        @Synchronized
        fun snapshot(): String = sb.toString()

        @Synchronized
        fun clear() {
            sb.setLength(0)
            lastPublishedAt = 0L
        }
    }

    private fun finishRunMessage(msgId: String, text: String, journal: AgentJournal? = null) {
        val existingIds = _modules.value.map { it.id }.toSet()
        val touched = journal?.touched.orEmpty().filter { it.id in existingIds }
        val canUndo = journal?.hasChanges == true
        if (canUndo && journal != null) undoJournals[msgId] = journal
        updateChatMessage(msgId) { m ->
            m.copy(
                text = text,
                isGenerating = false,
                approval = null,
                retryAttempt = 0,
                steps = m.steps.map { s ->
                    if (s.status == AgentStepStatus.RUNNING || s.status == AgentStepStatus.AWAITING_APPROVAL) {
                        s.copy(status = AgentStepStatus.ERROR, detail = "Прервано")
                    } else s
                },
                touchedModules = touched,
                canUndo = canUndo
            )
        }
    }

    private fun fallbackSummary(msgId: String): String {
        val steps = _chatMessages.value.firstOrNull { it.id == msgId }?.steps.orEmpty()
            .filter { it.tool != "note" && it.status == AgentStepStatus.DONE }
        if (steps.isEmpty()) {
            return "⚠️ Модель вернула пустой ответ. Попробуйте переформулировать запрос."
        }
        return "Готово.\n\n" + steps.joinToString("\n") { s ->
            if (s.detail.isNullOrBlank()) "- ${s.title}" else "- ${s.title}: ${s.detail}"
        }
    }

    /**
     * Один запрос пользователя к агенту: цикл «модель → инструменты → модель → …» до финального ответа.
     * Подвешивается на время работы (и на ожидание подтверждений), поэтому в тестах его можно просто await-ить.
     */
    suspend fun askAiTutor(userText: String, attachments: List<ChatAttachment> = emptyList()) {
        val text = userText.trim()
        val profile = _activeProfile.value
        val runMsgId = "agent_" + UUID.randomUUID().toString()

        val override = agentLlmOverride
        val imageGenerator: (suspend (String) -> Result<ByteArray>)? = imageGeneratorOverride ?: run {
            if (override == null && aiClient.supportsImageGeneration(profile.provider)) {
                val gen: suspend (String) -> Result<ByteArray> = { prompt ->
                    clientFor(profile.baseUrl).generateImage(profile.provider, profile.requestKey, prompt)
                }
                gen
            } else {
                null
            }
        }
        val imageBank = AgentImageBank(
            saveBytes = { bytes -> imageStore.saveBytes(bytes) },
            generator = imageGenerator,
            userTexts = { _chatMessages.value.filter { it.isUser }.takeLast(6).map { it.text } }
        )
        val history = buildAgentHistory(imageBank)

        // Откат доступен только для последнего запуска — иначе откат старых правок затёр бы новые.
        undoJournals.clear()
        _chatMessages.update { list -> list.map { if (it.canUndo) it.copy(canUndo = false) else it } }

        addChatMessage(text, isUser = true, attachments = attachments)
        _chatMessages.update { it + ChatMessage(id = runMsgId, text = "", isUser = false, isGenerating = true) }

        if (override == null) {
            if (profile.requestKey.isEmpty()) {
                finishRunMessage(
                    runMsgId,
                    "⚠️ **API-ключ не указан** для ${profile.provider.displayName}.\n\n" +
                        "Чтобы общаться с живой нейросетью и работать с файлами/фото, откройте **Настройки** (значок шестерёнки вверху) → " +
                        "выберите профиль → укажите ваш рабочий API-ключ."
                )
                return
            }
            val hasVisual = attachments.any {
                it.type == ChatAttachmentType.IMAGE || it.pdfPageImagesBase64.isNotEmpty()
            }
            if (profile.provider == AiProvider.DEEPSEEK && hasVisual) {
                finishRunMessage(
                    runMsgId,
                    "⚠️ **Модель ${profile.provider.displayName} не поддерживает анализ изображений и сканов PDF напрямую.**\n\n" +
                        "Переключитесь в шапке чата (круг с номером профиля) на профиль **Google Gemini**, **OpenAI** или **Anthropic**, " +
                        "либо прикрепите текстовый/DOCX/CSV-файл."
                )
                return
            }
        }

        val modelId = profile.modelId.ifBlank { profile.provider.defaultModel }
        val llm: AgentLlm = override ?: HttpAgentLlm(profile.provider, profile.requestKey, modelId, aiClient, profile.baseUrl)
        val agent = TutorAgent(llm, AgentToolbox(RepoLibrary(), imageBank))
        val journal = AgentJournal()

        // Живой текст ответа (стриминг): копим порции и публикуем в UI не чаще раза в ~60 мс,
        // чтобы чат не перерисовывался и не перепарсил Markdown на каждый токен.
        val streamBuffer = StreamBuffer()

        val listener = object : AgentListener {
            override fun onTextDelta(delta: String) {
                val snapshot = streamBuffer.append(delta) ?: return
                updateChatMessage(runMsgId) { it.copy(text = snapshot) }
            }

            override fun onNote(text: String) {
                // Ход закончился вызовами инструментов: набранный «вживую» текст переезжает в ленту действий.
                streamBuffer.clear()
                val note = AgentStep(
                    id = "note_" + UUID.randomUUID().toString(),
                    tool = "note",
                    title = text.take(400),
                    status = AgentStepStatus.DONE
                )
                updateChatMessage(runMsgId) { it.copy(text = "", steps = it.steps + note) }
            }

            override fun onRetry(attempt: Int) {
                // Повтор после сбоя: начатый ответ отбрасываем, он придёт заново.
                if (attempt >= 2) streamBuffer.clear()
                updateChatMessage(runMsgId) {
                    it.copy(retryAttempt = attempt, text = if (attempt >= 2) "" else it.text)
                }
            }

            override fun onStepStart(step: AgentStep) {
                updateChatMessage(runMsgId) { it.copy(steps = it.steps + step) }
            }

            override fun onStepUpdate(stepId: String, status: AgentStepStatus, detail: String?) {
                updateChatMessage(runMsgId) { m ->
                    m.copy(steps = m.steps.map { s -> if (s.id == stepId) s.copy(status = status, detail = detail) else s })
                }
            }

            override suspend fun confirm(stepId: String, request: AgentApprovalRequest): Boolean {
                val approvalId = "approval_" + UUID.randomUUID().toString()
                val deferred = CompletableDeferred<Boolean>()
                pendingApprovals[approvalId] = deferred
                updateChatMessage(runMsgId) {
                    it.copy(approval = AgentApproval(approvalId, request.title, request.details))
                }
                try {
                    return deferred.await()
                } finally {
                    pendingApprovals.remove(approvalId)
                    updateChatMessage(runMsgId) { it.copy(approval = null) }
                }
            }
        }

        val systemPrompt = AgentPrompt.build(
            _activeLanguage.value,
            _modules.value,
            getOrderedLibraryFolders(),
            canGenerateImages = imageBank.canGenerate
        )
        val effectiveText = when {
            text.isNotBlank() -> text
            attachments.isNotEmpty() ->
                "Проанализируй прикреплённые материалы. Кратко скажи, что в них, и предложи, что можно сделать (например, создать карточки)."
            else -> "Привет!"
        }
        registerImages(imageBank, attachments)

        try {
            val result = agent.run(
                systemPrompt = if (profile.extraPrompt.isBlank()) systemPrompt
                    else "$systemPrompt\n\nДополнительные указания пользователя:\n${profile.extraPrompt}",
                history = history,
                userMessage = AgentMessage.user(withImageRefs(effectiveText, imageBank, attachments), attachments),
                listener = listener,
                journal = journal
            )
            var finalText = result.finalText.ifBlank { fallbackSummary(runMsgId) }
            if (result.hitStepLimit) {
                finalText += "\n\n_Достигнут лимит шагов — задача могла быть выполнена не полностью. Напишите «продолжай», чтобы довести её до конца._"
            }
            finishRunMessage(runMsgId, finalText, journal)
        } catch (e: CancellationException) {
            // Уже показанную часть ответа не выбрасываем — пользователь успел её прочитать.
            val partial = streamBuffer.snapshot().trim()
            finishRunMessage(
                runMsgId,
                if (partial.isBlank()) "⏹ Остановлено." else "$partial\n\n⏹ Остановлено.",
                journal
            )
            throw e
        } catch (e: AgentLlmException) {
            finishRunMessage(
                runMsgId,
                "⚠️ **Ошибка подключения к ИИ (${profile.provider.displayName})**\n\n${e.userMessage}\n\n" +
                    "• Модель: `$modelId`\n" +
                    (if (e.httpCode != null) "• Код ответа: `HTTP ${e.httpCode}`\n" else "") +
                    (if (e.attempts > 1) "• Попыток: ${e.attempts} (сервер ИИ так и не ответил)\n" else "") +
                    "\n" + AiRetryPolicy.failureHint(e.httpCode, profile.provider.displayName, forAgent = true),
                journal
            )
        } catch (e: Exception) {
            finishRunMessage(
                runMsgId,
                "⚠️ **Ошибка агента**\n\n${e.localizedMessage ?: e.javaClass.simpleName}",
                journal
            )
        }
    }

    suspend fun generateFlashcardsForTopic(
        topic: String,
        attachments: List<ChatAttachment> = emptyList(),
        defaultCount: Int = AiClient.DEFAULT_FLASHCARD_COUNT
    ): List<Flashcard> {
        val profile = _activeProfile.value
        val moduleId = UUID.randomUUID().toString()

        if (attachments.isNotEmpty()) {
            val cleanTopic = topic.trim()
            val hasSpecifiedCount = if (cleanTopic.isNotBlank()) aiClient.hasUserSpecifiedCardCount(cleanTopic) else false
            val targetCount = if (cleanTopic.isNotBlank()) aiClient.extractRequestedCardCount(cleanTopic, defaultCount) else defaultCount

            if (profile.requestKey.isNotEmpty()) {
                val prompt = buildString {
                    append("Проанализируй прикреплённые материалы (файл/изображение)")
                    if (cleanTopic.isNotBlank()) {
                        append(" и указания пользователя: «$cleanTopic»")
                    }
                    append(".\n")
                    if (hasSpecifiedCount) {
                        append("Создай РОВНО ${targetCount.coerceAtMost(120)} учебных карточек по самым важным терминам, фактам и определениям.\n")
                    } else {
                        append("Создай от 10 до 16 качественных учебных карточек по ключевым терминам, понятиям и определениям из материала.\n")
                    }
                    append("Верни результат СТРОГО в виде JSON-массива объектов с ключами \"term\" и \"definition\":\n")
                    append("[{\"term\": \"Понятие\", \"definition\": \"Точное определение\"}]")
                }
                val rawResponse = clientFor(profile.baseUrl).generateChatResponse(
                    provider = profile.provider,
                    apiKey = profile.requestKey,
                    model = profile.modelId,
                    prompt = prompt,
                    attachments = attachments,
                    systemInstruction = "Ты — генератор учебных карточек в QuizApp. Извлекай термины и определения из прикреплённых файлов и фото. Возвращай только валидный JSON-массив объектов {\"term\": \"...\", \"definition\": \"...\"}."
                )
                if (!rawResponse.startsWith("⚠️")) {
                    val parsedFromAi = aiClient.parseFlashcardsFromJsonOrText(rawResponse, moduleId)
                    if (parsedFromAi.isNotEmpty()) {
                        return parsedFromAi
                    }
                }
            }

            // Local/direct extraction from attached text documents (CSV, TSV, JSON, TXT, DOCX, MD)
            val extractedCards = mutableListOf<Flashcard>()
            for (att in attachments) {
                val docText = att.extractedText?.trim().orEmpty()
                if (docText.isNotBlank()) {
                    val fromJsonOrPairs = aiClient.parseFlashcardsFromJsonOrText(docText, moduleId)
                    if (fromJsonOrPairs.isNotEmpty()) {
                        extractedCards.addAll(fromJsonOrPairs)
                        continue
                    }
                    val fromCsvOrText = importModuleFromTextOrCsv(docText).cards.map { it.copy(moduleId = moduleId) }
                    if (fromCsvOrText.isNotEmpty()) {
                        extractedCards.addAll(fromCsvOrText)
                        continue
                    }
                    val paragraphs = docText.lines()
                        .map { it.trim() }
                        .filter { it.length >= 12 && !it.startsWith("[PDF-") }
                    for ((idx, line) in paragraphs.take(targetCount.coerceAtLeast(12)).withIndex()) {
                        val words = line.split(Regex("\\s+")).filter { it.isNotBlank() }
                        if (words.size >= 3) {
                            val termPart = words.take(minOf(3, words.size / 2)).joinToString(" ").trim(',', '.', ':', ';', '-', '—')
                            val defPart = line
                            if (termPart.isNotBlank()) {
                                extractedCards.add(
                                    Flashcard(
                                        id = UUID.randomUUID().toString(),
                                        moduleId = moduleId,
                                        term = termPart,
                                        definition = defPart
                                    )
                                )
                            }
                        } else {
                            extractedCards.add(
                                Flashcard(
                                    id = UUID.randomUUID().toString(),
                                    moduleId = moduleId,
                                    term = "${att.name.substringBeforeLast(".")} — Пункт ${idx + 1}",
                                    definition = line
                                )
                            )
                        }
                    }
                } else if (att.type == ChatAttachmentType.IMAGE && !att.base64Data.isNullOrBlank()) {
                    val imgCards = generateCardsFromImage(att.base64Data, att.mimeType, moduleId)
                    extractedCards.addAll(imgCards)
                }
            }
            if (extractedCards.isNotEmpty()) {
                return if (hasSpecifiedCount && extractedCards.size > targetCount) {
                    extractedCards.take(targetCount)
                } else {
                    extractedCards
                }
            }

            val fallbackTopic = cleanTopic.ifBlank {
                attachments.firstOrNull()?.name?.substringBeforeLast(".")?.ifBlank { "Материал из файла" } ?: "Материал из файла"
            }
            return clientFor(profile.baseUrl).generateFlashcards(
                provider = profile.provider,
                apiKey = profile.requestKey,
                model = profile.modelId,
                topic = fallbackTopic,
                moduleId = moduleId,
                defaultCount = defaultCount
            )
        }

        return clientFor(profile.baseUrl).generateFlashcards(
            provider = profile.provider,
            apiKey = profile.requestKey,
            model = profile.modelId,
            topic = topic,
            moduleId = moduleId,
            defaultCount = defaultCount
        )
    }

    suspend fun generateCardsFromImage(
        imageBase64: String,
        mimeType: String = "image/jpeg",
        moduleId: String = UUID.randomUUID().toString()
    ): List<Flashcard> {
        val profile = _activeProfile.value
        return clientFor(profile.baseUrl).generateFlashcardsFromImage(
            provider = profile.provider,
            apiKey = profile.requestKey,
            model = profile.modelId,
            imageBase64 = imageBase64,
            mimeType = mimeType,
            moduleId = moduleId
        )
    }

    fun saveModule(module: StudyModule) {
        val cleanCategory = module.category.trim().ifBlank { "Общее" }
        val current = _modules.value.toMutableList()
        val index = current.indexOfFirst { it.id == module.id }
        val normalizedModule = module
            .copy(category = cleanCategory)
            .withModifiedStamp(current.getOrNull(index), System.currentTimeMillis())
        if (index >= 0) {
            current[index] = normalizedModule
        } else {
            current.add(0, normalizedModule)
        }
        _modules.value = current
        val overrides = loadCategoryOverrides().toMutableMap()
        overrides[normalizedModule.id] = cleanCategory
        persistCategoryOverrides(overrides)
        persistCustomModules(current.filter { !it.id.startsWith("seed_") })
        persistModifiedSeedModules(current.filter { it.id.startsWith("seed_") })
        persistCardProgress(current)
        persistModuleOrderIds(current)
        syncFolderOrderWithModules(current, _customFolders.value)
    }

    fun addCardToModule(
        moduleId: String,
        term: String,
        definition: String,
        exampleSentence: String? = null,
        image: CardImageUpdate? = null
    ) {
        val cleanTerm = term.trim()
        val cleanDef = definition.trim()
        val mod = _modules.value.find { it.id == moduleId } ?: return
        val imagePath = image?.path?.takeIf { CardImageStore.isValidPath(it) }
        val newCard = Flashcard(
            id = UUID.randomUUID().toString(),
            moduleId = moduleId,
            term = cleanTerm,
            definition = cleanDef,
            exampleSentence = exampleSentence?.trim()?.ifBlank { null },
            imagePath = imagePath,
            imageOnBack = imagePath != null && image?.onBack == true
        )
        // Текст можно не вписывать только на той стороне, где стоит картинка.
        if (!newCard.isFilled) return
        saveModule(mod.copy(cards = mod.cards + newCard))
    }

    /** Копирует в модуль содержимое карточек без прогресса изучения. null — модуля уже нет. */
    fun importCardsInto(moduleId: String, cards: List<Flashcard>): CardMerge? {
        val mod = _modules.value.find { it.id == moduleId } ?: return null
        val incoming = cards.filter { it.isFilled }.map {
            Flashcard(
                id = UUID.randomUUID().toString(),
                moduleId = moduleId,
                term = it.term,
                definition = it.definition,
                diagramType = it.diagramType,
                exampleSentence = it.exampleSentence,
                imagePath = it.imagePath,
                imageOnBack = it.imageOnBack
            )
        }
        val merge = mergeCards(mod.cards, incoming) { card -> imageStore.readBytes(card.imagePath)?.contentHashCode() }
        if (merge.added > 0 || merge.photosAttached > 0) saveModule(mod.copy(cards = merge.cards))
        return merge
    }

    fun updateCardInModule(
        moduleId: String,
        cardId: String,
        term: String,
        definition: String,
        exampleSentence: String? = null,
        /** null — картинку не менять; иначе установить (path == null — убрать картинку). */
        image: CardImageUpdate? = null
    ) {
        val cleanTerm = term.trim()
        val cleanDef = definition.trim()
        val mod = _modules.value.find { it.id == moduleId } ?: return
        var rejected = false
        val updatedCards = mod.cards.map { c ->
            if (c.id == cardId) {
                val withText = c.copy(
                    term = cleanTerm,
                    definition = cleanDef,
                    exampleSentence = exampleSentence?.trim()?.ifBlank { null }
                )
                val result = if (image == null) {
                    withText
                } else {
                    val path = image.path?.takeIf { CardImageStore.isValidPath(it) }
                    withText.copy(imagePath = path, imageOnBack = path != null && image.onBack)
                }
                // Текст можно не вписывать только на той стороне, где стоит картинка.
                if (result.isFilled) result else { rejected = true; c }
            } else c
        }
        if (rejected) return
        saveModule(mod.copy(cards = updatedCards))
    }

    fun deleteCardFromModule(moduleId: String, cardId: String) {
        val mod = _modules.value.find { it.id == moduleId } ?: return
        val updatedCards = mod.cards.filter { it.id != cardId }
        saveModule(mod.copy(cards = updatedCards))
    }

    fun updateModuleMetadata(moduleId: String, title: String, description: String, category: String) {
        val mod = _modules.value.find { it.id == moduleId } ?: return
        val cleanTitle = title.trim().ifBlank { mod.title }
        val cleanCategory = category.trim().ifBlank { mod.category }
        saveModule(
            mod.copy(
                title = cleanTitle,
                description = description.trim(),
                category = cleanCategory
            )
        )
    }

    private fun getModifiedSeedModules(seedModules: List<StudyModule>): List<StudyModule> {
        val defaults = createSeedModules().associateBy { it.id }
        return seedModules.filter { mod ->
            val orig = defaults[mod.id]
            orig == null || orig.cards != mod.cards || orig.title != mod.title || orig.description != mod.description || orig.category != mod.category
        }
    }

    private fun persistModifiedSeedModules(seedModules: List<StudyModule>) {
        val modified = getModifiedSeedModules(seedModules)
        prefs.edit().putString("modified_seed_modules_json", serializeModulesToJsonString(modified)).apply()
    }

    fun updateCardMastery(
        moduleId: String,
        cardId: String,
        isKnown: Boolean,
        grade: com.example.quizapp.data.model.AnkiGrade = if (isKnown) com.example.quizapp.data.model.AnkiGrade.GOOD else com.example.quizapp.data.model.AnkiGrade.AGAIN
    ) {
        updateCardReview(moduleId, cardId, grade)
    }

    /**
     * Применяет оценку [grade] к конкретной карточке по алгоритму SM-2: пересчитывает Ease Factor,
     * интервал, повторения, lapses и дату следующего повторения, сразу сохраняет прогресс.
     *
     * [baseline] — состояние карточки ДО первого ответа на этот вопрос. Если оно передано, оценка
     * считается от него, а не от текущего состояния: так пользователь может уточнить оценку после
     * ответа (Трудно/Хорошо/Легко) или исправить «ошибку» на «верно», и расписание не накопит
     * лишних шагов. Такая переоценка не увеличивает счётчик «изучено сегодня».
     *
     * [scheduleReview] = false — режим «Хорошо подготовиться к экзамену»: обновляется только прогресс
     * изучения, а расписание повторений (и флаг needsReview) карточки не меняется, поэтому она не
     * попадает в «Требуют повторения».
     *
     * Меняются только поля прогресса; текст, картинка и пр. остаются как есть.
     * @return true, если карточка найдена и обновлена.
     */
    fun updateCardReview(
        moduleId: String,
        cardId: String,
        grade: AnkiGrade,
        baseline: Flashcard? = null,
        nowMs: Long = System.currentTimeMillis(),
        scheduleReview: Boolean = true
    ): Boolean {
        val current = _modules.value.toMutableList()
        val mIdx = current.indexOfFirst { it.id == moduleId }
        if (mIdx < 0) return false
        val mod = current[mIdx]
        if (mod.cards.none { it.id == cardId }) return false
        val updatedCards = mod.cards.map { card ->
            if (card.id == cardId && !scheduleReview) {
                val reviewed = SpacedRepetitionEngine.applyExamPrepReview(baseline ?: card, grade, nowMs)
                card.copy(
                    masteryScore = reviewed.masteryScore,
                    isMastered = reviewed.isMastered,
                    reviewCount = reviewed.reviewCount,
                    lastStudiedTimestamp = reviewed.lastStudiedTimestamp
                )
            } else if (card.id == cardId) {
                val reviewed = SpacedRepetitionEngine.applyAnkiReview(baseline ?: card, grade, nowMs)
                card.copy(
                    masteryScore = reviewed.masteryScore,
                    isMastered = reviewed.isMastered,
                    needsReview = reviewed.needsReview,
                    reviewCount = reviewed.reviewCount,
                    lastStudiedTimestamp = reviewed.lastStudiedTimestamp,
                    easeFactor = reviewed.easeFactor,
                    intervalDays = reviewed.intervalDays,
                    repetitions = reviewed.repetitions,
                    lapses = reviewed.lapses,
                    nextReviewTimestamp = reviewed.nextReviewTimestamp
                )
            } else {
                card
            }
        }
        current[mIdx] = mod.copy(cards = updatedCards)
        _modules.value = current
        persistCardProgress(current)
        persistCustomModules(current.filter { !it.id.startsWith("seed_") })
        persistModifiedSeedModules(current.filter { it.id.startsWith("seed_") })

        // Recalculate total mastered cards across all modules and increment todayStudied
        val totalMasteredAcrossAll = current.sumOf { m -> m.cards.count { it.status == CardMasteryStatus.MASTERED } }
        val currentStats = _userStats.value
        val updatedStats = currentStats.copy(
            todayStudied = if (baseline == null) currentStats.todayStudied + 1 else currentStats.todayStudied,
            totalCardsLearned = totalMasteredAcrossAll
        )
        _userStats.value = updatedStats
        persistUserStats(updatedStats)
        return true
    }

    fun resetModuleProgress(moduleId: String): Boolean {
        val current = _modules.value.toMutableList()
        val mIdx = current.indexOfFirst { it.id == moduleId }
        if (mIdx < 0) return false
        val mod = current[mIdx]
        current[mIdx] = mod.copy(
            cards = mod.cards.map { card ->
                card.copy(
                    masteryScore = 0,
                    isMastered = false,
                    reviewCount = 0,
                    needsReview = false,
                    lastStudiedTimestamp = 0L,
                    easeFactor = 2.5f,
                    intervalDays = 0,
                    repetitions = 0,
                    lapses = 0,
                    nextReviewTimestamp = 0L
                )
            }
        )
        _modules.value = current
        persistCardProgress(current)
        persistCustomModules(current.filter { !it.id.startsWith("seed_") })
        persistModifiedSeedModules(current.filter { it.id.startsWith("seed_") })
        val updatedStats = _userStats.value.copy(
            totalCardsLearned = current.sumOf { m -> m.cards.count { it.status == CardMasteryStatus.MASTERED } }
        )
        _userStats.value = updatedStats
        persistUserStats(updatedStats)
        return true
    }

    fun toggleCardStarred(moduleId: String, cardId: String) {
        val current = _modules.value.toMutableList()
        val mIdx = current.indexOfFirst { it.id == moduleId }
        if (mIdx >= 0) {
            val mod = current[mIdx]
            val updatedCards = mod.cards.map { card ->
                if (card.id == cardId) card.copy(isStarred = !card.isStarred) else card
            }
            current[mIdx] = mod.copy(cards = updatedCards)
            _modules.value = current
            persistCardProgress(current)
            persistCustomModules(current.filter { !it.id.startsWith("seed_") })
            persistModifiedSeedModules(current.filter { it.id.startsWith("seed_") })
        }
    }

    fun deleteModule(moduleId: String) {
        val current = _modules.value.filter { it.id != moduleId }
        _modules.value = current
        val existingDeleted = prefs.getString("deleted_module_ids", "")
            .orEmpty()
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toMutableSet()
        existingDeleted.add(moduleId)
        val overrides = loadCategoryOverrides().toMutableMap()
        overrides.remove(moduleId)
        persistCategoryOverrides(overrides)
        persistLastOpenedMap(loadLastOpenedMap().filterKeys { it != moduleId })
        prefs.edit().putString("deleted_module_ids", existingDeleted.joinToString(",")).apply()
        persistCardProgress(current)
        persistCustomModules(current.filter { !it.id.startsWith("seed_") })
        persistModifiedSeedModules(current.filter { it.id.startsWith("seed_") })
        persistModuleOrderIds(current)
    }

    /**
     * Обновляет [StudyModule.lastModifiedTimestamp], только если содержимое модуля действительно
     * отличается от прежнего (или модуль новый). Холостое сохранение дату не трогает.
     */
    private fun StudyModule.withModifiedStamp(previous: StudyModule?, now: Long): StudyModule {
        if (previous == null) return copy(lastModifiedTimestamp = now)
        val changed = previous.title != title ||
            previous.description != description ||
            previous.cards != cards
        return copy(lastModifiedTimestamp = if (changed) now else previous.lastModifiedTimestamp)
    }

    private fun loadCreatedMap(): Map<String, Long> {
        val json = prefs.getString("module_created_json", null) ?: return emptyMap()
        val result = mutableMapOf<String, Long>()
        try {
            val obj = JSONObject(json)
            obj.keys().forEach { key ->
                val ts = obj.optLong(key, 0L)
                if (ts > 0L) result[key] = ts
            }
        } catch (_: Exception) {}
        return result
    }

    private fun persistCreatedMap(map: Map<String, Long>) {
        val obj = JSONObject()
        map.forEach { (id, ts) -> obj.put(id, ts) }
        prefs.edit().putString("module_created_json", obj.toString()).apply()
    }

    /**
     * Встроенные (seed) модули пересоздаются при каждом запуске с «текущим» временем, из-за чего
     * сортировка по дате была бы бессмысленной. Фиксируем для них дату первого запуска и храним её.
     */
    private fun stabilizeSeedTimestamps(
        list: List<StudyModule>,
        modifiedSeedIds: Set<String>
    ): List<StudyModule> {
        val createdMap = loadCreatedMap().toMutableMap()
        var changed = false
        val base = System.currentTimeMillis()
        var newSeedIndex = 0L
        val result = list.map { mod ->
            if (!mod.id.startsWith("seed_")) return@map mod
            val created = createdMap[mod.id] ?: (base + newSeedIndex++).also {
                createdMap[mod.id] = it
                changed = true
            }
            val modified = if (mod.id in modifiedSeedIds) {
                maxOf(mod.lastModifiedTimestamp, created)
            } else {
                created
            }
            mod.copy(createdTimestamp = created, lastModifiedTimestamp = modified)
        }
        if (changed) persistCreatedMap(createdMap)
        return result
    }

    private fun loadLastOpenedMap(): Map<String, Long> {
        val json = prefs.getString("module_last_opened_json", null) ?: return emptyMap()
        val result = mutableMapOf<String, Long>()
        try {
            val obj = JSONObject(json)
            obj.keys().forEach { key ->
                val ts = obj.optLong(key, 0L)
                if (ts > 0L) result[key] = ts
            }
        } catch (_: Exception) {}
        return result
    }

    private fun persistLastOpenedMap(map: Map<String, Long>) {
        val obj = JSONObject()
        map.forEach { (id, ts) -> obj.put(id, ts) }
        prefs.edit().putString("module_last_opened_json", obj.toString()).apply()
    }

    /**
     * Фиксирует, что пользователь открыл модуль. Порядок модулей в библиотеке не меняется —
     * обновляется только отметка времени, по которой считается раздел «Недавние».
     */
    fun markModuleOpened(moduleId: String) {
        val now = System.currentTimeMillis()
        val current = _modules.value
        if (current.none { it.id == moduleId }) return
        _modules.value = current.map { if (it.id == moduleId) it.copy(lastOpenedTimestamp = now) else it }
        val map = loadLastOpenedMap().toMutableMap()
        map[moduleId] = now
        persistLastOpenedMap(map)
    }

    private fun loadCategoryOverrides(): Map<String, String> {
        val json = prefs.getString("module_category_overrides_json", null) ?: return emptyMap()
        val result = mutableMapOf<String, String>()
        try {
            val obj = JSONObject(json)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                result[k] = obj.getString(k)
            }
        } catch (_: Exception) {}
        return result
    }

    private fun persistCategoryOverrides(overrides: Map<String, String>) {
        val obj = JSONObject()
        overrides.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString("module_category_overrides_json", obj.toString()).apply()
    }

    fun updateModuleCategory(moduleId: String, newCategory: String) {
        val cleanCategory = newCategory.trim().ifBlank { "Общее" }
        val current = _modules.value.map { mod ->
            if (mod.id == moduleId) mod.copy(category = cleanCategory) else mod
        }
        _modules.value = current
        val overrides = loadCategoryOverrides().toMutableMap()
        overrides[moduleId] = cleanCategory
        persistCategoryOverrides(overrides)
        persistCustomModules(current.filter { !it.id.startsWith("seed_") })
        persistModifiedSeedModules(current.filter { it.id.startsWith("seed_") })
        syncFolderOrderWithModules(current, _customFolders.value)
    }

    fun createFolder(folderName: String) {
        val clean = folderName.trim()
        if (clean.isBlank()) return
        val existingMatch = _customFolders.value.find { it.equals(clean, ignoreCase = true) }
        val updated = if (existingMatch != null) _customFolders.value else (_customFolders.value + clean)
        _customFolders.value = updated
        prefs.edit().putStringSet("user_custom_folders", updated).apply()

        val curOrder = _folderOrder.value
        if (curOrder.none { it.equals(clean, ignoreCase = true) }) {
            persistFolderOrder(curOrder + clean)
        }
    }

    fun renameFolder(oldName: String, newName: String) {
        val cleanOld = oldName.trim()
        val cleanNew = newName.trim()
        if (cleanOld.isBlank() || cleanNew.isBlank() || cleanOld.equals(cleanNew, ignoreCase = true)) return

        val updatedCustom = _customFolders.value.map {
            if (it.equals(cleanOld, ignoreCase = true)) cleanNew else it
        }.distinctBy { it.lowercase() }.toSet()
        _customFolders.value = updatedCustom
        prefs.edit().putStringSet("user_custom_folders", updatedCustom).apply()

        val updatedOrder = _folderOrder.value.map {
            if (it.equals(cleanOld, ignoreCase = true)) cleanNew else it
        }.distinctBy { it.lowercase() }
        persistFolderOrder(updatedOrder)

        val overrides = loadCategoryOverrides().toMutableMap()
        val updatedModules = _modules.value.map { mod ->
            if (mod.category.equals(cleanOld, ignoreCase = true)) {
                overrides[mod.id] = cleanNew
                mod.copy(category = cleanNew)
            } else mod
        }
        _modules.value = updatedModules
        persistCategoryOverrides(overrides)
        persistCustomModules(updatedModules.filter { !it.id.startsWith("seed_") })
        persistModifiedSeedModules(updatedModules.filter { it.id.startsWith("seed_") })
    }

    fun setFolderOrder(newOrder: List<String>) {
        persistFolderOrder(newOrder)
    }

    fun getOrderedLibraryFolders(): List<String> {
        val fromModules = _modules.value.map { it.category.trim().ifBlank { "Общее" } }
        val all = (_folderOrder.value + fromModules + _customFolders.value)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
        return all
    }

    fun deleteFolder(folderName: String) {
        val clean = folderName.trim()
        val updatedFolders = _customFolders.value.filterNot { it.equals(clean, ignoreCase = true) }.toSet()
        _customFolders.value = updatedFolders
        prefs.edit().putStringSet("user_custom_folders", updatedFolders).apply()

        val updatedOrder = _folderOrder.value.filterNot { it.equals(clean, ignoreCase = true) }
        persistFolderOrder(updatedOrder)

        val overrides = loadCategoryOverrides().toMutableMap()
        val updated = _modules.value.map { mod ->
            if (mod.category.equals(clean, ignoreCase = true)) {
                overrides[mod.id] = "Общее"
                mod.copy(category = "Общее")
            } else mod
        }
        _modules.value = updated
        persistCategoryOverrides(overrides)
        persistCustomModules(updated.filter { !it.id.startsWith("seed_") })
        persistModifiedSeedModules(updated.filter { it.id.startsWith("seed_") })
        syncFolderOrderWithModules(updated, updatedFolders)
    }

    fun addModulesToFolder(folderName: String, moduleIds: Set<String>) {
        val clean = folderName.trim().ifBlank { "Общее" }
        createFolder(clean)
        val overrides = loadCategoryOverrides().toMutableMap()
        val updated = _modules.value.map { mod ->
            if (mod.id in moduleIds) {
                overrides[mod.id] = clean
                mod.copy(category = clean)
            } else mod
        }
        _modules.value = updated
        persistCategoryOverrides(overrides)
        persistCustomModules(updated.filter { !it.id.startsWith("seed_") })
        persistModifiedSeedModules(updated.filter { it.id.startsWith("seed_") })
        syncFolderOrderWithModules(updated, _customFolders.value)
    }

    fun removeModulesFromFolder(folderName: String, moduleIds: Set<String>) {
        val clean = folderName.trim()
        val overrides = loadCategoryOverrides().toMutableMap()
        val updated = _modules.value.map { mod ->
            if (mod.id in moduleIds && mod.category.equals(clean, ignoreCase = true)) {
                overrides[mod.id] = "Общее"
                mod.copy(category = "Общее")
            } else mod
        }
        _modules.value = updated
        persistCategoryOverrides(overrides)
        persistCustomModules(updated.filter { !it.id.startsWith("seed_") })
        persistModifiedSeedModules(updated.filter { it.id.startsWith("seed_") })
        syncFolderOrderWithModules(updated, _customFolders.value)
    }

    /**
     * JSON модуля. Карточки остаются читаемыми: у карточки с картинкой есть только короткий `imageKey`,
     * а сами картинки (JPEG/PNG в base64) лежат отдельным разделом `images` в самом конце файла.
     */
    /**
     * @param includeImages false — карточки экспортируются без картинок (нет блока `images` и ссылок `imageKey`):
     * так делается текст для предпросмотра и копирования. Модуль с картинками отдаётся только файлом (includeImages = true).
     */
    fun exportModuleToJson(module: StudyModule, includeImages: Boolean = true): String {
        val usedImages = LinkedHashMap<String, ByteArray>()
        val root = JSONObject().apply {
            put("id", module.id)
            put("title", module.title)
            put("description", module.description)
            put("category", module.category)
            put("author", module.author)
            put("colorHex", module.colorHex)
            val cardsArray = JSONArray()
            module.cards.forEach { c ->
                cardsArray.put(JSONObject().apply {
                    put("id", c.id)
                    put("term", c.term)
                    put("definition", c.definition)
                    put("diagramType", c.diagramType ?: "")
                    put("exampleSentence", c.exampleSentence ?: "")
                    put("isMastered", c.isMastered)
                    val imgPath = c.imagePath
                    if (includeImages && imgPath != null && CardImageStore.isValidPath(imgPath)) {
                        val bytes = imageStore.readBytes(imgPath)
                        if (bytes != null) {
                            val key = imgPath.substringAfterLast('/')
                            usedImages[key] = bytes
                            put("imageKey", key)
                            put("imageOnBack", c.imageOnBack)
                        }
                    }
                })
            }
            put("cards", cardsArray)
        }
        if (usedImages.isNotEmpty()) {
            val images = JSONObject()
            for ((key, bytes) in usedImages) {
                images.put(key, Base64.encodeToString(bytes, Base64.NO_WRAP))
            }
            root.put("images", images)
        }
        return root.toString(2)
    }

    fun exportModuleToCsv(module: StudyModule): String {
        val sb = StringBuilder()
        sb.append("# ${module.title}\n")
        module.cards.forEach { card ->
            val termClean = card.term.replace("\t", " ").replace("\n", " ")
            val defClean = card.definition.replace("\t", " ").replace("\n", " ")
            // Сторона, заменённая картинкой, в текст не попадает (картинки в CSV/текст не выгружаются).
            if (termClean.isBlank() || defClean.isBlank()) return@forEach
            sb.append("$termClean\t$defClean\n")
        }
        return sb.toString()
    }

    fun importModuleFromJson(jsonStr: String): StudyModule {
        val obj = JSONObject(jsonStr)
        val modId = "import_" + UUID.randomUUID().toString()
        val cardsArr = obj.optJSONArray("cards") ?: JSONArray()
        val imagesObj = obj.optJSONObject("images")
        // Одна картинка на несколько карточек сохраняется один раз.
        val restoredByKey = HashMap<String, String>()
        val cards = mutableListOf<Flashcard>()
        for (i in 0 until cardsArr.length()) {
            val cObj = cardsArr.getJSONObject(i)
            val key = cObj.optString("imageKey")
            var imagePath: String? = restoredByKey[key]
            if (imagePath == null && key.isNotBlank() && imagesObj != null) {
                val encoded = imagesObj.optString(key)
                if (encoded.isNotBlank()) {
                    imagePath = try {
                        imageStore.saveRaw(Base64.decode(encoded, Base64.DEFAULT))
                    } catch (_: IllegalArgumentException) {
                        null
                    }
                    if (imagePath != null) restoredByKey[key] = imagePath
                }
            }
            cards.add(
                Flashcard(
                    id = UUID.randomUUID().toString(),
                    moduleId = modId,
                    term = cObj.optString("term").trim(),
                    definition = cObj.optString("definition").trim(),
                    diagramType = cObj.optString("diagramType").ifBlank { null },
                    exampleSentence = cObj.optString("exampleSentence").ifBlank { null },
                    imagePath = imagePath,
                    imageOnBack = imagePath != null && cObj.optBoolean("imageOnBack", false)
                )
            )
        }
        return StudyModule(
            id = modId,
            title = obj.optString("title", "Импортированный модуль"),
            description = obj.optString("description", "Импортировано из файла JSON"),
            category = obj.optString("category").trim().ifBlank { "Импорт" },
            author = obj.optString("author").trim().ifBlank { "QuizApp Import" },
            isVerified = false,
            colorHex = obj.optLong("colorHex", 0xFF16A34A),
            cards = cards,
            createdTimestamp = System.currentTimeMillis()
        )
    }

    fun importModuleFromTextOrCsv(rawText: String, defaultTitle: String = "Импортированный модуль"): StudyModule {
        val modId = "import_" + UUID.randomUUID().toString()
        val cards = mutableListOf<Flashcard>()
        val cleanText = rawText.removePrefix("\uFEFF")
        val lines = cleanText.lines()
        var extractedTitle = defaultTitle

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.startsWith("# ")) {
                val candidate = trimmed.removePrefix("# ").trim()
                if (candidate.isNotBlank()) extractedTitle = candidate
                continue
            }
            if (trimmed.isBlank() || trimmed.startsWith("//")) continue

            val separator = when {
                trimmed.contains("\t") -> "\t"
                trimmed.contains(" — ") -> " — "
                trimmed.contains(" – ") -> " – "
                trimmed.contains(" - ") -> " - "
                trimmed.contains(";") -> ";"
                trimmed.contains(": ") -> ": "
                trimmed.contains(",") -> ","
                else -> null
            }

            if (separator != null) {
                val parts = trimmed.split(separator, limit = 2)
                val t = parts[0].trim().trim('"')
                val d = parts[1].trim().trim('"')
                if (t.isNotBlank() && d.isNotBlank()) {
                    cards.add(
                        Flashcard(
                            id = UUID.randomUUID().toString(),
                            moduleId = modId,
                            term = t,
                            definition = d
                        )
                    )
                }
            }
        }

        return StudyModule(
            id = modId,
            title = extractedTitle,
            description = "Импортировано ${cards.size} карточек",
            category = "Импорт",
            author = "QuizApp Import",
            isVerified = false,
            colorHex = 0xFF0284C7,
            cards = cards,
            createdTimestamp = System.currentTimeMillis()
        )
    }

    /**
     * Exports the entire QuizApp database into a single structured JSON string:
     * - User-created modules and all their cards
     * - Modified seed modules (added/edited/removed terms) and deleted module IDs
     * - All card progress across every module (needsReview, learning, mastered, Anki SM-2, reviewCount, timestamps)
     * - All starred cards (isStarred ⭐)
     * - Custom library folders, folder ordering (folderOrder), module ordering (moduleOrderIds), and module-to-folder assignments (categoryOverrides)
     * - Study statistics and app preferences
     */
    fun exportFullDatabaseToJson(includeImages: Boolean = true): String {
        val root = buildFullDatabaseRoot()
        if (includeImages) {
            val images = JSONObject()
            for (path in referencedImagePaths()) {
                val bytes = imageStore.readBytes(path) ?: continue
                images.put(path, Base64.encodeToString(bytes, Base64.NO_WRAP))
            }
            root.put("cardImages", images)
        }
        return root.toString(2)
    }

    /**
     * Пишет полную резервную копию (с картинками карточек) прямо в поток: картинки кодируются по одной,
     * поэтому память не раздувается, даже если их много. Поток не закрывается — это делает вызывающий.
     */
    fun writeFullDatabaseBackup(out: OutputStream) {
        val base = buildFullDatabaseRoot().toString(2).trimEnd().removeSuffix("}").trimEnd()
        val writer = out.bufferedWriter(Charsets.UTF_8)
        writer.write(base)
        writer.write(",\n  \"cardImages\": {")
        var first = true
        for (path in referencedImagePaths()) {
            val bytes = imageStore.readBytes(path) ?: continue
            if (!first) writer.write(",")
            first = false
            writer.write("\n    \"")
            writer.write(path)
            writer.write("\": \"")
            writer.write(Base64.encodeToString(bytes, Base64.NO_WRAP))
            writer.write("\"")
        }
        writer.write("\n  }\n}\n")
        writer.flush()
    }

    private fun buildFullDatabaseRoot(): JSONObject {
        val currentModules = _modules.value
        val customMods = currentModules.filter { !it.id.startsWith("seed_") }
        val modifiedSeeds = getModifiedSeedModules(currentModules.filter { it.id.startsWith("seed_") })
        val progressJson = buildCardProgressJson(currentModules)

        val overridesObj = JSONObject()
        val storedOverrides = loadCategoryOverrides()
        storedOverrides.forEach { (k, v) -> overridesObj.put(k, v) }
        currentModules.forEach { mod ->
            overridesObj.put(mod.id, mod.category.trim().ifBlank { "Общее" })
        }

        val customFoldersArr = JSONArray()
        _customFolders.value.forEach { customFoldersArr.put(it) }

        val orderedFoldersArr = JSONArray()
        getOrderedLibraryFolders().forEach { orderedFoldersArr.put(it) }

        val moduleOrderArr = JSONArray()
        currentModules.forEach { moduleOrderArr.put(it.id) }

        val deletedIdsArr = JSONArray()
        prefs.getString("deleted_module_ids", "")
            .orEmpty()
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .forEach { deletedIdsArr.put(it) }

        val stats = _userStats.value
        val statsObj = JSONObject().apply {
            put("streakDays", stats.streakDays)
            put("dailyGoal", stats.dailyGoal)
            put("todayStudied", stats.todayStudied)
            put("totalCardsLearned", stats.totalCardsLearned)
        }

        val root = JSONObject().apply {
            put("backupFormat", "quizapp_full_db_v2")
            put("version", 2)
            put("exportedAt", System.currentTimeMillis())
            put("activeLanguage", _activeLanguage.value.code)
            put("themeMode", _themeMode.value.key)
            put("colorTheme", _colorTheme.value.key)
            put("showTutor", _showTutor.value)
            put("appSettings", appSettingsJson())
            put("amoled", _amoled.value)
            put("liquidGlass", _liquidGlass.value)
            put("customColor", _customColor.value)
            put("userStats", statsObj)
            put("customFolders", customFoldersArr)
            put("folderOrder", orderedFoldersArr)
            put("categoryOverrides", overridesObj)
            put("deletedModuleIds", deletedIdsArr)
            put("moduleOrderIds", moduleOrderArr)
            put("customModules", JSONArray(serializeModulesToJsonString(customMods)))
            put("modifiedSeedModules", JSONArray(serializeModulesToJsonString(modifiedSeeds)))
            put("cardProgress", progressJson)
        }
        return root
    }

    /**
     * Imports a full QuizApp database backup from JSON.
     * @param replaceExisting If true, restores the exact state from backup. If false, safely merges modules, progress, starred cards, and folders.
     */
    fun importFullDatabaseFromJson(
        jsonStr: String,
        replaceExisting: Boolean = true
    ): Result<DatabaseRestoreResult> {
        return try {
            val cleanJson = jsonStr
                .removePrefix("\uFEFF")
                .trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            if (cleanJson.isBlank()) {
                return Result.failure(IllegalArgumentException("Файл или текст резервной копии пуст."))
            }

            val root = JSONObject(cleanJson)

            // Fallback: if user passed a single-module JSON object {"title": "...", "cards": [...]}
            val isSingleModuleJson = root.has("cards") && !root.has("customModules") && !root.has("cardProgress") && !root.has("backupFormat")
            if (isSingleModuleJson) {
                val singleParsed = parseModulesJson(JSONArray().put(root).toString()).firstOrNull()
                    ?: importModuleFromJson(cleanJson)
                saveModule(singleParsed)
                return Result.success(buildCurrentDatabaseSummary())
            }

            // Картинки карточек из резервной копии кладём в папку card_images под теми же именами,
            // чтобы пути в карточках остались верными.
            root.optJSONObject("cardImages")?.let { images ->
                val keys = images.keys()
                while (keys.hasNext()) {
                    val path = keys.next()
                    val encoded = images.optString(path)
                    if (encoded.isBlank()) continue
                    try {
                        imageStore.restore(path, Base64.decode(encoded, Base64.DEFAULT))
                    } catch (_: IllegalArgumentException) {
                    }
                }
            }

            val incomingCustomMods = root.optJSONArray("customModules")?.let {
                parseModulesJson(it.toString())
            } ?: root.optJSONArray("modules")?.let {
                parseModulesJson(it.toString()).filter { m -> !m.id.startsWith("seed_") }
            } ?: emptyList()

            val incomingModifiedSeeds = root.optJSONArray("modifiedSeedModules")?.let {
                parseModulesJson(it.toString())
            } ?: emptyList()

            val incomingProgressObj = root.optJSONObject("cardProgress") ?: JSONObject()

            val incomingCustomFolders = mutableListOf<String>()
            root.optJSONArray("customFolders")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val f = arr.optString(i).trim()
                    if (f.isNotBlank() && incomingCustomFolders.none { it.equals(f, ignoreCase = true) }) {
                        incomingCustomFolders.add(f)
                    }
                }
            }

            val incomingFolderOrder = mutableListOf<String>()
            root.optJSONArray("folderOrder")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val f = arr.optString(i).trim()
                    if (f.isNotBlank() && incomingFolderOrder.none { it.equals(f, ignoreCase = true) }) {
                        incomingFolderOrder.add(f)
                    }
                }
            }

            val incomingOverrides = mutableMapOf<String, String>()
            root.optJSONObject("categoryOverrides")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optString(k).trim()
                    if (k.isNotBlank() && v.isNotBlank()) {
                        incomingOverrides[k] = v
                    }
                }
            }

            val incomingDeletedIds = mutableSetOf<String>()
            root.optJSONArray("deletedModuleIds")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i).trim()
                    if (id.isNotBlank()) incomingDeletedIds.add(id)
                }
            }

            val incomingModuleOrder = mutableListOf<String>()
            root.optJSONArray("moduleOrderIds")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i).trim()
                    if (id.isNotBlank()) incomingModuleOrder.add(id)
                }
            }

            fun applyProgressEntryToCard(card: Flashcard, modId: String, progressRoot: JSONObject): Flashcard {
                val cObj = progressRoot.optJSONObject("$modId:${card.id}") ?: return card
                val score = cObj.optInt("masteryScore", card.masteryScore).coerceIn(0, 2)
                return card.copy(
                    masteryScore = score,
                    isMastered = score >= 2 || cObj.optBoolean("isMastered", card.isMastered),
                    needsReview = cObj.optBoolean("needsReview", card.needsReview),
                    isStarred = cObj.optBoolean("isStarred", card.isStarred),
                    reviewCount = cObj.optInt("reviewCount", card.reviewCount),
                    lastStudiedTimestamp = cObj.optLong("lastStudiedTimestamp", card.lastStudiedTimestamp),
                    easeFactor = cObj.optDouble("easeFactor", card.easeFactor.toDouble()).toFloat(),
                    intervalDays = cObj.optInt("intervalDays", card.intervalDays),
                    repetitions = cObj.optInt("repetitions", card.repetitions),
                    lapses = cObj.optInt("lapses", card.lapses),
                    nextReviewTimestamp = cObj.optLong("nextReviewTimestamp", card.nextReviewTimestamp)
                )
            }

            fun mergeCards(existing: Flashcard, incoming: Flashcard): Flashcard {
                val useIncomingProgress = incoming.lastStudiedTimestamp > existing.lastStudiedTimestamp ||
                    (incoming.lastStudiedTimestamp == existing.lastStudiedTimestamp &&
                        (incoming.masteryScore > existing.masteryScore || incoming.reviewCount > existing.reviewCount || incoming.needsReview))
                val mergedScore = if (useIncomingProgress) incoming.masteryScore else maxOf(existing.masteryScore, incoming.masteryScore)
                val mergedMastered = if (useIncomingProgress) (mergedScore >= 2 || incoming.isMastered) else (mergedScore >= 2 || existing.isMastered || incoming.isMastered)
                val mergedNeedsReview = if (useIncomingProgress) incoming.needsReview else (existing.needsReview || incoming.needsReview)
                return existing.copy(
                    term = incoming.term.ifBlank { existing.term },
                    definition = incoming.definition.ifBlank { existing.definition },
                    exampleSentence = incoming.exampleSentence ?: existing.exampleSentence,
                    diagramType = incoming.diagramType ?: existing.diagramType,
                    imagePath = incoming.imagePath ?: existing.imagePath,
                    imageOnBack = if (incoming.imagePath != null) incoming.imageOnBack else existing.imageOnBack,
                    masteryScore = mergedScore,
                    isMastered = mergedMastered,
                    needsReview = mergedNeedsReview,
                    isStarred = existing.isStarred || incoming.isStarred,
                    reviewCount = maxOf(existing.reviewCount, incoming.reviewCount),
                    lastStudiedTimestamp = maxOf(existing.lastStudiedTimestamp, incoming.lastStudiedTimestamp),
                    easeFactor = if (useIncomingProgress) incoming.easeFactor else existing.easeFactor,
                    intervalDays = if (useIncomingProgress) incoming.intervalDays else maxOf(existing.intervalDays, incoming.intervalDays),
                    repetitions = if (useIncomingProgress) incoming.repetitions else maxOf(existing.repetitions, incoming.repetitions),
                    lapses = maxOf(existing.lapses, incoming.lapses),
                    // Расписание идёт вместе с тем прогрессом, который признан более свежим: иначе после
                    // AGAIN в копии осталась бы далёкая дата от старого интервала. Нулевое расписание
                    // («не было») никогда не затирает существующее при слиянии «в безопасном режиме».
                    nextReviewTimestamp = if (useIncomingProgress) {
                        incoming.nextReviewTimestamp
                    } else if (existing.nextReviewTimestamp > 0L) {
                        existing.nextReviewTimestamp
                    } else {
                        incoming.nextReviewTimestamp
                    }
                )
            }

            val finalDeletedIds: Set<String>
            val finalCustomFolders: Set<String>
            val finalOverrides: Map<String, String>
            val rawFinalModules: List<StudyModule>
            val finalFolderOrder: List<String>

            if (replaceExisting) {
                finalDeletedIds = incomingDeletedIds
                finalCustomFolders = incomingCustomFolders.toSet()
                finalOverrides = incomingOverrides.toMutableMap()

                val modifiedSeedsById = incomingModifiedSeeds.associateBy { it.id }
                val baseSeedList = createSeedModules()
                    .filter { it.id !in finalDeletedIds }
                    .map { modifiedSeedsById[it.id] ?: it }

                val rawAll = (incomingCustomMods.filter { it.id !in finalDeletedIds } + baseSeedList).map { mod ->
                    val overrideCat = finalOverrides[mod.id]
                    val resolvedCat = if (!overrideCat.isNullOrBlank()) overrideCat else mod.category.trim().ifBlank { "Общее" }
                    finalOverrides[mod.id] = resolvedCat
                    val updatedCards = mod.cards.map { c ->
                        applyProgressEntryToCard(c, mod.id, incomingProgressObj)
                    }
                    mod.copy(category = resolvedCat, cards = updatedCards)
                }

                rawFinalModules = if (incomingModuleOrder.isNotEmpty()) {
                    val byId = rawAll.associateBy { it.id }
                    val ordered = incomingModuleOrder.mapNotNull { byId[it] }
                    val remaining = rawAll.filter { it.id !in incomingModuleOrder.toSet() }
                    ordered + remaining
                } else {
                    rawAll
                }

                val categoriesFromMods = rawFinalModules.map { it.category.trim().ifBlank { "Общее" } }
                finalFolderOrder = (incomingFolderOrder + categoriesFromMods + finalCustomFolders)
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinctBy { it.lowercase() }
            } else {
                val currentDeleted = prefs.getString("deleted_module_ids", "")
                    .orEmpty()
                    .split(",")
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .toSet()
                val restoredIds = (incomingCustomMods.map { it.id } + incomingModifiedSeeds.map { it.id }).toSet()
                finalDeletedIds = (currentDeleted - restoredIds)

                val mergedCustomFolders = (_customFolders.value + incomingCustomFolders)
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinctBy { it.lowercase() }
                    .toSet()
                finalCustomFolders = mergedCustomFolders

                val mergedOverrides = loadCategoryOverrides().toMutableMap()
                incomingOverrides.forEach { (k, v) -> mergedOverrides[k] = v }
                finalOverrides = mergedOverrides

                val currentById = _modules.value.associateBy { it.id }.toMutableMap()

                val mergedCustomList = mutableListOf<StudyModule>()
                val currentCustom = _modules.value.filter { !it.id.startsWith("seed_") }.toMutableList()
                for (incMod in incomingCustomMods) {
                    val incWithProgress = incMod.copy(
                        cards = incMod.cards.map { applyProgressEntryToCard(it, incMod.id, incomingProgressObj) }
                    )
                    val existingIdx = currentCustom.indexOfFirst { it.id == incWithProgress.id }
                    if (existingIdx >= 0) {
                        val existingMod = currentCustom[existingIdx]
                        val existingCardsById = existingMod.cards.associateBy { it.id }
                        val mergedCards = incWithProgress.cards.map { incCard ->
                            val exCard = existingCardsById[incCard.id]
                            if (exCard != null) mergeCards(exCard, incCard) else incCard
                        }
                        val extraExisting = existingMod.cards.filter { ex -> mergedCards.none { it.id == ex.id } }
                        val resolvedCat = finalOverrides[incWithProgress.id] ?: incWithProgress.category.ifBlank { existingMod.category }
                        currentCustom[existingIdx] = incWithProgress.copy(
                            category = resolvedCat,
                            cards = mergedCards + extraExisting
                        )
                    } else {
                        val resolvedCat = finalOverrides[incWithProgress.id] ?: incWithProgress.category.ifBlank { "Пользовательские" }
                        mergedCustomList.add(incWithProgress.copy(category = resolvedCat))
                    }
                }
                val allCustom = mergedCustomList + currentCustom

                val incSeedsById = incomingModifiedSeeds.associateBy { it.id }
                val currentSeeds = _modules.value.filter { it.id.startsWith("seed_") }.ifEmpty { createSeedModules() }
                val mergedSeeds = currentSeeds.map { seedMod ->
                    val incSeed = incSeedsById[seedMod.id]
                    val baseCards = if (incSeed != null) {
                        val existingById = seedMod.cards.associateBy { it.id }
                        val combined = incSeed.cards.map { incC ->
                            val exC = existingById[incC.id]
                            if (exC != null) mergeCards(exC, incC) else incC
                        }
                        val extraEx = seedMod.cards.filter { ex -> combined.none { it.id == ex.id } }
                        combined + extraEx
                    } else {
                        seedMod.cards
                    }
                    val updatedCards = baseCards.map { c ->
                        val fromProg = applyProgressEntryToCard(c, seedMod.id, incomingProgressObj)
                        mergeCards(c, fromProg)
                    }
                    val resolvedCat = finalOverrides[seedMod.id] ?: incSeed?.category ?: seedMod.category
                    seedMod.copy(
                        title = incSeed?.title ?: seedMod.title,
                        description = incSeed?.description ?: seedMod.description,
                        category = resolvedCat,
                        cards = updatedCards
                    )
                }

                val combinedAll = allCustom + mergedSeeds
                rawFinalModules = if (incomingModuleOrder.isNotEmpty()) {
                    val byId = combinedAll.associateBy { it.id }
                    val ordered = incomingModuleOrder.mapNotNull { byId[it] }
                    val remaining = combinedAll.filter { it.id !in incomingModuleOrder.toSet() }
                    ordered + remaining
                } else {
                    combinedAll
                }

                val categoriesFromMods = rawFinalModules.map { it.category.trim().ifBlank { "Общее" } }
                finalFolderOrder = (incomingFolderOrder + _folderOrder.value + categoriesFromMods + finalCustomFolders)
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinctBy { it.lowercase() }
            }

            // Старые резервные копии: приводим SM-2-поля к допустимым значениям, но не придумываем
            // расписание там, где его не было (nextReviewTimestamp == 0 остаётся «без расписания»).
            val finalModules = rawFinalModules.map { it.withSanitizedSchedules() }

            _customFolders.value = finalCustomFolders
            _folderOrder.value = finalFolderOrder
            _modules.value = finalModules

            val totalMastered = finalModules.sumOf { m -> m.cards.count { it.status == CardMasteryStatus.MASTERED } }
            val incomingStatsObj = root.optJSONObject("userStats")
            val currentStats = _userStats.value
            val updatedStats = if (incomingStatsObj != null) {
                UserStudyStats(
                    streakDays = if (replaceExisting) incomingStatsObj.optInt("streakDays", 1) else maxOf(currentStats.streakDays, incomingStatsObj.optInt("streakDays", 1)),
                    dailyGoal = incomingStatsObj.optInt("dailyGoal", currentStats.dailyGoal),
                    todayStudied = if (replaceExisting) incomingStatsObj.optInt("todayStudied", 0) else maxOf(currentStats.todayStudied, incomingStatsObj.optInt("todayStudied", 0)),
                    totalCardsLearned = maxOf(totalMastered, incomingStatsObj.optInt("totalCardsLearned", totalMastered))
                )
            } else {
                currentStats.copy(totalCardsLearned = totalMastered)
            }
            _userStats.value = updatedStats

            if (replaceExisting) {
                if (root.has("showTutor")) setShowTutor(root.optBoolean("showTutor", true))
                if (root.has("amoled")) setAmoled(root.optBoolean("amoled", false))
                root.optJSONObject("appSettings")?.let { restoreAppSettings(it) }
                AppThemeMode.entries.find { it.key == root.optString("themeMode") }?.let { setThemeMode(it) }
                if (root.has("liquidGlass")) setLiquidGlass(root.optBoolean("liquidGlass", true))
                if (root.has("customColor")) setCustomColor(root.optString("customColor"))
                AppColorTheme.entries.find { it.key == root.optString("colorTheme") }?.let { setColorTheme(it) }
                val langCode = root.optString("activeLanguage", "")
                AppLanguage.entries.find { it.code == langCode }?.let { _activeLanguage.value = it }
            }

            // Persist everything atomically
            val overridesJson = JSONObject()
            finalOverrides.forEach { (k, v) -> overridesJson.put(k, v) }
            val folderOrderJson = JSONArray()
            finalFolderOrder.forEach { folderOrderJson.put(it) }
            val moduleOrderJson = JSONArray()
            finalModules.forEach { moduleOrderJson.put(it.id) }

            prefs.edit()
                .putString("deleted_module_ids", finalDeletedIds.joinToString(","))
                .putStringSet("user_custom_folders", finalCustomFolders)
                .putString("folder_order_json", folderOrderJson.toString())
                .putString("module_order_ids_json", moduleOrderJson.toString())
                .putString("module_category_overrides_json", overridesJson.toString())
                .putString("custom_modules_json", serializeModulesToJsonString(finalModules.filter { !it.id.startsWith("seed_") }))
                .putString("modified_seed_modules_json", serializeModulesToJsonString(getModifiedSeedModules(finalModules.filter { it.id.startsWith("seed_") })))
                .putString("card_progress_json", buildCardProgressJson(finalModules).toString())
                .putInt("stats_streak_days", updatedStats.streakDays)
                .putInt("stats_daily_goal", updatedStats.dailyGoal)
                .putInt("stats_today_studied", updatedStats.todayStudied)
                .putInt("stats_total_learned", updatedStats.totalCardsLearned)
                .putString("app_lang", _activeLanguage.value.code)
                .apply()

            Result.success(buildCurrentDatabaseSummary())
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Не удалось прочитать резервную копию базы: ${e.localizedMessage ?: "неверный формат JSON"}"))
        }
    }

    fun buildCurrentDatabaseSummary(): DatabaseRestoreResult {
        val allMods = _modules.value
        val customCount = allMods.count { !it.id.startsWith("seed_") }
        var totalCards = 0
        var mastered = 0
        var learning = 0
        var needsReview = 0
        var starred = 0
        val dueNow = ReviewQueue.build(allMods, System.currentTimeMillis()).totalDue
        for (mod in allMods) {
            totalCards += mod.cards.size
            for (c in mod.cards) {
                when (c.status) {
                    CardMasteryStatus.MASTERED -> mastered++
                    CardMasteryStatus.LEARNING -> learning++
                    CardMasteryStatus.NOT_STUDIED -> {}
                }
                if (c.needsReview) {
                    needsReview++
                }
                if (c.isStarred) {
                    starred++
                }
            }
        }
        val foldersCount = getOrderedLibraryFolders().size
        return DatabaseRestoreResult(
            totalModules = allMods.size,
            customModulesCount = customCount,
            totalCards = totalCards,
            masteredCards = mastered,
            learningCards = learning,
            needsReviewCards = needsReview,
            starredCards = starred,
            foldersCount = foldersCount,
            dueCards = dueNow
        )
    }

    private fun serializeModulesToJsonString(modulesList: List<StudyModule>): String {
        val jsonArr = JSONArray()
        modulesList.forEach { mod ->
            val obj = JSONObject().apply {
                put("id", mod.id)
                put("title", mod.title)
                put("description", mod.description)
                put("category", mod.category)
                put("author", mod.author)
                put("isVerified", mod.isVerified)
                put("colorHex", mod.colorHex)
                put("createdTimestamp", mod.createdTimestamp)
                put("lastModifiedTimestamp", mod.lastModifiedTimestamp)
                val cardsArr = JSONArray()
                mod.cards.forEach { c ->
                    cardsArr.put(JSONObject().apply {
                        put("id", c.id)
                        put("term", c.term)
                        put("definition", c.definition)
                        put("diagramType", c.diagramType ?: "")
                        put("exampleSentence", c.exampleSentence ?: "")
                        put("isMastered", c.isMastered)
                        put("masteryScore", c.masteryScore)
                        put("needsReview", c.needsReview)
                        put("isStarred", c.isStarred)
                        put("reviewCount", c.reviewCount)
                        put("lastStudiedTimestamp", c.lastStudiedTimestamp)
                        put("easeFactor", c.easeFactor.toDouble())
                        put("intervalDays", c.intervalDays)
                        put("repetitions", c.repetitions)
                        put("lapses", c.lapses)
                        put("nextReviewTimestamp", c.nextReviewTimestamp)
                        if (!c.imagePath.isNullOrBlank()) {
                            put("imagePath", c.imagePath)
                            put("imageOnBack", c.imageOnBack)
                        }
                    })
                }
                put("cards", cardsArr)
            }
            jsonArr.put(obj)
        }
        return jsonArr.toString()
    }

    private fun persistCustomModules(customModules: List<StudyModule>) {
        prefs.edit().putString("custom_modules_json", serializeModulesToJsonString(customModules)).apply()
    }

    private fun parseModulesJson(jsonStr: String): List<StudyModule> {
        val list = mutableListOf<StudyModule>()
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val modId = obj.optString("id").ifBlank { "user_" + UUID.randomUUID().toString() }
                val cardsArr = obj.optJSONArray("cards") ?: JSONArray()
                // Формат экспорта одного модуля: у карточки imageKey, сами картинки — в разделе images.
                val embeddedImages = obj.optJSONObject("images")
                val restoredByKey = HashMap<String, String>()
                val cards = mutableListOf<Flashcard>()
                for (j in 0 until cardsArr.length()) {
                    val cObj = cardsArr.optJSONObject(j) ?: continue
                    val term = cObj.optString("term").trim()
                    val def = cObj.optString("definition").trim()
                    if (term.isBlank() && def.isBlank()) continue
                    var cardImagePath: String? = cObj.optString("imagePath").takeIf { CardImageStore.isValidPath(it) }
                    val imageKey = cObj.optString("imageKey")
                    if (cardImagePath == null && imageKey.isNotBlank() && embeddedImages != null) {
                        cardImagePath = restoredByKey[imageKey]
                        if (cardImagePath == null) {
                            val encoded = embeddedImages.optString(imageKey)
                            if (encoded.isNotBlank()) {
                                cardImagePath = try {
                                    imageStore.saveRaw(Base64.decode(encoded, Base64.DEFAULT))
                                } catch (_: IllegalArgumentException) {
                                    null
                                }
                                if (cardImagePath != null) restoredByKey[imageKey] = cardImagePath
                            }
                        }
                    }
                    val score = cObj.optInt("masteryScore", if (cObj.optBoolean("isMastered", false)) 2 else 0).coerceIn(0, 2)
                    cards.add(
                        Flashcard(
                            id = cObj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            moduleId = modId,
                            term = term,
                            definition = def,
                            diagramType = cObj.optString("diagramType").ifBlank { null },
                            exampleSentence = cObj.optString("exampleSentence").ifBlank { null },
                            isMastered = score >= 2 || cObj.optBoolean("isMastered", false),
                            masteryScore = score,
                            needsReview = cObj.optBoolean("needsReview", false),
                            isStarred = cObj.optBoolean("isStarred", false),
                            reviewCount = cObj.optInt("reviewCount", 0),
                            lastStudiedTimestamp = cObj.optLong("lastStudiedTimestamp", 0L),
                            easeFactor = cObj.optDouble("easeFactor", 2.5).toFloat(),
                            intervalDays = cObj.optInt("intervalDays", 0),
                            repetitions = cObj.optInt("repetitions", 0),
                            lapses = cObj.optInt("lapses", 0),
                            nextReviewTimestamp = cObj.optLong("nextReviewTimestamp", 0L),
                            imagePath = cardImagePath,
                            imageOnBack = cardImagePath != null && cObj.optBoolean("imageOnBack", false)
                        )
                    )
                }
                val createdAt = obj.optLong("createdTimestamp", System.currentTimeMillis())
                list.add(
                    StudyModule(
                        id = modId,
                        title = obj.optString("title").ifBlank { "Без названия" },
                        description = obj.optString("description"),
                        category = obj.optString("category").ifBlank { "Пользовательские" },
                        author = obj.optString("author", "QuizApp"),
                        isVerified = obj.optBoolean("isVerified", false),
                        colorHex = obj.optLong("colorHex", 0xFF16A34A),
                        cards = cards,
                        createdTimestamp = createdAt,
                        lastModifiedTimestamp = obj.optLong("lastModifiedTimestamp", createdAt)
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    private fun createSeedModules(): List<StudyModule> {
        val englishModule = StudyModule(
            id = "seed_english",
            title = "English: Top Phrasal Verbs & Advanced Idioms",
            description = "Ключевые фразовые глаголы и популярные идиомы для свободного разговорного английского.",
            category = "Языки",
            author = "QuizApp English",
            isVerified = true,
            colorHex = 0xFF16A34A,
            cards = listOf(
                Flashcard("e1", "seed_english", "Bring up", "Упомянуть тему или воспитывать детей (To mention a topic or raise children).", exampleSentence = "She brought up an interesting point during the meeting."),
                Flashcard("e2", "seed_english", "Look forward to", "С нетерпением ждать чего-либо (To feel excited about something that is going to happen).", exampleSentence = "I'm looking forward to our weekend trip."),
                Flashcard("e3", "seed_english", "Figure out", "Понять, разобраться, найти решение (To understand or find the solution to a problem).", exampleSentence = "We need to figure out how to solve this quiz."),
                Flashcard("e4", "seed_english", "Call off", "Отменить мероприятие или договорённость (To cancel an event or agreement).", exampleSentence = "They called off the concert due to heavy rain."),
                Flashcard("e5", "seed_english", "Piece of cake", "Очень просто, пара пустяков (Something that is very easy to do).", exampleSentence = "Don't worry about the test, it's a piece of cake!"),
                Flashcard("e6", "seed_english", "Under the weather", "Слегка приболевший, нездоровится (Feeling slightly sick or unwell).", exampleSentence = "I'm feeling a bit under the weather today."),
                Flashcard("e7", "seed_english", "Break the ice", "Разрядить обстановку, начать разговор (To make people feel more comfortable).", exampleSentence = "He told a joke to break the ice with the new team."),
                Flashcard("e8", "seed_english", "Hit the books", "Усердно засесть за учёбу (To begin studying hard).", exampleSentence = "Final exams start tomorrow, time to hit the books."),
                Flashcard("e9", "seed_english", "Come across", "Случайно наткнуться, обнаружить (To find or meet by chance).", exampleSentence = "I came across an old photo album in the attic."),
                Flashcard("e10", "seed_english", "Put off", "Откладывать на потом (To postpone or delay an action).", exampleSentence = "Never put off till tomorrow what you can do today."),
                Flashcard("e11", "seed_english", "Run out of", "Закончиться, исчерпать запас (To use up all of something).", exampleSentence = "We have run out of coffee, let's buy some."),
                Flashcard("e12", "seed_english", "Get along with", "Ладить, быть в хороших отношениях (To have a friendly relationship).", exampleSentence = "She gets along well with all her colleagues."),
                Flashcard("e13", "seed_english", "Turn down", "Отклонить предложение или убавить громкость (To refuse or reduce volume).", exampleSentence = "He turned down the job offer in London."),
                Flashcard("e14", "seed_english", "Keep up with", "Поспевать за кем-то, держаться на одном уровне (To stay at the same level).", exampleSentence = "It is hard to keep up with rapid technological changes."),
                Flashcard("e15", "seed_english", "Give up", "Сдаваться, бросать занятие (To cease trying or quit).", exampleSentence = "Never give up on your dreams."),
                Flashcard("e16", "seed_english", "Bite the bullet", "Стиснуть зубы и сделать трудное дело (To face a painful situation courageously).", exampleSentence = "I decided to bite the bullet and go to the dentist."),
                Flashcard("e17", "seed_english", "Cost an arm and a leg", "Стоить баснословных денег (To be extremely expensive).", exampleSentence = "This new laptop costs an arm and a leg."),
                Flashcard("e18", "seed_english", "Once in a blue moon", "Крайне редко, в кои-то веки (Very rarely happening).", exampleSentence = "He visits his hometown once in a blue moon."),
                Flashcard("e19", "seed_english", "See eye to eye", "Полностью соглашаться, сходиться во взглядах (To agree fully with someone).", exampleSentence = "My brother and I rarely see eye to eye on politics."),
                Flashcard("e20", "seed_english", "Spill the beans", "Проболтаться, выдать секрет (To disclose a secret unintentionally).", exampleSentence = "Don't spill the beans about the surprise party!"),
                Flashcard("e21", "seed_english", "Burn the midnight oil", "Работать допоздна (To study or work late into the night).", exampleSentence = "The team burned the midnight oil before the launch."),
                Flashcard("e22", "seed_english", "Cut corners", "Халтурить, экономить в ущерб качеству (To do something carelessly to save time or money).", exampleSentence = "They cut corners during construction and now the roof leaks.")
            )
        )

        val itModule = StudyModule(
            id = "seed_it",
            title = "IT & Программирование: Computer Science & Kotlin",
            description = "Фундаментальные структуры данных, концепции ООП, алгоритмы и современные паттерны разработки.",
            category = "Точные науки",
            author = "QuizApp Dev",
            isVerified = true,
            colorHex = 0xFF0284C7,
            cards = listOf(
                Flashcard("it1", "seed_it", "Хеш-таблица (HashMap)", "Структура данных для хранения пар ключ-значение с поиском за среднее время O(1) благодаря хешированию."),
                Flashcard("it2", "seed_it", "Бинарный поиск (Binary Search)", "Эффективный алгоритм поиска элемента в отсортированном массиве с логарифмической сложностью O(log N)."),
                Flashcard("it3", "seed_it", "Инкапсуляция (Encapsulation)", "Принцип ООП, объединяющий данные и методы для работы с ними внутри класса и скрывающий внутреннюю реализацию."),
                Flashcard("it4", "seed_it", "Полиморфизм (Polymorphism)", "Способность объектов с одинаковым интерфейсом иметь различную реализацию методов."),
                Flashcard("it5", "seed_it", "Корутины (Coroutines)", "Механизм легковесной асинхронности в Kotlin, позволяющий писать неблокирующий код последовательно."),
                Flashcard("it6", "seed_it", "StateFlow", "Холодный или горячий реактивный поток состояния в Kotlin Coroutines, хранящий текущее значение для UI."),
                Flashcard("it7", "seed_it", "Паттерн MVVM", "Архитектурный шаблон Model-View-ViewModel, разделяющий бизнес-логику, состояние и графический интерфейс."),
                Flashcard("it8", "seed_it", "Рекурсия (Recursion)", "Метод решения задачи, при котором функция вызывает саму себя с уменьшающимся базовым случаем."),
                Flashcard("it9", "seed_it", "Стек (Stack / LIFO)", "Структура данных по принципу 'последним пришёл — первым ушёл' (push/pop)."),
                Flashcard("it10", "seed_it", "Очередь (Queue / FIFO)", "Структура данных по принципу 'первым пришёл — первым ушёл' (enqueue/dequeue)."),
                Flashcard("it11", "seed_it", "REST API", "Архитектурный стиль взаимодействия клиент-сервер по протоколу HTTP с методами GET, POST, PUT, DELETE."),
                Flashcard("it12", "seed_it", "JSON (JavaScript Object Notation)", "Текстовый формат обмена данными, основанный на парах ключ-значение и массивах."),
                Flashcard("it13", "seed_it", "Сложность O(N²)", "Квадратичная временная сложность, типичная для простых сортировок (пузырьковая, вставками) с вложенными циклами."),
                Flashcard("it14", "seed_it", "Быстрая сортировка (QuickSort)", "Алгоритм сортировки методом 'разделяй и властвуй' со средней сложностью O(N log N)."),
                Flashcard("it15", "seed_it", "Dependency Injection (DI)", "Паттерн внедрения зависимостей извне, повышающий тестируемость и слабую связность компонентов."),
                Flashcard("it16", "seed_it", "Иммутабельность (Immutability)", "Свойство объекта или переменной (val в Kotlin), запрещающее изменение состояния после создания."),
                Flashcard("it17", "seed_it", "Связный список (LinkedList)", "Последовательность узлов, где каждый элемент содержит данные и ссылку на следующий узел."),
                Flashcard("it18", "seed_it", "Дерево поиска (BST)", "Иерархическая древовидная структура, где левое поддерево меньше корня, а правое — больше."),
                Flashcard("it19", "seed_it", "Транзакция БД (ACID)", "Атомарная последовательность операций, гарантирующая целостность данных."),
                Flashcard("it20", "seed_it", "Jetpack Compose", "Современный декларативный инструментарий Android для создания интуитивного пользовательского интерфейса на Kotlin.")
            )
        )

        val anatomyModule = StudyModule(
            id = "seed_anatomy",
            title = "Анатомия и физиология человека",
            description = "Строение внутренних органов, сердечно-сосудистая система, дыхание и клетки организма.",
            category = "Медицина",
            author = "QuizApp Medical",
            isVerified = true,
            colorHex = 0xFF00BFA5,
            cards = listOf(
                Flashcard("a1", "seed_anatomy", "Левый желудочек", "Камера сердца с самой толстой мышечной стенкой, нагнетающая насыщенную кислородом кровь в аорту.", diagramType = "heart"),
                Flashcard("a2", "seed_anatomy", "Аорта", "Самая крупная артерия организма человека, начинающаяся от левого желудочка сердца.", diagramType = "heart"),
                Flashcard("a3", "seed_anatomy", "Правое предсердие", "Камера сердца, принимающая венозную бедную кислородом кровь из верхней и нижней полых вен.", diagramType = "heart"),
                Flashcard("a4", "seed_anatomy", "Митральный клапан", "Двустворчатый сердечный клапан, разделяющий левое предсердие и левый желудочек.", diagramType = "heart"),
                Flashcard("a5", "seed_anatomy", "Малый круг кровообращения", "Легочный круг: правый желудочек -> легочные артерии -> капилляры легких -> легочные вены -> левое предсердие.", diagramType = "heart"),
                Flashcard("a6", "seed_anatomy", "Митохондрия", "Энергетическая станция клетки, в которой в процессе клеточного дыхания синтезируется АТФ.", diagramType = "dna"),
                Flashcard("a7", "seed_anatomy", "Рибосома", "Немембранный органоид клетки, отвечающий за биосинтез полипептидных цепей (белков).", diagramType = "dna"),
                Flashcard("a8", "seed_anatomy", "ДНК (Дезоксирибонуклеиновая кислота)", "Макромолекула двойной спирали, обеспечивающая хранение и передачу генетической информации.", diagramType = "dna"),
                Flashcard("a9", "seed_anatomy", "Хромосома", "Комплекс ДНК и белков-гистонов, несущий наследственную информацию клетки.", diagramType = "dna"),
                Flashcard("a10", "seed_anatomy", "Эритроциты", "Красные кровяные тельца, содержащие гемоглобин и переносящие кислород от легких к тканям."),
                Flashcard("a11", "seed_anatomy", "Лейкоциты", "Белые кровяные клетки иммунной системы, защищающие организм от инфекций и патогенов."),
                Flashcard("a12", "seed_anatomy", "Тромбоциты", "Безъядерные клетки крови, участвующие в свертывании крови и образовании тромбов при травмах."),
                Flashcard("a13", "seed_anatomy", "Нефрон", "Структурно-функциональная единица почки, осуществляющая фильтрацию плазмы и образование мочи."),
                Flashcard("a14", "seed_anatomy", "Печень", "Самая крупная железа человека, участвующая в метаболизме, детоксикации и синтезе желчи."),
                Flashcard("a15", "seed_anatomy", "Нейрон", "Специализированная клетка нервной системы, проводящая электрические нервные импульсы."),
                Flashcard("a16", "seed_anatomy", "Синапс", "Место контакта между двумя нейронами для передачи нервного сигнала с помощью медиаторов."),
                Flashcard("a17", "seed_anatomy", "Альвеолы", "Легочные пузырьки, оплетенные капиллярами, в которых происходит газообмен O₂ и CO₂."),
                Flashcard("a18", "seed_anatomy", "Щитовидная железа", "Эндокринный орган на передней поверхности шеи, вырабатывающий тироксин и регулирующий обмен веществ."),
                Flashcard("a19", "seed_anatomy", "Диафрагма", "Главная дыхательная куполообразная мышца, разделяющая грудную и брюшную полости."),
                Flashcard("a20", "seed_anatomy", "Гемоглобин", "Железосодержащий сложный белок в эритроцитах, связывающий кислород.")
            )
        )

        val geoModule = StudyModule(
            id = "seed_geo",
            title = "Мировая география: Страны и столицы",
            description = "Столицы государств всех континентов, географические рекорды и знаменитые мировые объекты.",
            category = "География",
            author = "QuizApp Geography",
            isVerified = true,
            colorHex = 0xFFF59E0B,
            cards = listOf(
                Flashcard("geo1", "seed_geo", "Канада — Столица", "Оттава (крупнейшие города по населению — Торонто и Монреаль)."),
                Flashcard("geo2", "seed_geo", "Австралия — Столица", "Канберра (компромисс между Сиднеем и Мельбурном)."),
                Flashcard("geo3", "seed_geo", "Бразилия — Столица", "Бразилиа (спроектирована Оскаром Нимейером в 1960 году)."),
                Flashcard("geo4", "seed_geo", "Япония — Столица", "Токио (крупнейшая городская агломерация планеты)."),
                Flashcard("geo5", "seed_geo", "Исландия — Столица", "Рейкьявик (самая северная столица независимого государства)."),
                Flashcard("geo6", "seed_geo", "Египет — Столица", "Каир (крупнейший мегаполис арабского мира на берегах Нила)."),
                Flashcard("geo7", "seed_geo", "Турция — Столица", "Анкара (Стамбул — крупнейший исторический и финансовый центр)."),
                Flashcard("geo8", "seed_geo", "ЮАР — Столицы", "Претория (административная), Кейптаун (законодательная), Блумфонтейн (судебная)."),
                Flashcard("geo9", "seed_geo", "Байкал", "Самое глубокое озеро на планете (1642 м) и крупнейший резервуар пресной воды."),
                Flashcard("geo10", "seed_geo", "Самая длинная река мира", "Нил (по традиционным измерениям, ~6650 км) или Амазонка (самая полноводная река)."),
                Flashcard("geo11", "seed_geo", "Самая высокая вершина Земли", "Эверест / Джомолунгма (8848.86 метров над уровнем моря в Гималаях)."),
                Flashcard("geo12", "seed_geo", "Самый крупный океан", "Тихий океан (занимает почти половину водной поверхности Земли)."),
                Flashcard("geo13", "seed_geo", "Самая сухая пустыня", "Атакама в Южной Америке (в некоторых районах осадки не выпадали веками)."),
                Flashcard("geo14", "seed_geo", "Марианская впадина", "Глубочайший океанический желоб Земли (~11 000 метров ниже уровня океана)."),
                Flashcard("geo15", "seed_geo", "Швейцария — Де-факто столица", "Берн (официально Федеральный город Швейцарской Конфедерации)."),
                Flashcard("geo16", "seed_geo", "Норвегия — Столица", "Осло (расположен в глубине Осло-фьорда)."),
                Flashcard("geo17", "seed_geo", "Индия — Столица", "Нью-Дели (район в составе национальной столичной территории Дели)."),
                Flashcard("geo18", "seed_geo", "Аргентина — Столица", "Буэнос-Айрес (расположен на западном берегу залива Ла-Плата)."),
                Flashcard("geo19", "seed_geo", "Самый большой остров планеты", "Гренландия (площадь свыше 2.1 миллиона квадратных километров)."),
                Flashcard("geo20", "seed_geo", "Самый высокий водопад", "Анхель в Венесуэле (высота непрерывного падения воды 979 метров)."),
                Flashcard("geo21", "seed_geo", "Испания — Столица", "Мадрид (географический и политический центр Пиренейского полуострова)."),
                Flashcard("geo22", "seed_geo", "Мадагаскар — Столица", "Антананариву (расположен в центральной горной части острова).")
            )
        )

        val historyModule = StudyModule(
            id = "seed_history",
            title = "История: Великие эпохи и цивилизации",
            description = "Ключевые события древнего мира, средневековья, нового времени и поворотные моменты человечества.",
            category = "История",
            author = "QuizApp History",
            isVerified = true,
            colorHex = 0xFF8B5CF6,
            cards = listOf(
                Flashcard("h1", "seed_history", "Падение Западной Римской империи", "476 год н.э. — низложение последнего римского императора Ромула Августула вождём Одоакром."),
                Flashcard("h2", "seed_history", "Великая хартия вольностей (Magna Carta)", "1215 год — документ, ограничивший власть английского короля и заложивший основы правового государства."),
                Flashcard("h3", "seed_history", "Падение Константинополя", "1453 год — взятие столицы Византии османскими войсками султана Мехмеда II, конец эпохи Средневековья."),
                Flashcard("h4", "seed_history", "Открытие Америки Колумбом", "1492 год — первая экспедиция Христофора Колумба достигла Багамских островов, начало эпохи Великих открытий."),
                Flashcard("h5", "seed_history", "Начало Реформации", "1517 год — Мартин Лютер прибил '95 тезисов' к дверям замковой церкви в Виттенберге."),
                Flashcard("h6", "seed_history", "Декларация независимости США", "4 июля 1776 года — принятие документа о независимости 13 североамериканских колоний от Великобритании."),
                Flashcard("h7", "seed_history", "Взятие Бастилии", "14 июля 1789 года — начало Великой французской революции, символическое свержение абсолютизма."),
                Flashcard("h8", "seed_history", "Битва при Ватерлоо", "18 июня 1815 года — окончательное поражение Наполеона Бонапарта в Бельгии от войск союзников."),
                Flashcard("h9", "seed_history", "Отмена крепостного права в России", "1861 год — манифест императора Александра II об освобождении крестьян от крепостной зависимости."),
                Flashcard("h10", "seed_history", "Первая мировая война", "1914–1918 годы — глобальный военный конфликт между Антантой и Центральными державами."),
                Flashcard("h11", "seed_history", "Создание Организации Объединенных Наций (ООН)", "24 октября 1945 года — вступление в силу Устава ООН для поддержания глобального мира и безопасности."),
                Flashcard("h12", "seed_history", "Первый полет человека в космос", "12 апреля 1961 года — Юрий Гагарин на космическом корабле 'Восток-1' совершил виток вокруг Земли."),
                Flashcard("h13", "seed_history", "Высадка человека на Луну", "20 июля 1969 года — астронавты Нил Армстронг и Базз Олдрин ступили на поверхность Луны (миссия Аполлон-11)."),
                Flashcard("h14", "seed_history", "Падение Берлинской стены", "9 ноября 1989 года — объединение разделенного Берлина и символ завершения 'холодной войны'."),
                Flashcard("h15", "seed_history", "Древний Египет: Розеттский камень", "Каменная плита с надписью на трёх языках, позволившая Жан-Франсуа Шампольону расшифровать иероглифы."),
                Flashcard("h16", "seed_history", "Эпоха Возрождения (Ренессанс)", "XIV–XVI века — эпоха расцвета гуманизма, науки и искусства в Европе (Леонардо да Винчи, Микеланджело)."),
                Flashcard("h17", "seed_history", "Изобретение книгопечатания", "Около 1440 года — Иоганн Гутенберг разработал станок с подвижными металлическими литерами."),
                Flashcard("h18", "seed_history", "Столетняя война", "1337–1453 годы — серия военных конфликтов между Англией и Францией за контроль над землями."),
                Flashcard("h19", "seed_history", "Куликовская битва", "8 сентября 1380 года — победа объединённых русских полков под командованием Дмитрия Донского."),
                Flashcard("h20", "seed_history", "Промышленная революция", "Переход во второй половине XVIII века от ручного ремесленного труда к машинному фабричному производству.")
            )
        )

        val spanishModule = StudyModule(
            id = "seed_spanish",
            title = "Español Práctico: Фразы для общения",
            description = "Самые важные испанские выражения для путешествий, приветствий, покупок и повседневных диалогов.",
            category = "Языки",
            author = "QuizApp Spanish",
            isVerified = true,
            colorHex = 0xFFFF6D00,
            cards = listOf(
                Flashcard("s1", "seed_spanish", "¿Cómo estás? / ¿Qué tal?", "Как дела? / Как поживаешь? (Разговорное приветствие).", exampleSentence = "¡Hola amigo! ¿Qué tal todo?"),
                Flashcard("s2", "seed_spanish", "Mucho gusto / Encantado", "Приятно познакомиться / Очень рад знакомству.", exampleSentence = "Me llamo Carlos, mucho gusto."),
                Flashcard("s3", "seed_spanish", "De nada", "Не за что / Пожалуйста (Ответ на благодарность 'Gracias').", exampleSentence = "— ¡Muchas gracias! — De nada."),
                Flashcard("s4", "seed_spanish", "Por favor", "Пожалуйста (при вежливой просьбе).", exampleSentence = "Una cuenta, por favor."),
                Flashcard("s5", "seed_spanish", "¿Cuánto cuesta esto?", "Сколько это стоит? (Узнать цену в магазине).", exampleSentence = "¿Cuánto cuesta esta camiseta, por favor?"),
                Flashcard("s6", "seed_spanish", "¿Dónde está...?", "Где находится...? (Спросить дорогу).", exampleSentence = "¿Dónde está la estación de metro más cercana?"),
                Flashcard("s7", "seed_spanish", "La cuenta, por favor", "Счёт, пожалуйста (В ресторане или кафе).", exampleSentence = "Camarero, la cuenta, por favor."),
                Flashcard("s8", "seed_spanish", "Disculpe / Perdón", "Извините / Прошу прощения (Для привлечения внимания или извинения).", exampleSentence = "Disculpe, ¿sabe qué hora es?"),
                Flashcard("s9", "seed_spanish", "No entiendo / No comprendo", "Я не понимаю.", exampleSentence = "Hablo poco español, no entiendo."),
                Flashcard("s10", "seed_spanish", "¿Habla inglés?", "Вы говорите по-английски?", exampleSentence = "Disculpe, ¿habla inglés?"),
                Flashcard("s11", "seed_spanish", "Buenos días", "Доброе утро! (Используется до обеда).", exampleSentence = "¡Buenos días a todos!"),
                Flashcard("s12", "seed_spanish", "Buenas tardes", "Добрый день / Добрый вечер (После обеда и до заката).", exampleSentence = "¡Buenas tardes, señor!"),
                Flashcard("s13", "seed_spanish", "Buenas noches", "Доброй ночи / Спокойной ночи.", exampleSentence = "Hasta mañana, buenas noches."),
                Flashcard("s14", "seed_spanish", "Hasta luego / Hasta pronto", "До скорого / До встречи.", exampleSentence = "Nos vemos mañana, ¡hasta luego!"),
                Flashcard("s15", "seed_spanish", "¿Me puede ayudar?", "Вы можете мне помочь?", exampleSentence = "Disculpe, ¿me puede ayudar con las maletas?"),
                Flashcard("s16", "seed_spanish", "Lo siento mucho", "Мне очень жаль / Простите.", exampleSentence = "Lo siento mucho por llegar tarde."),
                Flashcard("s17", "seed_spanish", "Tengo una reserva", "У меня бронь (В отеле или ресторане).", exampleSentence = "Hola, tengo una reserva a nombre de David."),
                Flashcard("s18", "seed_spanish", "Con permiso", "С вашего позволения / Разрешите пройти.", exampleSentence = "Con permiso, tengo que pasar."),
                Flashcard("s19", "seed_spanish", "¡Buen provecho!", "Приятного аппетита!", exampleSentence = "La cena está servida, ¡buen provecho!"),
                Flashcard("s20", "seed_spanish", "¿Qué hora es?", "Который час?", exampleSentence = "¿Qué hora es, por favor?")
            )
        )

        val geometryModule = StudyModule(
            id = "seed_geometry",
            title = "Стереометрия и формулы геометрии: 3D фигуры",
            description = "Формулы объема и площади поверхности конуса, цилиндра, сферы, пирамиды и призмы.",
            category = "Точные науки",
            author = "QuizApp Geometry",
            isVerified = true,
            colorHex = 0xFF10B981,
            cards = listOf(
                Flashcard("g1", "seed_geometry", "Объем конуса", "V = 1/3 · π · r² · h (Треть объема цилиндра с тем же основанием и высотой).", diagramType = "cone"),
                Flashcard("g2", "seed_geometry", "Объем цилиндра", "V = π · r² · h (Произведение площади круга в основании на высоту).", diagramType = "cone"),
                Flashcard("g3", "seed_geometry", "Объем сферы (шара)", "V = 4/3 · π · r³ (Четыре трети пи на куб радиуса).", diagramType = "cone"),
                Flashcard("g4", "seed_geometry", "Площадь сферы", "S = 4 · π · r² (В четыре раза больше площади круга того же радиуса).", diagramType = "cone"),
                Flashcard("g5", "seed_geometry", "Боковая площадь конуса", "S_бок = π · r · l (где l — образующая конуса: l = √(r² + h²)).", diagramType = "cone"),
                Flashcard("g6", "seed_geometry", "Объем пирамиды", "V = 1/3 · S_осн · h (Одна треть произведения площади основания на высоту)."),
                Flashcard("g7", "seed_geometry", "Теорема Пифагора", "a² + b² = c² (В прямоугольном треугольнике квадрат гипотенузы равен сумме квадратов катетов)."),
                Flashcard("g8", "seed_geometry", "Площадь круга", "S = π · r² (где r — радиус, π ≈ 3.14159)."),
                Flashcard("g9", "seed_geometry", "Длина окружности", "C = 2 · π · r = π · d (где d — диаметр круга)."),
                Flashcard("g10", "seed_geometry", "Площадь треугольника", "S = 1/2 · a · h_a (Половина произведения основания на высоту)."),
                Flashcard("g11", "seed_geometry", "Формула Герона", "S = √(p · (p - a) · (p - b) · (p - c)), где p = (a + b + c)/2 — полупериметр."),
                Flashcard("g12", "seed_geometry", "Площадь трапеции", "S = (a + b) / 2 · h (Произведение полусуммы оснований на высоту)."),
                Flashcard("g13", "seed_geometry", "Объем прямоугольного параллелепипеда", "V = a · b · c (Произведение длины, ширины и высоты)."),
                Flashcard("g14", "seed_geometry", "Диагональ куба", "d = a · √3 (где a — длина ребра куба)."),
                Flashcard("g15", "seed_geometry", "Площадь правильного шестиугольника", "S = (3√3 / 2) · a² (Состоит из шести правильных треугольников)."),
                Flashcard("g16", "seed_geometry", "Теорема косинусов", "c² = a² + b² - 2ab · cos(γ) (Обобщение теоремы Пифагора для любого треугольника).")
            )
        )

        val physicsModule = StudyModule(
            id = "seed_physics",
            title = "Общая физика и законы природы",
            description = "Основные формулы механики, термодинамики, электромагнетизма и оптики.",
            category = "Точные науки",
            author = "QuizApp Physics",
            isVerified = true,
            colorHex = 0xFFEF4444,
            cards = listOf(
                Flashcard("p1", "seed_physics", "Второй закон Ньютона", "F = m · a (Сила равна произведению массы тела на его ускорение)."),
                Flashcard("p2", "seed_physics", "Закон всемирного тяготения", "F = G · (m₁ · m₂) / r² (Сила гравитационного притяжения между двумя телами)."),
                Flashcard("p3", "seed_physics", "Кинетическая энергия", "E_к = (m · v²) / 2 (Энергия движения тела массой m со скоростью v)."),
                Flashcard("p4", "seed_physics", "Потенциальная энергия в поле тяжести", "E_п = m · g · h (где g ≈ 9.8 м/с² — ускорение свободного падения)."),
                Flashcard("p5", "seed_physics", "Закон сохранения энергии", "В изолированной системе полная механическая энергия остается постоянной во времени."),
                Flashcard("p6", "seed_physics", "Закон Ома для участка цепи", "I = U / R (Сила тока прямо пропорциональна напряжению и обратно пропорциональна сопротивлению)."),
                Flashcard("p7", "seed_physics", "Мощность электрического тока", "P = U · I = I² · R = U² / R (Скорость выделения или потребления энергии)."),
                Flashcard("p8", "seed_physics", "Закон Джоуля — Ленца", "Q = I² · R · t (Количество теплоты, выделяемое проводником с током)."),
                Flashcard("p9", "seed_physics", "Закон Архимеда", "F_А = ρ_ж · g · V_погр (Выталкивающая сила равна весу вытесненной телом жидкости)."),
                Flashcard("p10", "seed_physics", "Уравнение Менделеева — Клапейрона", "P · V = (m / M) · R · T = ν · R · T (Уравнение состояния идеального газа)."),
                Flashcard("p11", "seed_physics", "Первый закон термодинамики", "ΔU = Q + A (Изменение внутренней энергии равно сумме переданного тепла и совершенной работы)."),
                Flashcard("p12", "seed_physics", "Скорость света в вакууме", "c ≈ 3 · 10⁸ м/с (Фундаментальная физическая константа, предел скорости в космосе)."),
                Flashcard("p13", "seed_physics", "Формула Планка", "E = h · ν (Энергия кванта света пропорциональна его частоте, где h — постоянная Планка)."),
                Flashcard("p14", "seed_physics", "Эквивалентность массы и энергии", "E = m · c² (Знаменитая релятивистская формула Альберта Эйнштейна)."),
                Flashcard("p15", "seed_physics", "Период математического маятника", "T = 2π · √(L / g) (Формула Гюйгенса для периода малых колебаний)."),
                Flashcard("p16", "seed_physics", "Закон Кулона", "F = k · (|q₁| · |q₂|) / r² (Сила взаимодействия двух неподвижных точечных зарядов)."),
                Flashcard("p17", "seed_physics", "Импульс тела (Количество движения)", "p = m · v (Векторная величина, равная произведению массы на скорость)."),
                Flashcard("p18", "seed_physics", "Давление", "P = F / S (Отношение силы, действующей перпендикулярно поверхности, к площади этой поверхности).")
            )
        )

        return listOf(
            englishModule,
            SeedEnglishModules.createA1Module(),
            SeedEnglishModules.createA2Module(),
            SeedEnglishModules.createOxford3000Module(),
            itModule,
            anatomyModule,
            geoModule,
            historyModule,
            spanishModule,
            geometryModule,
            physicsModule
        )
    }

}
