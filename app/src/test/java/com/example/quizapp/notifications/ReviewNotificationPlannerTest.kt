package com.example.quizapp.notifications

import com.example.quizapp.data.algorithm.ReviewQueue
import com.example.quizapp.data.model.AppLanguage
import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.StudyModule
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Чистая логика уведомлений о повторении: шаблоны, тихие часы, «скрытые» модули, «уже видел». */
class ReviewNotificationPlannerTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")
    private val hour = 60L * 60L * 1000L

    private fun at(day: Int, h: Int, min: Int = 0): Long =
        Calendar.getInstance(utc).apply {
            clear()
            set(2026, Calendar.DECEMBER, day, h, min, 0)
        }.timeInMillis

    /** Модуль с одной карточкой, срок повторения которой — [dueAt]. */
    private fun module(id: String, title: String = "Модуль $id", dueAt: Long) = StudyModule(
        id = id,
        title = title,
        description = "",
        category = "Тест",
        cards = listOf(
            Flashcard(id = "$id-c1", moduleId = id, term = "t", definition = "d", nextReviewTimestamp = dueAt)
        )
    )

    private fun plan(
        modules: List<StudyModule>,
        now: Long,
        settings: ReviewNotificationSettings = ReviewNotificationSettings(),
        state: ReviewNotificationState = ReviewNotificationState(),
        hidden: Set<String> = emptySet(),
        markSeen: Boolean = false
    ) = ReviewNotificationPlanner.plan(
        snapshot = ReviewQueue.build(modules, now),
        hiddenModuleIds = hidden,
        settings = settings,
        state = state,
        nowMs = now,
        language = AppLanguage.RU,
        zone = utc,
        markSeen = markSeen
    )

    @Test
    fun `one module due today - short template with module name`() {
        val now = at(4, 12)
        val result = plan(listOf(module("a", "Future Simple", now - hour)), now)
        assertEquals(1, result.notices.size)
        assertEquals(ReviewNotificationPlanner.Kind.TODAY, result.notices[0].kind)
        assertEquals("Пришло время повторить «Future Simple»", result.notices[0].text)
    }

    @Test
    fun `three modules due today - name and 'и ещё 2 модуля'`() {
        val now = at(4, 12)
        val mods = listOf("a", "b", "c").map { module(it, dueAt = now - hour) }
        val result = plan(mods, now)
        assertEquals(1, result.notices.size)
        assertTrue(result.notices[0].text.endsWith("и ещё 2 модуля"))
    }

    @Test
    fun `seven modules waiting since yesterday - backlog template`() {
        val now = at(4, 19)
        val mods = (1..7).map { module("m$it", dueAt = at(3, 10)) }
        val result = plan(mods, now)
        assertEquals(1, result.notices.size)
        assertEquals(ReviewNotificationPlanner.Kind.BACKLOG, result.notices[0].kind)
        assertEquals("7 модулей ждут вашего повторения", result.notices[0].text)
        // Модулей «на сегодня» нет — старое уведомление этого типа можно убрать.
        assertTrue(result.cancelToday)
    }

    @Test
    fun `backlog is sent once per day and not before the reminder hour`() {
        val mods = (1..4).map { module("m$it", dueAt = at(3, 10)) }
        val early = plan(mods, at(4, 10))
        assertTrue(early.notices.isEmpty())
        assertEquals(at(4, 18), early.nextWakeMs)

        val sent = plan(mods, at(4, 19))
        assertEquals(1, sent.notices.size)
        val again = plan(mods, at(4, 20), state = sent.newState)
        assertTrue(again.notices.isEmpty())
    }

    @Test
    fun `backlog below threshold is not sent`() {
        val mods = (1..2).map { module("m$it", dueAt = at(3, 10)) }
        val result = plan(mods, at(4, 19))
        assertTrue(result.notices.isEmpty())
        assertTrue(result.cancelBacklog)
    }

    @Test
    fun `quiet hours postpone the notification until they end`() {
        val now = at(4, 23)
        val result = plan(listOf(module("a", dueAt = at(4, 22, 30))), now)
        assertTrue(result.notices.isEmpty())
        assertEquals(at(5, 8), result.nextWakeMs)
    }

    @Test
    fun `hidden module is left out of notifications`() {
        val now = at(4, 12)
        val mods = listOf(module("a", dueAt = now - hour), module("b", dueAt = now - hour))
        val result = plan(mods, now, hidden = setOf("a", "b"))
        assertTrue(result.notices.isEmpty())
        assertTrue(result.cancelToday)
    }

    @Test
    fun `already notified module is not announced again but a new one is, after the gap`() {
        val now = at(4, 12)
        val first = plan(listOf(module("a", dueAt = now - hour)), now)
        assertEquals(1, first.notices.size)

        val repeat = plan(listOf(module("a", dueAt = now - hour)), now + 5 * 60_000L, state = first.newState)
        assertTrue(repeat.notices.isEmpty())

        val later = now + 2 * hour
        val withNew = plan(
            listOf(module("a", dueAt = now - hour), module("b", dueAt = later - 1000L)),
            later,
            state = first.newState
        )
        assertEquals(1, withNew.notices.size)
        assertTrue(withNew.notices[0].text.endsWith("и ещё 1 модуль"))
    }

    @Test
    fun `new module right after the previous notification waits for the gap`() {
        val now = at(4, 12)
        val first = plan(listOf(module("a", dueAt = now - hour)), now)
        val soon = now + 10 * 60_000L
        val result = plan(
            listOf(module("a", dueAt = now - hour), module("b", dueAt = soon - 1000L)),
            soon,
            state = first.newState
        )
        assertTrue(result.notices.isEmpty())
        assertEquals(now + hour, result.nextWakeMs)
    }

    @Test
    fun `user in the app - modules count as seen and nothing is sent`() {
        val now = at(4, 12)
        val result = plan(listOf(module("a", dueAt = now - hour)), now, markSeen = true)
        assertTrue(result.notices.isEmpty())
        assertEquals(setOf("a"), result.newState.todayModuleIds)
    }

    @Test
    fun `master switch off - nothing is sent and no alarm is needed`() {
        val now = at(4, 12)
        val result = plan(
            listOf(module("a", dueAt = now - hour)),
            now,
            settings = ReviewNotificationSettings(enabled = false)
        )
        assertTrue(result.notices.isEmpty())
        assertNull(result.nextWakeMs)
    }

    @Test
    fun `future due card schedules a wake-up at its due time`() {
        val now = at(4, 12)
        val result = plan(listOf(module("a", dueAt = at(4, 15))), now)
        assertTrue(result.notices.isEmpty())
        assertNotNull(result.nextWakeMs)
        assertEquals(at(4, 15), result.nextWakeMs)
    }

    @Test
    fun `long module title is shortened for the notification shade`() {
        val long = "Абвгд".repeat(8)
        val short = ReviewNotificationPlanner.limitTitle(long)
        assertEquals(ReviewNotificationPlanner.MAX_TITLE_CHARS, short.length)
        assertTrue(short.endsWith("…"))
        assertEquals("Короткое", ReviewNotificationPlanner.limitTitle("  Короткое "))
    }

    @Test
    fun `russian plural forms`() {
        val f = { n: Int -> ReviewNotificationPlanner.pluralRu(n, "модуль", "модуля", "модулей") }
        assertEquals("модуль", f(1))
        assertEquals("модуля", f(2))
        assertEquals("модуля", f(4))
        assertEquals("модулей", f(5))
        assertEquals("модулей", f(11))
        assertEquals("модулей", f(14))
        assertEquals("модуль", f(21))
        assertEquals("модулей", f(7))
    }
}
