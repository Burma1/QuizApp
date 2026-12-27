package com.example.quizapp.ui.screens

import com.example.quizapp.data.locale.L
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.quizapp.data.locale.QuizStrings
import com.example.quizapp.data.model.AgentApproval
import com.example.quizapp.data.model.AgentStep
import com.example.quizapp.data.model.AgentStepStatus
import com.example.quizapp.data.model.AppLanguage
import com.example.quizapp.data.model.ChatMessage

private val AgentAccent: Color
    @Composable get() = MaterialTheme.colorScheme.primary
private val AgentGreen = Color(0xFF16A34A)

/** Сообщение ассистента: лента действий агента, подтверждение, текст ответа, быстрые действия. */
@Composable
internal fun AssistantMessageBubble(
    msg: ChatMessage,
    language: AppLanguage,
    showMakeCardsButton: Boolean,
    onOpenSettings: () -> Unit,
    onResolveApproval: (String, Boolean) -> Unit,
    onUndo: (String) -> Unit,
    onOpenModule: (String) -> Unit,
    onQuickPrompt: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            shape = CircleShape,
            color = AgentAccent,
            modifier = Modifier
                .size(32.dp)
                .padding(top = 4.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Card(
            modifier = Modifier.fillMaxWidth(0.92f),
            shape = RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (msg.steps.isNotEmpty()) {
                    AgentStepsPanel(steps = msg.steps, isRunning = msg.isGenerating, messageId = msg.id)
                }

                val approval = msg.approval
                if (approval != null) {
                    ApprovalCard(approval = approval, onResolve = onResolveApproval)
                }

                if (msg.isGenerating) {
                    // Стриминг: ответ показывается по мере генерации, спиннер остаётся под текстом.
                    val isStreaming = msg.text.isNotBlank()
                    if (isStreaming) {
                        MarkdownMessageContent(
                            markdown = msg.text,
                            textColor = MaterialTheme.colorScheme.onSurface,
                            codeBackgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                            codeTextColor = MaterialTheme.colorScheme.primary,
                            accentColor = AgentAccent
                        )
                    }
                    if (approval == null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = AgentAccent,
                                strokeWidth = 2.dp
                            )
                            if (!isStreaming) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        msg.retryAttempt >= 2 -> QuizStrings.tutorThinkingAttempt(language, msg.retryAttempt)
                                        msg.steps.isEmpty() -> QuizStrings.tutorThinking(language)
                                        else -> QuizStrings.tutorWorking(language)
                                    },
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else if (msg.text.startsWith("⚠️")) {
                    ErrorBlock(text = msg.text, onOpenSettings = onOpenSettings)
                } else if (msg.text.isNotBlank()) {
                    MarkdownMessageContent(
                        markdown = msg.text,
                        textColor = MaterialTheme.colorScheme.onSurface,
                        codeBackgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                        codeTextColor = MaterialTheme.colorScheme.primary,
                        accentColor = AgentAccent
                    )
                }

                if (!msg.isGenerating && !msg.isUndone && msg.touchedModules.isNotEmpty()) {
                    TouchedModulesBlock(msg = msg, onOpenModule = onOpenModule)
                }

                if (!msg.isGenerating && msg.canUndo) {
                    OutlinedButton(
                        onClick = { onUndo(msg.id) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                        modifier = Modifier.testTag("agent_undo_${msg.id}")
                    ) {
                        Text(
                            text = L("↩ Отменить изменения агента", "↩ Undo agent changes", "↩ Deshacer cambios del agente"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                if (msg.isUndone) {
                    Text(
                        text = L("↩ Изменения агента отменены", "↩ Agent changes undone", "↩ Cambios deshechos"),
                        fontSize = 12.sp,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (showMakeCardsButton) {
                    OutlinedButton(
                        onClick = { onQuickPrompt(L("Создай модуль с карточками по ключевым понятиям из твоего предыдущего ответа", "Create a card module on the key ideas of your previous answer", "Crea un módulo con las ideas clave de tu respuesta")) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        border = BorderStroke(1.dp, AgentAccent.copy(alpha = 0.4f)),
                        modifier = Modifier.testTag("make_cards_from_reply_${msg.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Style,
                            contentDescription = null,
                            tint = AgentAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = L("Сделать карточки по этому ответу", "Make cards from this answer", "Hacer tarjetas de esta respuesta"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AgentAccent
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentStepsPanel(steps: List<AgentStep>, isRunning: Boolean, messageId: String) {
    // Пока агент работает — лента раскрыта; после ответа сворачивается в одну строку.
    var userToggled by remember(messageId) { mutableStateOf<Boolean?>(null) }
    val expanded = userToggled ?: isRunning
    val actionCount = steps.count { it.tool != "note" }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { userToggled = !expanded }
                    .testTag("agent_steps_toggle_$messageId"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isRunning) L("Работа агента · шагов: $actionCount", "Agent work · steps: $actionCount", "Trabajo del agente · pasos: $actionCount") else L("Действия агента · $actionCount", "Agent actions · $actionCount", "Acciones del agente · $actionCount"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (expanded) {
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    steps.forEach { step ->
                        if (step.tool == "note") {
                            Text(
                                text = step.title,
                                fontSize = 12.sp,
                                fontStyle = FontStyle.Italic,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            StepRow(step)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepRow(step: AgentStep) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .padding(top = 1.dp),
            contentAlignment = Alignment.Center
        ) {
            when (step.status) {
                AgentStepStatus.RUNNING -> CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    color = AgentAccent,
                    strokeWidth = 2.dp
                )
                AgentStepStatus.DONE -> Icon(Icons.Default.Check, null, tint = AgentGreen, modifier = Modifier.size(15.dp))
                AgentStepStatus.ERROR -> Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(15.dp))
                AgentStepStatus.DENIED -> Icon(Icons.Default.Close, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(15.dp))
                AgentStepStatus.AWAITING_APPROVAL -> Icon(Icons.Default.Warning, null, tint = Color(0xFFD97706), modifier = Modifier.size(15.dp))
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = step.title,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!step.detail.isNullOrBlank()) {
                Text(
                    text = step.detail,
                    fontSize = 11.sp,
                    color = if (step.status == AgentStepStatus.ERROR || step.status == AgentStepStatus.DENIED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ApprovalCard(approval: AgentApproval, onResolve: (String, Boolean) -> Unit) {
    val warn = Color(0xFFD97706)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = warn.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, warn.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("agent_approval_card")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, null, tint = warn, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = approval.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            approval.details.take(8).forEach { line ->
                Text(
                    text = "• $line",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (approval.details.size > 8) {
                Text(
                    text = L("… и ещё ${approval.details.size - 8}", "… and ${approval.details.size - 8} more", "… y ${approval.details.size - 8} más"),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = L("Удалённое можно будет вернуть кнопкой «Отменить» после ответа агента.", "Deleted items can be restored with «Undo» after the reply.", "Podrás recuperarlo con «Deshacer» tras la respuesta."),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onResolve(approval.id, true) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("agent_approval_confirm")
                ) {
                    Text(L("Подтвердить", "Confirm", "Confirmar"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                OutlinedButton(
                    onClick = { onResolve(approval.id, false) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("agent_approval_reject")
                ) {
                    Text(L("Отклонить", "Reject", "Rechazar"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun TouchedModulesBlock(msg: ChatMessage, onOpenModule: (String) -> Unit) {
    val shown = msg.touchedModules.take(5)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        shown.forEach { tm ->
            Surface(
                onClick = { onOpenModule(tm.id) },
                shape = RoundedCornerShape(10.dp),
                color = AgentGreen.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, AgentGreen.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_touched_module_${tm.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Style, null, tint = AgentGreen, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = L("Открыть «${tm.title}»", "Open «${tm.title}»", "Abrir «${tm.title}»"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (msg.touchedModules.size > shown.size) {
            Text(
                text = L("… и ещё модулей: ${msg.touchedModules.size - shown.size}", "… more modules: ${msg.touchedModules.size - shown.size}", "… más módulos: ${msg.touchedModules.size - shown.size}"),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ErrorBlock(text: String, onOpenSettings: () -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = L("Ошибка", "Error", "Error"),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.error
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        MarkdownMessageContent(
            markdown = text,
            textColor = MaterialTheme.colorScheme.onSurface,
            codeBackgroundColor = MaterialTheme.colorScheme.surfaceVariant,
            codeTextColor = MaterialTheme.colorScheme.primary,
            accentColor = MaterialTheme.colorScheme.error
        )
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = onOpenSettings,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("chat_fix_settings_button")
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = Color.White
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(L("Открыть Настройки ИИ", "Open AI settings", "Abrir ajustes de IA"), fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
        }
    }
}
