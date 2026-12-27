package com.example.quizapp.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import com.example.quizapp.data.locale.StringResources
import com.example.quizapp.data.model.AppColorTheme
import com.example.ui.theme.*

private fun Modifier.pick(onPick: (Float, Float) -> Unit) = pointerInput(Unit) {
    fun send(p: Offset) = onPick((p.x / size.width).coerceIn(0f, 1f), (p.y / size.height).coerceIn(0f, 1f))
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        send(down.position)
        drag(down.id) {
            it.consume()
            send(it.position)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceSettingsSubScreen(
    strings: StringResources,
    current: AppColorTheme,
    customHex: String,
    amoled: Boolean,
    liquidGlass: Boolean,
    onLiquidGlassChange: (Boolean) -> Unit,
    onAmoledChange: (Boolean) -> Unit,
    onApply: (AppColorTheme, String) -> Unit,
    onBack: () -> Unit
) {
    fun seedOf(theme: AppColorTheme, hex: String) = when (theme) {
        AppColorTheme.SYSTEM -> AppPrimaryGreen
        AppColorTheme.CUSTOM -> parseHexColor(hex) ?: AppPrimaryGreen
        else -> Color(theme.previewHex)
    }

    var selected by remember { mutableStateOf(current) }
    var hex by remember { mutableStateOf(seedOf(current, customHex).toHex()) }
    var hsv by remember { mutableStateOf(seedOf(current, customHex).toHsv()) }
    val seed = seedOf(selected, hex)
    val valid = parseHexColor(hex) != null

    fun choose(h: Float = hsv[0], s: Float = hsv[1], v: Float = hsv[2]) {
        hsv = floatArrayOf(h, s, v)
        hex = Color.hsv(h.coerceAtMost(359.9f), s, v).toHex()
        selected = AppColorTheme.CUSTOM
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.appearanceTitle, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("appearance_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(strings.appColorPreview, style = MaterialTheme.typography.labelLarge)
            ThemePreview(strings, appColorScheme(selected, hex, amoled))

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier
                .fillMaxWidth()
                .clickable { onAmoledChange(!amoled) }
                .testTag("amoled_row")
            ) {
                Column(Modifier.weight(1f)) {
                    Text(strings.amoledTitle, style = MaterialTheme.typography.titleMedium)
                    Text(
                        strings.amoledSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = amoled, onCheckedChange = onAmoledChange)
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier
                .fillMaxWidth()
                .clickable { onLiquidGlassChange(!liquidGlass) }
                .testTag("liquid_glass_row")
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        com.example.quizapp.data.locale.L("Закруглённая нижняя панель", "Rounded bottom bar", "Barra inferior redondeada"),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        com.example.quizapp.data.locale.L("Выключено — обычная панель", "Off: standard bar", "No: barra estándar"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = liquidGlass, onCheckedChange = onLiquidGlassChange)
            }

            Text(strings.appColorTitle, style = MaterialTheme.typography.labelLarge)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                AppColorTheme.entries.filter { it != AppColorTheme.CUSTOM }.forEach { theme ->
                    Box(
                        Modifier.size(40.dp)
                            .background(seedOf(theme, hex), CircleShape)
                            .border(if (theme == selected) 3.dp else 0.dp, if (theme == selected) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                            .clickable {
                                selected = theme
                                val color = seedOf(theme, hex)
                                hex = color.toHex()
                                hsv = color.toHsv()
                            }
                            .testTag("color_swatch_${theme.key}")
                    )
                }
            }
            val pure = Color.hsv(hsv[0].coerceAtMost(359.9f), 1f, 1f)
            Box(
                Modifier.fillMaxWidth().height(160.dp)
                    .background(Brush.horizontalGradient(listOf(Color.White, pure)))
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    .pick { x, y -> choose(s = x, v = 1f - y) }
            )
            Box(
                Modifier.fillMaxWidth().height(28.dp)
                    .background(Brush.horizontalGradient((0..6).map { Color.hsv((it * 60f).coerceAtMost(359.9f), 1f, 1f) }))
                    .pick { x, _ -> choose(h = x * 360f) }
            )
            OutlinedTextField(
                value = hex,
                onValueChange = { text ->
                    hex = text.take(7)
                    selected = AppColorTheme.CUSTOM
                    parseHexColor(hex)?.let { hsv = it.toHsv() }
                },
                label = { Text("HEX") },
                isError = !valid,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("color_hex_field")
            )
            Button(
                enabled = selected != AppColorTheme.CUSTOM || valid,
                onClick = { onApply(selected, if (selected == AppColorTheme.CUSTOM) seed.toHex() else customHex) },
                modifier = Modifier.fillMaxWidth().testTag("color_apply_button")
            ) { Text(strings.appColorApply) }
            TextButton(
                onClick = {
                    selected = AppColorTheme.SYSTEM
                    hex = AppPrimaryGreen.toHex()
                    hsv = AppPrimaryGreen.toHsv()
                },
                modifier = Modifier.fillMaxWidth().testTag("color_reset_button")
            ) { Text(strings.appColorReset) }
        }
    }
}

/** Уменьшенный экран изучения в выбранной, но ещё не применённой схеме. */
@Composable
private fun ThemePreview(strings: StringResources, scheme: ColorScheme) {
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth().testTag("theme_preview")
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            strings.termLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text("apple", style = MaterialTheme.typography.headlineSmall)
                    }
                }
                FilledTonalButton(
                    onClick = {},
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(strings.previewAddTerm, fontWeight = FontWeight.Bold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(
                        Triple(Icons.Default.Close, strings.stillLearning, StatusLearningDark),
                        Triple(Icons.Default.Check, strings.knowCard, StatusMasteredDark)
                    ).forEach { (icon, label, color) ->
                        OutlinedButton(
                            onClick = {},
                            shape = RoundedCornerShape(20.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
                            modifier = Modifier.weight(1f).height(54.dp)
                        ) {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(label, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
