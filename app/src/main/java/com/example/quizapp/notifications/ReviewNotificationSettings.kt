package com.example.quizapp.notifications

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Настройки уведомлений о повторении (раздел «Уведомления» в настройках).
 * Хранятся отдельно от основной базы: это настройки устройства, в резервную копию они не входят.
 */
data class ReviewNotificationSettings(
    /** Главный выключатель: выключен — не приходит ни одно уведомление о повторении. */
    val enabled: Boolean = true,
    /** Шаблон «Пришло время повторить «Модуль» и ещё N модулей» — модули, срок которых наступил сегодня. */
    val todayEnabled: Boolean = true,
    /** Шаблон «N модулей ждут вашего повторения» — модули, которые не повторили в предыдущие дни. */
    val backlogEnabled: Boolean = true,
    /** С какого числа накопившихся модулей напоминать (без учёта модулей «на сегодня»). */
    val backlogThreshold: Int = DEFAULT_BACKLOG_THRESHOLD,
    /** Во сколько (час, 0–23) присылать напоминание о накопившихся; не чаще раза в сутки. */
    val backlogHour: Int = DEFAULT_BACKLOG_HOUR,
    /** Не беспокоить в тихие часы: уведомление переносится на конец тихих часов. */
    val quietEnabled: Boolean = true,
    val quietStartHour: Int = DEFAULT_QUIET_START,
    val quietEndHour: Int = DEFAULT_QUIET_END
) {
    /** Значения всегда в допустимых границах (на случай испорченных настроек). */
    fun sanitized(): ReviewNotificationSettings = copy(
        backlogThreshold = backlogThreshold.coerceIn(MIN_BACKLOG_THRESHOLD, MAX_BACKLOG_THRESHOLD),
        backlogHour = backlogHour.coerceIn(0, 23),
        quietStartHour = quietStartHour.coerceIn(0, 23),
        quietEndHour = quietEndHour.coerceIn(0, 23)
    )

    /** Сколько типов уведомлений включено (для подписи в настройках). */
    val activeTypesCount: Int
        get() = if (!enabled) 0 else (if (todayEnabled) 1 else 0) + (if (backlogEnabled) 1 else 0)

    companion object {
        const val DEFAULT_BACKLOG_THRESHOLD = 3
        const val DEFAULT_BACKLOG_HOUR = 18
        const val DEFAULT_QUIET_START = 22
        const val DEFAULT_QUIET_END = 8
        const val MIN_BACKLOG_THRESHOLD = 1
        const val MAX_BACKLOG_THRESHOLD = 30
    }
}

/**
 * Что уже отправлено: нужно, чтобы не присылать одно и то же дважды.
 * Меняется только планировщиком ([ReviewNotificationPlanner]).
 */
data class ReviewNotificationState(
    /** Начало суток (локальное время), к которым относятся остальные поля. */
    val dayStartMs: Long = 0L,
    /** Модули «на сегодня», о которых пользователь уже уведомлён (или видел их в приложении). */
    val todayModuleIds: Set<String> = emptySet(),
    /** Когда последний раз уведомляли о модулях «на сегодня». */
    val todayNotifiedAtMs: Long = 0L,
    /** Начало суток, в которые уже отправляли напоминание о накопившихся (раз в сутки). */
    val backlogDayStartMs: Long = 0L
)

class ReviewNotificationStore private constructor(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<ReviewNotificationSettings> = _settings.asStateFlow()

    fun update(transform: (ReviewNotificationSettings) -> ReviewNotificationSettings) {
        val next = transform(_settings.value).sanitized()
        _settings.value = next
        prefs.edit()
            .putBoolean("enabled", next.enabled)
            .putBoolean("today_enabled", next.todayEnabled)
            .putBoolean("backlog_enabled", next.backlogEnabled)
            .putInt("backlog_threshold", next.backlogThreshold)
            .putInt("backlog_hour", next.backlogHour)
            .putBoolean("quiet_enabled", next.quietEnabled)
            .putInt("quiet_start", next.quietStartHour)
            .putInt("quiet_end", next.quietEndHour)
            .apply()
    }

    private fun loadSettings(): ReviewNotificationSettings {
        val d = ReviewNotificationSettings()
        return ReviewNotificationSettings(
            enabled = prefs.getBoolean("enabled", d.enabled),
            todayEnabled = prefs.getBoolean("today_enabled", d.todayEnabled),
            backlogEnabled = prefs.getBoolean("backlog_enabled", d.backlogEnabled),
            backlogThreshold = prefs.getInt("backlog_threshold", d.backlogThreshold),
            backlogHour = prefs.getInt("backlog_hour", d.backlogHour),
            quietEnabled = prefs.getBoolean("quiet_enabled", d.quietEnabled),
            quietStartHour = prefs.getInt("quiet_start", d.quietStartHour),
            quietEndHour = prefs.getInt("quiet_end", d.quietEndHour)
        ).sanitized()
    }

    fun loadState(): ReviewNotificationState = ReviewNotificationState(
        dayStartMs = prefs.getLong("state_day_start", 0L),
        todayModuleIds = prefs.getStringSet("state_today_ids", emptySet())?.toSet().orEmpty(),
        todayNotifiedAtMs = prefs.getLong("state_today_at", 0L),
        backlogDayStartMs = prefs.getLong("state_backlog_day", 0L)
    )

    fun saveState(state: ReviewNotificationState) {
        prefs.edit()
            .putLong("state_day_start", state.dayStartMs)
            .putStringSet("state_today_ids", state.todayModuleIds.toSet())
            .putLong("state_today_at", state.todayNotifiedAtMs)
            .putLong("state_backlog_day", state.backlogDayStartMs)
            .apply()
    }

    /** Системное окно разрешения на уведомления (Android 13+) уже показывали при первом запуске. */
    var permissionAsked: Boolean
        get() = prefs.getBoolean("permission_asked", false)
        set(value) {
            prefs.edit().putBoolean("permission_asked", value).apply()
        }

    companion object {
        private const val PREFS_NAME = "review_notifications"

        @Volatile
        private var instance: ReviewNotificationStore? = null

        fun shared(context: Context): ReviewNotificationStore =
            instance ?: synchronized(this) {
                instance ?: ReviewNotificationStore(context.applicationContext).also { instance = it }
            }
    }
}
