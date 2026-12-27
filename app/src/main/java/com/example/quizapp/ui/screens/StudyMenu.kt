package com.example.quizapp.ui.screens

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Switch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.automirrored.filled.ArrowRightAlt
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.quizapp.data.locale.LocalStrings
import com.example.quizapp.data.model.LearnMode
import com.example.quizapp.data.model.StudyDirection

internal class StudySettings(context: Context, private val screen: String) {
    private val prefs = context.getSharedPreferences("study_settings", Context.MODE_PRIVATE)

    var shuffled: Boolean
        get() = prefs.getBoolean("${screen}_shuffled", false)
        set(value) = prefs.edit().putBoolean("${screen}_shuffled", value).apply()

    fun direction(default: StudyDirection): StudyDirection =
        StudyDirection.entries.find { it.name == prefs.getString("${screen}_direction", null) } ?: default

    var learnMode: LearnMode
        get() = LearnMode.entries.find { it.name == prefs.getString("${screen}_mode", null) } ?: LearnMode.MIXED
        set(value) = prefs.edit().putString("${screen}_mode", value.name).apply()

    fun saveDirection(value: StudyDirection) =
        prefs.edit().putString("${screen}_direction", value.name).apply()
}

@Composable
internal fun StudyMenu(
    classic: Boolean?,
    onClassicChange: (Boolean) -> Unit,
    direction: StudyDirection,
    onDirectionChange: (StudyDirection) -> Unit,
    onRestart: (() -> Unit)?
) {
    val s = LocalStrings.current
    var expanded by remember { mutableStateOf(false) }
    var confirmRestart by remember { mutableStateOf(false) }

    @Composable
    fun option(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
        DropdownMenuItem(
            text = { Text(label) },
            trailingIcon = { if (selected) Icon(Icons.Default.Check, contentDescription = null) },
            onClick = {
                expanded = false
                if (!selected) onClick()
            },
            modifier = Modifier.testTag(tag)
        )
    }

    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.testTag("study_menu_button")) {
            Icon(Icons.Default.MoreVert, contentDescription = s.studyMenu)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            StudyDirection.entries.forEach { value ->
                val label = when (value) {
                    StudyDirection.TERM_TO_DEFINITION -> s.directionTermToDefinition
                    StudyDirection.DEFINITION_TO_TERM -> s.directionDefinitionToTerm
                    StudyDirection.BOTH -> s.directionBoth
                }
                option(label, value == direction, "menu_direction_${value.name}") { onDirectionChange(value) }
            }
            if (classic != null) {
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(s.classicCardsTitle) },
                    trailingIcon = { Switch(checked = classic, onCheckedChange = null) },
                    onClick = {
                        expanded = false
                        onClassicChange(!classic)
                    },
                    modifier = Modifier.testTag("menu_classic")
                )
            }
            if (onRestart != null) {
                HorizontalDivider()
                option(s.restartBtn, false, "menu_restart") { confirmRestart = true }
            }
        }
    }

    if (confirmRestart && onRestart != null) {
        AlertDialog(
            onDismissRequest = { confirmRestart = false },
            title = { Text(s.restartConfirmTitle) },
            text = { Text(s.restartConfirmText) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRestart = false
                        onRestart()
                    },
                    modifier = Modifier.testTag("confirm_restart_button")
                ) { Text(s.restartBtn) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestart = false }) { Text(s.cancelLabel) }
            }
        )
    }
}

@Composable
internal fun ShuffleButton(shuffled: Boolean, onClick: () -> Unit) {
    val s = LocalStrings.current
    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag("shuffle_button"),
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = if (shuffled) MaterialTheme.colorScheme.primary else Color.Transparent,
            contentColor = if (shuffled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
        )
    ) {
        Icon(
            imageVector = if (shuffled) Icons.Default.Shuffle else Icons.AutoMirrored.Filled.ArrowRightAlt,
            contentDescription = if (shuffled) s.orderShuffled else s.orderSequential
        )
    }
}
