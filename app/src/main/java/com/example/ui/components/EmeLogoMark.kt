package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.EmeThemeTokens

/**
 * Animated monochrome geometric emblem matching E.me's exclusive logo:
 * Three crisp capsule bars forming an architectural "E" with the middle bar
 * breaking into a floating dot (".").
 */
@Composable
fun EmeLogoMark(
    modifier: Modifier = Modifier,
    color: Color = EmeThemeTokens.colors.textPrimary,
    topBarProgress: Float = 1f,
    midBarProgress: Float = 1f,
    dotProgress: Float = 1f,
    bottomBarProgress: Float = 1f
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val barHeight = h * 0.235f
        val radius = CornerRadius(barHeight / 2f, barHeight / 2f)
        val gap = (h - barHeight * 3f) / 2f

        val topW = (w * topBarProgress.coerceIn(0f, 1f)).coerceAtLeast(if (topBarProgress > 0.02f) barHeight else 0f)
        if (topW > 0f) {
            drawRoundRect(
                color = color,
                topLeft = Offset(0f, 0f),
                size = Size(topW, barHeight),
                cornerRadius = radius
            )
        }

        val midMaxW = w * 0.65f
        val midY = barHeight + gap
        val midW = (midMaxW * midBarProgress.coerceIn(0f, 1f)).coerceAtLeast(if (midBarProgress > 0.02f) barHeight else 0f)
        if (midW > 0f) {
            drawRoundRect(
                color = color,
                topLeft = Offset(0f, midY),
                size = Size(midW, barHeight),
                cornerRadius = radius
            )
        }

        if (dotProgress > 0.01f) {
            val dotRadius = (barHeight / 2f) * dotProgress.coerceIn(0f, 1.25f)
            val dotCenter = Offset(w - barHeight / 2f, midY + barHeight / 2f)
            drawCircle(
                color = color,
                radius = dotRadius,
                center = dotCenter
            )
        }

        val botY = (barHeight + gap) * 2f
        val botW = (w * bottomBarProgress.coerceIn(0f, 1f)).coerceAtLeast(if (bottomBarProgress > 0.02f) barHeight else 0f)
        if (botW > 0f) {
            drawRoundRect(
                color = color,
                topLeft = Offset(0f, botY),
                size = Size(botW, barHeight),
                cornerRadius = radius
            )
        }
    }
}
