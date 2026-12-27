package com.example.quizapp.ui.screens

import com.example.quizapp.data.locale.L
import com.example.quizapp.data.locale.LocalStrings
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.quizapp.data.model.AppLanguage
import com.example.quizapp.data.model.StudyModule
import com.example.quizapp.data.repository.QuizRepository
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import java.io.File
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/** Текст без картинок обычно небольшой, но совсем огромный модуль в буфер обмена всё равно не поместится. */
private const val MAX_TEXT_EXPORT_CHARS = 400_000
private val TOO_BIG_FOR_TEXT_MESSAGE: String
    get() = L("Модуль слишком большой для буфера обмена — сохраните его как файл или нажмите «Поделиться»", "Module too large for the clipboard: save or share it", "Módulo demasiado grande: guárdalo o compártelo")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportExportScreen(
    modules: List<StudyModule>,
    activeLanguage: AppLanguage,
    repository: QuizRepository,
    initialTab: Int = 0,
    initialModuleId: String? = null,
    onBack: () -> Unit,
    onModuleImported: (StudyModule) -> Unit,
    onImportIntoExisting: (List<com.example.quizapp.data.model.Flashcard>) -> Unit = {}
) {
    val context = LocalContext.current
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }

    var rawInputText by remember { mutableStateOf("") }
    var importTitle by remember { mutableStateOf("") }
    var importCategory by remember { mutableStateOf("") }
    var importStatusMessage by remember { mutableStateOf<String?>(null) }
    var parsedCardsCount by remember { mutableIntStateOf(0) }

    val orderedModules = remember(modules) {
        val custom = modules.filter { !it.id.startsWith("seed_") }
        val seed = modules.filter { it.id.startsWith("seed_") }
        custom + seed
    }

    var selectedModuleId by remember(initialModuleId, orderedModules) {
        mutableStateOf(
            if (initialModuleId != null && orderedModules.any { it.id == initialModuleId }) {
                initialModuleId
            } else {
                orderedModules.firstOrNull()?.id
            }
        )
    }
    var exportFormat by remember { mutableStateOf("JSON") } // "JSON" or "CSV / Текст"
    var isModulePickerOpen by remember { mutableStateOf(false) }
    var moduleSearchQuery by remember { mutableStateOf("") }

    val currentExportModule = orderedModules.find { it.id == selectedModuleId } ?: orderedModules.firstOrNull()
    // Текст для предпросмотра, копирования и «Поделиться» текстом — ВСЕГДА без картинок.
    // Картинки (раздел images, base64) попадают только в файл: «Сохранить как файл» и «Поделиться» (JSON).
    val exportedText = remember(currentExportModule, exportFormat) {
        if (currentExportModule == null) ""
        else if (exportFormat == "JSON") {
            repository.exportModuleToJson(currentExportModule, includeImages = false)
        } else {
            repository.exportModuleToCsv(currentExportModule)
        }
    }
    val exportImagesCount = remember(currentExportModule) { currentExportModule?.cards?.count { it.hasImage } ?: 0 }
    val fileContentBuilder: () -> String = {
        if (currentExportModule != null && exportFormat == "JSON") {
            repository.exportModuleToJson(currentExportModule, includeImages = true)
        } else {
            exportedText
        }
    }
    val exportScope = rememberCoroutineScope()

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                var pickedName = ""
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) pickedName = cursor.getString(idx).orEmpty()
                    }
                }
                val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).readText()
                }.orEmpty().removePrefix("\uFEFF")

                rawInputText = content
                if (importTitle.isBlank() && pickedName.isNotBlank()) {
                    importTitle = pickedName.substringBeforeLast(".").trim()
                }
                val lines = content.lines()
                val detected = lines.count { line ->
                    val t = line.trim()
                    t.contains("\t") || t.contains(" - ") || t.contains(" — ") || t.contains(" – ") || t.contains(";") || t.contains(": ") || t.contains("\"term\"")
                }
                parsedCardsCount = maxOf(detected, 1)
                importStatusMessage = "Файл загружен: найдено примерно $detected карточек"
            } catch (e: Exception) {
                importStatusMessage = "Ошибка чтения файла: ${e.message}"
            }
        }
    }

    val saveExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            if (exportFormat == "JSON") "application/json" else "text/plain"
        )
    ) { uri: Uri? ->
        if (uri != null && exportedText.isNotBlank()) {
            try {
                val fileText = fileContentBuilder()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(fileText.toByteArray(StandardCharsets.UTF_8))
                }
                Toast.makeText(context, L("Файл успешно сохранён!", "File saved!", "¡Archivo guardado!"), Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, L("Ошибка сохранения: ${e.message}", "Save error: ${e.message}", "Error al guardar: ${e.message}"), Toast.LENGTH_LONG).show()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (selectedTab == 0) Icons.Default.FileUpload else Icons.Default.FileDownload,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (selectedTab == 0) L("Импорт карточек", "Import cards", "Importar tarjetas") else L("Экспорт модулей", "Export modules", "Exportar módulos"),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("import_export_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(L("Импорт из файла", "Import from file", "Importar de archivo"), fontWeight = FontWeight.Bold)
                        }
                    },
                    modifier = Modifier.testTag("tab_import")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(L("Экспорт модуля", "Export module", "Exportar módulo"), fontWeight = FontWeight.Bold)
                        }
                    },
                    modifier = Modifier.testTag("tab_export")
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (selectedTab == 0) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(
                                text = L("Загрузка из файла или вставка текста", "Load a file or paste text", "Carga un archivo o pega texto"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = L("Поддерживаются JSON-файлы QuizApp, CSV, TSV (таблицы) или формат: 'Термин - Определение'", "QuizApp JSON, CSV, TSV or lines «Term - Definition»", "JSON de QuizApp, CSV, TSV o «Término - Definición»"),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(14.dp))

                            OutlinedButton(
                                onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("pick_file_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(imageVector = Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(L("Выбрать файл (.json / .csv / .txt)", "Choose file (.json / .csv / .txt)", "Elegir archivo (.json / .csv / .txt)"), fontWeight = FontWeight.Bold)
                            }

                            importStatusMessage?.let { status ->
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = status,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = L("Или вставьте текст карточек напрямую:", "Or paste the card text:", "O pega el texto:"),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(
                                value = rawInputText,
                                onValueChange = {
                                    rawInputText = it
                                    val lines = it.lines()
                                    val detected = lines.count { line ->
                                        val t = line.trim()
                                        t.contains("\t") || t.contains(" - ") || t.contains(" — ") || t.contains(" – ") || t.contains(";") || t.contains(": ") || t.contains("\"term\"")
                                    }
                                    parsedCardsCount = detected
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .testTag("import_raw_text_field"),
                                placeholder = {
                                    Text(
                                        L("Пример:\nApple\tЯблоко\nBook\tКнига\nCat - Кот\nИли вставьте полный JSON...", "Example:\nApple\tЯблоко\nBook\tКнига\nCat - Кот\nOr paste full JSON...", "Ejemplo:\nApple\tManzana\nBook\tLibro\nCat - Gato\nO pega el JSON..."),
                                        fontSize = 13.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                )
                            )
                        }
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(
                                text = L("Параметры нового модуля", "New module settings", "Datos del nuevo módulo"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = importTitle,
                                onValueChange = { importTitle = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("import_title_input"),
                                label = { Text(L("Название модуля", "Module title", "Título del módulo")) },
                                placeholder = { Text(L("Импортированный набор слов", "Imported word set", "Lista importada")) },
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = importCategory,
                                onValueChange = { importCategory = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(L("Категория", "Category", "Categoría")) },
                                placeholder = { Text(L("Из файла, иначе «Импорт»", "From the file, else «Import»", "Del archivo, o «Importar»")) },
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true
                            )
                            Spacer(modifier = Modifier.height(16.dp))

                            Button(
                                onClick = {
                                    if (rawInputText.isNotBlank()) {
                                        try {
                                            val trimmed = rawInputText.removePrefix("\uFEFF").trim()
                                            val importedMod = if (trimmed.startsWith("{") && trimmed.contains("\"cards\"")) {
                                                repository.importModuleFromJson(trimmed)
                                            } else {
                                                repository.importModuleFromTextOrCsv(
                                                    rawText = trimmed,
                                                    defaultTitle = importTitle.trim().ifBlank { L("Импортированный модуль", "Imported module", "Módulo importado") }
                                                )
                                            }
                                            if (importedMod.cards.isEmpty()) {
                                                importStatusMessage = "Не удалось распознать карточки. Проверьте разделитель (табуляция, ' - ', ' — ', ';', ': ') или JSON."
                                                return@Button
                                            }
                                            val finalMod = importedMod.copy(
                                                title = importTitle.trim().ifBlank { importedMod.title },
                                                category = importCategory.trim().ifBlank { importedMod.category }
                                            )
                                            repository.saveModule(finalMod)
                                            onModuleImported(finalMod)
                                            Toast.makeText(context, L("Модуль '${finalMod.title}' (${finalMod.cards.size} карт.) сохранён!", "Module '${finalMod.title}' (${finalMod.cards.size} cards) saved!", "¡Módulo '${finalMod.title}' (${finalMod.cards.size}) guardado!"), Toast.LENGTH_LONG).show()
                                        } catch (e: Exception) {
                                            importStatusMessage = "Ошибка парсинга: ${e.message}"
                                        }
                                    }
                                },
                                enabled = rawInputText.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("execute_import_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(imageVector = Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(L("Импортировать в библиотеку", "Import to library", "Importar a la biblioteca"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    try {
                                        val trimmed = rawInputText.removePrefix("\uFEFF").trim()
                                        val cards = when {
                                            trimmed.startsWith("{") && trimmed.contains("\"cards\"") ->
                                                repository.importModuleFromJson(trimmed).cards
                                            // Другой JSON разобрался бы построчно в мусорные карточки
                                            trimmed.startsWith("{") || trimmed.startsWith("[{") -> emptyList()
                                            else -> repository.importModuleFromTextOrCsv(trimmed).cards
                                        }
                                        if (cards.isEmpty()) {
                                            importStatusMessage = "Не удалось распознать карточки. Нужен JSON модуля или список «термин - определение»."
                                        } else {
                                            onImportIntoExisting(cards)
                                        }
                                    } catch (e: Exception) {
                                        importStatusMessage = "Ошибка парсинга: ${e.message}"
                                    }
                                },
                                enabled = rawInputText.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("import_into_existing_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(LocalStrings.current.importIntoExisting, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(
                                text = L("Выберите модуль для экспорта", "Choose a module to export", "Elige un módulo"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(10.dp))

                            Surface(
                                onClick = {
                                    moduleSearchQuery = ""
                                    isModulePickerOpen = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                    .testTag("export_module_selector")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        if (currentExportModule != null) {
                                            val isCustom = !currentExportModule.id.startsWith("seed_")
                                            Text(
                                                text = if (isCustom) L("Мой / импортированный модуль", "My / imported module", "Módulo propio") else L("Стандартный модуль", "Built-in module", "Módulo estándar"),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isCustom) Color(0xFF16A34A) else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = currentExportModule?.title ?: L("Нет модулей", "No modules", "Sin módulos"),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = L("${currentExportModule?.cards?.size ?: 0} карт.", "${currentExportModule?.cards?.size ?: 0} cards", "${currentExportModule?.cards?.size ?: 0} tarj."),
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = L("Выбрать модуль", "Choose module", "Elegir módulo"),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = L("Формат экспорта:", "Export format:", "Formato:"),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                listOf("JSON", "CSV / Текст").forEach { format ->
                                    val isSelected = exportFormat == format
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { exportFormat = format }
                                            .border(
                                                width = if (isSelected) 2.dp else 1.dp,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            .padding(vertical = 10.dp),
                                        color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface
                                    ) {
                                        Text(
                                            text = format,
                                            textAlign = TextAlign.Center,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = L("Предпросмотр данных:", "Data preview:", "Vista previa:"),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp)
                            ) {
                                Text(
                                    text = exportedText.take(1200) + if (exportedText.length > 1200) "\n..." else "",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .padding(12.dp)
                                        .verticalScroll(rememberScrollState())
                                )
                            }

                            if (exportImagesCount > 0 && exportFormat == "JSON") {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = L("В модуле картинок: $exportImagesCount. В предпросмотр и копирование они не входят — ", "Pictures in module: $exportImagesCount. Preview and copy skip them; ", "Imágenes: $exportImagesCount. La vista y la copia no las incluyen; ") +
                                        L("картинки сохраняются только в файл (кнопки «Сохранить как файл» и «Поделиться»).", "they are saved only to a file (Save or Share).", "solo se guardan en archivo (Guardar o Compartir)."),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else if (exportImagesCount > 0) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = L("Картинки в CSV / текст не выгружаются. Чтобы передать модуль с картинками, выберите формат JSON.", "CSV / text has no pictures. Choose JSON to keep them.", "CSV / texto no lleva imágenes. Usa JSON."),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        if (exportedText.length > MAX_TEXT_EXPORT_CHARS) {
                                            Toast.makeText(context, TOO_BIG_FOR_TEXT_MESSAGE, Toast.LENGTH_LONG).show()
                                        } else {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            val clip = ClipData.newPlainText("QuizApp Module", exportedText)
                                            clipboard.setPrimaryClip(clip)
                                            Toast.makeText(context, L("Скопировано в буфер обмена!", "Copied to clipboard!", "¡Copiado!"), Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    enabled = exportedText.isNotBlank(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("export_copy_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(imageVector = Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(L("Копировать", "Copy", "Copiar"), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }

                                Button(
                                    onClick = {
                                        val moduleTitle = currentExportModule?.title ?: "module"
                                        if (exportFormat == "JSON") {
                                            // JSON (вместе с картинками) отдаём файлом: формируем .json и открываем меню «Поделиться».
                                            val safeName = moduleTitle
                                                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                                                .take(40)
                                                .ifBlank { "module" }
                                            exportScope.launch {
                                                val shareUri = try {
                                                    withContext(Dispatchers.IO) {
                                                        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                                        dir.listFiles()?.forEach { it.delete() }
                                                        val file = File(dir, "$safeName.json")
                                                        file.writeText(fileContentBuilder(), Charsets.UTF_8)
                                                        FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
                                                    }
                                                } catch (e: Exception) {
                                                    Toast.makeText(context, L("Не удалось подготовить файл: ${e.message}", "Could not prepare the file: ${e.message}", "No se pudo preparar: ${e.message}"), Toast.LENGTH_LONG).show()
                                                    null
                                                }
                                                if (shareUri != null) {
                                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "application/json"
                                                        putExtra(Intent.EXTRA_STREAM, shareUri)
                                                        putExtra(Intent.EXTRA_SUBJECT, moduleTitle)
                                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                    }
                                                    context.startActivity(Intent.createChooser(sendIntent, L("Поделиться модулем '$moduleTitle'", "Share module '$moduleTitle'", "Compartir '$moduleTitle'")))
                                                }
                                            }
                                        } else if (exportedText.length > MAX_TEXT_EXPORT_CHARS) {
                                            Toast.makeText(context, TOO_BIG_FOR_TEXT_MESSAGE, Toast.LENGTH_LONG).show()
                                        } else {
                                            // CSV / текст — только текст, без картинок.
                                            val sendIntent = Intent().apply {
                                                action = Intent.ACTION_SEND
                                                putExtra(Intent.EXTRA_TEXT, exportedText)
                                                type = "text/plain"
                                            }
                                            context.startActivity(Intent.createChooser(sendIntent, L("Поделиться модулем '$moduleTitle'", "Share module '$moduleTitle'", "Compartir '$moduleTitle'")))
                                        }
                                    },
                                    enabled = exportedText.isNotBlank(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("export_share_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                                ) {
                                    Icon(imageVector = Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(L("Поделиться", "Share", "Compartir"), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = {
                                    val safeName = (currentExportModule?.title ?: "module")
                                        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                                        .take(40)
                                        .ifBlank { "module" }
                                    val ext = if (exportFormat == "JSON") "json" else "txt"
                                    saveExportLauncher.launch("$safeName.$ext")
                                },
                                enabled = exportedText.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("export_save_file_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(imageVector = Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (exportFormat == "JSON") "Сохранить как файл .json" else "Сохранить как файл .txt",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (isModulePickerOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val filteredCustom = remember(orderedModules, moduleSearchQuery) {
            orderedModules.filter {
                !it.id.startsWith("seed_") &&
                    (moduleSearchQuery.isBlank() || it.title.contains(moduleSearchQuery, ignoreCase = true) ||
                        it.category.contains(moduleSearchQuery, ignoreCase = true))
            }
        }
        val filteredSeed = remember(orderedModules, moduleSearchQuery) {
            orderedModules.filter {
                it.id.startsWith("seed_") &&
                    (moduleSearchQuery.isBlank() || it.title.contains(moduleSearchQuery, ignoreCase = true) ||
                        it.category.contains(moduleSearchQuery, ignoreCase = true))
            }
        }

        ModalBottomSheet(
            onDismissRequest = { isModulePickerOpen = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = L("Выберите модуль для экспорта", "Choose a module to export", "Elige un módulo"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = moduleSearchQuery,
                    onValueChange = { moduleSearchQuery = it },
                    placeholder = { Text(L("Поиск модуля...", "Search module...", "Buscar módulo...")) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (filteredCustom.isNotEmpty()) {
                        item {
                            Text(
                                text = L("Мои и импортированные модули (${filteredCustom.size})", "My and imported modules (${filteredCustom.size})", "Mis módulos (${filteredCustom.size})"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF16A34A),
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                            )
                        }
                        items(filteredCustom, key = { it.id }) { mod ->
                            ExportModulePickerRow(
                                module = mod,
                                isSelected = mod.id == currentExportModule?.id,
                                isCustom = true,
                                onClick = {
                                    selectedModuleId = mod.id
                                    isModulePickerOpen = false
                                }
                            )
                        }
                    }

                    if (filteredSeed.isNotEmpty()) {
                        if (filteredCustom.isNotEmpty()) {
                            item { HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp)) }
                        }
                        item {
                            Text(
                                text = L("Стандартные модули (${filteredSeed.size})", "Built-in modules (${filteredSeed.size})", "Módulos estándar (${filteredSeed.size})"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                            )
                        }
                        items(filteredSeed, key = { it.id }) { mod ->
                            ExportModulePickerRow(
                                module = mod,
                                isSelected = mod.id == currentExportModule?.id,
                                isCustom = false,
                                onClick = {
                                    selectedModuleId = mod.id
                                    isModulePickerOpen = false
                                }
                            )
                        }
                    }

                    if (filteredCustom.isEmpty() && filteredSeed.isEmpty()) {
                        item {
                            Text(
                                text = L("Модули не найдены", "No modules found", "No hay resultados"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportModulePickerRow(
    module: StudyModule,
    isSelected: Boolean,
    isCustom: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("export_picker_item_${module.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = module.title,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = L("${module.category} • ${module.cards.size} карт.", "${module.category} • ${module.cards.size} cards", "${module.category} • ${module.cards.size} tarj.") + if (isCustom) L(" • Свой", " • Mine", " • Propio") else "",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = L("Выбрано", "Selected", "Seleccionado"),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
