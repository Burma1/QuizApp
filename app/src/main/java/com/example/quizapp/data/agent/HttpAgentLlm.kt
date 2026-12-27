package com.example.quizapp.data.agent

import com.example.quizapp.data.ai.AiClient
import com.example.quizapp.data.ai.AiRetryPolicy
import com.example.quizapp.data.model.AiProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Реализация [AgentLlm] поверх REST API провайдеров с нативным function calling:
 *  - Google Gemini (functionDeclarations / functionCall / functionResponse)
 *  - OpenAI-совместимые: OpenAI, DeepSeek, OpenRouter (tools / tool_calls / role=tool)
 *  - Anthropic (tools / tool_use / tool_result)
 *
 * HTTP-вызовы отменяемы: «Стоп» в UI реально обрывает запрос.
 *
 * Ответ приходит потоком (SSE): текст уходит в [onTextDelta] по мере генерации, а в конце хода
 * собирается тот же [AgentLlmTurn], что и раньше. Если задан [postOverride] (тесты), используется
 * прежний запрос «целиком».
 */
class HttpAgentLlm(
    private val provider: AiProvider,
    private val apiKey: String,
    private val model: String,
    private val ai: AiClient = AiClient(),
    private val baseUrl: String = ""
) : AgentLlm {

    private val transport: OkHttpClient by lazy {
        if (baseUrl.isBlank()) http
        else http.newBuilder().addInterceptor(com.example.quizapp.data.ai.AiEndpoint.interceptor(baseUrl)).build()
    }

    /** Вызывается перед каждой повторной попыткой (2, 3, …) после серверного сбоя. */
    override var onRetry: ((attempt: Int, reason: String) -> Unit)? = null

    /** Порции текста ответа по мере генерации (из фонового потока). */
    override var onTextDelta: ((String) -> Unit)? = null

    /** Тестовый шов: подмена сетевого слоя. В приложении всегда null. */
    internal var postOverride: (suspend (String, Map<String, String>, JSONObject) -> String)? = null

    companion object {
        private const val ANTHROPIC_DEFAULT_MAX_TOKENS = 8192
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        private val http: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .build()
        }
    }

    /**
     * Один шаг цикла агента с повторами.
     *
     * Серверные сбои (5xx/529, UNAVAILABLE, 200-ответ с серверной ошибкой) повторяются до
     * [AiRetryPolicy.MAX_ATTEMPTS] попыток; о каждой повторной попытке сообщается через [onRetry].
     * Всё остальное (нет сети, неверный ключ, квота/429, неверная модель) — ошибка сразу.
     */
    override suspend fun step(
        systemPrompt: String,
        messages: List<AgentMessage>,
        tools: List<AgentToolSpec>
    ): AgentLlmTurn {
        var attempt = 1
        var rateLimitRetries = 0
        while (true) {
            try {
                return when (provider) {
                    AiProvider.GOOGLE_GEMINI -> stepGemini(systemPrompt, messages, tools)
                    AiProvider.ANTHROPIC -> stepAnthropic(systemPrompt, messages, tools)
                    AiProvider.OPENAI -> stepOpenAi("https://api.openai.com/v1/chat/completions", systemPrompt, messages, tools)
                    AiProvider.DEEPSEEK -> stepOpenAi("https://api.deepseek.com/chat/completions", systemPrompt, messages, tools)
                    AiProvider.OPENROUTER -> stepOpenAi("https://openrouter.ai/api/v1/chat/completions", systemPrompt, messages, tools)
                }
            } catch (e: AgentLlmException) {
                if (!e.retryable) throw e
                if (e.rateLimited) rateLimitRetries++
                if (attempt >= AiRetryPolicy.MAX_ATTEMPTS || rateLimitRetries > AiRetryPolicy.MAX_RATE_LIMIT_RETRIES) {
                    throw AgentLlmException(
                        userMessage = e.userMessage,
                        httpCode = e.httpCode,
                        retryable = false,
                        attempts = attempt,
                        rateLimited = e.rateLimited
                    )
                }
                attempt++
                onRetry?.invoke(attempt, e.userMessage)
                delay(AiRetryPolicy.delayBeforeAttemptMs(attempt, e.retryAfterMs))
            } catch (e: IOException) {
                // Нет интернета, DNS, обрыв соединения, таймаут — это не сбой сервера: показываем ошибку сразу.
                throw AgentLlmException(
                    "Ошибка сети при обращении к ${provider.displayName}: ${e.message ?: e.javaClass.simpleName}. " +
                        "Проверьте подключение к интернету.",
                    attempts = attempt
                )
            }
        }
    }

    private suspend fun postJson(url: String, headers: Map<String, String>, payload: JSONObject): String {
        postOverride?.let { return it(url, headers, payload) }

        val builder = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
        for ((k, v) in headers) builder.addHeader(k, v)

        val response = transport.newCall(builder.build()).await()
        return withContext(Dispatchers.IO) {
            response.use { r ->
                val body = r.body?.string().orEmpty()
                if (!r.isSuccessful) throw httpError(r.code, body, r.header("Retry-After"))
                body
            }
        }
    }

    /**
     * Потоковый POST (SSE). Каждое событие отдаётся в [onEvent] из потока IO.
     * Ошибки HTTP превращаются в [AgentLlmException] так же, как в [postJson]; «Стоп» (отмена корутины)
     * обрывает соединение прямо во время чтения. Таймаут чтения (120 с) здесь — это «тишина в потоке»,
     * а не время всего ответа, поэтому длинные ответы больше не упираются в общий лимит.
     */
    private suspend fun postStream(
        url: String,
        headers: Map<String, String>,
        payload: JSONObject,
        onEvent: (event: String?, data: String) -> Unit
    ) {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
        for ((k, v) in headers) builder.addHeader(k, v)

        val call = transport.newCall(builder.build())
        val response = call.await()
        withContext(Dispatchers.IO) {
            val cancelWatcher = coroutineContext[Job]?.invokeOnCompletion { cause ->
                if (cause != null) call.cancel()
            }
            try {
                response.use { r ->
                    if (!r.isSuccessful) {
                        val body = r.body?.string().orEmpty()
                        throw httpError(r.code, body, r.header("Retry-After"))
                    }
                    val source = r.body?.source()
                        ?: throw AgentLlmException("Сервер вернул пустой ответ.", retryable = true)
                    val parser = SseParser(onEvent)
                    while (true) {
                        ensureActive()
                        val line = source.readUtf8Line() ?: break
                        parser.feedLine(line)
                    }
                    parser.finish()
                }
            } catch (e: IOException) {
                // Отмена обрывает чтение исключением IOException("Canceled") — возвращаем как отмену корутины.
                if (!isActive) throw CancellationException("Запрос отменён")
                throw e
            } finally {
                cancelWatcher?.dispose()
            }
        }
    }

    /**
     * Ошибка HTTP → [AgentLlmException]: серверные сбои (5xx) и временный лимит запросов в минуту (429
     * с подсказкой «retry in N s») помечаются как повторяемые; остальное показывается сразу.
     */
    private fun httpError(code: Int, body: String, retryAfterHeader: String?): AgentLlmException {
        val message = ai.extractErrorMessage(code, body, provider)
        val headerMs = retryAfterHeader?.trim()?.toLongOrNull()?.times(1000L)
        val rateWait = AiRetryPolicy.rateLimitWaitMs(code, message + " " + body, headerMs)
        return AgentLlmException(
            userMessage = message,
            httpCode = code,
            retryable = AiRetryPolicy.isServerSideHttpError(code) || rateWait != null,
            retryAfterMs = rateWait ?: headerMs,
            rateLimited = rateWait != null
        )
    }

    /**
     * Некоторые провайдеры (например, OpenRouter при сбое апстрима) отвечают HTTP 200,
     * но кладут ошибку в тело: {"error":{"code":503,...}}. Превращаем её в обычную ошибку.
     */
    private fun throwIfErrorBody(json: JSONObject) {
        val err = json.optJSONObject("error") ?: return
        val code = err.optInt("code", 0)
        val status = err.optString("status")
        val type = err.optString("type")
        val message = err.optString("message").ifBlank { status.ifBlank { "Ошибка сервера" } }
        val serverSide = AiRetryPolicy.isServerSideHttpError(code) ||
            status == "UNAVAILABLE" || status == "INTERNAL" ||
            type == "overloaded_error" || type == "api_error"
        val userMessage = if (code > 0) ai.extractErrorMessage(code, json.toString(), provider) else message
        val rateWait = AiRetryPolicy.rateLimitWaitMs(code, userMessage + " " + json.toString())
        throw AgentLlmException(
            userMessage = userMessage,
            httpCode = if (code > 0) code else null,
            retryable = serverSide || rateWait != null,
            retryAfterMs = rateWait,
            rateLimited = rateWait != null
        )
    }

    private suspend fun stepGemini(
        system: String,
        messages: List<AgentMessage>,
        tools: List<AgentToolSpec>
    ): AgentLlmTurn {
        val primary = ai.resolveSupportedGeminiModel(model)
        val candidates = (listOf(primary) + listOf("gemini-2.5-flash", "gemini-2.0-flash")).distinct()
        val payload = buildGeminiPayload(system, messages, tools)
        var notFound: AgentLlmException? = null
        for (m in candidates) {
            try {
                val body = if (postOverride == null) {
                    streamGemini(m, payload)
                } else {
                    postJson(
                        url = "https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent",
                        headers = mapOf("x-goog-api-key" to apiKey),
                        payload = payload
                    )
                }
                return parseGeminiResponse(body)
            } catch (e: AgentLlmException) {
                if (e.httpCode == 404) notFound = e else throw e
            }
        }
        throw notFound ?: AgentLlmException("Gemini не ответил.")
    }

    private suspend fun streamGemini(model: String, payload: JSONObject): String {
        val acc = GeminiStreamAccumulator({ throwIfErrorBody(it) }) { onTextDelta?.invoke(it) }
        postStream(
            url = "https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse",
            headers = mapOf("x-goog-api-key" to apiKey),
            payload = payload
        ) { _, data -> acc.accept(data) }
        return acc.toResponseJson()
    }

    internal fun buildGeminiPayload(
        system: String,
        messages: List<AgentMessage>,
        tools: List<AgentToolSpec>
    ): JSONObject {
        val contents = JSONArray()

        // Gemini надёжнее всего принимает чередующиеся роли — подряд идущие сообщения одной роли склеиваем.
        fun addContent(role: String, parts: JSONArray) {
            if (parts.length() == 0) return
            val last = if (contents.length() > 0) contents.getJSONObject(contents.length() - 1) else null
            if (last != null && last.optString("role") == role) {
                val existing = last.getJSONArray("parts")
                for (i in 0 until parts.length()) existing.put(parts.get(i))
            } else {
                val copy = JSONArray()
                for (i in 0 until parts.length()) copy.put(parts.get(i))
                contents.put(JSONObject().put("role", role).put("parts", copy))
            }
        }

        for (m in messages) {
            when (m.role) {
                AgentRole.USER -> {
                    addContent("user", ai.buildGeminiPartsForTurn(m.text, m.attachments, m.includeMedia, m.isHistorical))
                }
                AgentRole.ASSISTANT -> {
                    addContent("model", m.providerRaw ?: geminiPartsFromAgentParts(m))
                }
                AgentRole.TOOL -> {
                    addContent("user", geminiToolResponseParts(m))
                }
            }
        }

        val payload = JSONObject()
        payload.put(
            "systemInstruction",
            JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system)))
        )
        payload.put("contents", contents)
        if (tools.isNotEmpty()) {
            val declarations = JSONArray()
            for (t in tools) {
                val d = JSONObject().put("name", t.name).put("description", t.description)
                // Gemini отклоняет OBJECT-схему без свойств — для инструментов без параметров схему опускаем.
                val props = t.parameters.optJSONObject("properties")
                if (props != null && props.length() > 0) d.put("parameters", t.parameters)
                declarations.put(d)
            }
            payload.put("tools", JSONArray().put(JSONObject().put("functionDeclarations", declarations)))
            payload.put(
                "toolConfig",
                JSONObject().put("functionCallingConfig", JSONObject().put("mode", "AUTO"))
            )
        }
        return payload
    }

    private fun geminiPartsFromAgentParts(m: AgentMessage): JSONArray {
        val arr = JSONArray()
        for (p in m.parts) {
            when (p) {
                is AgentPart.Text -> {
                    if (p.text.isNotBlank()) arr.put(JSONObject().put("text", p.text))
                }
                is AgentPart.ToolCall -> {
                    val fc = JSONObject().put("name", p.name).put("args", p.args)
                    if (p.hasProviderId) fc.put("id", p.id)
                    arr.put(JSONObject().put("functionCall", fc))
                }
                is AgentPart.ToolResult -> {
                }
            }
        }
        return arr
    }

    private fun geminiToolResponseParts(m: AgentMessage): JSONArray {
        val arr = JSONArray()
        for (r in m.toolResults) {
            val response = JSONObject()
            response.put(if (r.isError) "error" else "result", parseJsonOrString(r.content))
            val fr = JSONObject().put("name", r.name).put("response", response)
            if (r.hasProviderId) fr.put("id", r.callId)
            arr.put(JSONObject().put("functionResponse", fr))
        }
        return arr
    }

    internal fun parseGeminiResponse(body: String): AgentLlmTurn {
        val json = JSONObject(body)
        throwIfErrorBody(json)
        val candidates = json.optJSONArray("candidates")
        if (candidates == null || candidates.length() == 0) {
            val block = json.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
            if (block.isNotBlank()) {
                throw AgentLlmException("Запрос отклонён фильтрами безопасности модели ($block). Попробуйте переформулировать.")
            }
            throw AgentLlmException("Модель не вернула ответ. Попробуйте ещё раз.", retryable = true)
        }
        val candidate = candidates.getJSONObject(0)
        val parts = candidate.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
        val finish = candidate.optString("finishReason")

        val text = StringBuilder()
        val calls = mutableListOf<AgentPart.ToolCall>()
        for (i in 0 until parts.length()) {
            val p = parts.optJSONObject(i) ?: continue
            val fc = p.optJSONObject("functionCall")
            if (fc != null) {
                val providerId = fc.optString("id")
                calls.add(
                    AgentPart.ToolCall(
                        id = if (providerId.isNotBlank()) providerId else "call_" + UUID.randomUUID().toString(),
                        name = fc.optString("name"),
                        args = fc.optJSONObject("args") ?: JSONObject(),
                        hasProviderId = providerId.isNotBlank()
                    )
                )
            } else if (p.has("text") && !p.optBoolean("thought", false)) {
                text.append(p.optString("text"))
            }
        }

        if (text.isEmpty() && calls.isEmpty()) {
            when {
                finish == "MALFORMED_FUNCTION_CALL" || finish == "UNEXPECTED_TOOL_CALL" ->
                    throw AgentLlmException("Модель вернула некорректный вызов функции ($finish).", retryable = true)
                finish == "MAX_TOKENS" ->
                    throw AgentLlmException("Ответ модели оборван по лимиту токенов. Попробуйте более короткий запрос.")
                finish.isNotBlank() && finish != "STOP" && finish != "OTHER" ->
                    throw AgentLlmException("Модель не вернула ответ (причина: $finish). Попробуйте переформулировать запрос.")
            }
            // STOP с пустым ответом после результатов инструментов — «сказать больше нечего».
            return AgentLlmTurn(text = "", toolCalls = emptyList())
        }
        return AgentLlmTurn(
            text = text.toString().trim(),
            toolCalls = calls,
            truncated = finish == "MAX_TOKENS",
            providerRaw = if (parts.length() > 0) parts else null
        )
    }

    private suspend fun stepOpenAi(
        url: String,
        system: String,
        messages: List<AgentMessage>,
        tools: List<AgentToolSpec>
    ): AgentLlmTurn {
        val payload = buildOpenAiPayload(system, messages, tools)
        val headers = mapOf("Authorization" to "Bearer $apiKey")
        if (postOverride != null) {
            return parseOpenAiResponse(postJson(url, headers, payload))
        }
        payload.put("stream", true)
        val acc = OpenAiStreamAccumulator({ throwIfErrorBody(it) }) { onTextDelta?.invoke(it) }
        postStream(url, headers, payload) { _, data -> acc.accept(data) }
        return parseOpenAiResponse(acc.toResponseJson())
    }

    internal fun buildOpenAiPayload(
        system: String,
        messages: List<AgentMessage>,
        tools: List<AgentToolSpec>
    ): JSONObject {
        val arr = JSONArray()
        arr.put(JSONObject().put("role", "system").put("content", system))
        for (m in messages) {
            when (m.role) {
                AgentRole.USER -> {
                    val content = ai.buildOpenAiMessageContent(m.text, m.attachments, m.includeMedia, m.isHistorical, provider)
                    arr.put(JSONObject().put("role", "user").put("content", content))
                }
                AgentRole.ASSISTANT -> {
                    val text = m.text
                    val calls = m.toolCalls
                    if (text.isNotBlank() || calls.isNotEmpty()) {
                        val o = JSONObject().put("role", "assistant")
                        o.put("content", if (text.isBlank()) JSONObject.NULL else text)
                        if (calls.isNotEmpty()) {
                            val tc = JSONArray()
                            for (c in calls) {
                                tc.put(
                                    JSONObject()
                                        .put("id", c.id)
                                        .put("type", "function")
                                        .put(
                                            "function",
                                            JSONObject().put("name", c.name).put("arguments", c.args.toString())
                                        )
                                )
                            }
                            o.put("tool_calls", tc)
                        }
                        arr.put(o)
                    }
                }
                AgentRole.TOOL -> {
                    for (r in m.toolResults) {
                        arr.put(
                            JSONObject()
                                .put("role", "tool")
                                .put("tool_call_id", r.callId)
                                .put("content", r.content)
                        )
                    }
                }
            }
        }

        val payload = JSONObject()
        payload.put("model", model.ifBlank { provider.defaultModel })
        payload.put("messages", arr)
        if (tools.isNotEmpty()) {
            val ta = JSONArray()
            for (t in tools) {
                ta.put(
                    JSONObject()
                        .put("type", "function")
                        .put(
                            "function",
                            JSONObject()
                                .put("name", t.name)
                                .put("description", t.description)
                                .put("parameters", t.parameters)
                        )
                )
            }
            payload.put("tools", ta)
        }
        return payload
    }

    internal fun parseOpenAiResponse(body: String): AgentLlmTurn {
        val json = JSONObject(body)
        throwIfErrorBody(json)
        val choices = json.optJSONArray("choices")
        if (choices == null || choices.length() == 0) {
            throw AgentLlmException("Модель не вернула ответ. Попробуйте ещё раз.", retryable = true)
        }
        val choice = choices.getJSONObject(0)
        val msg = choice.optJSONObject("message")
            ?: throw AgentLlmException("Модель не вернула сообщение. Попробуйте ещё раз.", retryable = true)
        val finish = choice.optString("finish_reason")

        val text = if (msg.isNull("content")) "" else msg.optString("content")

        val calls = mutableListOf<AgentPart.ToolCall>()
        val tcs = msg.optJSONArray("tool_calls")
        if (tcs != null) {
            for (i in 0 until tcs.length()) {
                val tc = tcs.optJSONObject(i) ?: continue
                val fn = tc.optJSONObject("function") ?: continue
                val argsStr = fn.optString("arguments")
                var parseError: String? = null
                val args = try {
                    if (argsStr.isBlank()) JSONObject() else JSONObject(argsStr)
                } catch (e: Exception) {
                    parseError = e.message ?: "invalid JSON"
                    JSONObject()
                }
                val id = tc.optString("id")
                calls.add(
                    AgentPart.ToolCall(
                        id = if (id.isNotBlank()) id else "call_" + UUID.randomUUID().toString(),
                        name = fn.optString("name"),
                        args = args,
                        hasProviderId = true,
                        parseError = parseError
                    )
                )
            }
        }

        if (text.isBlank() && calls.isEmpty() && finish == "length") {
            throw AgentLlmException("Ответ модели оборван по лимиту токенов. Попробуйте более короткий запрос.")
        }
        return AgentLlmTurn(
            text = text.trim(),
            toolCalls = calls,
            truncated = finish == "length"
        )
    }

    private suspend fun stepAnthropic(
        system: String,
        messages: List<AgentMessage>,
        tools: List<AgentToolSpec>
    ): AgentLlmTurn {
        val payload = buildAnthropicPayload(system, messages, tools)
        val url = "https://api.anthropic.com/v1/messages"
        val headers = mapOf("x-api-key" to apiKey, "anthropic-version" to "2023-06-01")
        if (postOverride != null) {
            return parseAnthropicResponse(postJson(url, headers, payload))
        }
        payload.put("stream", true)
        val acc = AnthropicStreamAccumulator({ throwIfErrorBody(it) }) { onTextDelta?.invoke(it) }
        postStream(url, headers, payload) { event, data -> acc.accept(event, data) }
        return acc.toTurn()
    }

    private fun anthropicMaxTokens(modelName: String): Int {
        val l = modelName.lowercase()
        return if (l.contains("claude-3-opus") || l.contains("claude-3-haiku")) 4096 else ANTHROPIC_DEFAULT_MAX_TOKENS
    }

    internal fun buildAnthropicPayload(
        system: String,
        messages: List<AgentMessage>,
        tools: List<AgentToolSpec>
    ): JSONObject {
        val arr = JSONArray()
        for (m in messages) {
            when (m.role) {
                AgentRole.USER -> {
                    val content = ai.buildAnthropicMessageContent(m.text, m.attachments, m.includeMedia, m.isHistorical)
                    arr.put(JSONObject().put("role", "user").put("content", content))
                }
                AgentRole.ASSISTANT -> {
                    val blocks = JSONArray()
                    for (p in m.parts) {
                        when (p) {
                            is AgentPart.Text -> {
                                if (p.text.isNotBlank()) blocks.put(JSONObject().put("type", "text").put("text", p.text))
                            }
                            is AgentPart.ToolCall -> {
                                blocks.put(
                                    JSONObject()
                                        .put("type", "tool_use")
                                        .put("id", p.id)
                                        .put("name", p.name)
                                        .put("input", p.args)
                                )
                            }
                            is AgentPart.ToolResult -> {
                            }
                        }
                    }
                    if (blocks.length() > 0) {
                        arr.put(JSONObject().put("role", "assistant").put("content", blocks))
                    }
                }
                AgentRole.TOOL -> {
                    val blocks = JSONArray()
                    for (r in m.toolResults) {
                        blocks.put(
                            JSONObject()
                                .put("type", "tool_result")
                                .put("tool_use_id", r.callId)
                                .put("content", r.content)
                                .put("is_error", r.isError)
                        )
                    }
                    if (blocks.length() > 0) {
                        arr.put(JSONObject().put("role", "user").put("content", blocks))
                    }
                }
            }
        }

        markCacheBreakpoint(arr)

        val payload = JSONObject()
        val resolvedModel = model.ifBlank { provider.defaultModel }
        payload.put("model", resolvedModel)
        payload.put("max_tokens", anthropicMaxTokens(resolvedModel))
        // cache_control: system + tools повторяются на каждом шаге цикла — кэшируем префикс.
        payload.put(
            "system",
            JSONArray().put(
                JSONObject()
                    .put("type", "text")
                    .put("text", system)
                    .put("cache_control", JSONObject().put("type", "ephemeral"))
            )
        )
        payload.put("messages", arr)
        if (tools.isNotEmpty()) {
            val ta = JSONArray()
            for (t in tools) {
                ta.put(
                    JSONObject()
                        .put("name", t.name)
                        .put("description", t.description)
                        .put("input_schema", t.parameters)
                )
            }
            payload.put("tools", ta)
        }
        return payload
    }

    /**
     * Вторая кэш-точка (первая — на system, а значит и на tools): последний блок диалога.
     * Каждый шаг цикла агента отличается от предыдущего только хвостом, поэтому провайдер
     * переиспользует уже обработанный префикс — шаги 2…N стартуют заметно быстрее и дешевле.
     * Если префикс короче минимума кэширования, метка просто игнорируется.
     */
    private fun markCacheBreakpoint(messages: JSONArray) {
        if (messages.length() == 0) return
        val last = messages.optJSONObject(messages.length() - 1) ?: return
        val blocks: JSONArray = when (val content = last.opt("content")) {
            is String -> {
                if (content.isBlank()) return
                val arr = JSONArray().put(JSONObject().put("type", "text").put("text", content))
                last.put("content", arr)
                arr
            }
            is JSONArray -> content
            else -> return
        }
        val block = blocks.optJSONObject(blocks.length() - 1) ?: return
        val type = block.optString("type")
        if (type == "tool_result" || (type == "text" && block.optString("text").isNotBlank())) {
            block.put("cache_control", JSONObject().put("type", "ephemeral"))
        }
    }

    internal fun parseAnthropicResponse(body: String): AgentLlmTurn {
        val json = JSONObject(body)
        throwIfErrorBody(json)
        val content = json.optJSONArray("content") ?: JSONArray()
        val text = StringBuilder()
        val calls = mutableListOf<AgentPart.ToolCall>()
        for (i in 0 until content.length()) {
            val block = content.optJSONObject(i) ?: continue
            when (block.optString("type")) {
                "text" -> text.append(block.optString("text"))
                "tool_use" -> {
                    val id = block.optString("id")
                    calls.add(
                        AgentPart.ToolCall(
                            id = if (id.isNotBlank()) id else "call_" + UUID.randomUUID().toString(),
                            name = block.optString("name"),
                            args = block.optJSONObject("input") ?: JSONObject(),
                            hasProviderId = true
                        )
                    )
                }
            }
        }
        val stop = json.optString("stop_reason")
        return AgentLlmTurn(
            text = text.toString().trim(),
            toolCalls = calls,
            truncated = stop == "max_tokens"
        )
    }

    private fun parseJsonOrString(s: String): Any {
        val t = s.trim()
        try {
            if (t.startsWith("{")) return JSONObject(t)
            if (t.startsWith("[")) return JSONArray(t)
        } catch (_: Exception) {
        }
        return s
    }
}

/** Превращает вызов OkHttp в отменяемую suspend-функцию: отмена корутины отменяет HTTP-запрос. */
private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (cont.isActive) cont.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            if (cont.isActive) cont.resume(response) else response.close()
        }
    })
    cont.invokeOnCancellation {
        try {
            this@await.cancel()
        } catch (_: Throwable) {
        }
    }
}
