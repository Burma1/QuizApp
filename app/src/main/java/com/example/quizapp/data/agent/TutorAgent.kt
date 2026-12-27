package com.example.quizapp.data.agent

import com.example.quizapp.data.model.AgentStep
import com.example.quizapp.data.model.AgentStepStatus
import com.example.quizapp.data.model.TouchedModule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import java.util.UUID

/** Канал связи агента с UI. */
interface AgentListener {
    /** Промежуточный текст модели между вызовами инструментов («Сначала посмотрю папки…»). */
    fun onNote(text: String)

    /**
     * Модель не ответила из-за серверного сбоя и запрос повторяется.
     * [attempt] — номер попытки (2, 3, …); 0 — снова всё в порядке, индикатор нужно сбросить.
     */
    fun onRetry(attempt: Int)

    /**
     * Очередная порция текста, которую модель генерирует прямо сейчас (стриминг).
     * Если ход закончился вызовами инструментов, этот текст затем придёт в [onNote].
     */
    fun onTextDelta(delta: String) {}

    fun onStepStart(step: AgentStep)

    fun onStepUpdate(stepId: String, status: AgentStepStatus, detail: String?)

    /** Приостанавливает агента до решения пользователя. true — разрешить. */
    suspend fun confirm(stepId: String, request: AgentApprovalRequest): Boolean
}

/**
 * Журнал изменений одного запуска агента: собирает обратные действия и затронутые модули.
 * Живёт снаружи [TutorAgent.run], поэтому доступен и после ошибки или остановки.
 */
class AgentJournal {
    private val undos = mutableListOf<() -> Unit>()
    private val touchedMap = LinkedHashMap<String, String>()

    val hasChanges: Boolean
        get() = undos.isNotEmpty()

    val touched: List<TouchedModule>
        get() = touchedMap.entries.map { TouchedModule(it.key, it.value) }

    fun record(out: ToolOutput) {
        out.undo?.let { undos.add(it) }
        out.touched.forEach { touchedMap[it.id] = it.title }
    }

    /** Откатывает все изменения в обратном порядке. Возвращает число откатанных операций. */
    fun undoAll(): Int {
        val count = undos.size
        for (u in undos.asReversed()) {
            try {
                u()
            } catch (_: Exception) {
                // Продолжаем откат остальных операций.
            }
        }
        undos.clear()
        return count
    }
}

data class AgentRunResult(
    val finalText: String,
    val hitStepLimit: Boolean = false,
    val llmCalls: Int = 0
)

/**
 * Автономный агент-репетитор (цикл ReAct с нативным function-calling):
 *
 *   модель → вызовы инструментов → результаты → модель → … → финальный ответ.
 *
 * - несколько вызовов за шаг выполняются по порядку, результаты возвращаются одним сообщением;
 * - опасные вызовы приостанавливают цикл до подтверждения пользователя;
 * - все изменения пишутся в [AgentJournal] для отмены;
 * - есть защита от зацикливания и лимит шагов.
 */
class TutorAgent(
    private val llm: AgentLlm,
    private val toolbox: AgentToolbox,
    private val maxSteps: Int = DEFAULT_MAX_STEPS
) {
    companion object {
        const val DEFAULT_MAX_STEPS = 30
        private const val MAX_IDENTICAL_CALLS = 2
        private const val COMPACT_THRESHOLD_CHARS = 80_000
        private const val KEEP_RECENT_TOOL_MESSAGES = 3
        private const val OLD_RESULT_PLACEHOLDER =
            "{\"note\":\"Старый результат сокращён для экономии контекста. Если нужны данные — прочитай их заново.\"}"
    }

    suspend fun run(
        systemPrompt: String,
        history: List<AgentMessage>,
        userMessage: AgentMessage,
        listener: AgentListener,
        journal: AgentJournal
    ): AgentRunResult {
        val messages = ArrayList<AgentMessage>(history)
        messages.add(userMessage)
        val seenCalls = HashMap<String, Int>()

        llm.onRetry = { attempt, _ -> listener.onRetry(attempt) }
        llm.onTextDelta = { delta -> listener.onTextDelta(delta) }
        try {
            return runLoop(systemPrompt, messages, seenCalls, listener, journal)
        } finally {
            llm.onRetry = null
            llm.onTextDelta = null
        }
    }

    private suspend fun runLoop(
        systemPrompt: String,
        messages: ArrayList<AgentMessage>,
        seenCalls: MutableMap<String, Int>,
        listener: AgentListener,
        journal: AgentJournal
    ): AgentRunResult {
        var llmCalls = 0

        while (llmCalls < maxSteps) {
            currentCoroutineContext().ensureActive()
            llmCalls++

            val turn = llm.step(systemPrompt, compact(messages), toolbox.specs)
            listener.onRetry(0)

            val parts = mutableListOf<AgentPart>()
            if (turn.text.isNotBlank()) parts.add(AgentPart.Text(turn.text))
            parts.addAll(turn.toolCalls)
            messages.add(AgentMessage(role = AgentRole.ASSISTANT, parts = parts, providerRaw = turn.providerRaw))

            if (turn.toolCalls.isEmpty()) {
                return AgentRunResult(finalText = turn.text.trim(), hitStepLimit = false, llmCalls = llmCalls)
            }
            if (turn.text.isNotBlank()) listener.onNote(turn.text.trim())

            val results = mutableListOf<AgentPart>()
            for (call in turn.toolCalls) {
                currentCoroutineContext().ensureActive()
                results.add(executeCall(call, turn.truncated, seenCalls, listener, journal))
            }
            messages.add(AgentMessage(role = AgentRole.TOOL, parts = results))
        }

        // Лимит шагов: просим модель подвести итог, инструменты больше не исполняем.
        messages.add(
            AgentMessage.user(
                "Лимит шагов исчерпан. Больше не вызывай инструменты: кратко скажи пользователю, " +
                    "что уже сделано и что осталось сделать."
            )
        )
        val summary = try {
            llm.step(systemPrompt, compact(messages), toolbox.specs).text.trim()
        } catch (e: AgentLlmException) {
            ""
        }
        return AgentRunResult(finalText = summary, hitStepLimit = true, llmCalls = llmCalls)
    }

    private suspend fun executeCall(
        call: AgentPart.ToolCall,
        turnTruncated: Boolean,
        seenCalls: MutableMap<String, Int>,
        listener: AgentListener,
        journal: AgentJournal
    ): AgentPart.ToolResult {
        val stepId = "step_" + UUID.randomUUID().toString()
        listener.onStepStart(AgentStep(stepId, call.name, toolbox.describe(call), AgentStepStatus.RUNNING))

        fun failure(message: String, status: AgentStepStatus = AgentStepStatus.ERROR): AgentPart.ToolResult {
            listener.onStepUpdate(stepId, status, message.take(140))
            return AgentPart.ToolResult(
                callId = call.id,
                name = call.name,
                content = JSONObject().put("error", message).toString(),
                isError = true,
                hasProviderId = call.hasProviderId
            )
        }

        if (turnTruncated) {
            return failure(
                "Ответ был обрезан по лимиту токенов, вызов не выполнен. " +
                    "Повтори его меньшими порциями (не более ~10 карточек на модуль и ~30 карточек за вызов)."
            )
        }
        if (call.parseError != null) {
            return failure("Аргументы вызова не удалось разобрать как JSON (${call.parseError}). Повтори вызов с корректным JSON.")
        }

        val key = call.name + ":" + call.args.toString()
        val times = (seenCalls[key] ?: 0) + 1
        seenCalls[key] = times
        if (times > MAX_IDENTICAL_CALLS) {
            return failure(
                "Этот же вызов уже выполнялся $MAX_IDENTICAL_CALLS раза подряд без изменений в библиотеке. " +
                    "Не повторяй его: либо измени подход, либо ответь пользователю."
            )
        }

        val approval = toolbox.approvalFor(call)
        if (approval != null) {
            listener.onStepUpdate(stepId, AgentStepStatus.AWAITING_APPROVAL, "Нужно подтверждение")
            val allowed = listener.confirm(stepId, approval)
            if (!allowed) {
                listener.onStepUpdate(stepId, AgentStepStatus.DENIED, "Отклонено пользователем")
                return AgentPart.ToolResult(
                    callId = call.id,
                    name = call.name,
                    content = JSONObject()
                        .put("error", "Пользователь отклонил это действие. Ничего не изменено. " +
                            "Не пытайся выполнить его снова — уточни у пользователя, чего он хочет.")
                        .toString(),
                    isError = true,
                    hasProviderId = call.hasProviderId
                )
            }
            listener.onStepUpdate(stepId, AgentStepStatus.RUNNING, null)
        }

        val out = try {
            toolbox.executeSuspend(call)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ToolOutput(
                content = JSONObject().put("error", "Внутренняя ошибка инструмента: ${e.message}").toString(),
                summary = "Внутренняя ошибка",
                isError = true
            )
        }

        journal.record(out)
        // Библиотека изменилась — повторные чтения снова законны.
        if (out.undo != null) seenCalls.clear()

        listener.onStepUpdate(
            stepId,
            if (out.isError) AgentStepStatus.ERROR else AgentStepStatus.DONE,
            out.summary
        )
        return AgentPart.ToolResult(
            callId = call.id,
            name = call.name,
            content = out.content,
            isError = out.isError,
            hasProviderId = call.hasProviderId
        )
    }

    /** Сокращает старые крупные результаты инструментов, когда контекст разрастается. */
    private fun compact(messages: List<AgentMessage>): List<AgentMessage> {
        var total = 0
        for (m in messages) {
            if (m.role == AgentRole.TOOL) {
                for (r in m.toolResults) total += r.content.length
            }
        }
        if (total <= COMPACT_THRESHOLD_CHARS) return messages

        val toolIndexes = messages.indices.filter { messages[it].role == AgentRole.TOOL }
        val keep = toolIndexes.takeLast(KEEP_RECENT_TOOL_MESSAGES).toSet()
        return messages.mapIndexed { i, m ->
            if (m.role == AgentRole.TOOL && i !in keep) {
                m.copy(
                    parts = m.parts.map { p ->
                        if (p is AgentPart.ToolResult && p.content.length > 400) {
                            p.copy(content = OLD_RESULT_PLACEHOLDER)
                        } else {
                            p
                        }
                    }
                )
            } else {
                m
            }
        }
    }
}
