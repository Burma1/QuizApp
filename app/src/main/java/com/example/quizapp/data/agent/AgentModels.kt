package com.example.quizapp.data.agent

import com.example.quizapp.data.model.ChatAttachment
import org.json.JSONArray
import org.json.JSONObject

/**
 * Провайдер-независимая модель диалога агента.
 *
 * Агент оперирует этими типами; конкретные форматы Gemini / OpenAI / Anthropic
 * строятся из них в [HttpAgentLlm].
 */
enum class AgentRole { USER, ASSISTANT, TOOL }

sealed class AgentPart {
    data class Text(val text: String) : AgentPart()

    /**
     * Вызов инструмента, запрошенный моделью.
     *
     * @param hasProviderId true, если [id] выдал сам провайдер (его нужно вернуть в ответе как есть);
     *                      false, если id сгенерирован локально.
     * @param parseError не null, если аргументы пришли в виде невалидного JSON.
     */
    data class ToolCall(
        val id: String,
        val name: String,
        val args: JSONObject,
        val hasProviderId: Boolean = true,
        val parseError: String? = null
    ) : AgentPart()

    data class ToolResult(
        val callId: String,
        val name: String,
        val content: String,
        val isError: Boolean = false,
        val hasProviderId: Boolean = true
    ) : AgentPart()
}

data class AgentMessage(
    val role: AgentRole,
    val parts: List<AgentPart>,
    val attachments: List<ChatAttachment> = emptyList(),
    /** Передавать ли бинарные вложения (фото, страницы PDF) модели в этом сообщении. */
    val includeMedia: Boolean = true,
    /** Сообщение из прошлых реплик: текстовые вложения сокращаются сильнее. */
    val isHistorical: Boolean = false,
    /**
     * «Сырые» части ответа модели (нужны Gemini: thoughtSignature должна вернуться как есть,
     * иначе модели 2.5/3 отклоняют следующий шаг цикла с вызовами функций).
     */
    val providerRaw: JSONArray? = null
) {
    val text: String
        get() = parts.filterIsInstance<AgentPart.Text>().joinToString("\n") { it.text }

    val toolCalls: List<AgentPart.ToolCall>
        get() = parts.filterIsInstance<AgentPart.ToolCall>()

    val toolResults: List<AgentPart.ToolResult>
        get() = parts.filterIsInstance<AgentPart.ToolResult>()

    companion object {
        fun user(
            text: String,
            attachments: List<ChatAttachment> = emptyList(),
            includeMedia: Boolean = true,
            isHistorical: Boolean = false
        ) = AgentMessage(
            role = AgentRole.USER,
            parts = listOf(AgentPart.Text(text)),
            attachments = attachments,
            includeMedia = includeMedia,
            isHistorical = isHistorical
        )

        fun assistant(text: String) = AgentMessage(
            role = AgentRole.ASSISTANT,
            parts = listOf(AgentPart.Text(text))
        )
    }
}

/** Описание инструмента для модели. [parameters] — JSON Schema (type=object). */
data class AgentToolSpec(
    val name: String,
    val description: String,
    val parameters: JSONObject
)

/** Один ответ модели: текст и/или вызовы инструментов. */
data class AgentLlmTurn(
    val text: String,
    val toolCalls: List<AgentPart.ToolCall> = emptyList(),
    /** Ответ оборван по лимиту токенов — вызовы инструментов могут быть неполными. */
    val truncated: Boolean = false,
    val providerRaw: JSONArray? = null
)

/** Абстракция над LLM: один «шаг» цикла агента. Подменяется в тестах. */
interface AgentLlm {
    suspend fun step(
        systemPrompt: String,
        messages: List<AgentMessage>,
        tools: List<AgentToolSpec>
    ): AgentLlmTurn

    /**
     * Вызывается, когда реализация начинает повторную попытку после серверного сбоя:
     * [attempt] — номер попытки (2, 3, …), [reason] — причина предыдущего сбоя.
     * Реализации без повторов могут не переопределять.
     */
    var onRetry: ((attempt: Int, reason: String) -> Unit)?
        get() = null
        set(value) {}

    /**
     * Стриминг: вызывается порциями по мере генерации текста моделью (SSE). Порции приходят из
     * фонового потока. Реализации без стриминга (и тестовые заглушки) его просто не вызывают —
     * тогда текст приходит целиком в [AgentLlmTurn.text], как и раньше.
     */
    var onTextDelta: ((String) -> Unit)?
        get() = null
        set(value) {}
}

/**
 * @param retryable серверный сбой, после которого имеет смысл повторить запрос
 * @param retryAfterMs подсказка сервера (заголовок Retry-After), мс
 * @param attempts сколько попыток было сделано к моменту, когда ошибка показана пользователю
 * @param rateLimited временный лимит запросов в минуту (429): повторяем после паузы [retryAfterMs],
 * но не больше AiRetryPolicy.MAX_RATE_LIMIT_RETRIES раз подряд
 */
class AgentLlmException(
    val userMessage: String,
    val httpCode: Int? = null,
    val retryable: Boolean = false,
    val retryAfterMs: Long? = null,
    val attempts: Int = 1,
    val rateLimited: Boolean = false
) : RuntimeException(userMessage)
