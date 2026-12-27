package com.example.quizapp.data.algorithm

import com.example.quizapp.data.model.AnkiGrade
import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.LearnStudyGoal
import kotlin.math.max
import kotlin.math.roundToInt

enum class LearnQuestionType {
    MULTIPLE_CHOICE,
    WRITTEN
}

data class LearnStepItem(
    val card: Flashcard,
    val questionType: LearnQuestionType,
    val isRetryInBlock: Boolean = false
)

/**
 * Anki SM-2 & Block-of-8 Adaptive Study Engine.
 *
 * Implements:
 * 1. Anki SM-2 calculation (Ease Factor, Interval Days, Repetitions, Lapses, Next Review Timestamp).
 * 2. Block-by-8 chunking for both Flashcards and Learn modes.
 * 3. Missed-card re-queueing across subsequent blocks so mistaken cards are repeated until mastered.
 * 4. Two-stage Learn block generation:
 *    - Stage 1: Multiple-choice recognition (тест-выбор) for the cards in the 8-card block.
 *    - Stage 2: Written recall (ввод на клавиатуре) for a subset of those tested cards.
 */
object SpacedRepetitionEngine {

    const val BLOCK_SIZE = 8
    const val MIN_EASE_FACTOR = 1.3f
    const val DEFAULT_EASE_FACTOR = 2.5f
    /** Верхняя граница интервала: даже хорошо выученная карточка возвращается хотя бы раз в год. */
    const val MAX_INTERVAL_DAYS = 365
    /** Через сколько минут после AGAIN карточка снова становится «просроченной» (повторное изучение). */
    const val RELEARN_DELAY_MINUTES = 10
    const val DAY_MS = 24 * 60 * 60 * 1000L
    const val MINUTE_MS = 60 * 1000L
    /** За сколько до срока ответ ещё считается повторением вовремя (занятия в разное время суток). */
    const val EARLY_TOLERANCE_MS = 12 * 60 * MINUTE_MS

    /**
     * Приводит SM-2-поля карточки к допустимым значениям (старые данные, импорт, ручная правка JSON):
     * - easeFactor: NaN/∞/меньше минимума → в допустимый диапазон;
     * - intervalDays, repetitions, lapses, reviewCount: не отрицательные, интервал не больше [MAX_INTERVAL_DAYS];
     * - nextReviewTimestamp: отрицательное значение → 0 («расписания нет»).
     *
     * Прогресс НЕ сбрасывается, а нулевое расписание (nextReviewTimestamp == 0) НЕ заменяется
     * выдуманной датой: у старых карточек просто нет расписания, и они не считаются просроченными,
     * пока пользователь не оценит их в первый раз.
     */
    fun sanitize(card: Flashcard): Flashcard {
        val ease = when {
            card.easeFactor.isNaN() || card.easeFactor.isInfinite() -> DEFAULT_EASE_FACTOR
            card.easeFactor < MIN_EASE_FACTOR -> MIN_EASE_FACTOR
            else -> card.easeFactor
        }
        val interval = card.intervalDays.coerceIn(0, MAX_INTERVAL_DAYS)
        val reps = card.repetitions.coerceAtLeast(0)
        val lapses = card.lapses.coerceAtLeast(0)
        val reviewCount = card.reviewCount.coerceAtLeast(0)
        val last = card.lastStudiedTimestamp.coerceAtLeast(0L)
        var next = card.nextReviewTimestamp.coerceAtLeast(0L)
        // Старые карточки с интервалом в годы подтягиваются к верхней границе вместе со сроком
        if (last > 0L) next = minOf(next, last + MAX_INTERVAL_DAYS * DAY_MS)
        val unchanged = ease == card.easeFactor && interval == card.intervalDays && reps == card.repetitions &&
            lapses == card.lapses && reviewCount == card.reviewCount && next == card.nextReviewTimestamp &&
            last == card.lastStudiedTimestamp
        return if (unchanged) card else card.copy(
            easeFactor = ease,
            intervalDays = interval,
            repetitions = reps,
            lapses = lapses,
            reviewCount = reviewCount,
            nextReviewTimestamp = next,
            lastStudiedTimestamp = last
        )
    }

    /**
     * Updates a card according to the Anki SM-2 spaced repetition algorithm.
     *
     * - AGAIN: забыли. Повторения обнуляются, прежний интервал НЕ сохраняется (intervalDays = 0),
     *   lapses + 1, ease −0.20 (повторный AGAIN на шаге повторного изучения lapse и ease не меняет), карточка уходит на повторное изучение с коротким шагом
     *   ([RELEARN_DELAY_MINUTES] мин), masteryScore = 0 — «забытая» карточка не остаётся MASTERED.
     * - HARD: вспомнили с трудом. Интервал растёт медленнее (×1.2), ease −0.14.
     * - GOOD: стандартный рост (×ease), ease без изменений.
     * - EASY: быстрый рост (×ease×1.3), ease +0.10.
     *
     * Для первых двух успешных повторений используются фиксированные шаги (GOOD: 1 → 4 дня,
     * HARD: 1 → 3 дня, EASY: 3 → 6 дней). Успешный ответ всегда даёт интервал минимум 1 день
     * и строго больше предыдущего (на стадии ≥ 3 повторений).
     */
    fun applyAnkiReview(
        card: Flashcard,
        grade: AnkiGrade,
        nowMs: Long = System.currentTimeMillis()
    ): Flashcard {
        val base = sanitize(card)
        val now = nowMs.coerceAtLeast(0L)
        val q = grade.quality
        return if (q < 3) {
            // Карточка уже на шаге повторного изучения (после предыдущего AGAIN): повторная ошибка
            // продлевает шаг, но не штрафует Ease Factor и не добавляет lapse второй раз — иначе
            // одна забытая карточка за сеанс (тест → письмо → повтор) получила бы несколько lapses.
            val alreadyRelearning = base.needsReview && base.repetitions == 0 && base.intervalDays == 0
            val newEase = if (alreadyRelearning) base.easeFactor else max(MIN_EASE_FACTOR, base.easeFactor - 0.20f)
            base.copy(
                masteryScore = 0,
                isMastered = false,
                needsReview = true,
                reviewCount = base.reviewCount + 1,
                lastStudiedTimestamp = now,
                easeFactor = newEase,
                intervalDays = 0,
                repetitions = 0,
                lapses = if (alreadyRelearning) base.lapses else base.lapses + 1,
                nextReviewTimestamp = now + RELEARN_DELAY_MINUTES * MINUTE_MS
            )
        } else if (base.repetitions > 0 && !base.needsReview && base.nextReviewTimestamp - now > EARLY_TOLERANCE_MS) {
            // Досрочный верный ответ: прогресс учитывается, расписание (интервал, срок, ease) не меняется
            val score = (base.masteryScore + if (grade == AnkiGrade.EASY) 2 else 1).coerceAtMost(2)
            base.copy(
                masteryScore = score,
                isMastered = score >= 2,
                reviewCount = base.reviewCount + 1,
                lastStudiedTimestamp = now
            )
        } else {
            val newReps = base.repetitions + 1
            val prevInterval = base.intervalDays.coerceAtLeast(1)
            val rawInterval = when (newReps) {
                1 -> if (grade == AnkiGrade.EASY) 3 else 1
                2 -> when (grade) {
                    AnkiGrade.EASY -> 6
                    AnkiGrade.HARD -> 3
                    else -> 4
                }
                else -> {
                    val multiplier = when (grade) {
                        AnkiGrade.HARD -> 1.2f
                        AnkiGrade.GOOD -> base.easeFactor
                        AnkiGrade.EASY -> base.easeFactor * 1.3f
                        AnkiGrade.AGAIN -> 1.0f
                    }
                    // Интервал после успешного ответа должен расти, а не «стоять на месте» из-за округления.
                    max(prevInterval + 1, (prevInterval * multiplier).roundToInt())
                }
            }
            val newInterval = rawInterval.coerceIn(1, MAX_INTERVAL_DAYS)
            val efDelta = (0.1f - (5 - q) * (0.08f + (5 - q) * 0.02f))
            val newEase = max(MIN_EASE_FACTOR, base.easeFactor + efDelta)
            val scoreIncrement = if (grade == AnkiGrade.EASY) 2 else 1
            val newScore = (base.masteryScore + scoreIncrement).coerceAtMost(2)

            base.copy(
                masteryScore = newScore,
                isMastered = newScore >= 2,
                needsReview = false,
                reviewCount = base.reviewCount + 1,
                lastStudiedTimestamp = now,
                easeFactor = newEase,
                intervalDays = newInterval,
                repetitions = newReps,
                nextReviewTimestamp = now + newInterval * DAY_MS
            )
        }
    }

    /**
     * Ответ в режиме «Хорошо подготовиться к экзамену»: меняется только прогресс изучения
     * (балл усвоения, счётчик ответов, время последнего ответа). Расписание интервальных повторений
     * (nextReviewTimestamp, intervalDays, repetitions, lapses, easeFactor) и флаг needsReview
     * НЕ трогаются — поэтому карточка не попадает в «Требуют повторения» из-за подготовки к экзамену.
     */
    fun applyExamPrepReview(
        card: Flashcard,
        grade: AnkiGrade,
        nowMs: Long = System.currentTimeMillis()
    ): Flashcard {
        val base = sanitize(card)
        val newScore = if (grade == AnkiGrade.AGAIN) {
            0
        } else {
            (base.masteryScore + if (grade == AnkiGrade.EASY) 2 else 1).coerceAtMost(2)
        }
        return base.copy(
            masteryScore = newScore,
            isMastered = newScore >= 2,
            reviewCount = base.reviewCount + 1,
            lastStudiedTimestamp = nowMs.coerceAtLeast(0L)
        )
    }

    /**
     * Через сколько миллисекунд карточка снова появится в очереди, если оценить её [grade] прямо сейчас.
     * Нужен для подписей на кнопках оценки («10 мин», «1 д», «4 д»…); сама карточка не изменяется.
     */
    fun previewDelayMs(card: Flashcard, grade: AnkiGrade, nowMs: Long = System.currentTimeMillis()): Long {
        val reviewed = applyAnkiReview(card, grade, nowMs)
        return (reviewed.nextReviewTimestamp - nowMs).coerceAtLeast(0L)
    }

    /**
     * Prioritizes cards for study according to the selected LearnStudyGoal and Anki SM-2 state:
     * - EXAM_PREP: сначала карточки с наступившим сроком повторения, затем lapses/needsReview,
     *   NOT_STUDIED, LEARNING и самый низкий easeFactor.
     * - MEMORIZE_ALL: NEW -> LEARNING -> DUE (срок повторения наступил) -> остальные, по ближайшему сроку.
     *
     * [nowMs] нужен, чтобы порядок не зависел от «скрытых» часов и проверялся в тестах.
     */
    fun orderCardsForGoal(
        cards: List<Flashcard>,
        goal: LearnStudyGoal,
        nowMs: Long = System.currentTimeMillis()
    ): List<Flashcard> {
        if (cards.isEmpty()) return emptyList()
        return when (goal) {
            LearnStudyGoal.EXAM_PREP -> {
                cards.sortedWith(
                    compareByDescending<Flashcard> { ReviewQueue.isDue(it, nowMs) }
                        .thenByDescending { it.needsReview }
                        .thenByDescending { it.lapses }
                        .thenBy { it.masteryScore }
                        .thenBy { it.easeFactor }
                )
            }
            LearnStudyGoal.MEMORIZE_ALL -> {
                cards.sortedWith(
                    compareBy<Flashcard> {
                        when (ReviewQueue.categoryOf(it, nowMs)) {
                            CardStudyCategory.NEW -> 0
                            CardStudyCategory.LEARNING -> 1
                            CardStudyCategory.DUE -> 2
                            CardStudyCategory.WAITING -> 3
                        }
                    }.thenByDescending { it.needsReview }
                        .thenBy { it.nextReviewTimestamp }
                )
            }
        }
    }

    /**
     * Builds the next block of up to 8 cards, combining:
     * 1. Cards missed in previous blocks (so mistaken cards are guaranteed to be shown again),
     * 2. Remaining unseen cards from the deck.
     *
     * Returns Pair(blockCards, newCursorIndex).
     */
    fun buildNextBlockOf8(
        allOrderedCards: List<Flashcard>,
        startIndex: Int,
        missedQueue: List<Flashcard>,
        blockSize: Int = BLOCK_SIZE
    ): Pair<List<Flashcard>, Int> {
        val block = mutableListOf<Flashcard>()

        val unseenRemaining = (allOrderedCards.size - startIndex).coerceAtLeast(0)
        val maxMissedToTake = if (unseenRemaining > 0) {
            minOf(missedQueue.size, blockSize / 2).coerceAtLeast(minOf(missedQueue.size, 3))
        } else {
            minOf(missedQueue.size, blockSize)
        }

        val takenMissed = missedQueue.take(maxMissedToTake)
        block.addAll(takenMissed)

        var cursor = startIndex
        while (block.size < blockSize && cursor < allOrderedCards.size) {
            val candidate = allOrderedCards[cursor]
            if (block.none { it.sessionKey == candidate.sessionKey }) {
                block.add(candidate)
            }
            cursor++
        }

        if (block.size < blockSize && missedQueue.size > takenMissed.size) {
            for (extra in missedQueue.drop(takenMissed.size)) {
                if (block.size >= blockSize) break
                if (block.none { it.sessionKey == extra.sessionKey }) {
                    block.add(extra)
                }
            }
        }

        return block to cursor
    }

    /**
     * Что осталось пройти в блоке после смены режима: уже отвеченные задания не повторяются,
     * а письменно отвеченная карточка не возвращается тестом.
     */
    fun remainingSteps(done: List<LearnStepItem>, planned: List<LearnStepItem>): List<LearnStepItem> =
        planned.filter { step ->
            done.none {
                it.card.sessionKey == step.card.sessionKey &&
                    (it.questionType == step.questionType || it.questionType == LearnQuestionType.WRITTEN)
            }
        }

    /**
     * Builds the initial sequence of LearnStepItems for an 8-card block:
     * Phase 1: All cards in the block are tested via Multiple Choice (тест-выбор).
     * Phase 2: A subset of cards from this block are then tested via Written keyboard input (письменный ввод)
     *          right after the multiple choice questions of the block!
     *
     * Goal customization:
     * - EXAM_PREP: ~Half of the block (3 to 4 cards) are selected for written reinforcement.
     * - MEMORIZE_ALL: Up to 5-6 cards (or all cards in small blocks) are selected for written reinforcement.
     */
    fun buildLearnStepsForBlock(
        blockCards: List<Flashcard>,
        goal: LearnStudyGoal,
        maxExamWritten: Int = 4
    ): List<LearnStepItem> {
        if (blockCards.isEmpty()) return emptyList()
        val steps = mutableListOf<LearnStepItem>()

        blockCards.forEach { card ->
            steps.add(
                LearnStepItem(
                    card = card,
                    questionType = LearnQuestionType.MULTIPLE_CHOICE
                )
            )
        }

        val writtenCount = when (goal) {
            LearnStudyGoal.EXAM_PREP -> (blockCards.size / 2).coerceIn(1, maxExamWritten.coerceAtLeast(1))
            LearnStudyGoal.MEMORIZE_ALL -> ((blockCards.size * 2) / 3).coerceAtLeast(1).coerceAtMost(blockCards.size)
        }

        // Prioritize cards that need more practice or shorter terms suitable for typing
        val writtenCandidates = blockCards
            .sortedWith(
                compareByDescending<Flashcard> { it.needsReview || it.lapses > 0 }
                    .thenBy { it.masteryScore }
                    .thenBy { it.term.length }
            )
            .take(writtenCount)

        writtenCandidates.forEach { card ->
            steps.add(
                LearnStepItem(
                    card = card,
                    questionType = LearnQuestionType.WRITTEN
                )
            )
        }

        return steps
    }
}
