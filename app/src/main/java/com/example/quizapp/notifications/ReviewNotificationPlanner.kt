package com.example.quizapp.notifications

import com.example.quizapp.data.algorithm.ReviewSnapshot
import com.example.quizapp.data.model.AppLanguage
import java.util.Calendar
import java.util.TimeZone

/**
 * Решает, какие уведомления о повторении отправить сейчас и когда проснуться в следующий раз.
 *
 * Логика чистая (без Android): время, часовой пояс и состояние приходят параметрами, поэтому её можно
 * проверять тестами. Два типа уведомлений:
 *
 *  • TODAY — «Пришло время повторить «Модуль» и ещё N модулей». Модули, у которых ПЕРВАЯ карточка
 *    к повторению стала такой сегодня. Приходит, как только появился новый такой модуль
 *    (не чаще раза в час и не в тихие часы).
 *  • BACKLOG — «N модулей ждут вашего повторения». Модули, которые ждут с прошлых дней
 *    (модули «на сегодня» не считаются). Не чаще раза в сутки, в заданный час, если накопилось
 *    не меньше заданного числа.
 *
 * Модуль, который пользователь скрыл на главной («Не показывать сейчас»), в уведомления не попадает.
 */
object ReviewNotificationPlanner {

    const val TODAY_MIN_GAP_MS = 60L * 60L * 1000L
    const val MAX_TITLE_CHARS = 28
    const val MAX_LISTED_MODULES = 5
    private const val MIN_WAKE_DELAY_MS = 30_000L

    enum class Kind { TODAY, BACKLOG }

    data class Notice(
        val kind: Kind,
        val title: String,
        /** Короткий текст для шторки уведомлений. */
        val text: String,
        /** Строки для развёрнутого вида (список модулей); может быть пустым. */
        val lines: List<String>
    )

    data class Plan(
        /** Что отправить прямо сейчас. */
        val notices: List<Notice>,
        /** Убрать из шторки уже показанное уведомление этого типа (повторять уже нечего или тип отключён). */
        val cancelToday: Boolean,
        val cancelBacklog: Boolean,
        val newState: ReviewNotificationState,
        /** Когда проснуться в следующий раз; null — будить не нужно. */
        val nextWakeMs: Long?
    )

    private data class ModuleDue(
        val id: String,
        val title: String,
        val dueCards: Int,
        val earliestDueMs: Long
    )

    /**
     * @param markSeen пользователь сейчас в приложении или только что вышел из него: все модули «на сегодня»
     *   считаются увиденными, уведомления не отправляются (иначе телефон зазвонил бы сразу после закрытия приложения).
     */
    fun plan(
        snapshot: ReviewSnapshot,
        hiddenModuleIds: Set<String>,
        settings: ReviewNotificationSettings,
        state: ReviewNotificationState,
        nowMs: Long,
        language: AppLanguage,
        zone: TimeZone = TimeZone.getDefault(),
        markSeen: Boolean = false
    ): Plan {
        val modules = snapshot.dueCards
            .filter { it.moduleId !in hiddenModuleIds }
            .groupBy { it.moduleId }
            .map { (id, cards) ->
                ModuleDue(
                    id = id,
                    title = cards.first().moduleTitle,
                    dueCards = cards.size,
                    earliestDueMs = cards.minOf { it.dueTimestamp }
                )
            }
            .sortedWith(compareByDescending<ModuleDue> { it.dueCards }.thenBy { it.title.lowercase() })

        val dayStart = startOfDay(nowMs, zone)
        val todayModules = modules.filter { it.earliestDueMs >= dayStart }
        val backlogModules = modules.filter { it.earliestDueMs < dayStart }

        // Состояние относится к конкретным суткам: новый день — «увиденное» и «отправленное» за вчера сбрасывается.
        val st = if (state.dayStartMs == dayStart) {
            state
        } else {
            state.copy(dayStartMs = dayStart, todayModuleIds = emptySet(), todayNotifiedAtMs = 0L)
        }

        val notices = mutableListOf<Notice>()
        val wakeCandidates = mutableListOf<Long>()
        val masterOn = settings.enabled

        val todayIds = todayModules.map { it.id }.toSet()
        var newTodayIds = if (todayIds.isEmpty()) emptySet() else st.todayModuleIds
        var newTodayAt = if (todayIds.isEmpty()) 0L else st.todayNotifiedAtMs
        val hasNewToday = (todayIds - st.todayModuleIds).isNotEmpty()

        if (markSeen) {
            newTodayIds = todayIds
            newTodayAt = nowMs
        } else if (masterOn && settings.todayEnabled && hasNewToday) {
            val afterGap = if (newTodayAt > 0L) newTodayAt + TODAY_MIN_GAP_MS else nowMs
            val postAt = quietEndAtOrAfter(maxOf(nowMs, afterGap), settings, zone)
            if (postAt <= nowMs) {
                notices += todayNotice(language, todayModules)
                newTodayIds = todayIds
                newTodayAt = nowMs
            } else {
                wakeCandidates += postAt
            }
        }

        var newBacklogDay = st.backlogDayStartMs
        val backlogOn = masterOn && settings.backlogEnabled
        val backlogReady = backlogModules.size >= settings.backlogThreshold
        if (backlogOn) {
            val sentToday = st.backlogDayStartMs == dayStart
            if (!sentToday && backlogReady) {
                val target = atHour(dayStart, settings.backlogHour, zone)
                val postAt = quietEndAtOrAfter(maxOf(nowMs, target), settings, zone)
                if (postAt <= nowMs) {
                    // Время напоминания уже наступило. Пользователь в приложении (markSeen) — список он видит,
                    // напоминать незачем; иначе отправляем. Если время ещё не пришло — просто проснёмся в него.
                    if (!markSeen) notices += backlogNotice(language, backlogModules)
                    newBacklogDay = dayStart
                } else {
                    wakeCandidates += postAt
                }
            } else {
                // Сегодня уже не нужно: проверим завтра в заданный час (накопиться может только со сменой суток).
                val tomorrow = nextDayStart(dayStart, zone)
                wakeCandidates += quietEndAtOrAfter(atHour(tomorrow, settings.backlogHour, zone), settings, zone)
            }
        }

        // Следующее пробуждение: когда у какой-нибудь карточки наступит срок
        if (masterOn && (settings.todayEnabled || settings.backlogEnabled)) {
            snapshot.nextDueTimestamp?.let { next ->
                if (next > nowMs) wakeCandidates += quietEndAtOrAfter(next, settings, zone)
            }
        }

        val nextWake = if (!masterOn) {
            null
        } else {
            wakeCandidates
                .filter { it > nowMs }
                .minOrNull()
                ?.let { maxOf(it, nowMs + MIN_WAKE_DELAY_MS) }
        }

        return Plan(
            notices = notices,
            cancelToday = todayModules.isEmpty() || !(masterOn && settings.todayEnabled),
            cancelBacklog = !backlogOn || !backlogReady,
            newState = ReviewNotificationState(
                dayStartMs = dayStart,
                todayModuleIds = newTodayIds,
                todayNotifiedAtMs = newTodayAt,
                backlogDayStartMs = newBacklogDay
            ),
            nextWakeMs = nextWake
        )
    }

    /** Обрезает длинное название, чтобы оно нормально помещалось в шторке уведомлений. */
    fun limitTitle(title: String, maxChars: Int = MAX_TITLE_CHARS): String {
        val clean = title.trim().replace(Regex("\\s+"), " ")
        return if (clean.length <= maxChars) clean else clean.take(maxChars - 1).trimEnd() + "…"
    }

    fun todayTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.RU -> "Пора повторять"
        AppLanguage.EN -> "Time to review"
        AppLanguage.ES -> "Hora de repasar"
    }

    fun backlogTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.RU -> "Накопились повторения"
        AppLanguage.EN -> "Reviews are piling up"
        AppLanguage.ES -> "Repasos acumulados"
    }

    /**
     * «Пришло время повторить «Название»» (один модуль) или
     * «Пришло время повторить «Название» и ещё N модулей» (несколько).
     */
    fun todayText(lang: AppLanguage, firstTitle: String, moduleCount: Int): String {
        val name = limitTitle(firstTitle)
        val others = (moduleCount - 1).coerceAtLeast(0)
        return when (lang) {
            AppLanguage.RU ->
                if (others == 0) "Пришло время повторить «$name»"
                else "Пришло время повторить «$name» и ещё $others ${pluralRu(others, "модуль", "модуля", "модулей")}"
            AppLanguage.EN ->
                if (others == 0) "Time to review “$name”"
                else "Time to review “$name” and $others more ${if (others == 1) "module" else "modules"}"
            AppLanguage.ES ->
                if (others == 0) "Es hora de repasar «$name»"
                else "Es hora de repasar «$name» y $others ${if (others == 1) "módulo" else "módulos"} más"
        }
    }

    /** «7 модулей ждут вашего повторения». */
    fun backlogText(lang: AppLanguage, moduleCount: Int): String = when (lang) {
        AppLanguage.RU -> "$moduleCount ${pluralRu(moduleCount, "модуль ждёт", "модуля ждут", "модулей ждут")} вашего повторения"
        AppLanguage.EN ->
            if (moduleCount == 1) "1 module is waiting for your review"
            else "$moduleCount modules are waiting for your review"
        AppLanguage.ES ->
            if (moduleCount == 1) "1 módulo espera tu repaso"
            else "$moduleCount módulos esperan tu repaso"
    }

    private fun todayNotice(lang: AppLanguage, modules: List<ModuleDue>): Notice =
        Notice(
            kind = Kind.TODAY,
            title = todayTitle(lang),
            text = todayText(lang, modules.first().title, modules.size),
            lines = moduleLines(lang, modules)
        )

    private fun backlogNotice(lang: AppLanguage, modules: List<ModuleDue>): Notice =
        Notice(
            kind = Kind.BACKLOG,
            title = backlogTitle(lang),
            text = backlogText(lang, modules.size),
            lines = moduleLines(lang, modules)
        )

    /** Список для развёрнутого уведомления: «Название — 12 карт.», не больше [MAX_LISTED_MODULES] строк. */
    private fun moduleLines(lang: AppLanguage, modules: List<ModuleDue>): List<String> {
        val cardsWord = when (lang) {
            AppLanguage.RU -> "карт."
            AppLanguage.EN -> "cards"
            AppLanguage.ES -> "tarj."
        }
        val lines = modules.take(MAX_LISTED_MODULES).map { "${limitTitle(it.title)} — ${it.dueCards} $cardsWord" }
        val rest = modules.size - MAX_LISTED_MODULES
        if (rest <= 0) return lines
        val more = when (lang) {
            AppLanguage.RU -> "…и ещё $rest"
            AppLanguage.EN -> "…and $rest more"
            AppLanguage.ES -> "…y $rest más"
        }
        return lines + more
    }

    /** Склонение по числу: 1 модуль, 2 модуля, 5 модулей (11–14 — «модулей»). */
    internal fun pluralRu(n: Int, one: String, few: String, many: String): String {
        val mod100 = n % 100
        val mod10 = n % 10
        return when {
            mod100 in 11..14 -> many
            mod10 == 1 -> one
            mod10 in 2..4 -> few
            else -> many
        }
    }

    internal fun startOfDay(ms: Long, zone: TimeZone): Long =
        Calendar.getInstance(zone).apply {
            timeInMillis = ms
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun atHour(dayStart: Long, hour: Int, zone: TimeZone): Long =
        Calendar.getInstance(zone).apply {
            timeInMillis = dayStart
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun nextDayStart(dayStart: Long, zone: TimeZone): Long =
        Calendar.getInstance(zone).apply {
            timeInMillis = dayStart
            add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis

    internal fun isQuiet(ms: Long, settings: ReviewNotificationSettings, zone: TimeZone): Boolean {
        if (!settings.quietEnabled) return false
        val start = settings.quietStartHour
        val end = settings.quietEndHour
        if (start == end) return false
        val hour = Calendar.getInstance(zone).apply { timeInMillis = ms }.get(Calendar.HOUR_OF_DAY)
        return if (start < end) hour in start until end else hour >= start || hour < end
    }

    /** Ближайший момент не раньше [ms], который не попадает в тихие часы. */
    internal fun quietEndAtOrAfter(ms: Long, settings: ReviewNotificationSettings, zone: TimeZone): Long {
        if (!isQuiet(ms, settings, zone)) return ms
        val c = Calendar.getInstance(zone).apply {
            timeInMillis = ms
            set(Calendar.HOUR_OF_DAY, settings.quietEndHour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= ms) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }
}
