package com.example.quizapp.ui.screens

import com.example.quizapp.data.locale.L
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import androidx.compose.ui.text.input.KeyboardType
import com.example.quizapp.data.locale.QuizStrings
import com.example.quizapp.data.model.AiProfile
import com.example.quizapp.data.model.AiProvider
import com.example.quizapp.data.model.AppColorTheme
import androidx.compose.material.icons.filled.Palette
import com.example.quizapp.data.model.AppLanguage
import com.example.quizapp.data.model.AppThemeMode
import com.example.quizapp.data.model.DatabaseRestoreResult
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.example.quizapp.ui.components.holdToDrag
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Notifications
import com.example.quizapp.notifications.ReviewNotificationSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SettingsSubPage {
    ROOT,
    AI_MODE,
    NOTIFICATIONS,
    DATABASE_BACKUP,
    APPEARANCE
}

/** С какого раздела открыть настройки. AI_MODE — «Режим ИИ» (например, из чата с репетитором). */
enum class SettingsStartPage { ROOT, AI_MODE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    startPage: SettingsStartPage = SettingsStartPage.ROOT,
    activeLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    themeMode: AppThemeMode,
    onThemeChange: (AppThemeMode) -> Unit,
    colorTheme: AppColorTheme = AppColorTheme.SYSTEM,
    onColorThemeChange: (AppColorTheme) -> Unit = {},
    customColor: String = "",
    onCustomColorChange: (String) -> Unit = {},
    classicFlashcards: Boolean = false,
    onClassicFlashcardsChange: (Boolean) -> Unit = {},
    showTutor: Boolean = true,
    askResume: Boolean = true,
    onAskResumeChange: (Boolean) -> Unit = {},
    onShowTutorChange: (Boolean) -> Unit = {},
    amoled: Boolean = false,
    liquidGlass: Boolean = true,
    onLiquidGlassChange: (Boolean) -> Unit = {},
    onAmoledChange: (Boolean) -> Unit = {},
    aiProfiles: List<AiProfile>,
    activeProfile: AiProfile,
    onSelectProfile: (String) -> Unit,
    onAddProfile: (name: String, provider: AiProvider, apiKey: String, modelId: String, fetchedModels: List<String>, baseUrl: String, extraPrompt: String) -> Unit,
    onSaveFetchedModels: (profileId: String, provider: AiProvider, models: List<String>) -> Unit = { _, _, _ -> },
    onUpdateProfile: (AiProfile) -> Unit,
    onDeleteProfile: (String) -> Unit,
    /** Новый порядок профилей ИИ (id по порядку) после переноса пальцем. */
    onReorderProfiles: (List<String>) -> Unit = {},
    notificationSettings: ReviewNotificationSettings = ReviewNotificationSettings(),
    onNotificationSettingsChange: (ReviewNotificationSettings) -> Unit = {},
    onFetchModels: suspend (AiProvider, String, String) -> com.example.quizapp.data.ai.FetchModelsResult,
    databaseSummary: DatabaseRestoreResult = DatabaseRestoreResult(0, 0, 0, 0, 0, 0, 0, 0),
    onExportFullDatabase: () -> String = { "{}" },
    /** Запись полной копии (вместе с картинками карточек) в файл потоком. null — только текст из onExportFullDatabase. */
    onWriteFullBackup: ((java.io.OutputStream) -> Unit)? = null,
    onImportFullDatabase: (String, Boolean) -> Result<DatabaseRestoreResult> = { _, _ ->
        Result.failure(IllegalStateException("Not wired"))
    },
    onOpenImportExport: () -> Unit = {},
    onBack: () -> Unit
) {
    val startSubPage = when (startPage) {
        SettingsStartPage.ROOT -> SettingsSubPage.ROOT
        SettingsStartPage.AI_MODE -> SettingsSubPage.AI_MODE
    }
    var subPage by remember { mutableStateOf(startSubPage) }
    // Если настройки открыли сразу на подразделе (из чата), «Назад» из него уходит обратно, а не в корень настроек.
    val closeSubPage: () -> Unit = {
        if (startSubPage != SettingsSubPage.ROOT && subPage == startSubPage) onBack()
        else subPage = SettingsSubPage.ROOT
    }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<AiProfile?>(null) }

    BackHandler(enabled = subPage != SettingsSubPage.ROOT) {
        closeSubPage()
    }

    // "main" — настройки, "new" — новый профиль, AiProfile — изменение профиля
    val page: Any = editingProfile ?: if (showCreateDialog) "new" else "main"
    AnimatedContent(
        targetState = page,
        transitionSpec = {
            val direction = if (targetState == "main") -1 else 1
            (slideInHorizontally(tween(260)) { direction * it / 4 } + fadeIn(tween(220)))
                .togetherWith(slideOutHorizontally(tween(260)) { -direction * it / 4 } + fadeOut(tween(150)))
        },
        label = "profile_editor"
    ) { target ->
        when (target) {
            "main" -> {
                AnimatedContent(
                    targetState = subPage,
                    transitionSpec = {
                        if (targetState != SettingsSubPage.ROOT) {
                            (slideInHorizontally(tween(220)) { it / 3 } + fadeIn(tween(180)))
                                .togetherWith(slideOutHorizontally(tween(180)) { -it / 4 } + fadeOut(tween(150)))
                        } else {
                            (slideInHorizontally(tween(220)) { -it / 3 } + fadeIn(tween(180)))
                                .togetherWith(slideOutHorizontally(tween(180)) { it / 4 } + fadeOut(tween(150)))
                        }
                    },
                    label = "settings_subscreen"
                ) { page ->
                    when (page) {
                        SettingsSubPage.ROOT -> {
                            SettingsRootScreen(
                                classicFlashcards = classicFlashcards,
                                onClassicFlashcardsChange = onClassicFlashcardsChange,
                                showTutor = showTutor,
 askResume = askResume,
 onAskResumeChange = onAskResumeChange,
                                onShowTutorChange = onShowTutorChange,
                                activeLanguage = activeLanguage,
                                activeProfile = activeProfile,
                                databaseSummary = databaseSummary,
                                notificationSettings = notificationSettings,
                                onOpenAiMode = { subPage = SettingsSubPage.AI_MODE },
                                onOpenNotifications = { subPage = SettingsSubPage.NOTIFICATIONS },
                                onOpenLanguageDialog = { showLanguageDialog = true },
                                onOpenAppearance = { subPage = SettingsSubPage.APPEARANCE },
                                onOpenDatabaseBackup = { subPage = SettingsSubPage.DATABASE_BACKUP },
                                onBack = onBack
                            )
                        }
                        SettingsSubPage.AI_MODE -> {
                            AiModeSettingsSubScreen(
                                    activeLanguage = activeLanguage,
                                    aiProfiles = aiProfiles,
                                    activeProfile = activeProfile,
                                    onSelectProfile = onSelectProfile,
                                    onAddClick = { showCreateDialog = true },
                                    onEditClick = { editingProfile = it },
                                    onDeleteClick = onDeleteProfile,
                                    onReorderProfiles = onReorderProfiles,
                                    onBack = closeSubPage
                            )
                        }
                        SettingsSubPage.NOTIFICATIONS -> {
                            NotificationsSettingsSubScreen(
                                activeLanguage = activeLanguage,
                                settings = notificationSettings,
                                onSettingsChange = onNotificationSettingsChange,
                                onBack = { subPage = SettingsSubPage.ROOT }
                            )
                        }
                        SettingsSubPage.APPEARANCE -> {
                            AppearanceSettingsSubScreen(
                                strings = QuizStrings.get(activeLanguage),
                                current = colorTheme,
                                customHex = customColor,
                                amoled = amoled,
 liquidGlass = liquidGlass,
 onLiquidGlassChange = onLiquidGlassChange,
                                onAmoledChange = onAmoledChange,
                                onApply = { theme, hex ->
                                    onCustomColorChange(hex)
                                    onColorThemeChange(theme)
                                },
                                onBack = closeSubPage
                            )
                        }
                        SettingsSubPage.DATABASE_BACKUP -> {
                            DatabaseBackupSubScreen(
                                activeLanguage = activeLanguage,
                                databaseSummary = databaseSummary,
                                onExportFullDatabase = onExportFullDatabase,
                                onWriteFullBackup = onWriteFullBackup,
                                onImportFullDatabase = onImportFullDatabase,
                                onBack = { subPage = SettingsSubPage.ROOT }
                            )
                        }
                    }
                }
            
            }
            "new" -> {
                val nextNumber = (aiProfiles.maxOfOrNull { it.orderNumber } ?: 0) + 1
                AiProfileModalDialog(
                    activeLanguage = activeLanguage,
                    title = "Новый профиль ИИ #$nextNumber",
                    orderNumber = nextNumber,
                    initialName = "",
                    initialProvider = AiProvider.GOOGLE_GEMINI,
                    initialApiKey = "",
                    initialModel = AiProvider.GOOGLE_GEMINI.defaultModel,
                    initialFetchedModels = emptyList(),
                    initialBaseUrl = "",
                    initialExtraPrompt = "",
                    onFetchModels = onFetchModels,
                    onModelsFetched = null,
                    onDismiss = { showCreateDialog = false },
                    onConfirm = { name, provider, apiKey, modelId, fetchedModels, baseUrl, extraPrompt ->
                        onAddProfile(name, provider, apiKey, modelId, fetchedModels, baseUrl, extraPrompt)
                        showCreateDialog = false
                    }
                )
            
            }
            else -> {
                val profileToEdit = target as AiProfile
                AiProfileModalDialog(
                    activeLanguage = activeLanguage,
                    title = "Профиль #${profileToEdit.orderNumber}",
                    orderNumber = profileToEdit.orderNumber,
                    initialName = profileToEdit.name,
                    initialProvider = profileToEdit.provider,
                    initialApiKey = profileToEdit.apiKey,
                    initialModel = profileToEdit.modelId,
                    initialFetchedModels = profileToEdit.fetchedModels,
                    initialBaseUrl = profileToEdit.baseUrl,
                    initialExtraPrompt = profileToEdit.extraPrompt,
                    onFetchModels = onFetchModels,
                    onModelsFetched = { provider, models ->
                        onSaveFetchedModels(profileToEdit.id, provider, models)
                    },
                    onDismiss = { editingProfile = null },
                    onConfirm = { name, provider, apiKey, modelId, fetchedModels, baseUrl, extraPrompt ->
                        onUpdateProfile(
                            profileToEdit.copy(
                                name = name,
                                provider = provider,
                                apiKey = apiKey,
                                modelId = modelId,
                                fetchedModels = fetchedModels,
                                baseUrl = baseUrl,
                                extraPrompt = extraPrompt
                            )
                        )
                        editingProfile = null
                    }
                )
            
            }
        }
    }

    if (showLanguageDialog) {
        LanguagePickerDialog(
            activeLanguage = activeLanguage,
            onSelect = { lang ->
                onLanguageChange(lang)
                showLanguageDialog = false
            },
            onDismiss = { showLanguageDialog = false }
        )
    }

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsRootScreen(
    classicFlashcards: Boolean,
    onClassicFlashcardsChange: (Boolean) -> Unit,
    showTutor: Boolean,
    askResume: Boolean,
    onAskResumeChange: (Boolean) -> Unit,
    onShowTutorChange: (Boolean) -> Unit,
    activeLanguage: AppLanguage,
    activeProfile: AiProfile,
    databaseSummary: DatabaseRestoreResult,
    notificationSettings: ReviewNotificationSettings,
    onOpenAiMode: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenLanguageDialog: () -> Unit,
    onOpenDatabaseBackup: () -> Unit,
    onBack: () -> Unit
) {
    val aiModeTitle = when (activeLanguage) {
        AppLanguage.RU -> "Режим ИИ"
        AppLanguage.EN -> "AI Mode"
        AppLanguage.ES -> "Modo IA"
    }
    val languageTitle = when (activeLanguage) {
        AppLanguage.RU -> "Язык"
        AppLanguage.EN -> "Language"
        AppLanguage.ES -> "Idioma"
    }
    val generalSectionTitle = when (activeLanguage) {
        AppLanguage.RU -> "Основные"
        AppLanguage.EN -> "General"
        AppLanguage.ES -> "General"
    }
    val appSectionTitle = when (activeLanguage) {
        AppLanguage.RU -> "База данных и приложение"
        AppLanguage.EN -> "Database & App"
        AppLanguage.ES -> "Base de datos y app"
    }
    val backupTitle = when (activeLanguage) {
        AppLanguage.RU -> "Полный импорт и экспорт базы"
        AppLanguage.EN -> "Full Database Backup & Restore"
        AppLanguage.ES -> "Copia completa de la base de datos"
    }
    val backupSubtitle = when (activeLanguage) {
        AppLanguage.RU -> "Карточки, прогресс изучения, папки и избранное (${databaseSummary.totalCards} карт.)"
        AppLanguage.EN -> "Cards, study progress, folders & starred (${databaseSummary.totalCards} cards)"
        AppLanguage.ES -> "Tarjetas, progreso, carpetas y favoritos (${databaseSummary.totalCards} tarj.)"
    }
    val aboutTitle = when (activeLanguage) {
        AppLanguage.RU -> "О приложении"
        AppLanguage.EN -> "About"
        AppLanguage.ES -> "Acerca de"
    }
    val aiSubtitle = buildString {
        append(activeProfile.name)
        append(" • ")
        append(activeProfile.modelId)
        if (activeProfile.apiKey.isBlank()) {
            append(
                when (activeLanguage) {
                    AppLanguage.RU -> " (ключ не задан)"
                    AppLanguage.EN -> " (no API key)"
                    AppLanguage.ES -> " (sin clave API)"
                }
            )
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = QuizStrings.settingsTitle(activeLanguage),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = generalSectionTitle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        SettingsListRow(
                            icon = Icons.Default.Psychology,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = aiModeTitle,
                            subtitle = aiSubtitle,
                            onClick = onOpenAiMode,
                            showChevron = true,
                            testTag = "settings_ai_mode_row"
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(start = 60.dp, end = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )

                        val appearanceStrings = QuizStrings.get(activeLanguage)
                        SettingsListRow(
                            icon = Icons.Default.Palette,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = appearanceStrings.appearanceTitle,
                            subtitle = appearanceStrings.appearanceSubtitle,
                            onClick = onOpenAppearance,
                            showChevron = true,
                            testTag = "settings_app_color_row"
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(start = 60.dp, end = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )

                        SettingsListRow(
                            icon = Icons.Default.Language,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = languageTitle,
                            subtitle = activeLanguage.displayName,
                            onClick = onOpenLanguageDialog,
                            showChevron = true,
                            testTag = "settings_language_row"
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(start = 60.dp, end = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )

                        SettingsListRow(
                            icon = Icons.Default.Notifications,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = notificationsTitle(activeLanguage),
                            subtitle = notificationsSummary(activeLanguage, notificationSettings),
                            onClick = onOpenNotifications,
                            showChevron = true,
                            testTag = "settings_notifications_row"
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(start = 60.dp, end = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )

                        SettingsListRow(
                            icon = Icons.Default.School,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = com.example.quizapp.data.locale.LocalStrings.current.showTutorTitle,
                            subtitle = com.example.quizapp.data.locale.LocalStrings.current.showTutorSubtitle,
                            onClick = { onShowTutorChange(!showTutor) },
                            showChevron = false,
                            testTag = "settings_show_tutor_row",
                            checked = showTutor
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 60.dp, end = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                        SettingsListRow(
                            icon = Icons.Default.Style,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = com.example.quizapp.data.locale.LocalStrings.current.classicCardsTitle,
                            subtitle = com.example.quizapp.data.locale.LocalStrings.current.classicCardsSubtitle,
                            onClick = { onClassicFlashcardsChange(!classicFlashcards) },
                            showChevron = false,
                            testTag = "settings_classic_cards_row",
                            checked = classicFlashcards
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 60.dp, end = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                        SettingsListRow(
                            icon = Icons.Default.History,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = com.example.quizapp.data.locale.L("Спрашивать о продолжении", "Ask before resuming", "Preguntar al continuar"),
                            subtitle = com.example.quizapp.data.locale.L("Выкл. — продолжать сразу", "Off: resume at once", "No: continuar directamente"),
                            onClick = { onAskResumeChange(!askResume) },
                            showChevron = false,
                            testTag = "settings_ask_resume_row",
                            checked = askResume
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = appSectionTitle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        SettingsListRow(
                            icon = Icons.Default.Backup,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = backupTitle,
                            subtitle = backupSubtitle,
                            onClick = onOpenDatabaseBackup,
                            showChevron = true,
                            testTag = "settings_import_export_row"
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(start = 60.dp, end = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )

                        SettingsListRow(
                            icon = Icons.Default.Info,
                            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            title = aboutTitle,
                            subtitle = "QuizApp • v${BuildConfig.VERSION_NAME}",
                            onClick = null,
                            showChevron = false,
                            testTag = "settings_about_row"
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DatabaseBackupSubScreen(
    activeLanguage: AppLanguage,
    databaseSummary: DatabaseRestoreResult,
    onExportFullDatabase: () -> String,
    onWriteFullBackup: ((java.io.OutputStream) -> Unit)?,
    onImportFullDatabase: (String, Boolean) -> Result<DatabaseRestoreResult>,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var replaceExisting by remember { mutableStateOf(true) }
    var showPasteBox by remember { mutableStateOf(false) }
    var pastedJson by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isErrorStatus by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }

    val saveBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                isBusy = true
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val output = context.contentResolver.openOutputStream(uri)
                            ?: error(L("Не удалось открыть поток для записи файла", "Could not open the file for writing", "No se pudo escribir el archivo"))
                        output.use { stream ->
                            val streamWriter = onWriteFullBackup
                            if (streamWriter != null) {
                                streamWriter(stream)
                            } else {
                                stream.write(onExportFullDatabase().toByteArray(Charsets.UTF_8))
                            }
                        }
                    }
                }
                isBusy = false
                result.onSuccess {
                    isErrorStatus = false
                    statusMessage = L("Полная резервная копия базы успешно сохранена в файл: ", "Full backup saved to file: ", "Copia completa guardada: ") +
                        L("${databaseSummary.totalModules} мод., ${databaseSummary.totalCards} карт. ", "${databaseSummary.totalModules} modules, ${databaseSummary.totalCards} cards ", "${databaseSummary.totalModules} módulos, ${databaseSummary.totalCards} tarjetas ") +
                        L("(усвоено: ${databaseSummary.masteredCards}, изучено: ${databaseSummary.learningCards}, ", "(mastered: ${databaseSummary.masteredCards}, learning: ${databaseSummary.learningCards}, ", "(dominadas: ${databaseSummary.masteredCards}, en estudio: ${databaseSummary.learningCards}, ") +
                        L("повторить: ${databaseSummary.needsReviewCards}, ⭐: ${databaseSummary.starredCards}, папок: ${databaseSummary.foldersCount}).", "review: ${databaseSummary.needsReviewCards}, ⭐: ${databaseSummary.starredCards}, folders: ${databaseSummary.foldersCount}).", "repasar: ${databaseSummary.needsReviewCards}, ⭐: ${databaseSummary.starredCards}, carpetas: ${databaseSummary.foldersCount}).")
                }.onFailure { e ->
                    isErrorStatus = true
                    statusMessage = L("Ошибка сохранения файла: ${e.localizedMessage ?: "неизвестная ошибка"}", "File save error: ${e.localizedMessage ?: "unknown"}", "Error al guardar: ${e.localizedMessage ?: "desconocido"}")
                }
            }
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                isBusy = true
                val readResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                            it.readText()
                        } ?: error(L("Не удалось прочитать выбранный файл", "Could not read the chosen file", "No se pudo leer el archivo"))
                    }
                }
                readResult.onSuccess { rawJson ->
                    val importRes = onImportFullDatabase(rawJson, replaceExisting)
                    isBusy = false
                    importRes.onSuccess { summary ->
                        isErrorStatus = false
                        statusMessage = L("База успешно восстановлена! Модулей: ${summary.totalModules} ", "Database restored! Modules: ${summary.totalModules} ", "¡Base restaurada! Módulos: ${summary.totalModules} ") +
                            L("(своих: ${summary.customModulesCount}), карточек: ${summary.totalCards} ", "(yours: ${summary.customModulesCount}), cards: ${summary.totalCards} ", "(propios: ${summary.customModulesCount}), tarjetas: ${summary.totalCards} ") +
                            L("(усвоено: ${summary.masteredCards}, изучено: ${summary.learningCards}, ", "(mastered: ${summary.masteredCards}, learning: ${summary.learningCards}, ", "(dominadas: ${summary.masteredCards}, en estudio: ${summary.learningCards}, ") +
                            L("требуют повторения: ${summary.needsReviewCards}, ⭐ избранных: ${summary.starredCards}, ", "to review: ${summary.needsReviewCards}, ⭐: ${summary.starredCards}, ", "a repasar: ${summary.needsReviewCards}, ⭐: ${summary.starredCards}, ") +
                            L("папок в библиотеке: ${summary.foldersCount}).", "library folders: ${summary.foldersCount}).", "carpetas: ${summary.foldersCount}).")
                    }.onFailure { err ->
                        isErrorStatus = true
                        statusMessage = err.message ?: L("Ошибка восстановления базы", "Restore failed", "Error al restaurar")
                    }
                }.onFailure { err ->
                    isBusy = false
                    isErrorStatus = true
                    statusMessage = L("Ошибка чтения файла: ${err.localizedMessage ?: "неизвестная ошибка"}", "File read error: ${err.localizedMessage ?: "unknown"}", "Error al leer: ${err.localizedMessage ?: "desconocido"}")
                }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when (activeLanguage) {
                            AppLanguage.RU -> L("Резервная копия базы", "Database backup", "Copia de seguridad")
                            AppLanguage.EN -> "Database Backup"
                            AppLanguage.ES -> "Copia de base de datos"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("db_backup_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("db_summary_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Backup,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = L("Текущее состояние базы QuizApp", "Current QuizApp database", "Base actual de QuizApp"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Text(
                        text = L("Полная резервная копия сохраняет и восстанавливает все созданные вами модули и карточки, прогресс изучения по всем карточкам (требуют повторения, изучено, усвоено + интервалы повторений), избранные карточки (⭐) и структуру/порядок папок в библиотеке.", "A full backup keeps your modules and cards, progress and review intervals, stars, library folders and app settings.", "La copia guarda módulos, tarjetas, progreso, intervalos, favoritos, carpetas y ajustes."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DbStatBadge(L("Модулей: ${databaseSummary.totalModules} (своих: ${databaseSummary.customModulesCount})", "Modules: ${databaseSummary.totalModules} (yours: ${databaseSummary.customModulesCount})", "Módulos: ${databaseSummary.totalModules} (propios: ${databaseSummary.customModulesCount})"))
                        DbStatBadge(L("Всего карточек: ${databaseSummary.totalCards}", "Total cards: ${databaseSummary.totalCards}", "Tarjetas: ${databaseSummary.totalCards}"))
                        DbStatBadge(L("Усвоено: ${databaseSummary.masteredCards}", "Mastered: ${databaseSummary.masteredCards}", "Dominadas: ${databaseSummary.masteredCards}"))
                        DbStatBadge(L("Изучено: ${databaseSummary.learningCards}", "Learning: ${databaseSummary.learningCards}", "En estudio: ${databaseSummary.learningCards}"))
                        DbStatBadge(L("Повторить: ${databaseSummary.dueCards}", "To review: ${databaseSummary.dueCards}", "Repasar: ${databaseSummary.dueCards}"))
                        DbStatBadge(L("⭐ Избранные: ${databaseSummary.starredCards}", "⭐ Starred: ${databaseSummary.starredCards}", "⭐ Marcadas: ${databaseSummary.starredCards}"))
                        DbStatBadge(L("Папок: ${databaseSummary.foldersCount}", "Folders: ${databaseSummary.foldersCount}", "Carpetas: ${databaseSummary.foldersCount}"))
                    }
                }
            }

            AnimatedVisibility(visible = statusMessage != null) {
                statusMessage?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isErrorStatus) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("db_backup_status_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isErrorStatus) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = if (isErrorStatus) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                },
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = if (isErrorStatus) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Text(
                text = L("Экспорт всей базы данных", "Export the whole database", "Exportar toda la base"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            saveBackupLauncher.launch("quizapp_full_backup.json")
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("export_full_db_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = L("Сохранить всю базу в файл (.json, с картинками)", "Save everything to a file (.json, with pictures)", "Guardar todo en archivo (.json, con imágenes)"),
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                val json = onExportFullDatabase()
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/json"
                                    putExtra(Intent.EXTRA_SUBJECT, L("Резервная копия базы QuizApp", "QuizApp database backup", "Copia de QuizApp"))
                                    putExtra(Intent.EXTRA_TEXT, json)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, L("Поделиться резервной копией", "Share backup", "Compartir copia")))
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("share_full_db_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(L("Поделиться", "Share", "Compartir"), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }

                        OutlinedButton(
                            onClick = {
                                val json = onExportFullDatabase()
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("QuizApp Full Backup", json))
                                isErrorStatus = false
                                statusMessage = L("JSON полной резервной копии скопирован в буфер обмена (${databaseSummary.totalCards} карточек). ", "Backup JSON copied (${databaseSummary.totalCards} cards). ", "JSON copiado (${databaseSummary.totalCards} tarjetas). ") +
                                    L("Картинки карточек в текстовую копию не входят — чтобы сохранить их, используйте «Сохранить всю базу в файл».", "The text copy has no pictures; use «Save to file» to keep them.", "La copia de texto no lleva imágenes; usa el archivo.")
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("copy_full_db_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(L("Скопировать", "Copy", "Copiar"), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            Text(
                text = L("Импорт и восстановление базы", "Import and restore", "Importar y restaurar"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = L("Режим импорта", "Import mode", "Modo de importación"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { replaceExisting = true }
                            .padding(vertical = 4.dp)
                            .testTag("import_mode_replace"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = replaceExisting,
                            onClick = { replaceExisting = true }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = L("Полное восстановление (заменить текущую базу)", "Full restore (replace current data)", "Restauración completa (sustituir)"),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = L("Точно восстанавливает все модули, прогресс, избранное и порядок папок из копии", "Restores modules, progress, stars and folder order exactly", "Restaura módulos, progreso, favoritos y orden"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { replaceExisting = false }
                            .padding(vertical = 4.dp)
                            .testTag("import_mode_merge"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = !replaceExisting,
                            onClick = { replaceExisting = false }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = L("Объединить с текущей базой", "Merge with current data", "Combinar con los datos actuales"),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = L("Сохраняет текущие модули и добавляет новые модули, папки и прогресс из файла", "Keeps current modules and adds those from the file", "Conserva lo actual y añade lo del archivo"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Button(
                        onClick = {
                            openBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("import_full_db_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = L("Восстановить базу из файла (.json)", "Restore from file (.json)", "Restaurar de archivo (.json)"),
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OutlinedButton(
                        onClick = { showPasteBox = !showPasteBox },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("toggle_paste_db_json"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentPaste,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (showPasteBox) L("Скрыть поле вставки JSON", "Hide JSON field", "Ocultar campo JSON") else L("Вставить JSON резервной копии из текста", "Paste backup JSON as text", "Pegar JSON como texto"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    AnimatedVisibility(visible = showPasteBox) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = pastedJson,
                                onValueChange = { pastedJson = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 120.dp, max = 220.dp)
                                    .testTag("import_full_db_text_input"),
                                label = { Text(L("JSON резервной копии базы QuizApp", "QuizApp backup JSON", "JSON de copia de QuizApp")) },
                                placeholder = { Text("{\"backupFormat\":\"quizapp_full_db_v2\", ...}") },
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                shape = RoundedCornerShape(12.dp)
                            )

                            FilledTonalButton(
                                onClick = {
                                    val res = onImportFullDatabase(pastedJson, replaceExisting)
                                    res.onSuccess { summary ->
                                        isErrorStatus = false
                                        statusMessage = L("База успешно восстановлена! Модулей: ${summary.totalModules} ", "Database restored! Modules: ${summary.totalModules} ", "¡Base restaurada! Módulos: ${summary.totalModules} ") +
                                            L("(своих: ${summary.customModulesCount}), карточек: ${summary.totalCards} ", "(yours: ${summary.customModulesCount}), cards: ${summary.totalCards} ", "(propios: ${summary.customModulesCount}), tarjetas: ${summary.totalCards} ") +
                                            L("(усвоено: ${summary.masteredCards}, изучено: ${summary.learningCards}, ", "(mastered: ${summary.masteredCards}, learning: ${summary.learningCards}, ", "(dominadas: ${summary.masteredCards}, en estudio: ${summary.learningCards}, ") +
                                            L("повторить: ${summary.needsReviewCards}, ⭐: ${summary.starredCards}, папок: ${summary.foldersCount}).", "review: ${summary.needsReviewCards}, ⭐: ${summary.starredCards}, folders: ${summary.foldersCount}).", "repasar: ${summary.needsReviewCards}, ⭐: ${summary.starredCards}, carpetas: ${summary.foldersCount}).")
                                        pastedJson = ""
                                        showPasteBox = false
                                    }.onFailure { err ->
                                        isErrorStatus = true
                                        statusMessage = err.message ?: L("Ошибка импорта JSON базы", "Backup JSON import failed", "Error al importar el JSON")
                                    }
                                },
                                enabled = pastedJson.isNotBlank() && !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .testTag("import_full_db_text_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Restore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = L("Применить резервную копию", "Apply backup", "Aplicar copia"),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DbStatBadge(label: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun SettingsListRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)?,
    showChevron: Boolean,
    testTag: String,
    checked: Boolean? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (checked != null) {
            androidx.compose.material3.Switch(checked = checked, onCheckedChange = null)
        }
        if (showChevron) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun LanguagePickerDialog(
    activeLanguage: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    val dialogTitle = when (activeLanguage) {
        AppLanguage.RU -> "Язык приложения"
        AppLanguage.EN -> "App Language"
        AppLanguage.ES -> "Idioma de la app"
    }
    val cancelLabel = when (activeLanguage) {
        AppLanguage.RU -> "Отмена"
        AppLanguage.EN -> "Cancel"
        AppLanguage.ES -> "Cancelar"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = dialogTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                AppLanguage.entries.forEach { lang ->
                    val selected = lang == activeLanguage
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(lang) }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag("lang_option_${lang.code}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onSelect(lang) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${lang.flagEmoji}  ${lang.displayName}",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(cancelLabel)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiModeSettingsSubScreen(
    activeLanguage: AppLanguage,
    aiProfiles: List<AiProfile>,
    activeProfile: AiProfile,
    onSelectProfile: (String) -> Unit,
    onAddClick: () -> Unit,
    onEditClick: (AiProfile) -> Unit,
    onDeleteClick: (String) -> Unit,
    onReorderProfiles: (List<String>) -> Unit,
    onBack: () -> Unit
) {
    val titleText = when (activeLanguage) {
        AppLanguage.RU -> "Режим ИИ"
        AppLanguage.EN -> "AI Mode"
        AppLanguage.ES -> "Modo IA"
    }

    // Перенос профилей пальцем (как у папок в библиотеке: удержать, затем вести вверх-вниз)
    val haptic = LocalHapticFeedback.current
    val dragScope = rememberCoroutineScope()
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragTop by remember { mutableFloatStateOf(0f) }
    var dragSettling by remember { mutableStateOf(false) }
    val workingOrder = remember { mutableStateListOf<String>() }
    val rowHeights = remember { mutableStateMapOf<String, Int>() }
    val profilesById = remember(aiProfiles) { aiProfiles.associateBy { it.id } }
    val shownProfiles = if (draggingId != null) workingOrder.mapNotNull { profilesById[it] } else aiProfiles
    val shownIds = shownProfiles.map { it.id }

    /** Верх строки в колонке при текущем порядке: сумма высот строк выше неё. */
    fun slotTopOf(id: String): Float {
        var y = 0f
        for (other in shownIds) {
            if (other == id) break
            y += (rowHeights[other] ?: 0).toFloat()
        }
        return y
    }

    val canReorder = aiProfiles.size > 1

    val startProfileDrag: (String) -> Unit = start@{ id ->
        if (draggingId != null || dragSettling || !canReorder) return@start
        workingOrder.clear()
        workingOrder.addAll(aiProfiles.map { it.id })
        dragTop = slotTopOf(id)
        draggingId = id
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    /**
     * Куда сейчас «попадает» переносимая строка: ближайшая к её середине строка — туда и переставляем
     * (за один шаг можно перескочить сразу несколько профилей, быстрый палец ничего не пропускает).
     * Чтобы порядок не дребезжал на границе двух строк, собственная строка «липкая»: пока середина не вышла
     * за её пределы больше чем на 20% высоты, остаёмся на месте. Так же устроен перенос папок в библиотеке.
     */
    fun profileReorderStep(id: String) {
        val current = workingOrder.indexOf(id)
        if (current < 0) return
        val height = rowHeights[id]?.toFloat() ?: return
        val center = dragTop + height / 2f
        var pos = 0f
        var bestIndex = current
        var bestDistance = Float.MAX_VALUE
        for ((i, other) in workingOrder.withIndex()) {
            val h = (rowHeights[other] ?: 0).toFloat()
            if (i == current) {
                val stick = h * 0.2f
                if (center >= pos - stick && center <= pos + h + stick) return
            }
            val distance = kotlin.math.abs(center - (pos + h / 2f))
            if (distance < bestDistance) {
                bestDistance = distance
                bestIndex = i
            }
            pos += h
        }
        if (bestIndex != current) {
            workingOrder.add(bestIndex, workingOrder.removeAt(current))
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val dragProfileBy: (String, Float) -> Unit = drag@{ id, dy ->
        if (draggingId != id || dragSettling) return@drag
        dragTop += dy
        profileReorderStep(id)
    }

    val endProfileDrag: () -> Unit = end@{
        val id = draggingId ?: return@end
        if (dragSettling) return@end
        dragSettling = true
        val finalOrder = workingOrder.toList()
        // Сохраняем сразу при отпускании — не ждём окончания анимации.
        if (finalOrder != aiProfiles.map { it.id }) onReorderProfiles(finalOrder)
        dragScope.launch {
            val target = slotTopOf(id)
            if (kotlin.math.abs(target - dragTop) > 0.5f) {
                animate(initialValue = dragTop, targetValue = target, animationSpec = tween(140)) { v, _ ->
                    dragTop = v
                }
            }
            draggingId = null
            dragSettling = false
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("ai_mode_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onAddClick,
                        modifier = Modifier.testTag("topbar_add_ai_profile_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = QuizStrings.addAiProfileButton(activeLanguage),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = QuizStrings.aiProfilesTitle(activeLanguage),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_profiles_card")
            ) {
                Column {
                    shownProfiles.forEachIndexed { idx, profile ->
                        // key: строка (и её жест) едет вместе с профилем при перестановке, а не остаётся на месте.
                        key(profile.id) {
                            val isSelected = profile.id == activeProfile.id
                            val isDragged = draggingId == profile.id
                            val slot = slotTopOf(profile.id)
                            // Остальные строки плавно «расступаются»: при смене места стартуют со старой позиции.
                            val shift = remember { Animatable(0f) }
                            var lastSlot by remember { mutableFloatStateOf(slot) }
                            LaunchedEffect(slot) {
                                val delta = lastSlot - slot
                                lastSlot = slot
                                if (draggingId != null && draggingId != profile.id && delta != 0f) {
                                    shift.snapTo(delta)
                                    shift.animateTo(0f, tween(150))
                                } else {
                                    shift.snapTo(0f)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onSizeChanged { rowHeights[profile.id] = it.height }
                                    .zIndex(if (isDragged) 1f else 0f)
                                    .graphicsLayer {
                                        if (isDragged) {
                                            translationY = dragTop - slotTopOf(profile.id)
                                            scaleX = 1.02f
                                            scaleY = 1.02f
                                            shadowElevation = 12.dp.toPx()
                                            shape = RoundedCornerShape(14.dp)
                                            clip = true
                                        } else {
                                            translationY = shift.value
                                        }
                                    }
                                    .background(
                                        if (isDragged) MaterialTheme.colorScheme.surfaceContainerHigh
                                        else Color.Transparent
                                    )
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = draggingId == null) { onSelectProfile(profile.id) }
                                            .holdToDrag(
                                                key = profile.id,
                                                enabled = canReorder,
                                                onHoldStart = { startProfileDrag(profile.id) },
                                                onDrag = { dy -> dragProfileBy(profile.id, dy) },
                                                onDragEnd = { endProfileDrag() }
                                            )
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                            .testTag("ai_profile_item_${profile.orderNumber}"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = isSelected,
                                            onClick = { onSelectProfile(profile.id) }
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = profile.name,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${profile.provider.displayName} • ${profile.modelId}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (profile.apiKey.isNotBlank()) "API-ключ: ••••${profile.apiKey.takeLast(4)}" else "API-ключ не указан",
                                                fontSize = 11.sp,
                                                color = if (profile.apiKey.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                            )
                                        }

                                        IconButton(
                                            onClick = { onEditClick(profile) },
                                            modifier = Modifier
                                                .size(44.dp)
                                                .testTag("edit_profile_${profile.orderNumber}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Edit,
                                                contentDescription = "Редактировать профиль",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }

                                        IconButton(
                                            onClick = { onDeleteClick(profile.id) },
                                            modifier = Modifier
                                                .size(44.dp)
                                                .testTag("delete_profile_${profile.orderNumber}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "Удалить профиль",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    if (idx < shownProfiles.lastIndex) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(start = 52.dp, end = 16.dp),
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (canReorder) {
                Text(
                    text = when (activeLanguage) {
                        AppLanguage.RU -> "Чтобы изменить порядок, удерживайте профиль секунду и перетащите его."
                        AppLanguage.EN -> "To change the order, press and hold a profile for a second, then drag it."
                        AppLanguage.ES -> "Para cambiar el orden, mantén pulsado un perfil un segundo y arrástralo."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }

            FilledTonalButton(
                onClick = onAddClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("add_ai_profile_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = QuizStrings.get(activeLanguage).aiNewService,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun AiProfileModalDialog(
    activeLanguage: AppLanguage,
    title: String,
    orderNumber: Int,
    initialName: String,
    initialProvider: AiProvider,
    initialApiKey: String,
    initialModel: String,
    initialFetchedModels: List<String>,
    initialBaseUrl: String,
    initialExtraPrompt: String,
    onFetchModels: suspend (AiProvider, String, String) -> com.example.quizapp.data.ai.FetchModelsResult,
    onModelsFetched: ((AiProvider, List<String>) -> Unit)?,
    onDismiss: () -> Unit,
    onConfirm: (name: String, provider: AiProvider, apiKey: String, modelId: String, fetchedModels: List<String>, baseUrl: String, extraPrompt: String) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    var profileName by remember { mutableStateOf(initialName) }
    var selectedProvider by remember { mutableStateOf(initialProvider) }
    var apiKey by remember { mutableStateOf(initialApiKey) }
    var address by remember { mutableStateOf(initialBaseUrl.ifBlank { defaultServiceUrl(initialProvider) }) }
    var extraPrompt by remember { mutableStateOf(initialExtraPrompt) }
    var isCustomServer by remember { mutableStateOf(initialBaseUrl.isNotBlank()) }
    var isKeyVisible by remember { mutableStateOf(false) }
    // Пустой baseUrl означает стандартный адрес провайдера
    val baseUrl = address.trim().trimEnd('/').takeIf { it != defaultServiceUrl(selectedProvider) }.orEmpty()
    var selectedModel by remember { mutableStateOf(initialModel) }
    // Списки моделей, загруженные с сервера, по провайдерам. Для профиля сюда сразу попадает
    // сохранённый в данных приложения список, поэтому после повторного открытия диалога
    // выбранная с сервера модель остаётся обычным выбором из списка, а не «Другой моделью».
    var fetchedByProvider by remember {
        mutableStateOf<Map<AiProvider, List<String>>>(
            if (initialFetchedModels.isNotEmpty()) mapOf(initialProvider to initialFetchedModels)
            else emptyMap()
        )
    }
    fun modelsFor(provider: AiProvider): List<String> =
        fetchedByProvider[provider]?.takeIf { it.isNotEmpty() } ?: provider.availableModels

    // Модель, которой нет в списке (загруженном или встроенном), — это «Другая модель».
    var isCustomModel by remember {
        mutableStateOf(
            initialModel.isNotBlank() &&
                initialModel !in (initialFetchedModels.ifEmpty { initialProvider.availableModels })
        )
    }
    var lastProvider by remember { mutableStateOf(initialProvider) }
    var availableModels by remember {
        mutableStateOf(initialFetchedModels.ifEmpty { initialProvider.availableModels })
    }
    var isLoadingModels by remember { mutableStateOf(false) }
    var loadStatusText by remember { mutableStateOf<String?>(null) }
    var isLoadError by remember { mutableStateOf(false) }
    var isModelDropdownOpen by remember { mutableStateOf(false) }

    LaunchedEffect(selectedProvider) {
        availableModels = modelsFor(selectedProvider)
        if (selectedProvider != lastProvider) {
            // Провайдера сменили вручную — модель прежнего провайдера не подходит.
            selectedModel = selectedProvider.defaultModel
            isCustomModel = false
            lastProvider = selectedProvider
        }
        loadStatusText = "Доступно моделей: ${availableModels.size}"
        isLoadError = false
    }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        focusedLabelColor = MaterialTheme.colorScheme.primary,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    )

    BackHandler(onBack = onDismiss)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        modifier = Modifier.testTag("ai_profile_dialog"),
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { screenPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(screenPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
                OutlinedTextField(
                    value = profileName,
                    onValueChange = { profileName = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_name_input"),
                    label = { Text("Название профиля") },
                    placeholder = { Text("Например: Gemini Flash / Мой GPT") },
                    shape = RoundedCornerShape(12.dp),
                    colors = textFieldColors,
                    singleLine = true
                )

                val strings = QuizStrings.get(activeLanguage)
                fun choose(provider: AiProvider, custom: Boolean) {
                    selectedProvider = provider
                    selectedModel = provider.defaultModel
                    isCustomServer = custom
                    // Старый адрес не должен получить ключ другого провайдера
                    address = if (custom) "" else defaultServiceUrl(provider)
                }
                Text(
                    text = strings.aiProvider,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        (AiProvider.entries + null).forEach { provider ->
                            val isSelected = if (provider == null) isCustomServer
                            else !isCustomServer && provider == selectedProvider
                            val pick = {
                                if (provider == null) choose(AiProvider.OPENAI, true) else choose(provider, false)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = pick)
                                    .padding(start = 16.dp, end = 8.dp)
                                    .testTag("dialog_provider_${provider?.name ?: "CUSTOM"}")
                            ) {
                                Text(provider?.displayName ?: strings.aiCustomProvider, modifier = Modifier.weight(1f))
                                androidx.compose.material3.RadioButton(selected = isSelected, onClick = pick)
                            }
                        }
                    }
                }
                if (isCustomServer) {
                    Text(strings.aiApiType, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(AiProvider.OPENAI, AiProvider.ANTHROPIC, AiProvider.GOOGLE_GEMINI).forEach { type ->
                            androidx.compose.material3.FilterChip(
                                selected = type == selectedProvider,
                                onClick = {
                                    selectedProvider = type
                                    selectedModel = type.defaultModel
                                },
                                label = { Text(type.displayName) }
                            )
                        }
                    }
                }

                val serverStrings = QuizStrings.get(activeLanguage)
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_base_url_input"),
                    label = { Text(serverStrings.serverAddress) },
                    placeholder = { Text("http://192.168.1.5:11434/v1") },
                    supportingText = {
                        Text(
                            text = when {
                                baseUrl.trim().startsWith("http://", ignoreCase = true) -> serverStrings.serverInsecure
                                baseUrl.isNotBlank() -> serverStrings.serverKeyNotice
                                else -> serverStrings.serverAddressHint
                            },
                            color = if (baseUrl.trim().startsWith("http://", ignoreCase = true)) {
                                MaterialTheme.colorScheme.error
                            } else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (baseUrl.isNotEmpty() && !isCustomServer) {
                            androidx.compose.material3.TextButton(onClick = { address = defaultServiceUrl(selectedProvider) }) {
                                Text(serverStrings.serverReset)
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = textFieldColors,
                    singleLine = true
                )

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_api_key_input"),
                    label = { Text("API Ключ (${selectedProvider.displayName})") },
                    placeholder = { Text("Введите ваш API ключ...") },
                    visualTransformation = if (isKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { isKeyVisible = !isKeyVisible }) {
                            Icon(
                                imageVector = if (isKeyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Показать/скрыть ключ",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = textFieldColors,
                    singleLine = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Модель ИИ",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (loadStatusText != null) {
                            Text(
                                text = loadStatusText!!,
                                fontSize = 11.sp,
                                color = if (isLoadError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            coroutineScope.launch {
                                isLoadingModels = true
                                loadStatusText = "Загрузка списка моделей..."
                                isLoadError = false
                                val result = onFetchModels(selectedProvider, apiKey, baseUrl)
                                when (result) {
                                    is com.example.quizapp.data.ai.FetchModelsResult.Success -> {
                                        availableModels = result.models
                                        // Сохраняем в данные приложения (а не только в память диалога).
                                        fetchedByProvider = fetchedByProvider + (selectedProvider to result.models)
                                        onModelsFetched?.invoke(selectedProvider, result.models)
                                        if (isCustomModel) {
                                            // Своя модель остаётся как есть; если она нашлась в списке — это обычный выбор.
                                            if (selectedModel in result.models) isCustomModel = false
                                        } else if (selectedModel !in result.models) {
                                            selectedModel = result.models.firstOrNull() ?: selectedProvider.defaultModel
                                        }
                                        loadStatusText = "Найдено моделей: ${result.count}"
                                        isLoadError = false
                                    }
                                    is com.example.quizapp.data.ai.FetchModelsResult.Error -> {
                                        loadStatusText = result.message
                                        isLoadError = true
                                    }
                                }
                                isLoadingModels = false
                            }
                        },
                        enabled = !isLoadingModels && !(isCustomServer && address.isBlank()),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("load_models_button")
                    ) {
                        if (isLoadingModels) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Загрузка...", fontSize = 12.sp)
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Загрузить модели", fontSize = 12.sp)
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { isModelDropdownOpen = true }
                            .testTag("select_model_dropdown"),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isCustomModel) {
                                    QuizStrings.anotherModel(activeLanguage)
                                } else {
                                    selectedModel.ifBlank { selectedProvider.defaultModel }
                                },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = QuizStrings.selectModelAction(activeLanguage, availableModels.size),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = isModelDropdownOpen,
                        onDismissRequest = { isModelDropdownOpen = false },
                        modifier = Modifier.heightIn(max = 260.dp)
                    ) {
                        // Первая строка — своя модель: список провайдера может быть неполным.
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = QuizStrings.anotherModel(activeLanguage),
                                    fontWeight = if (isCustomModel) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isCustomModel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = if (isCustomModel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = {
                                isCustomModel = true
                                isModelDropdownOpen = false
                            },
                            modifier = Modifier.testTag("model_option_custom")
                        )
                        HorizontalDivider()
                        availableModels.forEach { modelOption ->
                            val isSelected = !isCustomModel && modelOption == selectedModel
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = modelOption,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    selectedModel = modelOption
                                    isCustomModel = false
                                    isModelDropdownOpen = false
                                }
                            )
                        }
                    }
                }

                if (isCustomModel) {
                    OutlinedTextField(
                        value = selectedModel,
                        onValueChange = { selectedModel = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_model_input"),
                        label = { Text(QuizStrings.modelIdLabel(activeLanguage)) },
                        placeholder = {
                            Text(
                                if (selectedProvider == AiProvider.OPENROUTER) "openai/gpt-4o-mini" else selectedProvider.defaultModel
                            )
                        },
                        supportingText = { Text(QuizStrings.modelIdSupporting(activeLanguage)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        shape = RoundedCornerShape(12.dp),
                        colors = textFieldColors
                    )
                }

                OutlinedTextField(
                    value = extraPrompt,
                    onValueChange = { extraPrompt = it },
                    label = { Text(QuizStrings.get(activeLanguage).extraPromptLabel) },
                    placeholder = { Text(QuizStrings.get(activeLanguage).extraPromptHint) },
                    minLines = 3,
                    maxLines = 8,
                    shape = RoundedCornerShape(12.dp),
                    colors = textFieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_extra_prompt_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("cancel_profile_dialog_button")
                    ) {
                        Text("Отмена", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val finalName = profileName.trim().ifBlank {
                                "${selectedProvider.displayName} #$orderNumber"
                            }
                            onConfirm(
                                finalName,
                                selectedProvider,
                                apiKey.trim(),
                                selectedModel.trim().ifBlank { selectedProvider.defaultModel },
                                fetchedByProvider[selectedProvider].orEmpty(),
                                baseUrl.trim(),
                                extraPrompt.trim()
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        enabled = !(isCustomServer && address.isBlank()),
                        modifier = Modifier.testTag("save_profile_dialog_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = Color.White
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Сохранить", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
    }
}

private fun defaultServiceUrl(provider: AiProvider): String = when (provider) {
    AiProvider.GOOGLE_GEMINI -> "https://generativelanguage.googleapis.com/v1beta"
    AiProvider.OPENAI -> "https://api.openai.com/v1"
    AiProvider.ANTHROPIC -> "https://api.anthropic.com/v1"
    AiProvider.DEEPSEEK -> "https://api.deepseek.com"
    AiProvider.OPENROUTER -> "https://openrouter.ai/api/v1"
}

fun providerAccentColor(provider: AiProvider): Color = when (provider) {
    AiProvider.GOOGLE_GEMINI -> Color(0xFF1A73E8)
    AiProvider.OPENAI -> Color(0xFF10A37F)
    AiProvider.ANTHROPIC -> Color(0xFFD97706)
    AiProvider.DEEPSEEK -> Color(0xFF4F46E5)
    AiProvider.OPENROUTER -> Color(0xFF9333EA)
}
