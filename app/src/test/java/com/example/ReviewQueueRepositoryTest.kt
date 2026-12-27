package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.quizapp.data.algorithm.SpacedRepetitionEngine
import com.example.quizapp.data.model.AnkiGrade
import com.example.quizapp.data.model.CardMasteryStatus
import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.StudyModule
import com.example.quizapp.data.repository.QuizRepository
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Интервальные повторения на уровне репозитория: сохранение, перезапуск, очередь, импорт. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReviewQueueRepositoryTest {

    private lateinit var context: Context
    private val day = SpacedRepetitionEngine.DAY_MS
    private val minute = SpacedRepetitionEngine.MINUTE_MS

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("quizapp_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun customModule(id: String, cardCount: Int = 2) = StudyModule(
        id = id,
        title = "Модуль $id",
        description = "",
        category = "Тест",
        cards = (1..cardCount).map { i ->
            Flashcard(id = "$id-c$i", moduleId = id, term = "Термин $id-$i", definition = "Определение $id-$i")
        }
    )

    private fun QuizRepository.card(moduleId: String, cardId: String): Flashcard =
        modules.value.first { it.id == moduleId }.cards.first { it.id == cardId }

    @Test
    fun `scenario 8 - schedule and SM-2 fields survive an application restart`() {
        val t0 = System.currentTimeMillis()
        val repo = QuizRepository(context)
        repo.saveModule(customModule("rev_a", 3))
        repo.updateCardReview("rev_a", "rev_a-c1", AnkiGrade.GOOD, nowMs = t0)
        repo.updateCardReview("rev_a", "rev_a-c2", AnkiGrade.EASY, nowMs = t0)
        repo.updateCardReview("rev_a", "rev_a-c3", AnkiGrade.AGAIN, nowMs = t0)
        val before = listOf("rev_a-c1", "rev_a-c2", "rev_a-c3").map { repo.card("rev_a", it) }

        val reloaded = QuizRepository(context) // «перезапуск»: новый экземпляр читает сохранённое
        val after = listOf("rev_a-c1", "rev_a-c2", "rev_a-c3").map { reloaded.card("rev_a", it) }
        assertEquals(before, after)
        assertEquals(t0 + day, after[0].nextReviewTimestamp)
        assertEquals(t0 + 3 * day, after[1].nextReviewTimestamp)
        assertEquals(t0 + 10 * minute, after[2].nextReviewTimestamp)
        assertEquals(1, after[2].lapses)

        // После перезапуска срок определяется по сохранённым меткам времени.
        val snapshot = reloaded.currentReviewSnapshot(nowMs = t0 + day)
        val dueIds = snapshot.dueCards.filter { it.moduleId == "rev_a" }.map { it.card.id }.toSet()
        assertEquals(setOf("rev_a-c1", "rev_a-c3"), dueIds)
    }

    @Test
    fun `scenarios 2 and 3 - cards reappear after a week and a MASTERED card after its interval`() {
        val t0 = System.currentTimeMillis()
        val repo = QuizRepository(context)
        repo.saveModule(customModule("rev_b", 2))
        repo.updateCardReview("rev_b", "rev_b-c1", AnkiGrade.GOOD, nowMs = t0)
        repo.updateCardReview("rev_b", "rev_b-c2", AnkiGrade.GOOD, nowMs = t0)
        repo.updateCardReview("rev_b", "rev_b-c2", AnkiGrade.GOOD, nowMs = t0 + day)
        assertEquals(CardMasteryStatus.MASTERED, repo.card("rev_b", "rev_b-c2").status)

        val week = QuizRepository(context).currentReviewSnapshot(nowMs = t0 + 7 * day)
        assertEquals(2, week.dueCardsIn("rev_b"))

        val twoDays = repo.currentReviewSnapshot(nowMs = t0 + 2 * day)
        assertEquals(1, twoDays.dueCardsIn("rev_b")) // c1 (1 день); MASTERED c2 ещё ждёт
    }

    @Test
    fun `scenario 4 - cards due in five modules are reviewed in one session with source modules`() {
        val t0 = System.currentTimeMillis()
        val repo = QuizRepository(context)
        (1..5).forEach { i ->
            repo.saveModule(customModule("multi_$i", 3))
            repo.updateCardReview("multi_$i", "multi_$i-c1", AnkiGrade.GOOD, nowMs = t0)
        }
        val now = t0 + 2 * day
        val all = repo.startReviewSession(nowMs = now).filter { it.moduleId.startsWith("multi_") }
        assertEquals(5, all.size)
        assertEquals((1..5).map { "multi_$it" }.toSet(), all.map { it.moduleId }.toSet())

        val one = repo.startReviewSession("multi_3", now)
        assertEquals(listOf("multi_3-c1"), one.map { it.id })
        assertEquals("multi_3", one.single().moduleId)

        val snapshot = repo.currentReviewSnapshot(now)
        assertEquals(5, snapshot.dueModules.count { it.moduleId.startsWith("multi_") })
    }

    @Test
    fun `scenario 5 and 6 - AGAIN gives a short schedule and EASY grows faster than GOOD`() {
        val t0 = System.currentTimeMillis()
        val repo = QuizRepository(context)
        repo.saveModule(customModule("grades", 3))
        listOf("grades-c1", "grades-c2", "grades-c3").forEach {
            repo.updateCardReview("grades", it, AnkiGrade.GOOD, nowMs = t0)
            repo.updateCardReview("grades", it, AnkiGrade.GOOD, nowMs = t0 + day)
        }
        val now = t0 + 5 * day
        repo.updateCardReview("grades", "grades-c1", AnkiGrade.AGAIN, nowMs = now)
        repo.updateCardReview("grades", "grades-c2", AnkiGrade.GOOD, nowMs = now)
        repo.updateCardReview("grades", "grades-c3", AnkiGrade.EASY, nowMs = now)

        val again = repo.card("grades", "grades-c1")
        assertEquals(0, again.intervalDays)
        assertEquals(now + 10 * minute, again.nextReviewTimestamp)
        assertEquals(CardMasteryStatus.NOT_STUDIED, again.status)
        assertTrue(repo.card("grades", "grades-c3").intervalDays > repo.card("grades", "grades-c2").intervalDays)
    }

    @Test
    fun `re-grading from baseline replaces the provisional grade instead of stacking steps`() {
        val t0 = System.currentTimeMillis()
        val repo = QuizRepository(context)
        repo.saveModule(customModule("regrade", 1))
        val baseline = repo.card("regrade", "regrade-c1")
        val statsBefore = repo.userStats.value.todayStudied

        repo.updateCardReview("regrade", "regrade-c1", AnkiGrade.GOOD, nowMs = t0)
        repo.updateCardReview("regrade", "regrade-c1", AnkiGrade.EASY, baseline = baseline, nowMs = t0)

        val c = repo.card("regrade", "regrade-c1")
        assertEquals(1, c.repetitions) // не 2: оценка пересчитана от состояния до ответа
        assertEquals(3, c.intervalDays) // EASY на первом повторении
        assertEquals(1, c.reviewCount)
        assertEquals(statsBefore + 1, repo.userStats.value.todayStudied) // переоценка не считается новым ответом
    }

    @Test
    fun `editing keeps the schedule and deleting removes the card from the queue`() {
        val t0 = System.currentTimeMillis()
        val repo = QuizRepository(context)
        repo.saveModule(customModule("edit_del", 2))
        repo.updateCardReview("edit_del", "edit_del-c1", AnkiGrade.GOOD, nowMs = t0)
        repo.updateCardReview("edit_del", "edit_del-c2", AnkiGrade.GOOD, nowMs = t0)
        val scheduled = repo.card("edit_del", "edit_del-c1")

        repo.updateCardInModule("edit_del", "edit_del-c1", "Новый термин", "Новое определение")
        val edited = repo.card("edit_del", "edit_del-c1")
        assertEquals("Новый термин", edited.term)
        assertEquals(scheduled.nextReviewTimestamp, edited.nextReviewTimestamp)
        assertEquals(scheduled.easeFactor, edited.easeFactor, 0.0001f)

        repo.deleteCardFromModule("edit_del", "edit_del-c2")
        val snapshot = QuizRepository(context).currentReviewSnapshot(nowMs = t0 + 2 * day)
        assertEquals(setOf("edit_del-c1"), snapshot.dueCards.filter { it.moduleId == "edit_del" }.map { it.card.id }.toSet())
    }

    @Test
    fun `full backup round trip keeps ease interval repetitions lapses and schedule`() {
        val t0 = System.currentTimeMillis()
        val repo = QuizRepository(context)
        repo.saveModule(customModule("bk", 2))
        repo.updateCardReview("bk", "bk-c1", AnkiGrade.GOOD, nowMs = t0)
        repo.updateCardReview("bk", "bk-c1", AnkiGrade.HARD, nowMs = t0 + day)
        repo.updateCardReview("bk", "bk-c2", AnkiGrade.AGAIN, nowMs = t0)
        val expected = listOf("bk-c1", "bk-c2").map { repo.card("bk", it) }
        val json = repo.exportFullDatabaseToJson()

        context.getSharedPreferences("quizapp_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val fresh = QuizRepository(context)
        assertTrue(fresh.importFullDatabaseFromJson(json, replaceExisting = true).isSuccess)
        val restored = listOf("bk-c1", "bk-c2").map { fresh.card("bk", it) }
        for ((e, r) in expected.zip(restored)) {
            assertEquals(e.easeFactor, r.easeFactor, 0.0001f)
            assertEquals(e.intervalDays, r.intervalDays)
            assertEquals(e.repetitions, r.repetitions)
            assertEquals(e.lapses, r.lapses)
            assertEquals(e.nextReviewTimestamp, r.nextReviewTimestamp)
            assertEquals(e.masteryScore, r.masteryScore)
        }
    }

    @Test
    fun `scenario 10 - old backup without schedule restores progress but invents no review dates`() {
        val t0 = System.currentTimeMillis()
        val repo = QuizRepository(context)
        repo.saveModule(customModule("old_bk", 3))
        repo.updateCardReview("old_bk", "old_bk-c1", AnkiGrade.GOOD, nowMs = t0)
        repo.updateCardReview("old_bk", "old_bk-c1", AnkiGrade.GOOD, nowMs = t0 + day) // MASTERED
        repo.updateCardReview("old_bk", "old_bk-c2", AnkiGrade.GOOD, nowMs = t0)        // LEARNING

        // Превращаем копию в «старую»: убираем расписание SM-2 (nextReviewTimestamp) везде.
        val root = JSONObject(repo.exportFullDatabaseToJson())
        val progress = root.getJSONObject("cardProgress")
        progress.keys().asSequence().toList().forEach { progress.getJSONObject(it).remove("nextReviewTimestamp") }
        val mods = root.getJSONArray("customModules")
        for (i in 0 until mods.length()) {
            val cards = mods.getJSONObject(i).getJSONArray("cards")
            for (j in 0 until cards.length()) cards.getJSONObject(j).remove("nextReviewTimestamp")
        }

        context.getSharedPreferences("quizapp_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val fresh = QuizRepository(context)
        assertTrue(fresh.importFullDatabaseFromJson(root.toString(), replaceExisting = true).isSuccess)

        val c1 = fresh.card("old_bk", "old_bk-c1")
        val c2 = fresh.card("old_bk", "old_bk-c2")
        val c3 = fresh.card("old_bk", "old_bk-c3")
        assertEquals(CardMasteryStatus.MASTERED, c1.status)
        assertEquals(CardMasteryStatus.LEARNING, c2.status)
        assertEquals(0L, c1.nextReviewTimestamp)
        assertEquals(0L, c2.nextReviewTimestamp)
        assertEquals(0L, c3.nextReviewTimestamp)
        // Даже через годы такие карточки не попадают в очередь «случайно».
        assertEquals(0, fresh.currentReviewSnapshot(nowMs = t0 + 1000 * day).dueCardsIn("old_bk"))
    }

    @Test
    fun `safe merge does not let an old zero schedule wipe an existing one`() {
        val t0 = System.currentTimeMillis()
        val repo = QuizRepository(context)
        repo.saveModule(customModule("merge", 1))
        repo.updateCardReview("merge", "merge-c1", AnkiGrade.GOOD, nowMs = t0)
        val scheduled = repo.card("merge", "merge-c1")

        val root = JSONObject(repo.exportFullDatabaseToJson())
        val progress = root.getJSONObject("cardProgress")
        progress.keys().asSequence().toList().forEach { progress.getJSONObject(it).remove("nextReviewTimestamp") }
        assertTrue(repo.importFullDatabaseFromJson(root.toString(), replaceExisting = false).isSuccess)

        assertEquals(scheduled.nextReviewTimestamp, repo.card("merge", "merge-c1").nextReviewTimestamp)
    }

    @Test
    fun `scenario 9 - reactive snapshot picks up a card when its due time arrives while the app is open`() {
        val repo = QuizRepository(context)
        repo.saveModule(customModule("live", 1))
        // AGAIN, сделанный «10 минут назад минус 4 секунды», станет просроченным через ~4 секунды.
        val answeredAt = System.currentTimeMillis() - 10 * minute + 4_000L
        repo.updateCardReview("live", "live-c1", AnkiGrade.AGAIN, nowMs = answeredAt)
        assertEquals(0, repo.currentReviewSnapshot().dueCardsIn("live"))

        val deadline = System.currentTimeMillis() + 15_000L
        var seen = 0
        while (System.currentTimeMillis() < deadline && seen == 0) {
            seen = repo.reviewSnapshot.value.dueCardsIn("live")
            if (seen == 0) Thread.sleep(100)
        }
        assertEquals("срок наступил, а снимок очереди не обновился сам", 1, seen)
        assertFalse(repo.reviewSnapshot.value.isEmpty)
    }

    @Test
    fun `module summary counts due cards for the settings badge`() {
        val t0 = System.currentTimeMillis() - 3 * day
        val repo = QuizRepository(context)
        repo.saveModule(customModule("badge", 2))
        repo.updateCardReview("badge", "badge-c1", AnkiGrade.GOOD, nowMs = t0)
        assertEquals(1, repo.buildCurrentDatabaseSummary().dueCards)
    }

    @Test
    fun `cards with the same id in different modules are reviewed and saved independently`() {
        val t0 = System.currentTimeMillis()
        val repo = QuizRepository(context)
        fun mod(id: String) = StudyModule(
            id = id, title = id, description = "", category = "Тест",
            cards = listOf(Flashcard(id = "same", moduleId = id, term = "T-$id", definition = "D-$id"))
        )
        repo.saveModule(mod("dupA"))
        repo.saveModule(mod("dupB"))
        repo.updateCardReview("dupA", "same", AnkiGrade.EASY, nowMs = t0)
        repo.updateCardReview("dupB", "same", AnkiGrade.AGAIN, nowMs = t0)

        val a = repo.card("dupA", "same")
        val b = repo.card("dupB", "same")
        assertEquals(3, a.intervalDays)
        assertEquals(0, b.intervalDays)
        assertEquals(1, b.lapses)
        assertEquals(0, a.lapses)

        val reloaded = QuizRepository(context)
        assertEquals(a, reloaded.card("dupA", "same"))
        assertEquals(b, reloaded.card("dupB", "same"))

        val session = reloaded.startReviewSession(nowMs = t0 + 4 * day).filter { it.moduleId.startsWith("dup") }
        assertEquals(setOf("dupA", "dupB"), session.map { it.moduleId }.toSet())
        assertEquals(2, session.size)
    }

    @Test
    fun `removing a module from review clears the schedule but keeps study progress`() {
        val t0 = System.currentTimeMillis()
        val repo = QuizRepository(context)
        repo.saveModule(customModule("rm_a", 2))
        repo.saveModule(customModule("rm_b", 1))
        repo.updateCardReview("rm_a", "rm_a-c1", AnkiGrade.EASY, nowMs = t0)
        repo.updateCardReview("rm_a", "rm_a-c2", AnkiGrade.AGAIN, nowMs = t0)
        repo.updateCardReview("rm_b", "rm_b-c1", AnkiGrade.GOOD, nowMs = t0)
        repo.toggleCardStarred("rm_a", "rm_a-c1")
        val beforeA1 = repo.card("rm_a", "rm_a-c1")
        val beforeA2 = repo.card("rm_a", "rm_a-c2")
        val progressBefore = repo.modules.value.first { it.id == "rm_a" }.completionPercent

        assertTrue(repo.removeModuleFromReview("rm_a"))

        // Расписание и пометка «повторить» сняты.
        listOf("rm_a-c1", "rm_a-c2").forEach { id ->
            val c = repo.card("rm_a", id)
            assertEquals(0L, c.nextReviewTimestamp)
            assertFalse(c.needsReview)
        }
        // Прогресс на месте.
        val a1 = repo.card("rm_a", "rm_a-c1")
        val a2 = repo.card("rm_a", "rm_a-c2")
        assertEquals(CardMasteryStatus.MASTERED, a1.status)
        assertEquals(beforeA1.masteryScore, a1.masteryScore)
        assertEquals(beforeA1.reviewCount, a1.reviewCount)
        assertEquals(beforeA1.lastStudiedTimestamp, a1.lastStudiedTimestamp)
        assertEquals(beforeA1.intervalDays, a1.intervalDays)
        assertEquals(beforeA1.easeFactor, a1.easeFactor, 0.0001f)
        assertTrue(a1.isStarred)
        assertEquals(beforeA2.lapses, a2.lapses)
        assertEquals(progressBefore, repo.modules.value.first { it.id == "rm_a" }.completionPercent)

        // В очереди модуля больше нет, а соседний модуль не задет.
        val snapshot = repo.currentReviewSnapshot(nowMs = t0 + 30 * day)
        assertEquals(0, snapshot.dueCardsIn("rm_a"))
        assertEquals(1, snapshot.dueCardsIn("rm_b"))

        // Всё это переживает перезапуск приложения.
        val reloaded = QuizRepository(context)
        assertEquals(0L, reloaded.card("rm_a", "rm_a-c1").nextReviewTimestamp)
        assertEquals(CardMasteryStatus.MASTERED, reloaded.card("rm_a", "rm_a-c1").status)
        assertEquals(0, reloaded.currentReviewSnapshot(nowMs = t0 + 30 * day).dueCardsIn("rm_a"))
    }

    @Test
    fun `studying again after removal schedules the review again`() {
        val t0 = System.currentTimeMillis()
        val repo = QuizRepository(context)
        repo.saveModule(customModule("rm_again", 1))
        repo.updateCardReview("rm_again", "rm_again-c1", AnkiGrade.GOOD, nowMs = t0)
        repo.removeModuleFromReview("rm_again")
        assertEquals(0L, repo.card("rm_again", "rm_again-c1").nextReviewTimestamp)
        assertEquals(0, repo.currentReviewSnapshot(nowMs = t0 + 100 * day).dueCardsIn("rm_again"))

        repo.updateCardReview("rm_again", "rm_again-c1", AnkiGrade.GOOD, nowMs = t0 + day)

        assertTrue(repo.card("rm_again", "rm_again-c1").nextReviewTimestamp > t0 + day)
        assertEquals(1, repo.currentReviewSnapshot(nowMs = t0 + 100 * day).dueCardsIn("rm_again"))
    }

    @Test
    fun `old list of excluded modules is migrated into a schedule clear`() {
        val t0 = System.currentTimeMillis()
        val repo = QuizRepository(context)
        repo.saveModule(customModule("legacy_a", 1))
        repo.saveModule(customModule("legacy_b", 1))
        repo.updateCardReview("legacy_a", "legacy_a-c1", AnkiGrade.GOOD, nowMs = t0)
        repo.updateCardReview("legacy_b", "legacy_b-c1", AnkiGrade.GOOD, nowMs = t0)
        context.getSharedPreferences("quizapp_prefs", Context.MODE_PRIVATE).edit()
            .putString("review_excluded_ids_json", "[\"legacy_a\"]").commit()

        val reloaded = QuizRepository(context)

        assertEquals(0L, reloaded.card("legacy_a", "legacy_a-c1").nextReviewTimestamp)
        assertEquals(1, reloaded.card("legacy_a", "legacy_a-c1").masteryScore) // прогресс сохранён
        assertTrue(reloaded.card("legacy_b", "legacy_b-c1").nextReviewTimestamp > 0L)
        assertEquals(
            null,
            context.getSharedPreferences("quizapp_prefs", Context.MODE_PRIVATE).getString("review_excluded_ids_json", null)
        )
    }

    @Test
    fun `exam prep answers do not schedule a review or flag the card as needing review`() {
        val t0 = System.currentTimeMillis()
        val repo = QuizRepository(context)
        repo.saveModule(customModule("exam", 2))

        repo.updateCardReview("exam", "exam-c1", AnkiGrade.GOOD, nowMs = t0, scheduleReview = false)
        repo.updateCardReview("exam", "exam-c2", AnkiGrade.AGAIN, nowMs = t0, scheduleReview = false)

        val right = repo.card("exam", "exam-c1")
        val wrong = repo.card("exam", "exam-c2")
        listOf(right, wrong).forEach { c ->
            assertEquals(0L, c.nextReviewTimestamp)
            assertEquals(0, c.intervalDays)
            assertEquals(0, c.lapses)
            assertFalse(c.needsReview)
            assertEquals(1, c.reviewCount)
        }
        assertEquals(1, right.masteryScore) // прогресс изучения при этом считается
        assertEquals(0, wrong.masteryScore)

        // Даже через месяц в «Требуют повторения» ничего нет — ни до, ни после перезапуска.
        assertEquals(0, repo.currentReviewSnapshot(nowMs = t0 + 30 * day).dueCardsIn("exam"))
        val reloaded = QuizRepository(context)
        assertEquals(0, reloaded.currentReviewSnapshot(nowMs = t0 + 30 * day).dueCardsIn("exam"))
        assertEquals(1, reloaded.card("exam", "exam-c1").masteryScore)
    }

    @Test
    fun `exam prep leaves an existing memorize schedule untouched`() {
        val t0 = System.currentTimeMillis()
        val repo = QuizRepository(context)
        repo.saveModule(customModule("exam_keep", 1))
        repo.updateCardReview("exam_keep", "exam_keep-c1", AnkiGrade.GOOD, nowMs = t0)
        val scheduled = repo.card("exam_keep", "exam_keep-c1")

        repo.updateCardReview("exam_keep", "exam_keep-c1", AnkiGrade.AGAIN, nowMs = t0 + 1000, scheduleReview = false)

        val after = repo.card("exam_keep", "exam_keep-c1")
        assertEquals(scheduled.nextReviewTimestamp, after.nextReviewTimestamp)
        assertEquals(scheduled.intervalDays, after.intervalDays)
        assertEquals(scheduled.repetitions, after.repetitions)
        assertEquals(scheduled.lapses, after.lapses)
        assertEquals(scheduled.easeFactor, after.easeFactor, 0.0001f)
        assertFalse(after.needsReview)
    }

    @Test
    fun `memorize mode still schedules reviews`() {
        val t0 = System.currentTimeMillis()
        val repo = QuizRepository(context)
        repo.saveModule(customModule("memo", 1))

        repo.updateCardReview("memo", "memo-c1", AnkiGrade.GOOD, nowMs = t0, scheduleReview = true)

        assertEquals(t0 + day, repo.card("memo", "memo-c1").nextReviewTimestamp)
    }

    private fun com.example.quizapp.data.algorithm.ReviewSnapshot.dueCardsIn(moduleId: String): Int =
        dueCards.count { it.moduleId == moduleId }
}
