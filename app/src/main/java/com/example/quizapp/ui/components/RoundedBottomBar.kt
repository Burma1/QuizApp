package com.example.quizapp.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Вкладка, на которой бар был в прошлый раз: оттуда выделение переезжает на новую. */
private var lastTab = 0

/** Плавающая закруглённая панель: выбранная вкладка отмечена «таблеткой», которая переезжает между вкладками. */
@Composable
fun RoundedBottomBar(
    selected: Int,
    homeLabel: String,
    libraryLabel: String,
    onHome: () -> Unit,
    onLibrary: () -> Unit,
    homeTag: String,
    libraryTag: String
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(32.dp)
    val pill = RoundedCornerShape(26.dp)
    val position = remember { Animatable(lastTab.toFloat()) }
    LaunchedEffect(selected) {
        lastTab = selected
        position.animateTo(selected.toFloat(), tween(160))
    }

    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 40.dp, vertical = 10.dp)
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .shadow(8.dp, shape)
                .background(colors.surfaceContainer, shape)
                // На чёрном AMOLED-фоне тень не видна, край обозначает тонкая рамка
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), shape)
                .padding(6.dp)
        ) {
            val tabWidth = maxWidth / 2
            Box(
                Modifier
                    .offset(x = tabWidth * position.value)
                    .width(tabWidth)
                    .fillMaxHeight()
                    .background(colors.secondaryContainer, pill)
            )
            Row(Modifier.fillMaxWidth().fillMaxHeight()) {
                listOf(homeLabel, libraryLabel).forEachIndexed { index, label ->
                    val active = index == selected
                    val tint = if (active) colors.onSecondaryContainer else colors.onSurfaceVariant
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(pill)
                            .selectable(selected = active, role = Role.Tab) {
                                if (!active) if (index == 0) onHome() else onLibrary()
                            }
                            .padding(horizontal = 8.dp)
                            .testTag(if (index == 0) homeTag else libraryTag)
                    ) {
                        Icon(
                            imageVector = when {
                                index == 0 -> if (active) Icons.Filled.Home else Icons.Outlined.Home
                                else -> if (active) Icons.Filled.Folder else Icons.Outlined.Folder
                            },
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            label,
                            color = tint,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
