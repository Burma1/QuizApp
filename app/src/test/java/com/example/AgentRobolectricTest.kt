package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.quizapp.data.agent.AgentLibrary
import com.example.quizapp.data.agent.AgentLlm
import com.example.quizapp.data.agent.AgentLlmException
import com.example.quizapp.data.agent.AgentLlmTurn
import com.example.quizapp.data.agent.AgentMessage
import com.example.quizapp.data.agent.AgentPart
import com.example.quizapp.data.agent.AgentRole
import com.example.quizapp.data.agent.AgentToolSpec
import com.example.quizapp.data.agent.AgentToolbox
import com.example.quizapp.data.agent.HttpAgentLlm
import com.example.quizapp.data.ai.AiRetryPolicy
import com.example.quizapp.data.model.AgentStepStatus
import com.example.quizapp.data.model.AiProvider
import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.StudyModule
import com.example.quizapp.data.repository.QuizRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.UnknownHostException
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AgentRobolectricTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("quizapp_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    /** LLM по сценарию: каждый вызов step() отдаёт следующий заготовленный ход. */
    private class ScriptedLlm(private val turns: List<AgentLlmTurn>) : AgentLlm {
        var calls = 0
        val seen = mutableListOf<List<AgentMessage>>()

        override suspend fun step(
            systemPrompt: String,
            messages: List<AgentMessage>,
            tools: List<AgentToolSpec>
        ): AgentLlmTurn {
            seen.add(messages.toList())
            val turn = turns.getOrNull(calls) ?: error("Нет заготовленного хода №$calls")
            calls++
            return turn
        }
    }

    private fun call(name: String, args: String) =
        AgentPart.ToolCall("call_" + UUID.randomUUID().toString(), name, JSONObject(args))

    private fun toolTurn(vararg calls: AgentPart.ToolCall, text: String = "") =
        AgentLlmTurn(text = text, toolCalls = calls.toList())

    private fun finalTurn(text: String) = AgentLlmTurn(text = text)

    private fun card(id: String, moduleId: String, term: String, definition: String) =
        Flashcard(id = id, moduleId = moduleId, term = term, definition = definition)

    private fun module(id: String, title: String, folder: String, vararg cards: Flashcard) = StudyModule(
        id = id,
        title = title,
        description = "",
        category = folder,
        cards = cards.toList()
    )

    /** Простая библиотека в памяти для тестов инструментов без Android. */
    private class FakeLibrary(initial: List<StudyModule>) : AgentLibrary {
        var mods: List<StudyModule> = initial
        val extraFolders = mutableListOf<String>()

        override fun modules(): List<StudyModule> = mods

        override fun folders(): List<String> =
            (extraFolders + mods.map { it.category }).distinctBy { it.lowercase() }

        override fun applyBatch(upserts: List<StudyModule>, deleteIds: Set<String>, undeleteIds: Set<String>) {
            val remaining = mods.filter { it.id !in deleteIds }
            val existing = remaining.map { it.id }.toSet()
            val replacements = upserts.associateBy { it.id }
            mods = upserts.filter { it.id !in existing } + remaining.map { replacements[it.id] ?: it }
        }

        override fun createFolder(name: String) {
            extraFolders.add(name)
        }

        override fun renameFolder(oldName: String, newName: String) {
            mods = mods.map { if (it.category == oldName) it.copy(category = newName) else it }
            for (i in extraFolders.indices) if (extraFolders[i] == oldName) extraFolders[i] = newName
        }
    }

    private fun runTool(tb: AgentToolbox, name: String, args: String) =
        tb.execute(AgentPart.ToolCall("x", name, JSONObject(args)))

    @Test
    fun `agent reads the library creates modules in one batch and reports with steps`() = runTest {
        val repo = QuizRepository(context)
        val before = repo.modules.value.size
        val llm = ScriptedLlm(
            listOf(
                toolTurn(call("list_folders", "{}"), text = "Смотрю библиотеку"),
                toolTurn(
                    call(
                        "create_modules",
                        """{"modules":[
                            {"title":"Фрукты","folder":"Еда","cards":[
                                {"term":"Apple","definition":"Яблоко"},{"term":"Banana","definition":"Банан"}]},
                            {"title":"Овощи","folder":"Еда","cards":[{"term":"Carrot","definition":"Морковь"}]}
                        ]}"""
                    )
                ),
                finalTurn("Создал два модуля в папке «Еда».")
            )
        )
        repo.agentLlmOverride = llm

        repo.askAiTutor("Создай модули про еду")

        assertEquals(before + 2, repo.modules.value.size)
        val fruits = repo.modules.value.first { it.title == "Фрукты" }
        assertEquals("Еда", fruits.category)
        assertEquals(2, fruits.cards.size)
        assertTrue(repo.getOrderedLibraryFolders().contains("Еда"))

        val last = repo.chatMessages.value.last()
        assertFalse(last.isGenerating)
        assertEquals("Создал два модуля в папке «Еда».", last.text)
        assertTrue(last.steps.any { it.tool == "list_folders" && it.status == AgentStepStatus.DONE })
        assertTrue(last.steps.any { it.tool == "note" })
        assertEquals(2, last.touchedModules.size)
        assertTrue(last.canUndo)

        // Результат list_folders вернулся модели на втором шаге.
        val toolMsg = llm.seen[1].last { it.role == AgentRole.TOOL }
        assertTrue(JSONObject(toolMsg.toolResults.first().content).has("folders"))
    }

    @Test
    fun `agent edits cards across several modules in one call and undo restores them`() = runTest {
        val repo = QuizRepository(context)
        (1..3).forEach { i ->
            repo.saveModule(
                module(
                    "t_$i", "Модуль $i", "Тест",
                    card("t_${i}_a", "t_$i", "teh $i", "Ошибка $i"),
                    card("t_${i}_b", "t_$i", "ok $i", "Норм $i")
                )
            )
        }
        val updates = (1..3).joinToString(",") { """{"module_id":"t_$it","card_id":"t_${it}_a","term":"the $it"}""" }
        val llm = ScriptedLlm(
            listOf(
                toolTurn(call("get_modules", """{"module_ids":["t_1","t_2","t_3"]}""")),
                toolTurn(call("update_cards", """{"updates":[$updates]}""")),
                finalTurn("Исправил по одной карточке в трёх модулях.")
            )
        )
        repo.agentLlmOverride = llm

        repo.askAiTutor("Исправь опечатки в модулях 1-3")

        for (i in 1..3) {
            val m = repo.modules.value.first { it.id == "t_$i" }
            assertEquals("the $i", m.cards.first { it.id == "t_${i}_a" }.term)
            assertEquals("ok $i", m.cards.first { it.id == "t_${i}_b" }.term)
        }
        // За один вызов get_modules модель получила все три модуля.
        val readResult = llm.seen[1].last { it.role == AgentRole.TOOL }.toolResults.first()
        assertEquals(3, JSONObject(readResult.content).getJSONArray("modules").length())

        val msgId = repo.chatMessages.value.last().id
        repo.undoAgentChanges(msgId)
        for (i in 1..3) {
            val m = repo.modules.value.first { it.id == "t_$i" }
            assertEquals("teh $i", m.cards.first { it.id == "t_${i}_a" }.term)
        }
        val after = repo.chatMessages.value.last()
        assertTrue(after.isUndone)
        assertFalse(after.canUndo)
    }

    @Test
    fun `deleting modules waits for approval and honours rejection and approval and undo persists`() = runTest {
        val repo = QuizRepository(context)
        repo.saveModule(module("del_1", "Удаляемый", "Тест", card("d1", "del_1", "a", "b")))

        // 1. Отказ
        repo.agentLlmOverride = ScriptedLlm(
            listOf(
                toolTurn(call("delete_modules", """{"module_ids":["del_1"]}""")),
                finalTurn("Не стал удалять.")
            )
        )
        val job1 = launch { repo.askAiTutor("удали модуль Удаляемый") }
        runCurrent()
        val approval1 = repo.chatMessages.value.last().approval
        assertNotNull(approval1)
        assertTrue("До подтверждения модуль не должен удаляться", repo.modules.value.any { it.id == "del_1" })
        repo.resolveAgentApproval(approval1!!.id, false)
        job1.join()
        assertTrue(repo.modules.value.any { it.id == "del_1" })
        assertTrue(repo.chatMessages.value.last().steps.any { it.status == AgentStepStatus.DENIED })
        assertNull(repo.chatMessages.value.last().approval)

        // 2. Подтверждение
        repo.agentLlmOverride = ScriptedLlm(
            listOf(
                toolTurn(call("delete_modules", """{"module_ids":["del_1"]}""")),
                finalTurn("Удалил.")
            )
        )
        val job2 = launch { repo.askAiTutor("да, удали") }
        runCurrent()
        val approval2 = repo.chatMessages.value.last().approval
        assertNotNull(approval2)
        repo.resolveAgentApproval(approval2!!.id, true)
        job2.join()
        assertFalse(repo.modules.value.any { it.id == "del_1" })
        assertFalse(QuizRepository(context).modules.value.any { it.id == "del_1" })

        // 3. Отмена удаления возвращает модуль и сохраняет это после перезапуска
        repo.undoAgentChanges(repo.chatMessages.value.last().id)
        assertTrue(repo.modules.value.any { it.id == "del_1" })
        assertTrue(QuizRepository(context).modules.value.any { it.id == "del_1" })
    }

    @Test
    fun `stopping the agent keeps finished changes undoable and marks the message stopped`() = runTest {
        val repo = QuizRepository(context)
        repo.saveModule(module("stop_1", "Стоп", "Тест", card("s1", "stop_1", "x", "y")))
        repo.agentLlmOverride = object : AgentLlm {
            var n = 0
            override suspend fun step(
                systemPrompt: String,
                messages: List<AgentMessage>,
                tools: List<AgentToolSpec>
            ): AgentLlmTurn {
                n++
                return if (n == 1) {
                    toolTurn(call("add_cards", """{"additions":[{"module_id":"stop_1","cards":[{"term":"z","definition":"w"}]}]}"""))
                } else {
                    awaitCancellation()
                }
            }
        }

        val job = launch { repo.askAiTutor("добавь карточку и продолжай") }
        runCurrent()
        assertEquals(2, repo.modules.value.first { it.id == "stop_1" }.cards.size)
        job.cancelAndJoin()

        val last = repo.chatMessages.value.last()
        assertFalse(last.isGenerating)
        assertTrue(last.text.contains("Остановлено"))
        assertTrue(last.canUndo)
        repo.undoAgentChanges(last.id)
        assertEquals(1, repo.modules.value.first { it.id == "stop_1" }.cards.size)
    }

    @Test
    fun `truncated tool calls are not executed and the model is told to retry with smaller batches`() = runTest {
        val repo = QuizRepository(context)
        val before = repo.modules.value.size
        val llm = ScriptedLlm(
            listOf(
                AgentLlmTurn(
                    text = "",
                    toolCalls = listOf(call("create_modules", """{"modules":[{"title":"Обрезано"}]}""")),
                    truncated = true
                ),
                finalTurn("Ок")
            )
        )
        repo.agentLlmOverride = llm
        repo.askAiTutor("создай большой модуль")

        assertEquals(before, repo.modules.value.size)
        val result = llm.seen[1].last { it.role == AgentRole.TOOL }.toolResults.first()
        assertTrue(result.isError)
        assertTrue(result.content.contains("обрезан"))
    }

    @Test
    fun `identical repeated tool calls are stopped and step limit asks the model for a summary`() = runTest {
        val repo = QuizRepository(context)
        val same = """{"query":"abc"}"""
        val turns = mutableListOf<AgentLlmTurn>()
        repeat(3) { turns.add(toolTurn(call("search_cards", same))) }
        turns.add(finalTurn("Закончил."))
        val llm = ScriptedLlm(turns)
        repo.agentLlmOverride = llm
        repo.askAiTutor("найди abc")

        val third = llm.seen[3].last { it.role == AgentRole.TOOL }.toolResults.first()
        assertTrue(third.isError)
        assertTrue(third.content.contains("не повторяй", ignoreCase = true))
    }

    @Test
    fun `history sent to the model starts with a user turn and skips greeting and errors`() = runTest {
        val repo = QuizRepository(context)
        repo.agentLlmOverride = ScriptedLlm(listOf(finalTurn("Первый ответ")))
        repo.askAiTutor("Первый вопрос")

        val second = ScriptedLlm(listOf(finalTurn("Второй ответ")))
        repo.agentLlmOverride = second
        repo.askAiTutor("Второй вопрос")

        val firstStepMessages = second.seen[0]
        assertEquals(AgentRole.USER, firstStepMessages.first().role)
        assertEquals(listOf("Первый вопрос", "Первый ответ", "Второй вопрос"), firstStepMessages.map { it.text })
    }

    @Test
    fun `missing api key produces a clear error message instead of running the agent`() = runTest {
        val repo = QuizRepository(context)
        repo.askAiTutor("привет")
        val last = repo.chatMessages.value.last()
        assertTrue(last.text.startsWith("⚠️"))
        assertFalse(last.isGenerating)
    }

    @Test
    fun `list_modules filters by folder source and reports unknown folders with suggestions`() {
        val lib = FakeLibrary(
            listOf(
                module("a", "Глаголы", "Англ", card("a1", "a", "go", "идти")),
                module("b", "Фрукты", "Еда"),
                module("seed_x", "Встроенный", "Англ")
            )
        )
        val tb = AgentToolbox(lib)

        val inFolder = JSONObject(runTool(tb, "list_modules", """{"folder":"англ"}""").content)
        assertEquals(2, inFolder.getInt("total"))

        val userOnly = JSONObject(runTool(tb, "list_modules", """{"source":"user"}""").content)
        assertEquals(2, userOnly.getInt("total"))

        val bad = runTool(tb, "list_modules", """{"folder":"Нет такой"}""")
        assertTrue(bad.isError)
        assertTrue(bad.content.contains("Англ"))

        val folders = JSONObject(runTool(tb, "list_folders", "{}").content)
        assertEquals(3, folders.getInt("total_modules"))
        assertEquals(2, folders.getJSONArray("folders").length())
    }

    @Test
    fun `get_modules paginates large modules and supports term-only scans`() {
        val cards = (1..5).map { card("c$it", "m", "term$it", "def$it") }.toTypedArray()
        val tb = AgentToolbox(FakeLibrary(listOf(module("m", "Большой", "Тест", *cards))))

        val page1 = JSONObject(runTool(tb, "get_modules", """{"module_ids":["m"],"card_limit":2}""").content)
            .getJSONArray("modules").getJSONObject(0)
        assertEquals(2, page1.getJSONArray("items").length())
        assertEquals(2, page1.getInt("next_card_offset"))

        val last = JSONObject(runTool(tb, "get_modules", """{"module_ids":["m"],"card_limit":2,"card_offset":4}""").content)
            .getJSONArray("modules").getJSONObject(0)
        assertEquals(1, last.getJSONArray("items").length())
        assertFalse(last.has("next_card_offset"))

        val termsOnly = JSONObject(runTool(tb, "get_modules", """{"module_ids":["m"],"include_definitions":false}""").content)
            .getJSONArray("modules").getJSONObject(0).getJSONArray("items").getJSONObject(0)
        assertFalse(termsOnly.has("definition"))
    }

    @Test
    fun `get_modules reports problems for unknown ids but still returns the found ones`() {
        val tb = AgentToolbox(FakeLibrary(listOf(module("m", "Есть", "Тест", card("c", "m", "t", "d")))))
        val out = runTool(tb, "get_modules", """{"module_ids":["m","нет-такого"]}""")
        assertFalse(out.isError)
        val json = JSONObject(out.content)
        assertEquals(1, json.getJSONArray("modules").length())
        assertEquals(1, json.getJSONArray("problems").length())
    }

    @Test
    fun `add_cards resolves modules by title and skips duplicate terms`() {
        val lib = FakeLibrary(listOf(module("a", "Глаголы", "Англ")))
        val tb = AgentToolbox(lib)
        val out = runTool(
            tb, "add_cards",
            """{"additions":[{"module_id":"глаголы","cards":[
                {"term":"go","definition":"идти"},
                {"term":"GO","definition":"дубль"},
                {"term":"run","definition":"бежать"},
                {"term":"","definition":"пустой термин"}]}]}"""
        )
        assertFalse(out.isError)
        assertEquals(2, lib.modules().first { it.id == "a" }.cards.size)
        val entry = JSONObject(out.content).getJSONArray("results").getJSONObject(0)
        assertEquals(2, entry.getInt("added"))
        assertEquals(1, entry.getJSONArray("skipped_duplicate_terms").length())
        assertEquals(1, entry.getInt("skipped_invalid_cards"))
    }

    @Test
    fun `update_cards changes only passed fields keeps progress and can clear the example`() {
        val original = Flashcard(
            id = "c1", moduleId = "a", term = "teh", definition = "def",
            exampleSentence = "ex", masteryScore = 1, reviewCount = 3
        )
        val lib = FakeLibrary(listOf(module("a", "М", "Т", original)))
        val tb = AgentToolbox(lib)

        runTool(tb, "update_cards", """{"updates":[{"module_id":"a","card_id":"c1","term":"the"}]}""")
        var c = lib.modules().first().cards.first()
        assertEquals("the", c.term)
        assertEquals("def", c.definition)
        assertEquals("ex", c.exampleSentence)
        assertEquals(1, c.masteryScore)
        assertEquals(3, c.reviewCount)

        runTool(tb, "update_cards", """{"updates":[{"module_id":"a","card_id":"c1","example":""}]}""")
        c = lib.modules().first().cards.first()
        assertNull(c.exampleSentence)
        assertEquals("the", c.term)
    }

    @Test
    fun `several operations on one module in a single call are composed and undone together`() {
        val lib = FakeLibrary(
            listOf(module("a", "М", "Т", card("c1", "a", "one", "1"), card("c2", "a", "two", "2")))
        )
        val tb = AgentToolbox(lib)
        val out = runTool(
            tb, "update_cards",
            """{"updates":[
                {"module_id":"a","card_id":"c1","term":"ONE"},
                {"module_id":"a","card_id":"c2","term":"TWO"}]}"""
        )
        val cards = lib.modules().first().cards
        assertEquals(listOf("ONE", "TWO"), cards.map { it.term })

        out.undo!!.invoke()
        assertEquals(listOf("one", "two"), lib.modules().first().cards.map { it.term })
    }

    @Test
    fun `approval is required for module deletion and for bulk card deletion only`() {
        val cards = (1..12).map { card("c$it", "a", "t$it", "d$it") }.toTypedArray()
        val tb = AgentToolbox(FakeLibrary(listOf(module("a", "М", "Т", *cards))))

        assertNotNull(tb.approvalFor(call("delete_modules", """{"module_ids":["a"]}""")))
        assertNull(tb.approvalFor(call("delete_cards", """{"deletions":[{"module_id":"a","card_ids":["c1","c2"]}]}""")))
        val ids = (1..10).joinToString(",") { "\"c$it\"" }
        assertNotNull(tb.approvalFor(call("delete_cards", """{"deletions":[{"module_id":"a","card_ids":[$ids]}]}""")))
        assertNull(tb.approvalFor(call("add_cards", """{"additions":[]}""")))
    }

    @Test
    fun `update_modules moves many modules to a new folder and rename_folder is undoable`() {
        val lib = FakeLibrary(listOf(module("a", "А", "Старая"), module("b", "Б", "Старая"), module("c", "В", "Другая")))
        val tb = AgentToolbox(lib)

        runTool(tb, "update_modules", """{"updates":[{"module_id":"a","folder":"Новая"},{"module_id":"b","folder":"новая","title":"Бэ"}]}""")
        val moved = lib.modules().filter { it.category == "Новая" }
        assertEquals(2, moved.size)
        assertEquals("Бэ", lib.modules().first { it.id == "b" }.title)

        val renamed = runTool(tb, "rename_folder", """{"old_name":"Новая","new_name":"Итоговая"}""")
        assertFalse(renamed.isError)
        assertEquals(2, lib.modules().count { it.category == "Итоговая" })
        renamed.undo!!.invoke()
        assertEquals(2, lib.modules().count { it.category == "Новая" })

        val clash = runTool(tb, "rename_folder", """{"old_name":"Новая","new_name":"Другая"}""")
        assertTrue(clash.isError)
    }

    @Test
    fun `unknown tool and bad arguments return errors instead of throwing`() {
        val tb = AgentToolbox(FakeLibrary(emptyList()))
        assertTrue(runTool(tb, "format_disk", "{}").isError)
        assertTrue(runTool(tb, "add_cards", "{}").isError)
        assertTrue(runTool(tb, "get_modules", "{}").isError)
        assertTrue(runTool(tb, "delete_modules", """{"module_ids":["нет"]}""").isError)
    }

    @Test
    fun `gemini payload echoes raw model parts with thought signature and sends function responses`() {
        val llm = HttpAgentLlm(AiProvider.GOOGLE_GEMINI, "k", "gemini-2.5-flash")
        val raw = JSONArray("""[{"functionCall":{"name":"list_folders","args":{}},"thoughtSignature":"SIG123"}]""")
        val messages = listOf(
            AgentMessage.user("привет"),
            AgentMessage(
                role = AgentRole.ASSISTANT,
                parts = listOf(AgentPart.ToolCall("call_1", "list_folders", JSONObject(), hasProviderId = false)),
                providerRaw = raw
            ),
            AgentMessage(
                role = AgentRole.TOOL,
                parts = listOf(AgentPart.ToolResult("call_1", "list_folders", """{"folders":[]}""", false, hasProviderId = false))
            )
        )
        val specs = AgentToolbox(FakeLibrary(emptyList())).specs
        val payload = llm.buildGeminiPayload("sys", messages, specs)

        val contents = payload.getJSONArray("contents")
        assertEquals(3, contents.length())
        assertEquals("user", contents.getJSONObject(0).getString("role"))
        assertEquals("model", contents.getJSONObject(1).getString("role"))
        assertEquals(
            "SIG123",
            contents.getJSONObject(1).getJSONArray("parts").getJSONObject(0).getString("thoughtSignature")
        )
        val fr = contents.getJSONObject(2).getJSONArray("parts").getJSONObject(0).getJSONObject("functionResponse")
        assertEquals("list_folders", fr.getString("name"))
        assertFalse(fr.has("id"))
        assertTrue(fr.getJSONObject("response").getJSONObject("result").has("folders"))

        val decls = payload.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations")
        val byName = (0 until decls.length()).map { decls.getJSONObject(it) }.associateBy { it.getString("name") }
        assertEquals(specs.size, byName.size)
        assertFalse("Инструмент без параметров не должен иметь схему", byName.getValue("list_folders").has("parameters"))
        assertTrue(byName.getValue("get_modules").has("parameters"))
    }

    @Test
    fun `gemini payload merges consecutive same-role messages`() {
        val llm = HttpAgentLlm(AiProvider.GOOGLE_GEMINI, "k", "gemini-2.5-flash")
        val payload = llm.buildGeminiPayload("s", listOf(AgentMessage.user("a"), AgentMessage.user("b")), emptyList())
        val contents = payload.getJSONArray("contents")
        assertEquals(1, contents.length())
        assertEquals(2, contents.getJSONObject(0).getJSONArray("parts").length())
        assertFalse(payload.has("tools"))
    }

    @Test
    fun `gemini response parsing extracts calls ignores thoughts and handles empty stop and malformed calls`() {
        val llm = HttpAgentLlm(AiProvider.GOOGLE_GEMINI, "k", "m")
        val turn = llm.parseGeminiResponse(
            """{"candidates":[{"finishReason":"STOP","content":{"parts":[
                {"text":"размышляю","thought":true},
                {"text":"Смотрю."},
                {"functionCall":{"name":"get_modules","args":{"module_ids":["m1"]}},"thoughtSignature":"S"}
            ]}}]}"""
        )
        assertEquals("Смотрю.", turn.text)
        assertEquals(1, turn.toolCalls.size)
        assertEquals("get_modules", turn.toolCalls[0].name)
        assertFalse(turn.toolCalls[0].hasProviderId)
        assertNotNull(turn.providerRaw)
        assertFalse(turn.truncated)

        val empty = llm.parseGeminiResponse("""{"candidates":[{"finishReason":"STOP","content":{"parts":[]}}]}""")
        assertEquals("", empty.text)
        assertTrue(empty.toolCalls.isEmpty())

        try {
            llm.parseGeminiResponse("""{"candidates":[{"finishReason":"MALFORMED_FUNCTION_CALL"}]}""")
            fail("expected AgentLlmException")
        } catch (e: AgentLlmException) {
            assertTrue(e.retryable)
        }

        val cut = llm.parseGeminiResponse(
            """{"candidates":[{"finishReason":"MAX_TOKENS","content":{"parts":[{"text":"обры"}]}}]}"""
        )
        assertTrue(cut.truncated)
    }

    @Test
    fun `openai payload and response use tool_calls and tool role messages`() {
        val llm = HttpAgentLlm(AiProvider.OPENAI, "k", "gpt-4o-mini")
        val messages = listOf(
            AgentMessage.user("привет"),
            AgentMessage(
                AgentRole.ASSISTANT,
                listOf(AgentPart.ToolCall("call_a", "list_modules", JSONObject("""{"folder":"Еда"}""")))
            ),
            AgentMessage(AgentRole.TOOL, listOf(AgentPart.ToolResult("call_a", "list_modules", """{"total":0}""")))
        )
        val payload = llm.buildOpenAiPayload("sys", messages, AgentToolbox(FakeLibrary(emptyList())).specs)
        val arr = payload.getJSONArray("messages")
        assertEquals("system", arr.getJSONObject(0).getString("role"))
        val assistant = arr.getJSONObject(2)
        assertTrue(assistant.isNull("content"))
        val fn = assistant.getJSONArray("tool_calls").getJSONObject(0).getJSONObject("function")
        assertEquals("list_modules", fn.getString("name"))
        assertEquals("Еда", JSONObject(fn.getString("arguments")).getString("folder"))
        assertEquals("tool", arr.getJSONObject(3).getString("role"))
        assertEquals("call_a", arr.getJSONObject(3).getString("tool_call_id"))
        assertEquals("function", payload.getJSONArray("tools").getJSONObject(0).getString("type"))

        val turn = llm.parseOpenAiResponse(
            """{"choices":[{"finish_reason":"tool_calls","message":{"role":"assistant","content":null,"tool_calls":[
                {"id":"call_a","type":"function","function":{"name":"get_modules","arguments":"{\"module_ids\":[\"m1\"]}"}},
                {"id":"call_b","type":"function","function":{"name":"add_cards","arguments":"{broken"}}]}}]}"""
        )
        assertEquals("", turn.text)
        assertEquals(2, turn.toolCalls.size)
        assertEquals(1, turn.toolCalls[0].args.getJSONArray("module_ids").length())
        assertNull(turn.toolCalls[0].parseError)
        assertNotNull(turn.toolCalls[1].parseError)

        val cut = llm.parseOpenAiResponse("""{"choices":[{"finish_reason":"length","message":{"content":"обры"}}]}""")
        assertTrue(cut.truncated)
    }

    @Test
    fun `anthropic payload and response use tool_use and tool_result blocks`() {
        val llm = HttpAgentLlm(AiProvider.ANTHROPIC, "k", "claude-3-5-sonnet-20241022")
        val messages = listOf(
            AgentMessage.user("привет"),
            AgentMessage(
                AgentRole.ASSISTANT,
                listOf(
                    AgentPart.Text("Смотрю"),
                    AgentPart.ToolCall("toolu_1", "list_folders", JSONObject())
                )
            ),
            AgentMessage(AgentRole.TOOL, listOf(AgentPart.ToolResult("toolu_1", "list_folders", """{"error":"x"}""", isError = true)))
        )
        val payload = llm.buildAnthropicPayload("sys", messages, AgentToolbox(FakeLibrary(emptyList())).specs)
        assertEquals(8192, payload.getInt("max_tokens"))
        assertEquals("ephemeral", payload.getJSONArray("system").getJSONObject(0).getJSONObject("cache_control").getString("type"))
        val arr = payload.getJSONArray("messages")
        assertEquals(3, arr.length())
        val blocks = arr.getJSONObject(1).getJSONArray("content")
        assertEquals("text", blocks.getJSONObject(0).getString("type"))
        assertEquals("tool_use", blocks.getJSONObject(1).getString("type"))
        val result = arr.getJSONObject(2).getJSONArray("content").getJSONObject(0)
        assertEquals("tool_result", result.getString("type"))
        assertEquals("toolu_1", result.getString("tool_use_id"))
        assertTrue(result.getBoolean("is_error"))
        assertTrue(payload.getJSONArray("tools").getJSONObject(0).has("input_schema"))

        val opus = HttpAgentLlm(AiProvider.ANTHROPIC, "k", "claude-3-opus-20240229")
            .buildAnthropicPayload("s", listOf(AgentMessage.user("a")), emptyList())
        assertEquals(4096, opus.getInt("max_tokens"))

        val turn = llm.parseAnthropicResponse(
            """{"stop_reason":"tool_use","content":[
                {"type":"text","text":"Читаю."},
                {"type":"tool_use","id":"toolu_9","name":"get_modules","input":{"module_ids":["a","b"]}}]}"""
        )
        assertEquals("Читаю.", turn.text)
        assertEquals("toolu_9", turn.toolCalls[0].id)
        assertEquals(2, turn.toolCalls[0].args.getJSONArray("module_ids").length())
    }

    private val geminiOk = """{"candidates":[{"finishReason":"STOP","content":{"parts":[{"text":"Привет"}]}}]}"""

    @Test
    fun `retry policy treats only server side http errors as retryable and backs off`() {
        listOf(500, 502, 503, 504, 529).forEach { assertTrue("$it", AiRetryPolicy.isServerSideHttpError(it)) }
        // 429 — не сбой сервера (временный лимит обрабатывается отдельно, см. rateLimitWaitMs), 401/403 = ключ,
        // 404 = модель, 400 = запрос — без повторов.
        listOf(400, 401, 403, 404, 408, 429, 501, 505).forEach {
            assertFalse("$it", AiRetryPolicy.isServerSideHttpError(it))
        }
        assertEquals(8, AiRetryPolicy.MAX_ATTEMPTS)
        // Паузы растут и не дают серией повторов выбить лимит 5 запросов в минуту.
        assertEquals(3_000L, AiRetryPolicy.delayBeforeAttemptMs(2))
        assertEquals(6_000L, AiRetryPolicy.delayBeforeAttemptMs(3))
        assertEquals(12_000L, AiRetryPolicy.delayBeforeAttemptMs(4))
        assertEquals(20_000L, AiRetryPolicy.delayBeforeAttemptMs(5))
        assertEquals(30_000L, AiRetryPolicy.delayBeforeAttemptMs(10))
        assertEquals(30_000L, AiRetryPolicy.delayBeforeAttemptMs(20))
        assertEquals(5_000L, AiRetryPolicy.delayBeforeAttemptMs(2, retryAfterMs = 5_000L))
        assertEquals(25_000L, AiRetryPolicy.delayBeforeAttemptMs(2, retryAfterMs = 25_000L))
        assertEquals(70_000L, AiRetryPolicy.delayBeforeAttemptMs(2, retryAfterMs = 600_000L))
    }

    @Test
    fun `temporary per minute rate limit is waited out but daily or empty quota is not`() {
        val perMinute = "Превышен лимит запросов или квота (429): You exceeded your current quota. " +
            "Quota exceeded for metric: generate_content_free_tier_requests, limit: 5, model: gemini-3.8-flash, " +
            "description: Generate content requests per minute limit exceeded on Free Tier. Please retry in 24.898563354s."
        assertEquals(25_898L, AiRetryPolicy.rateLimitWaitMs(429, perMinute))
        // Не 429 — не лимит.
        assertEquals(null, AiRetryPolicy.rateLimitWaitMs(503, perMinute))
        // Дневная квота — ждать бесполезно.
        assertEquals(null, AiRetryPolicy.rateLimitWaitMs(429, "Quota exceeded: GenerateRequestsPerDayPerProjectPerModel-FreeTier. Please retry in 20s."))
        // Нулевой лимит модели на тарифе.
        assertEquals(null, AiRetryPolicy.rateLimitWaitMs(429, "Quota exceeded, limit: 0, Please retry in 20s."))
        // Закончились деньги (OpenAI).
        assertEquals(null, AiRetryPolicy.rateLimitWaitMs(429, "You exceeded your current quota (insufficient_quota)"))
        // Слишком долгое ожидание — показываем ошибку сразу.
        assertEquals(null, AiRetryPolicy.rateLimitWaitMs(429, "Rate limit. Please retry in 600s."))
        // Нет подсказки о времени — ошибка сразу.
        assertEquals(null, AiRetryPolicy.rateLimitWaitMs(429, "Too many requests"))
    }

    @Test
    fun `rate limited requests wait and succeed on the next try`() = runTest {
        val llm = HttpAgentLlm(AiProvider.GOOGLE_GEMINI, "k", "gemini-2.5-flash")
        var calls = 0
        llm.postOverride = { _, _, _ ->
            calls++
            if (calls == 1) {
                throw AgentLlmException(
                    "Превышен лимит запросов или квота (429): per minute. Please retry in 24s.",
                    429, retryable = true, retryAfterMs = 25_000L, rateLimited = true
                )
            } else {
                geminiOk
            }
        }
        val attempts = mutableListOf<Int>()
        llm.onRetry = { attempt, _ -> attempts.add(attempt) }

        val turn = llm.step("sys", listOf(AgentMessage.user("привет")), emptyList())

        assertEquals("Привет", turn.text)
        assertEquals(2, calls)
        assertEquals(listOf(2), attempts)
    }

    @Test
    fun `rate limit that never clears is reported after a few waits`() = runTest {
        val llm = HttpAgentLlm(AiProvider.GOOGLE_GEMINI, "k", "gemini-2.5-flash")
        var calls = 0
        llm.postOverride = { _, _, _ ->
            calls++
            throw AgentLlmException(
                "Превышен лимит запросов или квота (429): per minute. Please retry in 24s.",
                429, retryable = true, retryAfterMs = 25_000L, rateLimited = true
            )
        }
        try {
            llm.step("sys", listOf(AgentMessage.user("привет")), emptyList())
            fail("expected AgentLlmException")
        } catch (e: AgentLlmException) {
            assertEquals(429, e.httpCode)
            assertFalse(e.retryable)
        }
        // Первая попытка + MAX_RATE_LIMIT_RETRIES ожиданий.
        assertEquals(1 + AiRetryPolicy.MAX_RATE_LIMIT_RETRIES, calls)
    }

    @Test
    fun `server errors are retried with attempt numbers until the model answers`() = runTest {
        val llm = HttpAgentLlm(AiProvider.GOOGLE_GEMINI, "k", "gemini-2.5-flash")
        var calls = 0
        llm.postOverride = { _, _, _ ->
            calls++
            if (calls < 3) {
                throw AgentLlmException("Ошибка сервера (503): high demand", 503, retryable = true)
            } else {
                geminiOk
            }
        }
        val attempts = mutableListOf<Int>()
        llm.onRetry = { attempt, _ -> attempts.add(attempt) }

        val turn = llm.step("sys", listOf(AgentMessage.user("привет")), emptyList())

        assertEquals("Привет", turn.text)
        assertEquals(3, calls)
        assertEquals(listOf(2, 3), attempts)
    }

    @Test
    fun `retrying stops after eight attempts and reports how many were made`() = runTest {
        val llm = HttpAgentLlm(AiProvider.GOOGLE_GEMINI, "k", "gemini-2.5-flash")
        var calls = 0
        llm.postOverride = { _, _, _ ->
            calls++
            throw AgentLlmException("Ошибка сервера (503): high demand", 503, retryable = true)
        }
        val attempts = mutableListOf<Int>()
        llm.onRetry = { attempt, _ -> attempts.add(attempt) }

        try {
            llm.step("sys", listOf(AgentMessage.user("привет")), emptyList())
            fail("expected AgentLlmException")
        } catch (e: AgentLlmException) {
            assertEquals(8, e.attempts)
            assertEquals(503, e.httpCode)
            assertFalse(e.retryable)
        }
        assertEquals(8, calls)
        assertEquals((2..8).toList(), attempts)
    }

    @Test
    fun `non server errors are reported immediately without retries`() = runTest {
        val llm = HttpAgentLlm(AiProvider.OPENAI, "k", "gpt-4o-mini")
        var calls = 0
        val attempts = mutableListOf<Int>()
        llm.onRetry = { attempt, _ -> attempts.add(attempt) }

        // Неверный ключ / закончилась квота — не сбой сервера.
        llm.postOverride = { _, _, _ ->
            calls++
            throw AgentLlmException("Превышен лимит запросов или квота (429): insufficient_quota", 429, retryable = false)
        }
        try {
            llm.step("sys", listOf(AgentMessage.user("привет")), emptyList())
            fail("expected AgentLlmException")
        } catch (e: AgentLlmException) {
            assertEquals(429, e.httpCode)
            assertEquals(1, e.attempts)
        }
        assertEquals(1, calls)
        assertTrue(attempts.isEmpty())

        // Нет интернета — тоже сразу, с понятным текстом.
        calls = 0
        llm.postOverride = { _, _, _ ->
            calls++
            throw UnknownHostException("api.openai.com")
        }
        try {
            llm.step("sys", listOf(AgentMessage.user("привет")), emptyList())
            fail("expected AgentLlmException")
        } catch (e: AgentLlmException) {
            assertTrue(e.userMessage.contains("Ошибка сети"))
            assertFalse(e.retryable)
        }
        assertEquals(1, calls)
        assertTrue(attempts.isEmpty())
    }

    @Test
    fun `server error delivered inside an http 200 body is retried but auth errors are not`() = runTest {
        val llm = HttpAgentLlm(AiProvider.OPENROUTER, "k", "openai/gpt-4o-mini")
        var calls = 0
        llm.postOverride = { _, _, _ ->
            calls++
            if (calls == 1) {
                """{"error":{"code":503,"message":"Provider returned error"}}"""
            } else {
                """{"choices":[{"finish_reason":"stop","message":{"role":"assistant","content":"Готово"}}]}"""
            }
        }
        val attempts = mutableListOf<Int>()
        llm.onRetry = { attempt, _ -> attempts.add(attempt) }
        val turn = llm.step("sys", listOf(AgentMessage.user("привет")), emptyList())
        assertEquals("Готово", turn.text)
        assertEquals(listOf(2), attempts)

        llm.postOverride = { _, _, _ ->
            """{"error":{"code":401,"message":"No auth credentials found"}}"""
        }
        try {
            llm.step("sys", listOf(AgentMessage.user("привет")), emptyList())
            fail("expected AgentLlmException")
        } catch (e: AgentLlmException) {
            assertEquals(401, e.httpCode)
            assertFalse(e.retryable)
        }
    }

    @Test
    fun `gemini 503 UNAVAILABLE body inside a successful response is treated as a server failure`() {
        val llm = HttpAgentLlm(AiProvider.GOOGLE_GEMINI, "k", "m")
        try {
            llm.parseGeminiResponse(
                """{"error":{"code":503,"message":"This model is currently experiencing high demand.","status":"UNAVAILABLE"}}"""
            )
            fail("expected AgentLlmException")
        } catch (e: AgentLlmException) {
            assertTrue(e.retryable)
            assertEquals(503, e.httpCode)
        }
    }

    @Test
    fun `chat shows the retry attempt while the server keeps failing and clears it afterwards`() = runTest {
        val repo = QuizRepository(context)
        val observed = mutableListOf<Int>()
        repo.agentLlmOverride = object : AgentLlm {
            override var onRetry: ((attempt: Int, reason: String) -> Unit)? = null

            override suspend fun step(
                systemPrompt: String,
                messages: List<AgentMessage>,
                tools: List<AgentToolSpec>
            ): AgentLlmTurn {
                onRetry?.invoke(2, "503")
                observed.add(repo.chatMessages.value.last().retryAttempt)
                onRetry?.invoke(3, "503")
                observed.add(repo.chatMessages.value.last().retryAttempt)
                return finalTurn("Ответил")
            }
        }

        repo.askAiTutor("привет")

        assertEquals(listOf(2, 3), observed)
        val last = repo.chatMessages.value.last()
        assertEquals(0, last.retryAttempt)
        assertEquals("Ответил", last.text)
    }

    @Test
    fun `exhausted retries show an error with the attempt count while other errors show none`() = runTest {
        val repo = QuizRepository(context)
        repo.agentLlmOverride = object : AgentLlm {
            override suspend fun step(
                systemPrompt: String,
                messages: List<AgentMessage>,
                tools: List<AgentToolSpec>
            ): AgentLlmTurn = throw AgentLlmException("Ошибка сервера (503): high demand", 503, attempts = 10)
        }
        repo.askAiTutor("привет")
        val exhausted = repo.chatMessages.value.last()
        assertTrue(exhausted.text.startsWith("⚠️"))
        assertTrue(exhausted.text.contains("HTTP 503"))
        assertTrue(exhausted.text.contains("Попыток: 10"))
        assertEquals(0, exhausted.retryAttempt)
        assertFalse(exhausted.isGenerating)

        repo.agentLlmOverride = object : AgentLlm {
            override suspend fun step(
                systemPrompt: String,
                messages: List<AgentMessage>,
                tools: List<AgentToolSpec>
            ): AgentLlmTurn = throw AgentLlmException("Неверный API-ключ", 401)
        }
        repo.askAiTutor("ещё раз")
        val authError = repo.chatMessages.value.last()
        assertTrue(authError.text.startsWith("⚠️"))
        assertTrue(authError.text.contains("HTTP 401"))
        assertFalse(authError.text.contains("Попыток"))
    }
}
