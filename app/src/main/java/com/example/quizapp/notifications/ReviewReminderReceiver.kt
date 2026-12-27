package com.example.quizapp.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Принимает будильник и системные события (загрузка телефона, обновление приложения, смена времени
 * или часового пояса), после которых нужно заново рассчитать и поставить напоминание.
 */
class ReviewReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        val app = context.applicationContext
        Thread {
            try {
                ReviewReminderEngine.run(app, ReviewReminderEngine.Mode.ALARM)
            } catch (_: Throwable) {
                // Напоминание не должно ронять приложение.
            } finally {
                pending.finish()
            }
        }.start()
    }
}
