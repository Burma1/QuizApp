package com.example.quizapp.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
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
import com.example.quizapp.data.model.CardMerge
import com.example.quizapp.data.model.StudyModule

/** Подтверждение и итог импорта в выбранный в библиотеке модуль. */
@Composable
fun ImportIntoDialogs(
    chosen: StudyModule,
    cardCount: Int,
    onImport: (StudyModule) -> CardMerge?,
    onCancel: () -> Unit,
    onDone: () -> Unit
) {
    val s = LocalStrings.current
    var result by remember { mutableStateOf<CardMerge?>(null) }
    val done = result
    if (done == null) {
        AlertDialog(
            onDismissRequest = onCancel,
            title = { Text(chosen.title) },
            text = { Text("${s.importCards}: $cardCount") },
            confirmButton = {
                TextButton(
                    onClick = { result = onImport(chosen) },
                    modifier = Modifier.testTag("import_target_confirm")
                ) { Text(s.importAction) }
            },
            dismissButton = { TextButton(onClick = onCancel) { Text(s.cancelLabel) } }
        )
    } else {
        AlertDialog(
            onDismissRequest = onDone,
            title = { Text(chosen.title) },
            text = {
                Column {
                    Text("${s.importAdded}: ${done.added}")
                    Text("${s.importDuplicates}: ${done.duplicates}")
                    if (done.photosAttached > 0) Text("${s.importPhotos}: ${done.photosAttached}")
                }
            },
            confirmButton = { TextButton(onClick = onDone) { Text("OK") } }
        )
    }
}
