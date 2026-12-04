package com.example.quizapp.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.quizapp.data.model.AppLanguage
import com.example.quizapp.notifications.ReviewNotificationPlanner
import com.example.quizapp.notifications.ReviewNotificationSettings
import com.example.quizapp.notifications.ReviewNotifier

private fun tr(lang: AppLanguage, ru: String, en: String, es: String): String = when (lang) {
    AppLanguage.RU -> ru
    AppLanguage.EN -> en
    AppLanguage.ES -> es
}

internal fun notificationsTitle(lang: AppLanguage): String =
    tr(lang, "Уведомления", "Notifications", "Notificaciones")

/** Подпись строки «Уведомления» в корне настроек. */
internal fun notificationsSummary(lang: AppLanguage, s: ReviewNotificationSettings): String {
    val n = s.activeTypesCount
    return when {
        !s.enabled -> tr(lang, "Выключены", "Off", "Desactivadas")
        n == 0 -> tr(lang, "Ничего не выбрано", "Nothing selected", "Nada seleccionado")
        else -> tr(lang, "Повторения: включено $n из 2", "Reviews: $n of 2 on", "Repasos: $n de 2 activos")
    }
}

private fun hourLabel(hour: Int): String = "%02d:00".format(hour)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotificationsSettingsSubScreen(
    activeLanguage: AppLanguage,
    settings: ReviewNotificationSettings,
    onSettingsChange: (ReviewNotificationSettings) -> Unit,
    onBack: () -> Unit
) {
    val lang = activeLanguage
    val context = LocalContext.current

    // Разрешение могли выдать или отозвать в системных настройках — перепроверяем при возврате на экран.
    var permissionTick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val canPost = remember(permissionTick) { ReviewNotifier.canPost(context) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = notificationsTitle(lang),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("notifications_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SettingsCard {
                SwitchRow(
                    title = tr(lang, "Уведомления о повторении", "Review reminders", "Avisos de repaso"),
                    subtitle = tr(
                        lang,
                        "Напоминать, когда пора повторять модули",
                        "Remind me when modules are due for review",
                        "Avisar cuando toca repasar módulos"
                    ),
                    checked = settings.enabled,
                    onCheckedChange = { onSettingsChange(settings.copy(enabled = it)) },
                    testTag = "notifications_master_switch"
                )
            }

            if (settings.enabled && !canPost) {
                PermissionWarning(lang = lang, context = context)
            }

            SectionTitle(tr(lang, "Что присылать", "What to send", "Qué enviar"))
            SettingsCard {
                TemplateRow(
                    title = tr(lang, "Пора повторить сегодня", "Due today", "Toca repasar hoy"),
                    description = tr(
                        lang,
                        "Когда у модуля сегодня наступил срок повторения. Не чаще раза в час.",
                        "When a module's review time arrives today. At most once an hour.",
                        "Cuando hoy llega el repaso de un módulo. Como máximo una vez por hora."
                    ),
                    example = ReviewNotificationPlanner.todayText(
                        lang,
                        tr(lang, "Модуль 2", "Module 2", "Módulo 2"),
                        3
                    ),
                    checked = settings.todayEnabled,
                    enabled = settings.enabled,
                    onCheckedChange = { onSettingsChange(settings.copy(todayEnabled = it)) },
                    testTag = "notifications_today_switch"
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
                TemplateRow(
                    title = tr(lang, "Накопились повторения", "Reviews piling up", "Repasos acumulados"),
                    description = tr(
                        lang,
                        "Модули, которые ждут повторения с прошлых дней (сегодняшние не считаются). Раз в сутки.",
                        "Modules waiting since previous days (today's don't count). Once a day.",
                        "Módulos pendientes de días anteriores (los de hoy no cuentan). Una vez al día."
                    ),
                    example = ReviewNotificationPlanner.backlogText(lang, 7),
                    checked = settings.backlogEnabled,
                    enabled = settings.enabled,
                    onCheckedChange = { onSettingsChange(settings.copy(backlogEnabled = it)) },
                    testTag = "notifications_backlog_switch"
                )
                if (settings.enabled && settings.backlogEnabled) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    StepperRow(
                        title = tr(lang, "Напоминать, если накопилось", "Remind me when at least", "Avisar si hay al menos"),
                        value = settings.backlogThreshold,
                        valueSuffix = tr(lang, "мод.", "mod.", "mód."),
                        min = ReviewNotificationSettings.MIN_BACKLOG_THRESHOLD,
                        max = ReviewNotificationSettings.MAX_BACKLOG_THRESHOLD,
                        onChange = { onSettingsChange(settings.copy(backlogThreshold = it)) },
                        testTag = "notifications_backlog_threshold"
                    )
                    HourPickerRow(
                        title = tr(lang, "Время напоминания", "Reminder time", "Hora del aviso"),
                        hour = settings.backlogHour,
                        onChange = { onSettingsChange(settings.copy(backlogHour = it)) },
                        testTag = "notifications_backlog_hour"
                    )
                }
            }

            SectionTitle(tr(lang, "Тихие часы", "Quiet hours", "Horas de silencio"))
            SettingsCard {
                SwitchRow(
                    title = tr(lang, "Не беспокоить ночью", "Do not disturb at night", "No molestar de noche"),
                    subtitle = tr(
                        lang,
                        "В это время уведомления не приходят — их покажут, когда тихие часы закончатся",
                        "No notifications during this time — they appear when quiet hours end",
                        "Sin avisos en este horario: llegan cuando terminan las horas de silencio"
                    ),
                    checked = settings.quietEnabled,
                    enabled = settings.enabled,
                    onCheckedChange = { onSettingsChange(settings.copy(quietEnabled = it)) },
                    testTag = "notifications_quiet_switch"
                )
                if (settings.enabled && settings.quietEnabled) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    HourPickerRow(
                        title = tr(lang, "С", "From", "Desde"),
                        hour = settings.quietStartHour,
                        onChange = { onSettingsChange(settings.copy(quietStartHour = it)) },
                        testTag = "notifications_quiet_start"
                    )
                    HourPickerRow(
                        title = tr(lang, "До", "Until", "Hasta"),
                        hour = settings.quietEndHour,
                        onChange = { onSettingsChange(settings.copy(quietEndHour = it)) },
                        testTag = "notifications_quiet_end"
                    )
                }
            }

            OutlinedButton(
                onClick = { openSystemNotificationSettings(context) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("notifications_system_settings_button")
            ) {
                Text(
                    text = tr(
                        lang,
                        "Системные настройки уведомлений",
                        "System notification settings",
                        "Ajustes del sistema"
                    )
                )
            }

            Text(
                text = tr(
                    lang,
                    "Модуль, убранный из повторений на главном экране, в уведомления не попадает, пока вы его не вернёте. " +
                        "Пока вы в приложении, уведомления не показываются.",
                    "A module removed from reviews on the home screen is left out of notifications until you restore it. " +
                        "Nothing is shown while you are in the app.",
                    "Un módulo quitado de los repasos en la pantalla principal no genera avisos hasta que lo devuelvas. " +
                        "No se muestran avisos mientras estás en la app."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }
}

private fun openSystemNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        // На нестандартных прошивках откроем хотя бы общие настройки приложения.
        try {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(android.net.Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 8.dp)
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column { content() }
    }
}

@Composable
private fun PermissionWarning(lang: AppLanguage, context: Context) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("notifications_permission_warning")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.NotificationsOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = tr(
                        lang,
                        "Android не разрешает приложению показывать уведомления",
                        "Android is blocking notifications for this app",
                        "Android bloquea los avisos de esta app"
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            FilledTonalButton(
                onClick = { openSystemNotificationSettings(context) },
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(tr(lang, "Разрешить в настройках", "Allow in settings", "Permitir en ajustes"))
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.testTag(testTag)
        )
    }
}

/** Переключатель шаблона: название, пояснение и пример того, как уведомление будет выглядеть в шторке. */
@Composable
private fun TemplateRow(
    title: String,
    description: String,
    example: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                modifier = Modifier.testTag(testTag)
            )
        }
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest
        ) {
            Text(
                text = example,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled && checked) 1f else 0.5f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun StepperRow(
    title: String,
    value: Int,
    valueSuffix: String,
    min: Int,
    max: Int,
    onChange: (Int) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = { onChange((value - 1).coerceAtLeast(min)) },
            enabled = value > min,
            modifier = Modifier.testTag("${testTag}_minus")
        ) {
            Icon(Icons.Default.Remove, contentDescription = "−")
        }
        Text(
            text = "$value $valueSuffix",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("${testTag}_value")
        )
        IconButton(
            onClick = { onChange((value + 1).coerceAtMost(max)) },
            enabled = value < max,
            modifier = Modifier.testTag("${testTag}_plus")
        ) {
            Icon(Icons.Default.Add, contentDescription = "+")
        }
    }
}

@Composable
private fun HourPickerRow(
    title: String,
    hour: Int,
    onChange: (Int) -> Unit,
    testTag: String
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Box {
            TextButton(
                onClick = { expanded = true },
                modifier = Modifier.testTag(testTag)
            ) {
                Text(
                    text = hourLabel(hour),
                    fontWeight = FontWeight.SemiBold
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                for (h in 0..23) {
                    DropdownMenuItem(
                        text = { Text(hourLabel(h)) },
                        onClick = {
                            expanded = false
                            onChange(h)
                        }
                    )
                }
            }
        }
    }
}
