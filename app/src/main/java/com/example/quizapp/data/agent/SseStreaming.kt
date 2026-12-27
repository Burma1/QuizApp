package com.example.quizapp.data.agent

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.TreeMap
import java.util.UUID

/**
 * Стриминг ответа модели по SSE (Server-Sent Events).
 *
 * Идея: каждый провайдер присылает ответ кусочками. [SseParser] режет поток на события, а сборщики
 * ([GeminiStreamAccumulator], [OpenAiStreamAccumulator], [AnthropicStreamAccumulator]) на лету
 * отдают текст в UI и в конце собирают ТОЧНО ТАКОЙ ЖЕ ответ, какой раньше приходил одним куском
 * (Gemini и OpenAI — «синтетический» JSON, который разбирают прежние parseGeminiResponse /
 * parseOpenAiResponse, поэтому вся обработка ошибок, обрезки по токенам и вызовов инструментов
 * осталась прежней).
 */

/** Построчный разбор SSE: события разделяются пустой строкой, строки «:…» — комментарии (keep-alive). */
internal class SseParser(private val onEvent: (event: String?, data: String) -> Unit) {
    private var event: String? = null
    private val data = StringBuilder()
    private var hasData = false

    fun feedLine(line: String) {
        when {
            line.isEmpty() -> dispatch()
            line.startsWith(":") -> Unit
            line.startsWith("event:") -> event = line.substring(6).trim()
            line.startsWith("data:") -> {
                if (hasData) data.append('\n')
                data.append(line.substring(5).removePrefix(" "))
                hasData = true
            }
        }
    }

    /** Поток закончился без завершающей пустой строки — отдаём последнее событие. */
    fun finish() = dispatch()

    private fun dispatch() {
        if (!hasData) {
            event = null
            return
        }
        val payload = data.toString()
        val name = event
        data.setLength(0)
        hasData = false
        event = null
        onEvent(name, payload)
    }
}

/** org.json: optString от JSON null возвращает строку "null" — здесь null и отсутствие дают "". */
private fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key)

private fun parseJsonOrNull(data: String): JSONObject? =
    try {
        JSONObject(data)
    } catch (_: JSONException) {
        null
    }

internal class GeminiStreamAccumulator(
    private val checkError: (JSONObject) -> Unit,
    private val onText: (String) -> Unit
) {
    private val parts = JSONArray()
    private var finishReason = ""
    private var blockReason = ""
    private var sawCandidate = false

    fun accept(data: String) {
        val json = parseJsonOrNull(data) ?: return
        checkError(json)

        val block = json.optJSONObject("promptFeedback")?.str("blockReason").orEmpty()
        if (block.isNotBlank()) blockReason = block

        val candidate = json.optJSONArray("candidates")?.optJSONObject(0) ?: return
        sawCandidate = true
        val finish = candidate.str("finishReason")
        if (finish.isNotBlank()) finishReason = finish

        val chunk = candidate.optJSONObject("content")?.optJSONArray("parts") ?: return
        for (i in 0 until chunk.length()) {
            val part = chunk.optJSONObject(i) ?: continue
            if (isVisibleText(part)) {
                val t = part.str("text")
                if (t.isNotEmpty()) onText(t)
            }
            append(part)
        }
    }

    /** Текст для пользователя (части-«мысли» и вызовы функций не показываем). */
    private fun isVisibleText(p: JSONObject): Boolean =
        p.has("text") && !p.has("functionCall") && !p.optBoolean("thought", false)

    /** Текстовая часть без подписи: только такие части можно безопасно склеивать между собой. */
    private fun isPlainText(p: JSONObject): Boolean =
        isVisibleText(p) && !p.has("thoughtSignature")

    /**
     * Сохраняем части как пришли (Gemini 2.5/3 требует вернуть thoughtSignature без изменений),
     * склеивая только подряд идущие «чистые» текстовые куски — иначе история раздулась бы
     * сотнями крошечных частей.
     */
    private fun append(part: JSONObject) {
        val last = if (parts.length() > 0) parts.optJSONObject(parts.length() - 1) else null
        if (last != null && isPlainText(last) && isPlainText(part)) {
            last.put("text", last.str("text") + part.str("text"))
        } else {
            parts.put(JSONObject(part.toString()))
        }
    }

    /** Ответ в формате обычного (не потокового) generateContent — его разбирает parseGeminiResponse. */
    fun toResponseJson(): String {
        val root = JSONObject()
        val candidates = JSONArray()
        if (sawCandidate) {
            val candidate = JSONObject()
                .put("content", JSONObject().put("role", "model").put("parts", parts))
            if (finishReason.isNotBlank()) candidate.put("finishReason", finishReason)
            candidates.put(candidate)
        }
        root.put("candidates", candidates)
        if (blockReason.isNotBlank()) {
            root.put("promptFeedback", JSONObject().put("blockReason", blockReason))
        }
        return root.toString()
    }
}

internal class OpenAiStreamAccumulator(
    private val checkError: (JSONObject) -> Unit,
    private val onText: (String) -> Unit
) {
    private class CallBuf {
        var id = ""
        var name = ""
        val args = StringBuilder()
    }

    private val text = StringBuilder()
    private val calls = TreeMap<Int, CallBuf>()
    private var finish = ""
    private var sawChoice = false

    fun accept(data: String) {
        if (data.trim() == "[DONE]") return
        val json = parseJsonOrNull(data) ?: return
        checkError(json)

        val choice = json.optJSONArray("choices")?.optJSONObject(0) ?: return
        sawChoice = true
        val fr = choice.str("finish_reason")
        if (fr.isNotBlank()) finish = fr

        val delta = choice.optJSONObject("delta") ?: return
        val piece = delta.str("content")
        if (piece.isNotEmpty()) {
            text.append(piece)
            onText(piece)
        }

        val toolCalls = delta.optJSONArray("tool_calls") ?: return
        for (i in 0 until toolCalls.length()) {
            val tc = toolCalls.optJSONObject(i) ?: continue
            val id = tc.str("id")
            // Обычно у вызова есть index; если провайдер его не шлёт — новый id значит новый вызов.
            val index = when {
                tc.has("index") -> tc.optInt("index")
                id.isNotBlank() -> calls.size
                else -> (calls.size - 1).coerceAtLeast(0)
            }
            val buf = calls.getOrPut(index) { CallBuf() }
            if (id.isNotBlank()) buf.id = id
            val fn = tc.optJSONObject("function") ?: continue
            val name = fn.str("name")
            if (name.isNotBlank()) buf.name = name
            buf.args.append(fn.str("arguments"))
        }
    }

    /** Ответ в формате обычного chat/completions — его разбирает parseOpenAiResponse. */
    fun toResponseJson(): String {
        if (!sawChoice) return JSONObject().put("choices", JSONArray()).toString()
        val message = JSONObject().put("role", "assistant")
        message.put("content", if (text.isEmpty()) JSONObject.NULL else text.toString())
        if (calls.isNotEmpty()) {
            val arr = JSONArray()
            for (buf in calls.values) {
                arr.put(
                    JSONObject()
                        .put("id", buf.id)
                        .put("type", "function")
                        .put("function", JSONObject().put("name", buf.name).put("arguments", buf.args.toString()))
                )
            }
            message.put("tool_calls", arr)
        }
        val choice = JSONObject().put("message", message).put("finish_reason", finish)
        return JSONObject().put("choices", JSONArray().put(choice)).toString()
    }
}

internal class AnthropicStreamAccumulator(
    private val checkError: (JSONObject) -> Unit,
    private val onText: (String) -> Unit
) {
    private class Block(val type: String) {
        val text = StringBuilder()
        var id = ""
        var name = ""
        val json = StringBuilder()
    }

    private val blocks = TreeMap<Int, Block>()
    private var stopReason = ""

    fun accept(event: String?, data: String) {
        val json = parseJsonOrNull(data) ?: return
        // Событие «error» (например, overloaded_error) приходит прямо в потоке.
        checkError(json)

        when (json.str("type").ifBlank { event.orEmpty() }) {
            "content_block_start" -> {
                val block = json.optJSONObject("content_block") ?: return
                val b = Block(block.str("type"))
                when (b.type) {
                    "tool_use" -> {
                        b.id = block.str("id")
                        b.name = block.str("name")
                    }
                    "text" -> {
                        val t = block.str("text")
                        if (t.isNotEmpty()) {
                            b.text.append(t)
                            onText(t)
                        }
                    }
                }
                blocks[json.optInt("index")] = b
            }
            "content_block_delta" -> {
                val b = blocks[json.optInt("index")] ?: return
                val delta = json.optJSONObject("delta") ?: return
                when (delta.str("type")) {
                    "text_delta" -> {
                        val t = delta.str("text")
                        if (t.isNotEmpty()) {
                            b.text.append(t)
                            onText(t)
                        }
                    }
                    "input_json_delta" -> b.json.append(delta.str("partial_json"))
                }
            }
            "message_delta" -> {
                val reason = json.optJSONObject("delta")?.str("stop_reason").orEmpty()
                if (reason.isNotBlank()) stopReason = reason
            }
        }
    }

    fun toTurn(): AgentLlmTurn {
        val text = StringBuilder()
        val calls = mutableListOf<AgentPart.ToolCall>()
        for (b in blocks.values) {
            when (b.type) {
                "text" -> text.append(b.text)
                "tool_use" -> {
                    val raw = b.json.toString()
                    var parseError: String? = null
                    val args = try {
                        if (raw.isBlank()) JSONObject() else JSONObject(raw)
                    } catch (e: JSONException) {
                        parseError = e.message ?: "invalid JSON"
                        JSONObject()
                    }
                    calls.add(
                        AgentPart.ToolCall(
                            id = if (b.id.isNotBlank()) b.id else "call_" + UUID.randomUUID().toString(),
                            name = b.name,
                            args = args,
                            hasProviderId = true,
                            parseError = parseError
                        )
                    )
                }
            }
        }
        return AgentLlmTurn(
            text = text.toString().trim(),
            toolCalls = calls,
            truncated = stopReason == "max_tokens"
        )
    }
}
