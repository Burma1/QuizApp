package com.example.quizapp.data.model

enum class AppLanguage(val displayName: String, val code: String, val flagEmoji: String) {
    RU("Русский", "ru", "🇷🇺"),
    EN("English", "en", "🇬🇧"),
    ES("Español", "es", "🇪🇸")
}

enum class AppThemeMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark")
}

enum class AppColorTheme(
    val key: String,
    val titleRu: String,
    val titleEn: String,
    val titleEs: String,
    val previewHex: Long
) {
    SYSTEM("system", "Динамический (Система)", "Dynamic (System)", "Dinámico (Sistema)", 0xFF4F46E5),
    INDIGO("indigo", "Индиго", "Indigo", "Índigo", 0xFF4355B9),
    OCEAN("ocean", "Океан", "Ocean", "Océano", 0xFF006493),
    EMERALD("emerald", "Изумруд", "Emerald", "Esmeralda", 0xFF006C4C),
    VIOLET("violet", "Аметист", "Violet", "Violeta", 0xFF6750A4),
    ROSE("rose", "Рубин", "Rose", "Rubí", 0xFF9C4146),
    CUSTOM("custom", "Свой", "Custom", "Propio", 0xFF22C55E);

    val seedColorHex: Long
        get() = previewHex

    fun label(lang: AppLanguage): String = when (lang) {
        AppLanguage.RU -> titleRu
        AppLanguage.EN -> titleEn
        AppLanguage.ES -> titleEs
    }
}

enum class CardMasteryStatus {
    NOT_STUDIED, // Не изучено / Требует повторения
    LEARNING,    // Изучено (на этапе закрепления, 1 правильный сеанс)
    MASTERED     // Усвоено (2+ успешных сеанса)
}

enum class AiProvider(
    val displayName: String,
    val defaultModel: String,
    val availableModels: List<String>
) {
    GOOGLE_GEMINI(
        displayName = "Google Gemini",
        defaultModel = "gemini-3.8-flash",
        availableModels = listOf(
            "gemini-3.8-flash",
            "gemini-3.5-flash-lite",
            "gemini-2.5-flash",
            "gemini-2.5-pro",
            "gemini-2.0-flash",
            "gemini-2.0-flash-lite",
            "gemini-1.5-pro",
            "gemini-1.5-flash"
        )
    ),
    OPENAI(
        displayName = "OpenAI",
        defaultModel = "gpt-4o-mini",
        availableModels = listOf(
            "gpt-4o-mini",
            "gpt-4o",
            "gpt-4.1-mini",
            "gpt-4.1",
            "o3-mini",
            "gpt-3.5-turbo"
        )
    ),
    ANTHROPIC(
        displayName = "Anthropic Claude",
        defaultModel = "claude-3-5-sonnet-20241022",
        availableModels = listOf(
            "claude-3-5-sonnet-20241022",
            "claude-3-7-sonnet-20250219",
            "claude-3-5-haiku-20241022",
            "claude-3-opus-20240229"
        )
    ),
    DEEPSEEK(
        displayName = "DeepSeek",
        defaultModel = "deepseek-chat",
        availableModels = listOf(
            "deepseek-chat",
            "deepseek-reasoner"
        )
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        defaultModel = "google/gemini-3.8-flash",
        availableModels = listOf(
            "google/gemini-3.8-flash",
            "google/gemini-3.5-flash-lite",
            "google/gemini-2.5-flash",
            "openai/gpt-4o-mini",
            "anthropic/claude-3.5-sonnet",
            "deepseek/deepseek-chat",
            "meta-llama/llama-3.3-70b-instruct"
        )
    )
}

data class AiProfile(
    val id: String,
    val orderNumber: Int,
    val name: String,
    val provider: AiProvider,
    val apiKey: String = "",
    val modelId: String = provider.defaultModel,
    /** Список моделей, загруженный с сервера провайдера для этого профиля (хранится в данных приложения). */
    val fetchedModels: List<String> = emptyList(),
    /** Свой адрес сервера с тем же API, что у [provider]. Пусто — адрес провайдера. */
    val baseUrl: String = "",
    /** Дополнение к промпту репетитора в чате. */
    val extraPrompt: String = ""
) {
    /** Локальные серверы работают без ключа, а проверки перед запросом ждут непустой. */
    val requestKey: String
        get() = apiKey.trim().ifEmpty { if (baseUrl.isBlank()) "" else com.example.quizapp.data.ai.AiEndpoint.NO_KEY }
}

enum class LearnStudyGoal {
    EXAM_PREP,    // Хорошо подготовиться к экзамену (интенсивное адаптивное повторение + тест и письмо)
    MEMORIZE_ALL  // Запомнить весь материал (глубокое интервальное усвоение по алгоритму Anki SM-2)
}

enum class AnkiGrade(val quality: Int) {
    AGAIN(0), // Снова (< 1 мин, повтор в текущем и следующем блоке)
    HARD(3),
    GOOD(4),
    EASY(5)
}

/** Подпись стороны карточки, на которой текст заменён картинкой. */
const val IMAGE_SIDE_LABEL = "🖼 Картинка"

data class Flashcard(
    val id: String,
    val moduleId: String,
    val term: String,
    val definition: String,
    val diagramType: String? = null, // "cone", "heart", "dna", "wind"
    val exampleSentence: String? = null,
    val isMastered: Boolean = false,
    val masteryScore: Int = if (isMastered) 2 else 0, // 0 = Не изучено, 1 = Изучено, 2+ = Усвоено
    val reviewCount: Int = 0,
    val needsReview: Boolean = false,
    val isStarred: Boolean = false,
    val lastStudiedTimestamp: Long = 0L,
    val easeFactor: Float = 2.5f,
    val intervalDays: Int = 0,
    val repetitions: Int = 0,
    val lapses: Int = 0,
    val nextReviewTimestamp: Long = 0L,
    /**
     * Относительный путь к картинке карточки внутри папки приложения, например `card_images/<uuid>.jpg`.
     * Сами файлы лежат в одной папке (см. CardImageStore); null — у карточки нет картинки.
     */
    val imagePath: String? = null,
    /** На какой стороне показывать картинку: false — на лицевой (вместе с термином), true — на обратной. */
    val imageOnBack: Boolean = false
) {
    /**
     * Ключ карточки в сессии, где смешаны модули: id в разных модулях может совпасть (короткие id встроенных
     * модулей, ручные правки, восстановленные копии), поэтому сравнивать карточки сессии нужно по паре «модуль + id».
     */
    val sessionKey: String
        get() = "$moduleId\u0000$id"

    val hasImage: Boolean
        get() = !imagePath.isNullOrBlank()

    /** Картинка стоит на лицевой стороне и может заменять термин. */
    val imageReplacesTerm: Boolean
        get() = hasImage && !imageOnBack

    /** Картинка стоит на обратной стороне и может заменять определение. */
    val imageReplacesDefinition: Boolean
        get() = hasImage && imageOnBack

    /**
     * Карточка заполнена: термин и определение вписаны, либо сторону заменяет картинка
     * (картинка на лицевой стороне — можно не вписывать термин, на обратной — определение).
     */
    val isFilled: Boolean
        get() = (term.isNotBlank() || imageReplacesTerm) &&
            (definition.isNotBlank() || imageReplacesDefinition)

    /** Термин как строка для списков, тестов и вариантов ответа: если он заменён картинкой — подпись-заменитель. */
    val termText: String
        get() = term.ifBlank { if (hasImage) IMAGE_SIDE_LABEL else "" }

    /** Определение как строка для списков, тестов и вариантов ответа (см. [termText]). */
    val definitionText: String
        get() = definition.ifBlank { if (hasImage) IMAGE_SIDE_LABEL else "" }

    val status: CardMasteryStatus
        get() = when {
            masteryScore >= 2 || isMastered -> CardMasteryStatus.MASTERED
            masteryScore == 1 -> CardMasteryStatus.LEARNING
            else -> CardMasteryStatus.NOT_STUDIED
        }
}

/** Изменение картинки карточки при редактировании: path == null — убрать картинку. */
data class CardImageUpdate(
    val path: String?,
    val onBack: Boolean = false
)

data class StudyModule(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val author: String = "QuizApp",
    val isVerified: Boolean = true,
    val colorHex: Long = 0xFF4355B9,
    val cards: List<Flashcard>,
    val createdTimestamp: Long = System.currentTimeMillis(),
    val lastStudiedTimestamp: Long = 0L,
    val isBookmarked: Boolean = false,
    val lastOpenedTimestamp: Long = 0L,
    /**
     * Момент последнего изменения СОДЕРЖИМОГО модуля (название, описание, карточки).
     * Прогресс изучения и перенос между папками сюда не входят.
     */
    val lastModifiedTimestamp: Long = createdTimestamp
) {
    /**
     * Момент последнего реального использования модуля: открытие пользователем
     * либо последнее изучение любой из карточек (для тех, у кого история открытий ещё пуста).
     * Создание/импорт модуля сюда НЕ входит.
     */
    val lastActivityTimestamp: Long
        get() = maxOf(lastOpenedTimestamp, cards.maxOfOrNull { it.lastStudiedTimestamp } ?: 0L)

    val notStudiedCount: Int = cards.count { it.status == CardMasteryStatus.NOT_STUDIED }
    val learningCount: Int = cards.count { it.status == CardMasteryStatus.LEARNING }
    val masteredCount: Int = cards.count { it.status == CardMasteryStatus.MASTERED }
    /**
     * Устаревший показатель «в процессе изучения» (флаг needsReview или статус LEARNING). Он не зависит от времени
     * и НЕ означает «срок повторения наступил». Для очереди повторений используйте ReviewSnapshot / ReviewQueue.
     */
    val needsReviewCount: Int = cards.count { it.needsReview || it.status == CardMasteryStatus.LEARNING }
    val starredCount: Int = cards.count { it.isStarred }
    val completionPercent: Int = if (cards.isEmpty()) 0 else {
        val totalPoints = cards.size * 2
        val earnedPoints = cards.sumOf {
            when (it.status) {
                CardMasteryStatus.MASTERED -> 2
                CardMasteryStatus.LEARNING -> 1
                CardMasteryStatus.NOT_STUDIED -> 0
            }
        }
        ((earnedPoints * 100) / totalPoints).coerceIn(0, 100)
    }
}

data class DatabaseRestoreResult(
    val totalModules: Int,
    val customModulesCount: Int,
    val totalCards: Int,
    val masteredCards: Int,
    val learningCards: Int,
    val needsReviewCards: Int,
    val starredCards: Int,
    val foldersCount: Int,
    /** Сколько карточек сейчас просрочено по расписанию SM-2 (срок повторения наступил). */
    val dueCards: Int = 0
)

data class UserStudyStats(
    val streakDays: Int = 1,
    val dailyGoal: Int = 20,
    val todayStudied: Int = 0,
    val totalCardsLearned: Int = 0
)

enum class ChatAttachmentType {
    IMAGE,
    FILE
}

data class ChatAttachment(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String,
    val mimeType: String,
    val type: ChatAttachmentType,
    val uriString: String? = null,
    val base64Data: String? = null,
    val pdfPageImagesBase64: List<String> = emptyList(),
    val extractedText: String? = null,
    val sizeBytes: Long = 0L
)

/** Статус одного шага (вызова инструмента) в работе агента. */
enum class AgentStepStatus {
    RUNNING,
    DONE,
    ERROR,
    AWAITING_APPROVAL,
    DENIED
}

/** Один шаг агента, показываемый пользователю в ленте действий. */
data class AgentStep(
    val id: String,
    val tool: String,
    val title: String,
    val status: AgentStepStatus,
    val detail: String? = null
)

/** Запрос подтверждения опасного действия (удаление модулей, массовое удаление карточек). */
data class AgentApproval(
    val id: String,
    val title: String,
    val details: List<String> = emptyList()
)

/** Модуль, который агент создал или изменил (для кнопок «Открыть»). */
data class TouchedModule(
    val id: String,
    val title: String
)

data class ChatMessage(
    val id: String,
    val text: String,
    val isUser: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
    val isGenerating: Boolean = false,
    val attachments: List<ChatAttachment> = emptyList(),
    // Поля агента (только для сообщений ассистента)
    val steps: List<AgentStep> = emptyList(),
    val approval: AgentApproval? = null,
    val touchedModules: List<TouchedModule> = emptyList(),
    val canUndo: Boolean = false,
    val isUndone: Boolean = false,
    /** Номер текущей попытки запроса к ИИ после серверного сбоя (2, 3, …); 0 — повторов нет. */
    val retryAttempt: Int = 0
)

data class MagicNotesResult(
    val title: String,
    val summary: String,
    val bullets: List<String>,
    val cards: List<Flashcard>
)
