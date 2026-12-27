package com.example.quizapp.data.algorithm

import com.example.quizapp.data.model.AnkiGrade
import com.example.quizapp.data.model.AppLanguage
import com.example.quizapp.data.model.CardMasteryStatus
import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.LearnStudyGoal
import com.example.quizapp.data.model.StudyModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Чистые JUnit-тесты (без Android): расчёты SM-2, определение просроченных карточек,
 * категории, очередь по всем модулям и граничные случаи.
 */
class SpacedRepetitionReviewTest {

    private val day = SpacedRepetitionEngine.DAY_MS
    private val minute = SpacedRepetitionEngine.MINUTE_MS
    private val t0 = 1_700_000_000_000L

    private fun card(id: String = "c1", moduleId: String = "m1", block: Flashcard.() -> Flashcard = { this }): Flashcard =
        Flashcard(id = id, moduleId = moduleId, term = "term-$id", definition = "def-$id").block()

    private fun module(id: String, vararg cards: Flashcard) = StudyModule(
        id = id,
        title = "Module $id",
        description = "",
        category = "Общее",
        cards = cards.toList()
    )

    @Test
    fun `first GOOD schedules one day and sets timestamp relative to now`() {
        val r = SpacedRepetitionEngine.applyAnkiReview(card(), AnkiGrade.GOOD, t0)
        assertEquals(1, r.repetitions)
        assertEquals(1, r.intervalDays)
        assertEquals(t0 + day, r.nextReviewTimestamp)
        assertEquals(t0, r.lastStudiedTimestamp)
        assertEquals(1, r.reviewCount)
        assertEquals(CardMasteryStatus.LEARNING, r.status)
    }

    @Test
    fun `first EASY jumps to three days and MASTERED`() {
        val r = SpacedRepetitionEngine.applyAnkiReview(card(), AnkiGrade.EASY, t0)
        assertEquals(3, r.intervalDays)
        assertEquals(CardMasteryStatus.MASTERED, r.status)
        assertEquals(t0 + 3 * day, r.nextReviewTimestamp)
    }

    @Test
    fun `second review steps are ordered HARD less than GOOD less than EASY`() {
        val afterFirst = SpacedRepetitionEngine.applyAnkiReview(card(), AnkiGrade.GOOD, t0)
        val hard = SpacedRepetitionEngine.applyAnkiReview(afterFirst, AnkiGrade.HARD, t0 + day)
        val good = SpacedRepetitionEngine.applyAnkiReview(afterFirst, AnkiGrade.GOOD, t0 + day)
        val easy = SpacedRepetitionEngine.applyAnkiReview(afterFirst, AnkiGrade.EASY, t0 + day)
        assertEquals(3, hard.intervalDays)
        assertEquals(4, good.intervalDays)
        assertEquals(6, easy.intervalDays)
        assertTrue(hard.intervalDays < good.intervalDays && good.intervalDays < easy.intervalDays)
    }

    @Test
    fun `mature card grows slower on HARD standard on GOOD and faster on EASY`() {
        val mature = card {
            copy(repetitions = 3, intervalDays = 10, easeFactor = 2.5f, masteryScore = 2, isMastered = true,
                reviewCount = 3, lastStudiedTimestamp = t0, nextReviewTimestamp = t0 + 10 * day)
        }
        val now = t0 + 10 * day
        val hard = SpacedRepetitionEngine.applyAnkiReview(mature, AnkiGrade.HARD, now)
        val good = SpacedRepetitionEngine.applyAnkiReview(mature, AnkiGrade.GOOD, now)
        val easy = SpacedRepetitionEngine.applyAnkiReview(mature, AnkiGrade.EASY, now)
        assertEquals(12, hard.intervalDays)
        assertEquals(25, good.intervalDays)
        assertTrue(easy.intervalDays > good.intervalDays)
        assertTrue(hard.intervalDays > mature.intervalDays)
        assertEquals(4, hard.repetitions)
        // Ease Factor: HARD снижает, GOOD не меняет, EASY повышает.
        assertTrue(hard.easeFactor < mature.easeFactor)
        assertEquals(mature.easeFactor, good.easeFactor, 0.0001f)
        assertTrue(easy.easeFactor > mature.easeFactor)
    }

    @Test
    fun `AGAIN on a MASTERED card forgets it - short relearning step and old interval is not kept`() {
        val mastered = card {
            copy(repetitions = 5, intervalDays = 40, easeFactor = 2.6f, masteryScore = 2, isMastered = true,
                reviewCount = 5, lapses = 1, lastStudiedTimestamp = t0, nextReviewTimestamp = t0 + 40 * day)
        }
        val now = t0 + 40 * day
        val r = SpacedRepetitionEngine.applyAnkiReview(mastered, AnkiGrade.AGAIN, now)
        assertEquals(0, r.intervalDays)
        assertEquals(0, r.repetitions)
        assertEquals(2, r.lapses)
        assertEquals(0, r.masteryScore)
        assertFalse(r.isMastered)
        assertTrue(r.needsReview)
        assertEquals(CardMasteryStatus.NOT_STUDIED, r.status)
        assertEquals(now + SpacedRepetitionEngine.RELEARN_DELAY_MINUTES * minute, r.nextReviewTimestamp)
        assertEquals(2.4f, r.easeFactor, 0.0001f)
        // Старый интервал (40 дн.) больше нигде не фигурирует как актуальный.
        assertTrue(r.nextReviewTimestamp - now < day)
    }

    @Test
    fun `after AGAIN the next successful answer restarts from one day`() {
        val lapsed = SpacedRepetitionEngine.applyAnkiReview(
            card { copy(repetitions = 4, intervalDays = 20, masteryScore = 2, isMastered = true, reviewCount = 4) },
            AnkiGrade.AGAIN, t0
        )
        val relearned = SpacedRepetitionEngine.applyAnkiReview(lapsed, AnkiGrade.GOOD, t0 + 10 * minute)
        assertEquals(1, relearned.repetitions)
        assertEquals(1, relearned.intervalDays)
        assertFalse(relearned.needsReview)
    }

    @Test
    fun `ease factor never drops below minimum and interval never below one day on success`() {
        var c = card()
        var now = t0
        repeat(30) {
            c = SpacedRepetitionEngine.applyAnkiReview(c, AnkiGrade.HARD, now)
            now += c.intervalDays * day
            assertTrue(c.easeFactor >= SpacedRepetitionEngine.MIN_EASE_FACTOR)
            assertTrue(c.intervalDays >= 1)
        }
        // Ease Factor снижается только при «настоящих» провалах (после успешного повторения), и не ниже минимума.
        var cycled = card()
        repeat(30) {
            cycled = SpacedRepetitionEngine.applyAnkiReview(cycled, AnkiGrade.GOOD, t0)
            cycled = SpacedRepetitionEngine.applyAnkiReview(cycled, AnkiGrade.AGAIN, t0)
        }
        assertEquals(SpacedRepetitionEngine.MIN_EASE_FACTOR, cycled.easeFactor, 0.0001f)
        assertEquals(30, cycled.lapses)
    }

    @Test
    fun `repeated AGAIN while relearning does not stack lapses or ease penalties`() {
        val mastered = card {
            copy(repetitions = 5, intervalDays = 40, easeFactor = 2.5f, masteryScore = 2, isMastered = true, reviewCount = 5)
        }
        val first = SpacedRepetitionEngine.applyAnkiReview(mastered, AnkiGrade.AGAIN, t0)
        val second = SpacedRepetitionEngine.applyAnkiReview(first, AnkiGrade.AGAIN, t0 + minute)
        val third = SpacedRepetitionEngine.applyAnkiReview(second, AnkiGrade.AGAIN, t0 + 2 * minute)
        assertEquals(1, third.lapses)
        assertEquals(first.easeFactor, third.easeFactor, 0.0001f)
        assertEquals(mastered.reviewCount + 3, third.reviewCount) // ответы считаются
        assertEquals(t0 + 2 * minute + SpacedRepetitionEngine.RELEARN_DELAY_MINUTES * minute, third.nextReviewTimestamp)
        // После успешного ответа и нового провала lapse снова засчитывается.
        val graduated = SpacedRepetitionEngine.applyAnkiReview(third, AnkiGrade.GOOD, t0 + 20 * minute)
        val lapsedAgain = SpacedRepetitionEngine.applyAnkiReview(graduated, AnkiGrade.AGAIN, t0 + 2 * day)
        assertEquals(2, lapsedAgain.lapses)
    }

    @Test
    fun `interval strictly grows on successful answers even with tiny ease factor`() {
        val c = card { copy(repetitions = 3, intervalDays = 1, easeFactor = 1.3f, reviewCount = 3) }
        val r = SpacedRepetitionEngine.applyAnkiReview(c, AnkiGrade.HARD, t0)
        assertTrue(r.intervalDays > c.intervalDays)
    }

    @Test
    fun `early successful answers do not inflate the interval`() {
        val first = SpacedRepetitionEngine.applyAnkiReview(card(), AnkiGrade.GOOD, t0)
        var c = first
        repeat(10) { c = SpacedRepetitionEngine.applyAnkiReview(c, AnkiGrade.GOOD, t0 + minute * (it + 1)) }
        assertEquals(first.intervalDays, c.intervalDays)
        assertEquals(first.repetitions, c.repetitions)
        assertEquals(first.nextReviewTimestamp, c.nextReviewTimestamp)
        assertEquals(11, c.reviewCount)
    }

    @Test
    fun `stretched old schedule is pulled back to one year`() {
        val old = card { copy(repetitions = 12, intervalDays = 7_000, lastStudiedTimestamp = t0, nextReviewTimestamp = t0 + 7_000 * day) }
        val fixed = SpacedRepetitionEngine.sanitize(old)
        assertEquals(365, fixed.intervalDays)
        assertEquals(t0 + 365 * day, fixed.nextReviewTimestamp)
    }

    @Test
    fun `interval is capped and timestamp does not overflow`() {
        val c = card { copy(repetitions = 50, intervalDays = SpacedRepetitionEngine.MAX_INTERVAL_DAYS, easeFactor = 3.0f) }
        val r = SpacedRepetitionEngine.applyAnkiReview(c, AnkiGrade.EASY, t0)
        assertEquals(SpacedRepetitionEngine.MAX_INTERVAL_DAYS, r.intervalDays)
        assertTrue(r.nextReviewTimestamp > t0)
    }

    @Test
    fun `corrupted values are repaired and never produce negative intervals or timestamps`() {
        val broken = card {
            copy(easeFactor = Float.NaN, intervalDays = -7, repetitions = -2, lapses = -1,
                reviewCount = -3, nextReviewTimestamp = -5L, lastStudiedTimestamp = -9L)
        }
        val fixed = SpacedRepetitionEngine.sanitize(broken)
        assertEquals(SpacedRepetitionEngine.DEFAULT_EASE_FACTOR, fixed.easeFactor, 0.0001f)
        assertEquals(0, fixed.intervalDays)
        assertEquals(0, fixed.repetitions)
        assertEquals(0, fixed.lapses)
        assertEquals(0, fixed.reviewCount)
        assertEquals(0L, fixed.nextReviewTimestamp)
        assertEquals(0L, fixed.lastStudiedTimestamp)

        val r = SpacedRepetitionEngine.applyAnkiReview(broken, AnkiGrade.GOOD, t0)
        assertTrue(r.intervalDays >= 1)
        assertTrue(r.nextReviewTimestamp > t0)
        assertTrue(r.easeFactor >= SpacedRepetitionEngine.MIN_EASE_FACTOR)
    }

    @Test
    fun `sanitize keeps legacy zero schedule and healthy progress untouched`() {
        val legacy = card { copy(masteryScore = 2, isMastered = true, reviewCount = 4, easeFactor = 2.1f, intervalDays = 6, repetitions = 2, lapses = 1) }
        val fixed = SpacedRepetitionEngine.sanitize(legacy)
        assertEquals(legacy, fixed)
        assertEquals(0L, fixed.nextReviewTimestamp)
    }

    @Test
    fun `preview delay does not change the card and matches the real review`() {
        val c = card()
        val preview = SpacedRepetitionEngine.previewDelayMs(c, AnkiGrade.GOOD, t0)
        assertEquals(day, preview)
        assertEquals(SpacedRepetitionEngine.previewDelayMs(c, AnkiGrade.AGAIN, t0), SpacedRepetitionEngine.RELEARN_DELAY_MINUTES * minute)
        assertEquals(0, c.reviewCount)
        assertEquals(0L, c.nextReviewTimestamp)
    }

    @Test
    fun `due boundary - equal to now is due, one millisecond later is not, zero is never due`() {
        assertTrue(ReviewQueue.isDue(card { copy(nextReviewTimestamp = t0) }, t0))
        assertFalse(ReviewQueue.isDue(card { copy(nextReviewTimestamp = t0 + 1) }, t0))
        assertTrue(ReviewQueue.isDue(card { copy(nextReviewTimestamp = t0 - 1) }, t0))
        assertFalse(ReviewQueue.isDue(card { copy(nextReviewTimestamp = 0L) }, t0))
    }

    @Test
    fun `scenario 1 - card learned today becomes due exactly after one day`() {
        val learned = SpacedRepetitionEngine.applyAnkiReview(card(), AnkiGrade.GOOD, t0)
        assertFalse(ReviewQueue.isDue(learned, t0 + day - 1))
        assertEquals(CardStudyCategory.LEARNING, ReviewQueue.categoryOf(learned, t0 + day - 1))
        assertTrue(ReviewQueue.isDue(learned, t0 + day))
        assertEquals(CardStudyCategory.DUE, ReviewQueue.categoryOf(learned, t0 + day))
    }

    @Test
    fun `scenario 2 - card is still in the queue after a week without opening the app`() {
        val learned = SpacedRepetitionEngine.applyAnkiReview(card(), AnkiGrade.GOOD, t0)
        val snapshot = ReviewQueue.build(listOf(module("m1", learned)), t0 + 7 * day)
        assertEquals(1, snapshot.totalDue)
        assertEquals(6 * day, snapshot.dueCards.first().overdueMs)
    }

    @Test
    fun `scenario 3 - MASTERED card returns to the queue when its interval expires`() {
        var c = SpacedRepetitionEngine.applyAnkiReview(card(), AnkiGrade.GOOD, t0)
        c = SpacedRepetitionEngine.applyAnkiReview(c, AnkiGrade.GOOD, t0 + day)
        assertEquals(CardMasteryStatus.MASTERED, c.status)
        val dueAt = t0 + day + 4 * day
        assertEquals(CardStudyCategory.WAITING, ReviewQueue.categoryOf(c, dueAt - 1))
        assertEquals(CardStudyCategory.DUE, ReviewQueue.categoryOf(c, dueAt))
        assertEquals(CardMasteryStatus.MASTERED, c.status) // статус не мешает попасть в очередь
    }

    @Test
    fun `scenario 5 - AGAIN replaces the long schedule with a short one`() {
        val mature = card {
            copy(repetitions = 4, intervalDays = 30, masteryScore = 2, isMastered = true, reviewCount = 4,
                nextReviewTimestamp = t0 + 30 * day)
        }
        val now = t0 + 30 * day
        val r = SpacedRepetitionEngine.applyAnkiReview(mature, AnkiGrade.AGAIN, now)
        assertFalse(ReviewQueue.isDue(r, now + 9 * minute))
        assertTrue(ReviewQueue.isDue(r, now + 10 * minute))
        assertTrue(ReviewQueue.isRelearning(r))
    }

    @Test
    fun `scenario 6 - EASY grows the interval more than GOOD`() {
        val c = card {
            copy(repetitions = 2, intervalDays = 4, reviewCount = 2, masteryScore = 2, isMastered = true,
                nextReviewTimestamp = t0)
        }
        val good = SpacedRepetitionEngine.applyAnkiReview(c, AnkiGrade.GOOD, t0)
        val easy = SpacedRepetitionEngine.applyAnkiReview(c, AnkiGrade.EASY, t0)
        assertTrue(easy.intervalDays > good.intervalDays)
        assertTrue(easy.nextReviewTimestamp > good.nextReviewTimestamp)
    }

    @Test
    fun `categories are mutually exclusive - new card is never due and lapsed card is never new`() {
        val fresh = card()
        assertEquals(CardStudyCategory.NEW, ReviewQueue.categoryOf(fresh, t0))

        val lapsed = SpacedRepetitionEngine.applyAnkiReview(fresh, AnkiGrade.AGAIN, t0)
        // Сразу после AGAIN: NOT_STUDIED по статусу, но НЕ «новая» — изучается.
        assertEquals(CardMasteryStatus.NOT_STUDIED, lapsed.status)
        assertEquals(CardStudyCategory.LEARNING, ReviewQueue.categoryOf(lapsed, t0 + minute))
        // Через 10 минут — к повторению, но по-прежнему не «новая».
        assertEquals(CardStudyCategory.DUE, ReviewQueue.categoryOf(lapsed, t0 + 10 * minute))
        assertFalse(ReviewQueue.isNew(lapsed))

        val samples = listOf(
            fresh,
            lapsed,
            card { copy(masteryScore = 1, reviewCount = 1, nextReviewTimestamp = t0 + day) },
            card { copy(masteryScore = 2, isMastered = true, reviewCount = 2, nextReviewTimestamp = t0 + 5 * day) },
            card { copy(masteryScore = 2, isMastered = true, reviewCount = 2, nextReviewTimestamp = t0 - day) },
            card { copy(needsReview = true) },
            card { copy(masteryScore = 2, isMastered = true) }
        )
        for (now in listOf(t0 - day, t0, t0 + 2 * day, t0 + 100 * day)) {
            for (c in samples) {
                val cat = ReviewQueue.categoryOf(c, now)
                val flags = listOf(
                    cat == CardStudyCategory.NEW && ReviewQueue.isDue(c, now),
                    cat == CardStudyCategory.NEW && !ReviewQueue.isNew(c),
                    cat == CardStudyCategory.DUE && !ReviewQueue.isDue(c, now)
                )
                assertFalse("category conflict for $c at $now: $cat", flags.any { it })
            }
        }
    }

    @Test
    fun `legacy progress without schedule is not treated as due`() {
        val legacyMastered = card { copy(masteryScore = 2, isMastered = true, reviewCount = 3, nextReviewTimestamp = 0L) }
        val legacyLearning = card("c2") { copy(masteryScore = 1, reviewCount = 1, nextReviewTimestamp = 0L) }
        val snapshot = ReviewQueue.build(listOf(module("m1", legacyMastered, legacyLearning)), t0 + 1000 * day)
        assertEquals(0, snapshot.totalDue)
        assertEquals(CardStudyCategory.WAITING, ReviewQueue.categoryOf(legacyMastered, t0))
        assertEquals(CardStudyCategory.LEARNING, ReviewQueue.categoryOf(legacyLearning, t0))
    }

    @Test
    fun `scenario 4 - cards due in five modules are all in one queue with source modules`() {
        val modules = (1..5).map { i ->
            module(
                "m$i",
                card("m$i-a", "m$i") { copy(masteryScore = 2, isMastered = true, reviewCount = 2, nextReviewTimestamp = t0 - i * day) },
                card("m$i-b", "m$i") { copy(masteryScore = 1, reviewCount = 1, nextReviewTimestamp = t0 + 3 * day) },
                card("m$i-new", "m$i")
            )
        }
        val snapshot = ReviewQueue.build(modules, t0)
        assertEquals(5, snapshot.totalDue)
        assertEquals(5, snapshot.dueModulesCount)
        assertEquals(modules.map { it.id }.toSet(), snapshot.dueModules.map { it.moduleId }.toSet())
        snapshot.dueModules.forEach { assertEquals(1, it.dueCount); assertEquals(3, it.totalCards) }
        assertEquals(snapshot.dueCards.map { it.moduleId }.toSet(), modules.map { it.id }.toSet())
        // Все карточки доступны для одной общей сессии.
        assertEquals(5, ReviewQueue.sessionCards(snapshot).size)
        assertEquals(1, ReviewQueue.sessionCards(snapshot, "m3").size)
        assertEquals(2, ReviewQueue.sessionCards(snapshot, limit = 2).size)
        // Ближайший будущий срок — у «изучаемых» карточек.
        assertEquals(t0 + 3 * day, snapshot.nextDueTimestamp)
    }

    @Test
    fun `scenario 7 - module with new learning due and waiting cards is split correctly`() {
        val m = module(
            "m1",
            card("new1"),
            card("new2"),
            card("learn") { copy(masteryScore = 1, reviewCount = 1, nextReviewTimestamp = t0 + day) },
            card("due1") { copy(masteryScore = 2, isMastered = true, reviewCount = 3, nextReviewTimestamp = t0 - 1) },
            card("due2") { copy(masteryScore = 1, reviewCount = 1, nextReviewTimestamp = t0) },
            card("wait") { copy(masteryScore = 2, isMastered = true, reviewCount = 3, nextReviewTimestamp = t0 + 9 * day) }
        )
        val stats = ReviewQueue.build(listOf(m), t0).statsFor("m1")
        assertEquals(2, stats.newCount)
        assertEquals(1, stats.learningCount)
        assertEquals(2, stats.dueCount)
        assertEquals(1, stats.waitingCount)
        assertEquals(m.cards.size, stats.total)
        assertEquals(2, ReviewQueue.dueCardsOf(m, t0).size)
    }

    @Test
    fun `queue is sorted by priority - relearning first then most overdue`() {
        val relearning = card("relearn") {
            copy(lapses = 1, repetitions = 0, intervalDays = 0, reviewCount = 3, nextReviewTimestamp = t0 - minute, needsReview = true)
        }
        val veryOverdue = card("old") {
            copy(masteryScore = 2, isMastered = true, repetitions = 3, intervalDays = 4, reviewCount = 3, nextReviewTimestamp = t0 - 40 * day)
        }
        val slightlyOverdue = card("slight") {
            copy(masteryScore = 2, isMastered = true, repetitions = 3, intervalDays = 30, reviewCount = 3, nextReviewTimestamp = t0 - day)
        }
        val snapshot = ReviewQueue.build(listOf(module("m1", slightlyOverdue, veryOverdue, relearning)), t0)
        assertEquals(listOf("relearn", "old", "slight"), snapshot.dueCards.map { it.card.id })
    }

    @Test
    fun `card with stale moduleId is attributed to the module that really contains it`() {
        val stale = card("x", moduleId = "old_module") { copy(masteryScore = 2, isMastered = true, reviewCount = 1, nextReviewTimestamp = t0 - 1) }
        val snapshot = ReviewQueue.build(listOf(module("real", stale)), t0)
        assertEquals("real", snapshot.dueCards.single().moduleId)
        assertEquals("real", snapshot.dueCards.single().card.moduleId)
        assertEquals("Module real", snapshot.dueCards.single().moduleTitle)
    }

    @Test
    fun `empty library and library without due cards give empty snapshot`() {
        assertTrue(ReviewQueue.build(emptyList(), t0).isEmpty)
        val snapshot = ReviewQueue.build(listOf(module("m1", card())), t0)
        assertTrue(snapshot.isEmpty)
        assertNull(snapshot.nextDueTimestamp)
        assertEquals(0, snapshot.dueCountFor("m1"))
        assertEquals(0, snapshot.dueCountFor("unknown"))
    }

    @Test
    fun `scenario 9 - the same cards become due as time moves forward`() {
        val learned = SpacedRepetitionEngine.applyAnkiReview(card(), AnkiGrade.GOOD, t0)
        val mods = listOf(module("m1", learned))
        val before = ReviewQueue.build(mods, t0 + day - 1)
        val after = ReviewQueue.build(mods, t0 + day)
        assertEquals(0, before.totalDue)
        assertEquals(t0 + day, before.nextDueTimestamp)
        assertEquals(1, after.totalDue)
        assertNull(after.nextDueTimestamp)
    }

    @Test
    fun `goal ordering puts due cards before waiting ones and keeps new cards first for MEMORIZE_ALL`() {
        val due = card("due") { copy(masteryScore = 2, isMastered = true, reviewCount = 2, nextReviewTimestamp = t0 - day) }
        val waiting = card("waiting") { copy(masteryScore = 2, isMastered = true, reviewCount = 2, nextReviewTimestamp = t0 + day) }
        val fresh = card("fresh")
        val exam = SpacedRepetitionEngine.orderCardsForGoal(listOf(waiting, fresh, due), LearnStudyGoal.EXAM_PREP, t0)
        assertEquals("due", exam.first().id)
        val memorize = SpacedRepetitionEngine.orderCardsForGoal(listOf(waiting, due, fresh), LearnStudyGoal.MEMORIZE_ALL, t0)
        assertEquals(listOf("fresh", "due", "waiting"), memorize.map { it.id })
    }

    @Test
    fun `interval labels are short and localized`() {
        assertEquals("10 мин", ReviewIntervalFormat.format(10 * minute, AppLanguage.RU))
        assertEquals("1 д", ReviewIntervalFormat.format(day, AppLanguage.RU))
        assertEquals("3 д", ReviewIntervalFormat.format(3 * day, AppLanguage.RU))
        assertEquals("2 нед", ReviewIntervalFormat.format(14 * day, AppLanguage.RU))
        assertEquals("2 mo", ReviewIntervalFormat.format(65 * day, AppLanguage.EN))
        assertEquals("1 y", ReviewIntervalFormat.format(400 * day, AppLanguage.EN))
        assertEquals("1 мин", ReviewIntervalFormat.format(0L, AppLanguage.RU))
    }

    @Test
    fun `same card id in two modules gives two independent queue entries`() {
        val a = card("dup", "mA") { copy(masteryScore = 2, isMastered = true, reviewCount = 2, nextReviewTimestamp = t0 - day) }
        val b = card("dup", "mB") { copy(masteryScore = 1, reviewCount = 1, nextReviewTimestamp = t0 - 2 * day) }
        val snapshot = ReviewQueue.build(listOf(module("mA", a), module("mB", b)), t0)
        assertEquals(2, snapshot.totalDue)
        assertEquals(setOf("mA", "mB"), snapshot.dueCards.map { it.moduleId }.toSet())
        assertEquals(2, ReviewQueue.sessionCards(snapshot).map { it.sessionKey }.toSet().size)
        assertEquals(1, ReviewQueue.sessionCards(snapshot, "mA").size)
    }

    @Test
    fun `block builder keeps both cards that share an id across modules`() {
        val a = card("dup", "mA")
        val b = card("dup", "mB")
        val (block, cursor) = SpacedRepetitionEngine.buildNextBlockOf8(listOf(a, b), 0, emptyList())
        assertEquals(2, block.size)
        assertEquals(2, cursor)
        // Ошибочная карточка из одного модуля не вытесняет одноимённую из другого.
        val (second, _) = SpacedRepetitionEngine.buildNextBlockOf8(listOf(b), 0, listOf(a))
        assertEquals(setOf("mA", "mB"), second.map { it.moduleId }.toSet())
    }

    @Test
    fun `session key differs by module even when ids match`() {
        assertFalse(card("x", "mA").sessionKey == card("x", "mB").sessionKey)
        assertEquals(card("x", "mA").sessionKey, card("x", "mA").copy(term = "other").sessionKey)
    }
}
