package com.example.quizapp.data.ai

/**
 * Единая политика повторов для всех запросов к ИИ (агент и обычные ответы).
 *
 * Повторяем два вида временных сбоев:
 *  1. Сбой на стороне сервера провайдера (5xx, например Gemini 503 UNAVAILABLE «model is currently
 *     experiencing high demand»). Паузы между попытками растут — 3, 6, 12, 20, 30 с, — потому что каждый
 *     повторный запрос засчитывается в лимит провайдера: на бесплатном тарифе Gemini это всего 5 запросов
 *     в минуту, и частые повторы сами превращали 503 в ошибку 429.
 *  2. Временный лимит запросов в минуту (429), когда сервер сам сообщает, через сколько секунд можно
 *     повторить («Please retry in 24.8s»). Ждём указанное время и повторяем, не больше [MAX_RATE_LIMIT_RETRIES] раз.
 *
 * Всё остальное — нет интернета, неверный ключ, дневная квота или закончились деньги (429 без подсказки о
 * времени), неверная модель, отказ по безопасности — показывается пользователю сразу, без повторов.
 */
object AiRetryPolicy {
    /** Всего попыток, включая первую. */
    const val MAX_ATTEMPTS = 8

    /** Сколько раз подряд ждём снятия временного лимита 429, прежде чем показать ошибку. */
    const val MAX_RATE_LIMIT_RETRIES = 3

    private val BACKOFF_MS = longArrayOf(3_000L, 6_000L, 12_000L, 20_000L)
    private const val MAX_BACKOFF_MS = 30_000L
    private const val MAX_RETRY_AFTER_MS = 70_000L

    /** Дольше этого лимит считаем «не временным» и сразу показываем ошибку. */
    private const val MAX_RATE_LIMIT_WAIT_MS = 65_000L
    private const val RATE_LIMIT_SAFETY_MS = 1_000L
    private const val DEFAULT_PER_MINUTE_WAIT_MS = 30_000L

    private val RETRY_IN_SECONDS = Regex("""(?:retry|try again) in ([0-9]+(?:\.[0-9]+)?)\s*s""")
    private val RETRY_IN_MILLIS = Regex("""(?:retry|try again) in ([0-9]+(?:\.[0-9]+)?)\s*ms""")
    private val RETRY_DELAY_FIELD = Regex("""retrydelay"?\s*[:=]\s*"?([0-9]+(?:\.[0-9]+)?)s""")
    private val ZERO_LIMIT = Regex("""limit: 0\b""")

    /** 5xx (кроме «не реализовано» и «версия HTTP не поддерживается») и 529 Anthropic «overloaded». */
    fun isServerSideHttpError(code: Int): Boolean =
        code in 500..599 && code != 501 && code != 505

    /**
     * Сколько мс ждать до повтора, если [code] — временный лимит запросов (429); иначе null.
     *
     * @param text текст ошибки сервера (из него берём «retry in N s» и признаки дневной квоты)
     * @param retryAfterMs подсказка из заголовка Retry-After, мс
     */
    fun rateLimitWaitMs(code: Int, text: String, retryAfterMs: Long? = null): Long? {
        if (code != 429) return null
        val low = text.lowercase()
        // Дневная квота, нулевой лимит модели на этом тарифе, закончились деньги — ждать бесполезно.
        if ("perday" in low || "per day" in low || "per_day" in low ||
            ZERO_LIMIT.containsMatchIn(low) ||
            "insufficient_quota" in low || "billing_hard_limit" in low
        ) return null

        val hinted: Long? =
            RETRY_IN_SECONDS.find(low)?.groupValues?.get(1)?.toDoubleOrNull()?.let { (it * 1000).toLong() }
                ?: RETRY_DELAY_FIELD.find(low)?.groupValues?.get(1)?.toDoubleOrNull()?.let { (it * 1000).toLong() }
                ?: RETRY_IN_MILLIS.find(low)?.groupValues?.get(1)?.toDoubleOrNull()?.toLong()
                ?: retryAfterMs
                ?: if ("per minute" in low || "perminute" in low || "per_minute" in low) DEFAULT_PER_MINUTE_WAIT_MS else null

        val wait = hinted ?: return null
        if (wait > MAX_RATE_LIMIT_WAIT_MS) return null
        return wait + RATE_LIMIT_SAFETY_MS
    }

    /**
     * Подсказка под текстом ошибки. Для 429 это не «проверьте ключ», а объяснение про лимиты:
     * ключ при этом рабочий, просто исчерпан лимит запросов или квота тарифа.
     */
    fun failureHint(code: Int?, providerName: String, forAgent: Boolean = false): String {
        val tail = if (forAgent) " Если модель не поддерживает вызов функций, выберите другую." else ""
        return when (code) {
            429 -> "Ключ рабочий — исчерпан лимит запросов или квота тарифа $providerName " +
                "(на бесплатном тарифе Gemini — около 5 запросов в минуту). " +
                "Подождите минуту и повторите, выберите другую модель в Настройках или подключите платный тариф."
            else -> "Проверьте правильность API-ключа и выбранной модели в Настройках.$tail"
        }
    }

    /**
     * Пауза перед попыткой номер [nextAttempt] (2..MAX_ATTEMPTS).
     * Нарастает: 3с, 6с, 12с, 20с, затем 30с; если сервер прислал время ожидания — не меньше него (но не дольше 70с).
     */
    fun delayBeforeAttemptMs(nextAttempt: Int, retryAfterMs: Long? = null): Long {
        val index = (nextAttempt - 2).coerceAtLeast(0)
        val base = if (index < BACKOFF_MS.size) BACKOFF_MS[index] else MAX_BACKOFF_MS
        val hinted = (retryAfterMs ?: 0L).coerceIn(0L, MAX_RETRY_AFTER_MS)
        return maxOf(base, hinted)
    }
}
