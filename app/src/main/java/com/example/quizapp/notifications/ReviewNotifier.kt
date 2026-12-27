package com.example.quizapp.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.quizapp.data.model.AppLanguage

/** Показ и скрытие уведомлений о повторении. Два канала — пользователь может выключить любой в системных настройках. */
object ReviewNotifier {
    const val CHANNEL_TODAY = "review_today"
    const val CHANNEL_BACKLOG = "review_backlog"
    private const val ID_TODAY = 4101
    private const val ID_BACKLOG = 4102
    private const val ACCENT_COLOR = 0xFF16A34A.toInt()

    fun ensureChannels(context: Context, lang: AppLanguage) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val today = NotificationChannel(
            CHANNEL_TODAY,
            when (lang) {
                AppLanguage.RU -> "Пора повторять"
                AppLanguage.EN -> "Time to review"
                AppLanguage.ES -> "Hora de repasar"
            },
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = when (lang) {
                AppLanguage.RU -> "Модули, у которых сегодня наступил срок повторения"
                AppLanguage.EN -> "Modules whose review time has come today"
                AppLanguage.ES -> "Módulos cuyo repaso toca hoy"
            }
        }
        val backlog = NotificationChannel(
            CHANNEL_BACKLOG,
            when (lang) {
                AppLanguage.RU -> "Накопившиеся повторения"
                AppLanguage.EN -> "Reviews piling up"
                AppLanguage.ES -> "Repasos acumulados"
            },
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = when (lang) {
                AppLanguage.RU -> "Напоминание раз в сутки, если модулей к повторению накопилось много"
                AppLanguage.EN -> "Once a day, when many modules are waiting for review"
                AppLanguage.ES -> "Una vez al día, cuando hay muchos módulos pendientes"
            }
        }
        manager.createNotificationChannel(today)
        manager.createNotificationChannel(backlog)
    }

    /** Разрешены ли уведомления приложения (на Android 13+ это ещё и runtime-разрешение). */
    fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    @SuppressLint("MissingPermission")
    fun post(context: Context, notice: ReviewNotificationPlanner.Notice) {
        if (!canPost(context)) return
        val isToday = notice.kind == ReviewNotificationPlanner.Kind.TODAY
        val openApp = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            if (isToday) ID_TODAY else ID_BACKLOG,
            openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, if (isToday) CHANNEL_TODAY else CHANNEL_BACKLOG)
            .setSmallIcon(R.drawable.ic_stat_review)
            .setColor(ACCENT_COLOR)
            .setContentTitle(notice.title)
            .setContentText(notice.text)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(if (isToday) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent)
        if (notice.lines.isNotEmpty()) {
            val style = NotificationCompat.InboxStyle().setBigContentTitle(notice.title)
            notice.lines.forEach { style.addLine(it) }
            style.setSummaryText(notice.text)
            builder.setStyle(style)
        } else {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(notice.text))
        }
        try {
            NotificationManagerCompat.from(context).notify(if (isToday) ID_TODAY else ID_BACKLOG, builder.build())
        } catch (_: SecurityException) {
            // Разрешение отозвали между проверкой и показом — уведомление просто не покажется.
        }
    }

    fun cancel(context: Context, kind: ReviewNotificationPlanner.Kind) {
        NotificationManagerCompat.from(context).cancel(
            if (kind == ReviewNotificationPlanner.Kind.TODAY) ID_TODAY else ID_BACKLOG
        )
    }

    fun cancelAll(context: Context) {
        cancel(context, ReviewNotificationPlanner.Kind.TODAY)
        cancel(context, ReviewNotificationPlanner.Kind.BACKLOG)
    }
}
