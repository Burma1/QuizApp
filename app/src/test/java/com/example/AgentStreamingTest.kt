package com.example

import com.example.quizapp.data.agent.AgentLlmException
import com.example.quizapp.data.agent.AnthropicStreamAccumulator
import com.example.quizapp.data.agent.GeminiStreamAccumulator
import com.example.quizapp.data.agent.HttpAgentLlm
import com.example.quizapp.data.agent.OpenAiStreamAccumulator
import com.example.quizapp.data.agent.SseParser
import com.example.quizapp.data.model.AiProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Стриминг ответа ИИ: разбор SSE и сборка хода агента из кусочков для всех провайдеров. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AgentStreamingTest {

    private val noCheck: (JSONObject) -> Unit = {}

    private fun feed(lines: List<String>): List<Pair<String?, String>> {
        val events = mutableListOf<Pair<String?, String>>()
        val parser = SseParser { event, data -> events.add(event to data) }
        lines.forEach { parser.feedLine(it) }
        parser.finish()
        return events
    }

    @Test
    fun `sse parser splits events skips comments and joins multiline data`() {
        val events = feed(
            listOf(
                ": OPENROUTER PROCESSING",
                "",
                "event: message_start",
                "data: {\"a\":1}",
                "",
                "data: first",
                "data: second",
                "",
                "data: [DONE]"
            )
        )
        assertEquals(3, events.size)
        assertEquals("message_start", events[0].first)
        assertEquals("{\"a\":1}", events[0].second)
        assertNull(events[1].first)
        assertEquals("first\nsecond", events[1].second)
        assertEquals("[DONE]", events[2].second)
    }

    @Test
    fun `gemini stream emits text live and builds the same turn as a plain response`() {
        val live = StringBuilder()
        val acc = GeminiStreamAccumulator(noCheck) { live.append(it) }
        acc.accept("""{"candidates":[{"content":{"role":"model","parts":[{"text":"Привет, "}]}}]}""")
        acc.accept("""{"candidates":[{"content":{"role":"model","parts":[{"text":"мир!"}]}}]}""")
        acc.accept("""{"candidates":[{"finishReason":"STOP","content":{"role":"model","parts":[{"text":""}]}}]}""")

        assertEquals("Привет, мир!", live.toString())

        val llm = HttpAgentLlm(AiProvider.GOOGLE_GEMINI, "k", "gemini-2.5-flash")
        val turn = llm.parseGeminiResponse(acc.toResponseJson())
        assertEquals("Привет, мир!", turn.text)
        assertTrue(turn.toolCalls.isEmpty())
        // Подряд идущие чистые текстовые куски склеены в одну часть.
        assertEquals(1, turn.providerRaw?.length())
    }

    @Test
    fun `gemini stream keeps thought signatures and function calls untouched`() {
        val acc = GeminiStreamAccumulator(noCheck) {}
        acc.accept("""{"candidates":[{"content":{"parts":[{"text":"Смотрю."}]}}]}""")
        acc.accept(
            """{"candidates":[{"content":{"parts":[
                {"functionCall":{"name":"list_folders","args":{}},"thoughtSignature":"SIG"}]},
                "finishReason":"STOP"}]}"""
        )
        val llm = HttpAgentLlm(AiProvider.GOOGLE_GEMINI, "k", "gemini-2.5-flash")
        val turn = llm.parseGeminiResponse(acc.toResponseJson())
        assertEquals("Смотрю.", turn.text)
        assertEquals(1, turn.toolCalls.size)
        assertEquals("list_folders", turn.toolCalls[0].name)
        val raw = turn.providerRaw
        assertNotNull(raw)
        assertEquals(2, raw!!.length())
        assertEquals("SIG", raw.getJSONObject(1).getString("thoughtSignature"))
    }

    @Test
    fun `gemini stream without candidates is reported as retryable and block reason is kept`() {
        val llm = HttpAgentLlm(AiProvider.GOOGLE_GEMINI, "k", "gemini-2.5-flash")

        val empty = GeminiStreamAccumulator(noCheck) {}
        try {
            llm.parseGeminiResponse(empty.toResponseJson())
            fail("ожидалась ошибка")
        } catch (e: AgentLlmException) {
            assertTrue(e.retryable)
        }

        val blocked = GeminiStreamAccumulator(noCheck) {}
        blocked.accept("""{"promptFeedback":{"blockReason":"SAFETY"}}""")
        try {
            llm.parseGeminiResponse(blocked.toResponseJson())
            fail("ожидалась ошибка")
        } catch (e: AgentLlmException) {
            assertFalse(e.retryable)
            assertTrue(e.userMessage.contains("SAFETY"))
        }
    }

    @Test
    fun `openai stream assembles text and fragmented tool calls`() {
        val live = StringBuilder()
        val acc = OpenAiStreamAccumulator(noCheck) { live.append(it) }
        acc.accept("""{"choices":[{"delta":{"role":"assistant","content":"Сейчас "}}]}""")
        acc.accept("""{"choices":[{"delta":{"content":"посмотрю."}}]}""")
        acc.accept(
            """{"choices":[{"delta":{"tool_calls":[
                {"index":0,"id":"call_1","type":"function","function":{"name":"get_modules","arguments":"{\"module_"}}]}}]}"""
        )
        acc.accept(
            """{"choices":[{"delta":{"tool_calls":[
                {"index":0,"function":{"arguments":"ids\":[\"a\",\"b\"]}"}}]}}]}"""
        )
        acc.accept("""{"choices":[{"delta":{},"finish_reason":"tool_calls"}]}""")
        acc.accept("[DONE]")

        assertEquals("Сейчас посмотрю.", live.toString())

        val llm = HttpAgentLlm(AiProvider.OPENAI, "k", "gpt-4o")
        val turn = llm.parseOpenAiResponse(acc.toResponseJson())
        assertEquals("Сейчас посмотрю.", turn.text)
        assertEquals(1, turn.toolCalls.size)
        assertEquals("call_1", turn.toolCalls[0].id)
        assertEquals("get_modules", turn.toolCalls[0].name)
        assertNull(turn.toolCalls[0].parseError)
        assertEquals(2, turn.toolCalls[0].args.getJSONArray("module_ids").length())
        assertFalse(turn.truncated)
    }

    @Test
    fun `openai stream handles parallel calls null ids and length truncation`() {
        val acc = OpenAiStreamAccumulator(noCheck) {}
        acc.accept(
            """{"choices":[{"delta":{"content":null,"tool_calls":[
                {"index":0,"id":"c0","function":{"name":"list_folders","arguments":"{}"}},
                {"index":1,"id":"c1","function":{"name":"list_modules","arguments":"{}"}}]}}]}"""
        )
        acc.accept("""{"choices":[{"delta":{},"finish_reason":"length"}]}""")
        val llm = HttpAgentLlm(AiProvider.DEEPSEEK, "k", "deepseek-chat")
        val turn = llm.parseOpenAiResponse(acc.toResponseJson())
        assertEquals(listOf("list_folders", "list_modules"), turn.toolCalls.map { it.name })
        assertEquals("", turn.text)
        assertTrue(turn.truncated)
    }

    @Test
    fun `openai stream without choices is retryable and error chunks are checked`() {
        val llm = HttpAgentLlm(AiProvider.OPENROUTER, "k", "m")
        try {
            llm.parseOpenAiResponse(OpenAiStreamAccumulator(noCheck) {}.toResponseJson())
            fail("ожидалась ошибка")
        } catch (e: AgentLlmException) {
            assertTrue(e.retryable)
        }

        val failing = OpenAiStreamAccumulator({ json ->
            if (json.has("error")) throw AgentLlmException("upstream", 503, retryable = true)
        }) {}
        try {
            failing.accept("""{"error":{"code":503,"message":"upstream"}}""")
            fail("ожидалась ошибка")
        } catch (e: AgentLlmException) {
            assertEquals(503, e.httpCode)
            assertTrue(e.retryable)
        }
    }

    @Test
    fun `anthropic stream assembles text and tool use from json deltas`() {
        val live = StringBuilder()
        val acc = AnthropicStreamAccumulator(noCheck) { live.append(it) }
        acc.accept("message_start", """{"type":"message_start","message":{"id":"m1"}}""")
        acc.accept("content_block_start", """{"type":"content_block_start","index":0,"content_block":{"type":"text","text":""}}""")
        acc.accept("content_block_delta", """{"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"Читаю "}}""")
        acc.accept("content_block_delta", """{"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"модули."}}""")
        acc.accept("content_block_stop", """{"type":"content_block_stop","index":0}""")
        acc.accept(
            "content_block_start",
            """{"type":"content_block_start","index":1,"content_block":{"type":"tool_use","id":"toolu_1","name":"get_modules","input":{}}}"""
        )
        acc.accept("content_block_delta", """{"type":"content_block_delta","index":1,"delta":{"type":"input_json_delta","partial_json":"{\"module_ids\":"}}""")
        acc.accept("content_block_delta", """{"type":"content_block_delta","index":1,"delta":{"type":"input_json_delta","partial_json":"[\"a\"]}"}}""")
        acc.accept("content_block_stop", """{"type":"content_block_stop","index":1}""")
        acc.accept("message_delta", """{"type":"message_delta","delta":{"stop_reason":"tool_use"},"usage":{"output_tokens":9}}""")
        acc.accept("message_stop", """{"type":"message_stop"}""")

        assertEquals("Читаю модули.", live.toString())
        val turn = acc.toTurn()
        assertEquals("Читаю модули.", turn.text)
        assertEquals(1, turn.toolCalls.size)
        assertEquals("toolu_1", turn.toolCalls[0].id)
        assertEquals("a", turn.toolCalls[0].args.getJSONArray("module_ids").getString(0))
        assertNull(turn.toolCalls[0].parseError)
        assertFalse(turn.truncated)
    }

    @Test
    fun `anthropic stream marks cut off tool json and max tokens as truncated`() {
        val acc = AnthropicStreamAccumulator(noCheck) {}
        acc.accept(
            "content_block_start",
            """{"type":"content_block_start","index":0,"content_block":{"type":"tool_use","id":"t","name":"add_cards","input":{}}}"""
        )
        acc.accept("content_block_delta", """{"type":"content_block_delta","index":0,"delta":{"type":"input_json_delta","partial_json":"{\"cards\":[{\"term\":"}}""")
        acc.accept("message_delta", """{"type":"message_delta","delta":{"stop_reason":"max_tokens"}}""")
        val turn = acc.toTurn()
        assertTrue(turn.truncated)
        assertNotNull(turn.toolCalls[0].parseError)
    }

    @Test
    fun `anthropic stream error event is passed to the error check`() {
        val acc = AnthropicStreamAccumulator({ json ->
            if (json.has("error")) {
                throw AgentLlmException(json.getJSONObject("error").optString("message"), retryable = true)
            }
        }) {}
        try {
            acc.accept("error", """{"type":"error","error":{"type":"overloaded_error","message":"Overloaded"}}""")
            fail("ожидалась ошибка")
        } catch (e: AgentLlmException) {
            assertTrue(e.retryable)
            assertEquals("Overloaded", e.userMessage)
        }
    }

    @Test
    fun `anthropic payload marks the conversation tail for prompt caching`() {
        val llm = HttpAgentLlm(AiProvider.ANTHROPIC, "k", "claude-sonnet")
        val payload = llm.buildAnthropicPayload(
            "sys",
            listOf(com.example.quizapp.data.agent.AgentMessage.user("привет")),
            emptyList()
        )
        val content = payload.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        val last = content.getJSONObject(content.length() - 1)
        assertEquals("text", last.getString("type"))
        assertEquals("ephemeral", last.getJSONObject("cache_control").getString("type"))
    }
}
