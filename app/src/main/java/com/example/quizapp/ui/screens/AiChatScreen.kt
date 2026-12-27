package com.example.quizapp.ui.screens

import com.example.quizapp.data.locale.L
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.quizapp.data.locale.QuizStrings
import com.example.quizapp.data.model.AiProfile
import com.example.quizapp.data.model.AppLanguage
import com.example.quizapp.data.model.ChatAttachment
import com.example.quizapp.data.model.ChatAttachmentType
import com.example.quizapp.data.model.ChatMessage
import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.StudyModule
import com.example.quizapp.ui.components.ChatAttachmentHelper
import kotlinx.coroutines.launch
import java.util.UUID

/** Сколько фото и файлов можно прикрепить к одному сообщению репетитору. */
private const val MAX_CHAT_ATTACHMENTS = 20

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiChatScreen(
    messages: List<ChatMessage>,
    activeLanguage: AppLanguage,
    aiProfiles: List<AiProfile>,
    activeProfile: AiProfile,
    isAgentRunning: Boolean,
    onSelectProfile: (String) -> Unit,
    onBack: () -> Unit,
    onSendMessage: (String, List<ChatAttachment>) -> Unit,
    onRegenerate: () -> Unit = {},
    onEditMessage: (String, String, List<ChatAttachment>) -> Unit = { _, _, _ -> },
    onStop: () -> Unit,
    onResolveApproval: (String, Boolean) -> Unit,
    onUndo: (String) -> Unit,
    onOpenSettings: () -> Unit,
    /** «Управление профилями ИИ…» в меню профиля: сразу раздел «Режим ИИ» (по умолчанию — общие настройки). */
    onOpenAiProfileSettings: () -> Unit = onOpenSettings,
    onClearHistory: () -> Unit = {},
    onOpenModule: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var inputText by remember { mutableStateOf("") }
    var isAttaching by remember { mutableStateOf(false) }
    var isAttachMenuOpen by remember { mutableStateOf(false) }
    var isProfileMenuOpen by remember { mutableStateOf(false) }
    val pendingAttachments = remember { mutableStateListOf<ChatAttachment>() }
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    // Меню по долгому нажатию и режим редактирования сообщения пользователя
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val inputFocusRequester = remember { FocusRequester() }
    var menuMessageId by remember { mutableStateOf<String?>(null) }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }

    fun cancelEditing() {
        editingMessage = null
        inputText = ""
        pendingAttachments.clear()
    }

    fun copyToClipboard(text: String) {
        clipboard.setText(AnnotatedString(text))
        if (android.os.Build.VERSION.SDK_INT < 33) {
            Toast.makeText(context, QuizStrings.chatCopied(activeLanguage), Toast.LENGTH_SHORT).show()
        }
    }

    // Сообщение, которое редактировали, пропало (очистка диалога и т.п.) — выходим из режима правки
    LaunchedEffect(messages) {
        val editing = editingMessage
        if (editing != null && messages.none { it.id == editing.id }) {
            cancelEditing()
        }
    }

    // Можно выбрать сразу несколько фото / файлов за один раз (всего до MAX_CHAT_ATTACHMENTS на сообщение).
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(MAX_CHAT_ATTACHMENTS)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            coroutineScope.launch {
                isAttaching = true
                var failed = 0
                var skippedByLimit = 0
                for (uri in uris) {
                    if (pendingAttachments.size >= MAX_CHAT_ATTACHMENTS) {
                        skippedByLimit++
                        continue
                    }
                    val att = ChatAttachmentHelper.loadImageAttachment(context, uri)
                    if (att != null) pendingAttachments.add(att) else failed++
                }
                if (skippedByLimit > 0) {
                    Toast.makeText(context, L("Максимум $MAX_CHAT_ATTACHMENTS вложений на сообщение — лишние не добавлены", "Up to $MAX_CHAT_ATTACHMENTS attachments per message; extras skipped", "Máximo $MAX_CHAT_ATTACHMENTS adjuntos; los demás no se añadieron"), Toast.LENGTH_SHORT).show()
                } else if (failed > 0) {
                    Toast.makeText(
                        context,
                        if (uris.size == 1) L("Не удалось загрузить изображение", "Could not load the image", "No se pudo cargar la imagen") else L("Не удалось загрузить изображений: $failed", "Images not loaded: $failed", "Imágenes sin cargar: $failed"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                isAttaching = false
            }
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            coroutineScope.launch {
                isAttaching = true
                var skippedByLimit = 0
                val errors = mutableListOf<String>()
                for (uri in uris) {
                    if (pendingAttachments.size >= MAX_CHAT_ATTACHMENTS) {
                        skippedByLimit++
                        continue
                    }
                    ChatAttachmentHelper.loadDocumentAttachment(context, uri)
                        .onSuccess { att -> pendingAttachments.add(att) }
                        .onFailure { err -> errors.add(err.message ?: L("Не удалось прочитать файл", "Could not read the file", "No se pudo leer el archivo")) }
                }
                if (skippedByLimit > 0) {
                    Toast.makeText(context, L("Максимум $MAX_CHAT_ATTACHMENTS вложений на сообщение — лишние не добавлены", "Up to $MAX_CHAT_ATTACHMENTS attachments per message; extras skipped", "Máximo $MAX_CHAT_ATTACHMENTS adjuntos; los demás no se añadieron"), Toast.LENGTH_SHORT).show()
                } else if (errors.isNotEmpty()) {
                    Toast.makeText(context, errors.first(), Toast.LENGTH_LONG).show()
                }
                isAttaching = false
            }
        }
    }

    val quickPrompts = when (activeLanguage) {
        AppLanguage.RU -> listOf(
            L("Какие у меня есть папки и модули?", "What folders and modules do I have?", "¿Qué carpetas y módulos tengo?"),
            L("Найди и исправь ошибки в моих карточках", "Find and fix mistakes in my cards", "Encuentra y corrige errores en mis tarjetas"),
            L("Создай модуль с карточками по теме Present Perfect", "Create a card module on Present Perfect", "Crea un módulo sobre Present Perfect"),
            L("Разбери прикреплённый материал и сделай карточки", "Go through the attachment and make cards", "Analiza el adjunto y haz tarjetas")
        )
        AppLanguage.EN -> listOf(
            "What folders and modules do I have?",
            "Find and fix mistakes in my cards",
            "Create a module with cards about Present Perfect",
            "Analyze the attached file and make flashcards"
        )
        AppLanguage.ES -> listOf(
            "¿Qué carpetas y módulos tengo?",
            "Encuentra y corrige errores en mis tarjetas",
            "Crea un módulo con tarjetas sobre Present Perfect",
            "Analiza el archivo adjunto y crea tarjetas"
        )
    }

    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)

    val lastStepCount = messages.lastOrNull()?.steps?.size ?: 0
    LaunchedEffect(messages.size, imeBottomPx, lastStepCount) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    val activeAccent = providerAccentColor(activeProfile.provider)

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Psychology,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = QuizStrings.aiTutor(activeLanguage),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("chat_back_button")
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
                        onClick = onClearHistory,
                        modifier = Modifier.testTag("chat_reset_history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = L("Сбросить историю", "Clear history", "Borrar historial"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Box(modifier = Modifier.padding(end = 4.dp)) {
                        Surface(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable { isProfileMenuOpen = true }
                                .testTag("chat_profile_selector_button"),
                            shape = CircleShape,
                            color = activeAccent,
                            border = BorderStroke(2.dp, MaterialTheme.colorScheme.surface)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${(aiProfiles.indexOfFirst { it.id == activeProfile.id } + 1).coerceAtLeast(1)}",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = isProfileMenuOpen,
                            onDismissRequest = { isProfileMenuOpen = false }
                        ) {
                            Text(
                                text = L("Выбор профиля ИИ", "Choose AI profile", "Elegir perfil de IA"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                            HorizontalDivider()
                            aiProfiles.forEachIndexed { profileIndex, profile ->
                                val isCurrent = profile.id == activeProfile.id
                                val pColor = providerAccentColor(profile.provider)
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Surface(
                                                shape = CircleShape,
                                                color = if (isCurrent) pColor else MaterialTheme.colorScheme.surfaceVariant,
                                                modifier = Modifier.size(26.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = "${profileIndex + 1}",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (isCurrent) Color.White else MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = profile.name,
                                                    fontSize = 13.sp,
                                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "${profile.provider.displayName} • ${profile.modelId}",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (isCurrent) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = null,
                                                    tint = pColor,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    },
                                    onClick = {
                                        onSelectProfile(profile.id)
                                        isProfileMenuOpen = false
                                    },
                                    modifier = Modifier.testTag("chat_switch_profile_${profileIndex + 1}")
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Settings,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = L("Управление профилями ИИ...", "Manage AI profiles...", "Gestionar perfiles..."),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                },
                                onClick = {
                                    isProfileMenuOpen = false
                                    onOpenAiProfileSettings()
                                }
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("chat_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.ime
                            .union(WindowInsets.navigationBars)
                            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                    )
            ) {
                Column {
                    editingMessage?.let { editing ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                                .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                                .testTag("chat_editing_banner"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = QuizStrings.chatEditingMessage(activeLanguage),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = editing.text.ifBlank { "📎" },
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { cancelEditing() },
                                modifier = Modifier.testTag("chat_cancel_edit_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = QuizStrings.chatCancelEdit(activeLanguage),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (pendingAttachments.isNotEmpty() || isAttaching) {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isAttaching) {
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.height(56.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(L("Чтение файла...", "Reading file...", "Leyendo archivo..."), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                            items(pendingAttachments, key = { it.id }) { att ->
                                PendingAttachmentChip(
                                    attachment = att,
                                    onRemove = { pendingAttachments.remove(att) }
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            IconButton(
                                onClick = { isAttachMenuOpen = true },
                                enabled = !isAttaching,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("chat_attach_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AttachFile,
                                    contentDescription = L("Прикрепить фото или файл", "Attach a photo or file", "Adjuntar foto o archivo"),
                                    tint = if (pendingAttachments.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            DropdownMenu(
                                expanded = isAttachMenuOpen,
                                onDismissRequest = { isAttachMenuOpen = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(L("Фото / картинки (можно несколько)", "Photos / images (several allowed)", "Fotos / imágenes (varias)"), fontWeight = FontWeight.Medium) },
                                    leadingIcon = {
                                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    },
                                    onClick = {
                                        isAttachMenuOpen = false
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.testTag("chat_menu_attach_photo")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(L("Документы и файлы (можно несколько)", "Documents and files (several allowed)", "Documentos y archivos (varios)"), fontWeight = FontWeight.Medium)
                                            Text(
                                                text = "PDF, DOCX, ZIP, TXT, CSV, JSON, MD",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Default.UploadFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    },
                                    onClick = {
                                        isAttachMenuOpen = false
                                        documentPickerLauncher.launch(arrayOf("*/*"))
                                    },
                                    modifier = Modifier.testTag("chat_menu_attach_file")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(inputFocusRequester)
                                .testTag("chat_input_field"),
                            placeholder = {
                                Text(
                                    text = if (pendingAttachments.isNotEmpty()) {
                                        L("Что сделать с файлом или фото?..", "What to do with the file or photo?..", "¿Qué hago con el archivo o la foto?..")
                                    } else {
                                        QuizStrings.chatHint(activeLanguage)
                                    },
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            shape = RoundedCornerShape(20.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            ),
                            maxLines = 4
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        if (isAgentRunning) {
                            IconButton(
                                onClick = onStop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error)
                                    .testTag("chat_stop_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Stop,
                                    contentDescription = L("Остановить", "Stop", "Detener"),
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        } else {
                            val canSend = (inputText.isNotBlank() || pendingAttachments.isNotEmpty()) && !isAttaching
                            IconButton(
                                onClick = {
                                    if (canSend) {
                                        val textToSend = inputText.trim()
                                        val attsToSend = pendingAttachments.toList()
                                        val editing = editingMessage
                                        inputText = ""
                                        pendingAttachments.clear()
                                        editingMessage = null
                                        if (editing != null) {
                                            onEditMessage(editing.id, textToSend, attsToSend)
                                        } else {
                                            onSendMessage(textToSend, attsToSend)
                                        }
                                    }
                                },
                                enabled = canSend,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(if (canSend) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                    .testTag("chat_send_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send",
                                    tint = if (canSend) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            if (messages.size <= 1) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(quickPrompts) { prompt ->
                        Surface(
                            modifier = Modifier.clickable {
                                inputText = prompt
                            },
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = prompt,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    val isLastMessage = msg.id == messages.lastOrNull()?.id
                    val canModify = !isAgentRunning && !msg.isGenerating
                    val actions = buildList {
                        if (msg.text.isNotBlank() && !msg.isGenerating) {
                            add(
                                MessageAction(
                                    label = QuizStrings.chatCopy(activeLanguage),
                                    icon = Icons.Default.ContentCopy,
                                    testTag = "msg_action_copy"
                                ) { copyToClipboard(msg.text) }
                            )
                        }
                        if (msg.isUser && canModify) {
                            add(
                                MessageAction(
                                    label = QuizStrings.chatEdit(activeLanguage),
                                    icon = Icons.Default.Edit,
                                    testTag = "msg_action_edit"
                                ) {
                                    editingMessage = msg
                                    inputText = msg.text
                                    pendingAttachments.clear()
                                    pendingAttachments.addAll(msg.attachments)
                                    coroutineScope.launch {
                                        try {
                                            inputFocusRequester.requestFocus()
                                        } catch (_: Exception) {
                                        }
                                    }
                                }
                            )
                        }
                        if (!msg.isUser && isLastMessage && canModify && !msg.id.startsWith("msg_")) {
                            add(
                                MessageAction(
                                    label = QuizStrings.chatRegenerate(activeLanguage),
                                    icon = Icons.Default.Refresh,
                                    testTag = "msg_action_regenerate"
                                ) { onRegenerate() }
                            )
                        }
                    }
                    MessageActionsBox(
                        actions = actions,
                        expanded = menuMessageId == msg.id,
                        alignEnd = msg.isUser,
                        onLongPress = {
                            if (actions.isNotEmpty()) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                menuMessageId = msg.id
                            }
                        },
                        onDismiss = { menuMessageId = null }
                    ) {
                        if (msg.isUser) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                Box(
                                    modifier = Modifier
                                        .widthIn(max = 320.dp)
                                        .clip(
                                            RoundedCornerShape(
                                                topStart = 18.dp,
                                                topEnd = 18.dp,
                                                bottomStart = 18.dp,
                                                bottomEnd = 4.dp
                                            )
                                        )
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                        .padding(14.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (msg.attachments.isNotEmpty()) {
                                            SentAttachmentsList(attachments = msg.attachments)
                                        }
                                        if (msg.text.isNotBlank()) {
                                            MarkdownMessageContent(
                                                markdown = msg.text,
                                                textColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                codeBackgroundColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f),
                                                codeTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                accentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            AssistantMessageBubble(
                                msg = msg,
                                language = activeLanguage,
                                showMakeCardsButton = !isAgentRunning &&
                                    msg.id == messages.lastOrNull()?.id &&
                                    !msg.id.startsWith("msg_") &&
                                    msg.steps.isEmpty() &&
                                    msg.text.length > 70 &&
                                    !msg.text.startsWith("⚠️"),
                                onOpenSettings = onOpenSettings,
                                onResolveApproval = onResolveApproval,
                                onUndo = onUndo,
                                onOpenModule = onOpenModule,
                                onQuickPrompt = { prompt -> onSendMessage(prompt, emptyList()) }
                            )
                        }

                    }
                }
            }
        }
    }
}

@Composable
private fun PendingAttachmentChip(
    attachment: ChatAttachment,
    onRemove: () -> Unit
) {
    if (attachment.type == ChatAttachmentType.IMAGE && attachment.uriString != null) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
        ) {
            AsyncImage(
                model = attachment.uriString,
                contentDescription = attachment.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Surface(
                onClick = onRemove,
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(3.dp)
                    .size(20.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = L("Убрать вложение", "Remove attachment", "Quitar adjunto"),
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    } else {
        val isPdf = attachment.name.lowercase().endsWith(".pdf") || attachment.mimeType == "application/pdf"
        val isZip = attachment.name.lowercase().endsWith(".zip") || attachment.mimeType == "application/zip"
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = when {
                        isPdf -> Icons.Default.PictureAsPdf
                        isZip -> Icons.Default.FolderZip
                        else -> Icons.Default.Description
                    },
                    contentDescription = null,
                    tint = if (isPdf) Color(0xFFDC2626) else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.widthIn(max = 140.dp)) {
                    Text(
                        text = attachment.name,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val sizeLabel = ChatAttachmentHelper.formatFileSize(attachment.sizeBytes)
                    if (sizeLabel.isNotBlank()) {
                        Text(
                            text = sizeLabel,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f)
                        )
                    }
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = L("Убрать файл", "Remove file", "Quitar archivo"),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SentAttachmentsList(attachments: List<ChatAttachment>) {
    val images = attachments.filter { it.type == ChatAttachmentType.IMAGE && it.uriString != null }
    val files = attachments.filter { it.type == ChatAttachmentType.FILE || it.uriString == null }

    if (images.isNotEmpty()) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(images, key = { it.id }) { img ->
                AsyncImage(
                    model = img.uriString,
                    contentDescription = img.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(110.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                )
            }
        }
    }
    if (files.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            files.forEach { file ->
                val isPdf = file.name.lowercase().endsWith(".pdf") || file.mimeType == "application/pdf"
                val isZip = file.name.lowercase().endsWith(".zip") || file.mimeType == "application/zip"
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = when {
                                isPdf -> Icons.Default.PictureAsPdf
                                isZip -> Icons.Default.FolderZip
                                else -> Icons.Default.Description
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = file.name,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        val sizeStr = ChatAttachmentHelper.formatFileSize(file.sizeBytes)
                        if (sizeStr.isNotBlank()) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = sizeStr,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Пункт меню сообщения (копировать / изменить / сгенерировать заново). */
private class MessageAction(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val testTag: String,
    val onClick: () -> Unit
)

/**
 * Обёртка сообщения: по долгому нажатию показывает всплывающее меню действий, как в мессенджерах.
 * Меню раскрывается под сообщением, прижатым к той стороне, с которой оно выровнено.
 */
@Composable
private fun MessageActionsBox(
    actions: List<MessageAction>,
    expanded: Boolean,
    alignEnd: Boolean,
    onLongPress: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    val currentOnLongPress by androidx.compose.runtime.rememberUpdatedState(onLongPress)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectTapGestures(onLongPress = { currentOnLongPress() })
            }
    ) {
        content()
        Box(modifier = Modifier.align(if (alignEnd) Alignment.BottomEnd else Alignment.BottomStart)) {
            DropdownMenu(
                expanded = expanded && actions.isNotEmpty(),
                onDismissRequest = onDismiss
            ) {
                actions.forEach { action ->
                    DropdownMenuItem(
                        text = { Text(action.label, fontWeight = FontWeight.Medium) },
                        leadingIcon = {
                            Icon(
                                imageVector = action.icon,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        onClick = {
                            onDismiss()
                            action.onClick()
                        },
                        modifier = Modifier.testTag(action.testTag)
                    )
                }
            }
        }
    }
}
