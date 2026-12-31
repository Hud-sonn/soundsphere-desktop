package com.soundsphere.desktop.blend

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke

/** The Blend mark of the phone app: two overlapping circles with a sound wave, drawn on a 64 x 64 grid. */
@Composable
fun BlendMark(modifier: Modifier = Modifier) {
    val left = MaterialTheme.colorScheme.tertiary
    val right = MaterialTheme.colorScheme.primary
    val accent = MaterialTheme.colorScheme.onSurface
    Canvas(modifier) {
        val unit = size.minDimension / 64f

        fun at(
            x: Float,
            y: Float,
        ) = Offset(x * unit, y * unit)

        fun Path.curve(vararg points: Float) =
            cubicTo(points[0] * unit, points[1] * unit, points[2] * unit, points[3] * unit, points[4] * unit, points[5] * unit)

        for ((color, center) in listOf(left to at(26f, 32f), right to at(38f, 32f))) {
            drawCircle(color, 18f * unit, center, alpha = 0.2f)
            drawCircle(color, 18f * unit, center, style = Stroke(2.5f * unit))
        }
        val wave =
            Path().apply {
                moveTo(22f * unit, 32f * unit)
                curve(22f, 28f, 26f, 28f, 28f, 32f)
                curve(30f, 36f, 34f, 36f, 36f, 32f)
                curve(38f, 28f, 42f, 28f, 42f, 32f)
            }
        drawPath(wave, accent, style = Stroke(2.5f * unit, cap = StrokeCap.Round))
    }
}
