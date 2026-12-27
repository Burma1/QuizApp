package com.example.quizapp.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** true — панель рисует корень приложения и она не уезжает вместе с экраном. */
val LocalBarHosted = compositionLocalOf { false }
val LocalLiquidGlass = compositionLocalOf { true }

object BottomBarState {
    /** Экран поверх вкладки (поиск на главной) прячет панель. */
    var hidden by mutableStateOf(false)
}

/** Панель на самом экране вкладки. Под общей панелью остаётся только место нужной высоты. */
@Composable
fun AppBottomBar(
    selected: Int,
    homeLabel: String,
    libraryLabel: String,
    onHome: () -> Unit,
    onLibrary: () -> Unit,
    homeTag: String,
    libraryTag: String
) {
    if (LocalBarHosted.current) {
        Spacer(Modifier.navigationBarsPadding().height(if (LocalLiquidGlass.current) 84.dp else 80.dp))
    } else {
        BottomTabs(selected, homeLabel, libraryLabel, onHome, onLibrary, homeTag, libraryTag)
    }
}

@Composable
fun BottomTabs(
    selected: Int,
    homeLabel: String,
    libraryLabel: String,
    onHome: () -> Unit,
    onLibrary: () -> Unit,
    homeTag: String,
    libraryTag: String
) {
    if (LocalLiquidGlass.current) {
        RoundedBottomBar(selected, homeLabel, libraryLabel, onHome, onLibrary, homeTag, libraryTag)
        return
    }
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
        NavigationBarItem(
            selected = selected == 0,
            onClick = { if (selected != 0) onHome() },
            icon = { Icon(if (selected == 0) Icons.Filled.Home else Icons.Outlined.Home, contentDescription = homeLabel) },
            label = { Text(homeLabel, fontWeight = if (selected == 0) FontWeight.SemiBold else null) },
            modifier = Modifier.testTag(homeTag)
        )
        NavigationBarItem(
            selected = selected == 1,
            onClick = { if (selected != 1) onLibrary() },
            icon = { Icon(if (selected == 1) Icons.Filled.Folder else Icons.Outlined.Folder, contentDescription = libraryLabel) },
            label = { Text(libraryLabel, fontWeight = if (selected == 1) FontWeight.SemiBold else null) },
            modifier = Modifier.testTag(libraryTag)
        )
    }
}
