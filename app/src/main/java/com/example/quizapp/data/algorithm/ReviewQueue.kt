package com.example.quizapp.data.algorithm

import com.example.quizapp.data.model.AppLanguage
import com.example.quizapp.data.model.CardMasteryStatus
import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.StudyModule

/**
 * Единственное место, где решается «пора ли повторять карточку».
 *
 * Логика чистая (без Android и без Compose) и принимает текущее время параметром, поэтому
 * полностью тестируется. Ни главный экран, ни библиотека, ни экран модуля не должны сами
 * сравнивать [Flashcard.nextReviewTimestamp] со временем — они берут готовый [ReviewSnapshot].
 */

/** Четыре взаимоисключающие категории карточки. Любая карточка в любой момент — ровно в одной. */
enum class CardStudyCategory {
    /** Ещё ни разу не изучалась. */
    NEW,

    /** В процессе изучения: уже отвечали, но карточка не закреплена и срок повторения ещё не наступил. */
    LEARNING,

    /** Срок интервального повторения наступил (независимо от статуса NOT_STUDIED/LEARNING/MASTERED). */
    DUE,

    /** Закреплена, следующее повторение запланировано на будущее. */
    WAITING
}

/** Карточка, которую пора повторить, вместе с информацией об исходном модуле. */
data class DueCard(
    /** Карточка; [Flashcard.moduleId] принудительно равен id модуля, в котором она реально лежит. */
    val card: Flashcard,
    val moduleId: String,
    val moduleTitle: String,
    val moduleColorHex: Long,
    /** Момент, на который было назначено повторение. */
    val dueTimestamp: Long,
    /** Насколько карточка просрочена (мс, ≥ 0). */
    val overdueMs: Long,
    /** Карточка на коротком шаге повторного изучения после AGAIN. */
    val isRelearning: Boolean
)

/** Сколько карточек к повторению в одном модуле. */
data class DueModuleSummary(
    val moduleId: String,
    val moduleTitle: String,
    val moduleColorHex: Long,
    val dueCount: Int,
    val totalCards: Int
)

/** Разбивка карточек одного модуля по категориям. */
data class ModuleReviewStats(
    val newCount: Int = 0,
    val learningCount: Int = 0,
    val dueCount: Int = 0,
    val waitingCount: Int = 0
) {
    val total: Int get() = newCount + learningCount + dueCount + waitingCount
}

/**
 * Снимок очереди повторений на момент [nowMs]. Неизменяемый: при наступлении срока
 * репозиторий просто строит новый снимок, и все экраны обновляются от одного источника.
 */
data class ReviewSnapshot(
    val nowMs: Long = 0L,
    /** Все карточки к повторению, отсортированные по приоритету (самые срочные — первыми). */
    val dueCards: List<DueCard> = emptyList(),
    /** Модули с карточками к повторению: больше карточек — выше. */
    val dueModules: List<DueModuleSummary> = emptyList(),
    /** Статистика по категориям для каждого модуля (по id модуля). */
    val moduleStats: Map<String, ModuleReviewStats> = emptyMap(),
    /** Ближайший будущий срок повторения среди всех карточек; null — запланированных нет. */
    val nextDueTimestamp: Long? = null
) {
    val totalDue: Int get() = dueCards.size
    val dueModulesCount: Int get() = dueModules.size
    val isEmpty: Boolean get() = dueCards.isEmpty()

    fun dueCountFor(moduleId: String): Int = moduleStats[moduleId]?.dueCount ?: 0

    fun statsFor(moduleId: String): ModuleReviewStats = moduleStats[moduleId] ?: ModuleReviewStats()

    /** Карточки к повторению (в порядке приоритета): все модули либо один модуль. */
    fun cardsFor(moduleId: String? = null): List<DueCard> =
        if (moduleId == null) dueCards else dueCards.filter { it.moduleId == moduleId }
}

object ReviewQueue {

    /** Срок повторения наступил: расписание есть (> 0) и оно не позже [nowMs]. */
    fun isDue(card: Flashcard, nowMs: Long): Boolean =
        card.nextReviewTimestamp > 0L && card.nextReviewTimestamp <= nowMs

    /**
     * Карточка ни разу не изучалась: нет ни одного ответа, расписания, ошибок и флага «повторить».
     * Забытая (AGAIN) или уже отвеченная карточка новой не считается никогда.
     */
    fun isNew(card: Flashcard): Boolean =
        card.reviewCount == 0 &&
            card.lastStudiedTimestamp == 0L &&
            card.repetitions == 0 &&
            card.lapses == 0 &&
            card.masteryScore == 0 &&
            !card.isMastered &&
            !card.needsReview &&
            card.nextReviewTimestamp == 0L

    /** Категория карточки. Порядок проверок гарантирует, что «новая» и «к повторению» не пересекаются. */
    fun categoryOf(card: Flashcard, nowMs: Long): CardStudyCategory = when {
        isDue(card, nowMs) -> CardStudyCategory.DUE
        isNew(card) -> CardStudyCategory.NEW
        card.status != CardMasteryStatus.MASTERED -> CardStudyCategory.LEARNING
        else -> CardStudyCategory.WAITING
    }

    /** Карточка на коротком шаге повторного изучения после AGAIN (интервал сброшен, есть ошибки). */
    fun isRelearning(card: Flashcard): Boolean =
        card.lapses > 0 && card.repetitions == 0 && card.intervalDays == 0

    /**
     * Приоритет повторения (меньше — раньше):
     * 1. карточки на повторном изучении после AGAIN;
     * 2. более просроченные относительно собственного интервала;
     * 3. с меньшим Ease Factor (труднее запоминаются);
     * 4. по id — для стабильного порядка.
     */
    private val priorityComparator: Comparator<DueCard> =
        compareByDescending<DueCard> { it.isRelearning }
            .thenByDescending { overdueRatio(it) }
            .thenBy { it.card.easeFactor }
            .thenBy { it.moduleId }
            .thenBy { it.card.id }

    private fun overdueRatio(due: DueCard): Double {
        val intervalMs = due.card.intervalDays.coerceAtLeast(1) * SpacedRepetitionEngine.DAY_MS
        return due.overdueMs.toDouble() / intervalMs.toDouble()
    }

    /** Карточки одного модуля, у которых срок повторения наступил. */
    fun dueCardsOf(module: StudyModule, nowMs: Long): List<Flashcard> =
        module.cards.filter { isDue(it, nowMs) }

    /** Разбивка карточек списка по категориям. */
    fun statsOf(cards: List<Flashcard>, nowMs: Long): ModuleReviewStats {
        var n = 0
        var l = 0
        var d = 0
        var w = 0
        for (c in cards) {
            when (categoryOf(c, nowMs)) {
                CardStudyCategory.NEW -> n++
                CardStudyCategory.LEARNING -> l++
                CardStudyCategory.DUE -> d++
                CardStudyCategory.WAITING -> w++
            }
        }
        return ModuleReviewStats(newCount = n, learningCount = l, dueCount = d, waitingCount = w)
    }

    /**
     * Строит снимок очереди по ВСЕМ модулям за один проход.
     * [excludedModuleIds] — модули, убранные пользователем из повторений: их карточки не попадают в очередь
     * (dueCards / dueModules) и не задают ближайший срок; статистика самого модуля при этом считается как обычно.
     */
    fun build(modules: List<StudyModule>, nowMs: Long, excludedModuleIds: Set<String> = emptySet()): ReviewSnapshot {
        val due = ArrayList<DueCard>()
        val summaries = ArrayList<DueModuleSummary>()
        val stats = HashMap<String, ModuleReviewStats>(modules.size * 2)
        var nextFuture: Long? = null

        for (mod in modules) {
            val excluded = mod.id in excludedModuleIds
            var dueInModule = 0
            var n = 0
            var l = 0
            var w = 0
            for (card in mod.cards) {
                if (!excluded && card.nextReviewTimestamp > nowMs && (nextFuture == null || card.nextReviewTimestamp < nextFuture)) {
                    nextFuture = card.nextReviewTimestamp
                }
                when (categoryOf(card, nowMs)) {
                    CardStudyCategory.DUE -> {
                        dueInModule++
                        if (!excluded) due.add(
                            DueCard(
                                card = if (card.moduleId == mod.id) card else card.copy(moduleId = mod.id),
                                moduleId = mod.id,
                                moduleTitle = mod.title,
                                moduleColorHex = mod.colorHex,
                                dueTimestamp = card.nextReviewTimestamp,
                                overdueMs = (nowMs - card.nextReviewTimestamp).coerceAtLeast(0L),
                                isRelearning = isRelearning(card)
                            )
                        )
                    }
                    CardStudyCategory.NEW -> n++
                    CardStudyCategory.LEARNING -> l++
                    CardStudyCategory.WAITING -> w++
                }
            }
            stats[mod.id] = ModuleReviewStats(newCount = n, learningCount = l, dueCount = dueInModule, waitingCount = w)
            if (dueInModule > 0 && !excluded) {
                summaries.add(
                    DueModuleSummary(
                        moduleId = mod.id,
                        moduleTitle = mod.title,
                        moduleColorHex = mod.colorHex,
                        dueCount = dueInModule,
                        totalCards = mod.cards.size
                    )
                )
            }
        }

        due.sortWith(priorityComparator)
        summaries.sortWith(compareByDescending<DueModuleSummary> { it.dueCount }.thenBy { it.moduleTitle.lowercase() })
        return ReviewSnapshot(
            nowMs = nowMs,
            dueCards = due,
            dueModules = summaries,
            moduleStats = stats,
            nextDueTimestamp = nextFuture
        )
    }

    /**
     * Карточки для сессии повторения: либо из всех модулей, либо из одного. Список «замораживается»
     * в момент старта сессии — карточка, оценённая во время сессии, не пропадает из неё на полпути.
     */
    fun sessionCards(snapshot: ReviewSnapshot, moduleId: String? = null, limit: Int? = null): List<Flashcard> {
        val cards = snapshot.cardsFor(moduleId).map { it.card }
        return if (limit != null && limit > 0) cards.take(limit) else cards
    }
}

/** Форматирование интервала для подписей на кнопках оценки: «10 мин», «1 д», «3 нед», «2 мес», «1 г». */
object ReviewIntervalFormat {
    fun format(delayMs: Long, lang: AppLanguage = AppLanguage.RU): String {
        val minutes = (delayMs / SpacedRepetitionEngine.MINUTE_MS).coerceAtLeast(1L)
        val (min, hour, day, week, month, year) = when (lang) {
            AppLanguage.RU -> UnitLabels("мин", "ч", "д", "нед", "мес", "г")
            AppLanguage.EN -> UnitLabels("min", "h", "d", "w", "mo", "y")
            AppLanguage.ES -> UnitLabels("min", "h", "d", "sem", "mes", "a")
        }
        return when {
            minutes < 60L -> "$minutes $min"
            minutes < 24L * 60L -> "${minutes / 60L} $hour"
            else -> {
                val days = minutes / (24L * 60L)
                when {
                    days < 14L -> "$days $day"
                    days < 60L -> "${days / 7L} $week"
                    days < 365L -> "${days / 30L} $month"
                    else -> "${days / 365L} $year"
                }
            }
        }
    }

    private data class UnitLabels(
        val min: String,
        val hour: String,
        val day: String,
        val week: String,
        val month: String,
        val year: String
    )
}
