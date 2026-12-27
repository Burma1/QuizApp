package com.example.quizapp.ui.components

import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp

/** Логотип из res/drawable/ic_app_logo.xml, перекрашенный в цвета темы. */
@Composable
fun AppLogo(contentDescription: String, modifier: Modifier = Modifier) {
    val background = MaterialTheme.colorScheme.surface
    val accent = MaterialTheme.colorScheme.primary
    val image = ImageVector.Builder(
        defaultWidth = 72.dp,
        defaultHeight = 72.dp,
        viewportWidth = 72f,
        viewportHeight = 72f
    ).apply {
        addPath(addPathNodes("M0,0h72v72h-72z"), fill = SolidColor(background))
        group(translationX = -18f, translationY = -18f) {
            addPath(
                addPathNodes("M36,28 L70,24 C73.3,23.6 76.3,26 76.7,29.3 L81,65 C81.4,68.3 79,71.3 75.7,71.7 L41.7,75.7 C38.4,76.1 35.4,73.7 35,70.4 L30.7,34.7 C30.3,31.4 32.7,28.4 36,28 Z"),
                fill = SolidColor(accent),
                fillAlpha = 0.38f
            )
            addPath(
                addPathNodes("M34,33 L68,33 C71.3,33 74,35.7 74,39 L74,73 C74,76.3 71.3,79 68,79 L34,79 C30.7,79 28,76.3 28,73 L28,39 C28,35.7 30.7,33 34,33 Z"),
                fill = SolidColor(accent)
            )
            addPath(
                addPathNodes("M47.5,63.2 L39.3,55 L42.1,52.2 L47.5,57.6 L59.9,45.2 L62.7,48 L47.5,63.2 Z"),
                fill = SolidColor(background)
            )
        }
    }.build()
    Image(painter = rememberVectorPainter(image), contentDescription = contentDescription, modifier = modifier)
}
