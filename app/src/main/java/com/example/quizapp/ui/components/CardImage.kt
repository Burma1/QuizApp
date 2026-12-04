package com.example.quizapp.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.quizapp.data.images.CardImageStore
import android.view.ViewGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.DialogWindowProvider
import coil.size.Size
import java.io.File

/** Файл картинки карточки или null, если картинки нет / файл потерян (тогда карточка выглядит как текстовая). */
@Composable
fun rememberCardImageFile(imagePath: String?): File? {
    val context = LocalContext.current
    return remember(imagePath) { CardImageStore.resolveExisting(context, imagePath) }
}

/**
 * Картинка карточки. Всегда [ContentScale.Fit]: картинка показывается целиком, без обрезки
 * (схемы и фото не теряют края), а свободное место по бокам заливается спокойным фоном.
 * Если файла нет — не рисует ничего.
 */
@Composable
fun CardImage(
    imagePath: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    cornerRadius: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    /** Показать в углу кнопку «на весь экран» (режимы карточек, заучивания и теста). */
    allowFullscreen: Boolean = false
) {
    val file = rememberCardImageFile(imagePath) ?: return
    val context = LocalContext.current
    val shape = RoundedCornerShape(cornerRadius)
    val clickModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    var showFullscreen by remember(imagePath) { mutableStateOf(false) }
    if (showFullscreen) {
        CardImagePreviewDialog(
            imagePath = imagePath,
            contentDescription = contentDescription,
            onDismiss = { showFullscreen = false }
        )
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .then(clickModifier)
            .testTag("card_image"),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(file).crossfade(true).build(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
        if (allowFullscreen) {
            Surface(
                onClick = { showFullscreen = true },
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(36.dp)
                    .testTag("card_image_fullscreen_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Fullscreen,
                        contentDescription = "Fullscreen",
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

/**
 * Просмотр картинки на весь экран.
 *  - щипок двумя пальцами — масштаб (1×…6×), в увеличенном виде картинку можно двигать пальцем;
 *  - двойной тап — приблизить / вернуть исходный размер;
 *  - закрывается ТОЛЬКО системной кнопкой «Назад»: тап по картинке или по фону ничего не закрывает,
 *    чтобы просмотр нельзя было закрыть случайно.
 */
@Composable
fun CardImagePreviewDialog(
    imagePath: String?,
    contentDescription: String? = null,
    onDismiss: () -> Unit
) {
    val file = rememberCardImageFile(imagePath) ?: return
    Dialog(
        onDismissRequest = onDismiss, // вызывается только кнопкой «Назад» (см. properties)
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        // Окно диалога — на весь экран, без затемняющей подложки.
        val dialogView = LocalView.current
        SideEffect {
            (dialogView.parent as? DialogWindowProvider)?.window?.apply {
                setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                setDimAmount(0f)
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("card_image_fullscreen")
        ) {
            ZoomableImage(
                file = file,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

private const val MAX_ZOOM = 6f
private const val DOUBLE_TAP_ZOOM = 2.5f

/** Картинка с зумом щипком, перетаскиванием и двойным тапом. */
@Composable
private fun ZoomableImage(
    file: File,
    contentDescription: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    // Не даём утащить картинку за границы экрана.
    fun clamp(o: Offset, s: Float): Offset {
        val maxX = boxSize.width * (s - 1f) / 2f
        val maxY = boxSize.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    Box(
        modifier = modifier
            .onSizeChanged { boxSize = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        if (scale > 1.01f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            // Приближаем так, чтобы точка двойного тапа осталась под пальцем.
                            offset = clamp((center - tap) * (DOUBLE_TAP_ZOOM - 1f), DOUBLE_TAP_ZOOM)
                            scale = DOUBLE_TAP_ZOOM
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, MAX_ZOOM)
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val c = centroid - center
                    // Масштаб вокруг точки между пальцами + перетаскивание.
                    val moved = c - (c - offset) * (newScale / scale) + pan
                    scale = newScale
                    offset = if (newScale <= 1.001f) Offset.Zero else clamp(moved, newScale)
                }
            }
            .testTag("card_image_zoomable"),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            // Size.ORIGINAL: при зуме картинка остаётся чёткой (файлы в хранилище ≤ 1280 px).
            model = ImageRequest.Builder(context).data(file).size(Size.ORIGINAL).crossfade(true).build(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )
    }
}

/**
 * Блок «Картинка карточки» для редакторов: выбор из галереи, предпросмотр, замена, удаление и
 * выбор стороны карточки. Сам ничего не сохраняет в карточку — результат отдаёт в [onChange].
 * Выбранная картинка копируется в папку приложения (см. CardImageStore).
 */
@Composable
fun CardImageEditor(
    imagePath: String?,
    imageOnBack: Boolean,
    onChange: (path: String?, onBack: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    previewHeight: Dp = 150.dp,
    onBusyChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    // Файлы, выбранные в этом редакторе и ещё не сохранённые в карточку: при замене/удалении их можно стереть.
    val pickedHere = remember { mutableListOf<String>() }
    val file = rememberCardImageFile(imagePath)

    fun forgetPicked(path: String?) {
        if (path != null && path in pickedHere) {
            CardImageStore(context).delete(path)
            pickedHere.remove(path)
        }
    }

    val pickLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                onBusyChange(true)
                val saved = withContext(Dispatchers.IO) { CardImageStore(context).saveFromUri(uri) }
                busy = false
                onBusyChange(false)
                if (saved != null) {
                    forgetPicked(imagePath)
                    pickedHere.add(saved)
                    onChange(saved, imageOnBack)
                } else {
                    Toast.makeText(context, "Не удалось загрузить картинку", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    val launchPicker: () -> Unit = {
        pickLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (file == null) {
            OutlinedButton(
                onClick = launchPicker,
                enabled = !busy,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_image_button")
            ) {
                Icon(
                    imageVector = Icons.Default.AddPhotoAlternate,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (busy) "Загрузка…" else "Добавить картинку")
            }
        } else {
            CardImage(
                imagePath = imagePath,
                contentDescription = contentDescription,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(previewHeight)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = launchPicker,
                    enabled = !busy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("replace_image_button")
                ) {
                    Text(if (busy) "Загрузка…" else "Заменить")
                }
                TextButton(
                    onClick = {
                        forgetPicked(imagePath)
                        onChange(null, false)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("remove_image_button")
                ) {
                    Text("Убрать")
                }
            }
            Text(
                text = "Показывать на:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !imageOnBack,
                    onClick = { onChange(imagePath, false) },
                    label = { Text("Лицевой стороне") },
                    modifier = Modifier.testTag("image_front_chip")
                )
                FilterChip(
                    selected = imageOnBack,
                    onClick = { onChange(imagePath, true) },
                    label = { Text("Обратной") },
                    modifier = Modifier.testTag("image_back_chip")
                )
            }
        }
    }
}
