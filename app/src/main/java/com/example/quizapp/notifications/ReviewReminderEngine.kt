package com.example.quizapp.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.quizapp.data.repository.QuizRepository

/**
 * Связывает очередь повторений, настройки и систему: считает план, показывает/убирает уведомления
 * и ставит следующий будильник. Без фоновой службы: система будит приложение будильником
 * ([ReviewReminderReceiver]) ровно тогда, когда нужно что-то проверить.
 */
object ReviewReminderEngine {
    const val ACTION_ALARM = "com.burmal.quizapp.action.REVIEW_ALARM"
    private const val ALARM_REQUEST_CODE = 4100

    enum class Mode {
        /** Сработал будильник или система (перезагрузка, смена времени): можно показывать уведомления. */
        ALARM,

        /** Пользователь открыл приложение: убрать уведомления, считать модули увиденными. */
        FOREGROUND,

        /** Пользователь вышел из приложения: считать модули увиденными и поставить будильник. */
        BACKGROUND
    }

    /** Приложение сейчас на экране (выставляет MainActivity). Тогда будильник уведомление не показывает. */
    @Volatile
    var appInForeground: Boolean = false

    fun run(context: Context, mode: Mode, nowMs: Long = System.currentTimeMillis()) {
        val app = context.applicationContext
        val repository = QuizRepository.shared(app)
        val store = ReviewNotificationStore.shared(app)
        val settings = store.settings.value
        val language = repository.activeLanguage.value

        // Будильник сработал, пока пользователь в приложении: он и так всё видит.
        val effective = if (mode == Mode.ALARM && appInForeground) Mode.FOREGROUND else mode
        val markSeen = effective != Mode.ALARM

        val plan = ReviewNotificationPlanner.plan(
            snapshot = repository.currentReviewSnapshot(nowMs),
            // Убранные из повторений модули уже исключены из снимка очереди.
            hiddenModuleIds = emptySet(),
            settings = settings,
            state = store.loadState(),
            nowMs = nowMs,
            language = language,
            markSeen = markSeen
        )
        store.saveState(plan.newState)

        ReviewNotifier.ensureChannels(app, language)
        if (effective == Mode.FOREGROUND) {
            ReviewNotifier.cancelAll(app)
        } else {
            if (plan.cancelToday) ReviewNotifier.cancel(app, ReviewNotificationPlanner.Kind.TODAY)
            if (plan.cancelBacklog) ReviewNotifier.cancel(app, ReviewNotificationPlanner.Kind.BACKLOG)
        }
        if (!markSeen) {
            plan.notices.forEach { ReviewNotifier.post(app, it) }
        }
        schedule(app, plan.nextWakeMs)
    }

    private fun alarmIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            Intent(context, ReviewReminderReceiver::class.java).setAction(ACTION_ALARM),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /** Один будильник на всё приложение: новый заменяет старый. null — снять будильник. */
    private fun schedule(context: Context, wakeAtMs: Long?) {
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pending = alarmIntent(context)
        if (wakeAtMs == null) {
            alarms.cancel(pending)
            return
        }
        try {
            // Неточный будильник не требует специального разрешения; срабатывает и в режиме сна (может чуть опоздать).
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, wakeAtMs, pending)
        } catch (_: SecurityException) {
            alarms.set(AlarmManager.RTC_WAKEUP, wakeAtMs, pending)
        }
    }
}
