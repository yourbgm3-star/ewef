package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.EmeLogoMark
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.EmeThemeTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/**
 * 3-second exclusive monochrome motion splash screen for E.me.
 * Adapts to Light/Dark theme while keeping only 2 text elements (3 words total).
 */
@Composable
fun SplashScreen(
    onFinished: () -> Unit
) {
    val c = EmeThemeTokens.colors
    val ink = c.textPrimary
    val bg = if (c.isDark) Color(0xFF000000) else Color(0xFFF3F5FA)

    val topBar = androidx.compose.runtime.remember { Animatable(0f) }
    val midBar = androidx.compose.runtime.remember { Animatable(0f) }
    val dotScale = androidx.compose.runtime.remember { Animatable(0f) }
    val bottomBar = androidx.compose.runtime.remember { Animatable(0f) }

    val progressSweep = androidx.compose.runtime.remember { Animatable(0f) }
    val rippleOne = androidx.compose.runtime.remember { Animatable(0f) }
    val rippleTwo = androidx.compose.runtime.remember { Animatable(0f) }
    val orbitAngle = androidx.compose.runtime.remember { Animatable(0f) }
    val titleAlpha = androidx.compose.runtime.remember { Animatable(0f) }
    val titleOffsetY = androidx.compose.runtime.remember { Animatable(24f) }
    val taglineAlpha = androidx.compose.runtime.remember { Animatable(0f) }
    val exitScale = androidx.compose.runtime.remember { Animatable(1f) }
    val exitAlpha = androidx.compose.runtime.remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        val snappyEase = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

        launch {
            delay(180)
            topBar.animateTo(1f, tween(520, easing = snappyEase))
        }
        launch {
            delay(320)
            midBar.animateTo(1f, tween(480, easing = snappyEase))
        }
        launch {
            delay(460)
            bottomBar.animateTo(1f, tween(520, easing = snappyEase))
        }
        launch {
            delay(620)
            dotScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }

        launch {
            progressSweep.animateTo(360f, tween(2550, easing = FastOutSlowInEasing))
        }
        launch {
            orbitAngle.animateTo(540f, tween(3000, easing = LinearEasing))
        }

        launch {
            delay(500)
            rippleOne.animateTo(1f, tween(1300, easing = FastOutSlowInEasing))
        }
        launch {
            delay(1200)
            rippleTwo.animateTo(1f, tween(1400, easing = FastOutSlowInEasing))
        }

        launch {
            delay(760)
            titleAlpha.animateTo(1f, tween(500, easing = FastOutSlowInEasing))
        }
        launch {
            delay(760)
            titleOffsetY.animateTo(0f, tween(550, easing = snappyEase))
        }
        launch {
            delay(1080)
            taglineAlpha.animateTo(1f, tween(550, easing = FastOutSlowInEasing))
        }

        delay(2620)
        launch { exitScale.animateTo(1.06f, tween(380, easing = FastOutSlowInEasing)) }
        exitAlpha.animateTo(0f, tween(380, easing = FastOutSlowInEasing))
        onFinished()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .graphicsLayer {
                alpha = exitAlpha.value
                scaleX = exitScale.value
                scaleY = exitScale.value
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f - 24.dp.toPx())
            val maxDim = size.minDimension

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ink.copy(alpha = if (c.isDark) 0.08f else 0.06f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxDim * 0.52f
                ),
                radius = maxDim * 0.52f,
                center = center
            )

            val dialRadius = 112.dp.toPx()
            drawCircle(
                color = ink.copy(alpha = 0.08f),
                radius = dialRadius,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            for (i in 0 until 24) {
                val angleRad = Math.toRadians((i * 15.0) - 90.0)
                val isMajor = i % 6 == 0
                val innerR = dialRadius + if (isMajor) 10.dp.toPx() else 12.dp.toPx()
                val outerR = dialRadius + if (isMajor) 20.dp.toPx() else 16.dp.toPx()
                drawLine(
                    color = ink.copy(alpha = if (isMajor) 0.38f else 0.14f),
                    start = Offset(
                        center.x + (cos(angleRad) * innerR).toFloat(),
                        center.y + (sin(angleRad) * innerR).toFloat()
                    ),
                    end = Offset(
                        center.x + (cos(angleRad) * outerR).toFloat(),
                        center.y + (sin(angleRad) * outerR).toFloat()
                    ),
                    strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            drawArc(
                color = ink.copy(alpha = 0.9f),
                startAngle = -90f,
                sweepAngle = progressSweep.value,
                useCenter = false,
                topLeft = Offset(center.x - dialRadius, center.y - dialRadius),
                size = Size(dialRadius * 2f, dialRadius * 2f),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )

            val orbitRadius = dialRadius + 28.dp.toPx()
            val orbitRad = Math.toRadians(orbitAngle.value - 90.0)
            val orbitPos = Offset(
                center.x + (cos(orbitRad) * orbitRadius).toFloat(),
                center.y + (sin(orbitRad) * orbitRadius).toFloat()
            )
            drawCircle(
                color = ink.copy(alpha = 0.10f),
                radius = orbitRadius,
                center = center,
                style = Stroke(width = 0.6.dp.toPx())
            )
            drawCircle(
                color = ink,
                radius = 3.5.dp.toPx(),
                center = orbitPos
            )

            if (rippleOne.value > 0f && rippleOne.value < 1f) {
                val r = dialRadius * (0.9f + rippleOne.value * 0.9f)
                drawCircle(
                    color = ink.copy(alpha = (1f - rippleOne.value) * 0.25f),
                    radius = r,
                    center = center,
                    style = Stroke(width = 1.2.dp.toPx())
                )
            }
            if (rippleTwo.value > 0f && rippleTwo.value < 1f) {
                val r = dialRadius * (0.9f + rippleTwo.value * 0.95f)
                drawCircle(
                    color = ink.copy(alpha = (1f - rippleTwo.value) * 0.20f),
                    radius = r,
                    center = center,
                    style = Stroke(width = 1.dp.toPx())
                )
            }
        }

        // Logo dead center inside the circular dial frame
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = (-24).dp)
                .size(116.dp),
            contentAlignment = Alignment.Center
        ) {
            EmeLogoMark(
                modifier = Modifier.size(80.dp),
                color = ink,
                topBarProgress = topBar.value,
                midBarProgress = midBar.value,
                dotProgress = dotScale.value,
                bottomBarProgress = bottomBar.value
            )
        }

        // App name & English tagline strictly outside and below the circular frame
        val textTop = (maxHeight / 2f) - 24.dp + 140.dp + 24.dp
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = textTop)
        ) {
            Text(
                text = stringResource(R.string.app_name),
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 36.sp,
                letterSpacing = (-1.2).sp,
                color = ink,
                modifier = Modifier.graphicsLayer {
                    alpha = titleAlpha.value
                    translationY = titleOffsetY.value
                }
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = stringResource(R.string.splash_tagline),
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                letterSpacing = 1.8.sp,
                color = c.textSecondary,
                modifier = Modifier.graphicsLayer {
                    alpha = taglineAlpha.value
                }
            )
        }
    }
}
