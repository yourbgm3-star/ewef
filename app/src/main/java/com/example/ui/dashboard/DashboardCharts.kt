package com.example.ui.dashboard

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.EmeThemeTokens

internal object DashboardColors {
    val Focus = Color(0xFF3B82F6)
    val Library = Color(0xFF10B981)
    val Lecture = Color(0xFF8B5CF6)
    val Notes = Color(0xFFF59E0B)
    val Schedule = Color(0xFFEC4899)

    fun forModule(module: DashboardModule): Color = when (module) {
        DashboardModule.FOCUS -> Focus
        DashboardModule.LIBRARY -> Library
        DashboardModule.LECTURE -> Lecture
        DashboardModule.NOTES -> Notes
        DashboardModule.SCHEDULE -> Schedule
    }
}

@Composable
internal fun StackedActivityBarChart(
    buckets: List<DashboardActivityBucket>,
    modifier: Modifier = Modifier
) {
    val c = EmeThemeTokens.colors
    var selectedIdx by remember(buckets) { mutableIntStateOf(-1) }
    val animProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "bar_anim"
    )
    val maxTotal = remember(buckets) {
        buckets.maxOfOrNull { it.total }?.takeIf { it > 0f } ?: 1f
    }
    val hasData = remember(buckets) { buckets.any { it.total > 0f } }

    Column(modifier = modifier.fillMaxWidth()) {
        if (selectedIdx in buckets.indices) {
            val b = buckets[selectedIdx]
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (c.isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFF1F5F9),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = b.label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = c.textPrimary
                    )
                    Text(
                        text = buildString {
                            val parts = mutableListOf<String>()
                            if (b.focusMinutes > 0f) parts.add("Focus ${b.focusMinutes.toInt()}d")
                            if (b.lectureMinutes > 0f) parts.add("Ma'ruza ${b.lectureMinutes.toInt()}d")
                            if (b.notesUnits > 0f) parts.add("Eslatma ${(b.notesUnits / 10f).toInt()}")
                            if (b.libraryUnits > 0f) parts.add("Kutubxona ${(b.libraryUnits / 8f).toInt()}")
                            if (b.scheduleUnits > 0f) parts.add("Jadval")
                            append(if (parts.isEmpty()) "Faollik yo'q" else parts.joinToString(" · "))
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(168.dp)) {
                val barCount = buckets.size.coerceAtLeast(1)
                val slotW = size.width / barCount
                val barW = (slotW * 0.50f).coerceIn(14f, 44f)
                val maxH = size.height - 12f
                val gridColor = if (c.isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFE2E8F0)

                // Subtle horizontal gridlines
                for (step in 1..3) {
                    val y = size.height - (maxH * step / 3f)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f
                    )
                }

                buckets.forEachIndexed { idx, bucket ->
                    val centerX = slotW * idx + slotW / 2f
                    val left = centerX - barW / 2f
                    val isSelected = idx == selectedIdx
                    val baseAlpha = if (selectedIdx == -1 || isSelected) 1f else 0.42f

                    if (bucket.total <= 0f) {
                        drawRoundRect(
                            color = gridColor,
                            topLeft = Offset(left, size.height - 8f),
                            size = Size(barW, 8f),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    } else {
                        val segments = listOf(
                            DashboardColors.Focus to bucket.focusMinutes,
                            DashboardColors.Library to bucket.libraryUnits,
                            DashboardColors.Lecture to bucket.lectureMinutes,
                            DashboardColors.Notes to bucket.notesUnits,
                            DashboardColors.Schedule to bucket.scheduleUnits
                        ).filter { it.second > 0f }

                        var currentBottom = size.height
                        segments.forEachIndexed { segIdx, (color, value) ->
                            val rawH = (value / maxTotal) * maxH * animProgress
                            val segH = rawH.coerceAtLeast(4f)
                            val top = (currentBottom - segH).coerceAtLeast(0f)
                            val radius = if (segIdx == segments.lastIndex || segIdx == 0) 8f else 2f
                            drawRoundRect(
                                color = color.copy(alpha = baseAlpha),
                                topLeft = Offset(left, top + 1.5f),
                                size = Size(barW, (currentBottom - top - 1.5f).coerceAtLeast(2f)),
                                cornerRadius = CornerRadius(radius, radius)
                            )
                            currentBottom = top
                        }
                    }
                }
            }

            if (!hasData) {
                Text(
                    text = "Hali ma'lumot yo'q",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textTertiary
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            buckets.forEachIndexed { idx, bucket ->
                val active = idx == selectedIdx
                Text(
                    text = bucket.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 11.sp
                    ),
                    color = if (active) c.textPrimary else c.textTertiary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            selectedIdx = if (selectedIdx == idx) -1 else idx
                        }
                        .padding(vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
internal fun ModuleDonutChart(
    shares: List<ModuleShare>,
    centerValue: String,
    centerLabel: String,
    modifier: Modifier = Modifier
) {
    val c = EmeThemeTokens.colors
    val nonZero = remember(shares) { shares.filter { it.value > 0f } }
    val totalVal = remember(nonZero) { nonZero.sumOf { it.value.toDouble() }.toFloat() }
    val animProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "donut_anim"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(152.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(144.dp)) {
                val strokeWidth = 22.dp.toPx()
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                val trackColor = if (c.isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFE2E8F0)

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )

                if (totalVal > 0f) {
                    var startAngle = -90f
                    nonZero.forEach { share ->
                        val rawSweep = (share.value / totalVal) * 360f * animProgress
                        val sweep = (rawSweep - if (nonZero.size > 1) 4f else 0f).coerceAtLeast(2f)
                        drawArc(
                            color = DashboardColors.forModule(share.module),
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                        startAngle += rawSweep
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = centerValue,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp
                    ),
                    color = c.textPrimary
                )
                Text(
                    text = centerLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = c.textTertiary
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            shares.forEach { share ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(DashboardColors.forModule(share.module))
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = share.module.label,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                            color = c.textSecondary
                        )
                    }
                    Text(
                        text = "${share.percentage}%",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        ),
                        color = c.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
internal fun FocusMiniSparkline(
    values: List<Float>,
    color: Color,
    modifier: Modifier = Modifier
) {
    val maxVal = remember(values) { values.maxOrNull()?.takeIf { it > 0f } ?: 1f }
    val anim by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "sparkline_anim"
    )

    Canvas(modifier = modifier.fillMaxWidth().height(42.dp)) {
        if (values.size < 2) {
            drawLine(
                color = color.copy(alpha = 0.25f),
                start = Offset(0f, size.height * 0.72f),
                end = Offset(size.width, size.height * 0.72f),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )
            return@Canvas
        }
        val stepX = size.width / (values.size - 1)
        val linePath = Path()
        val fillPath = Path()
        values.forEachIndexed { idx, v ->
            val x = stepX * idx
            val norm = (v / maxVal).coerceIn(0f, 1f) * anim
            val y = size.height - (norm * (size.height - 8f)) - 4f
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                val prevX = stepX * (idx - 1)
                val prevNorm = (values[idx - 1] / maxVal).coerceIn(0f, 1f) * anim
                val prevY = size.height - (prevNorm * (size.height - 8f)) - 4f
                val ctrlX = (prevX + x) / 2f
                linePath.cubicTo(ctrlX, prevY, ctrlX, y, x, y)
                fillPath.cubicTo(ctrlX, prevY, ctrlX, y, x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0.0f))
            )
        )
        drawPath(
            path = linePath,
            color = color,
            style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
internal fun BentoProgressRing(
    progress: Float,
    color: Color,
    label: String,
    size: Dp = 56.dp,
    modifier: Modifier = Modifier
) {
    val c = EmeThemeTokens.colors
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "ring_anim"
    )
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = 6.dp.toPx()
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            val topLeft = Offset(stroke / 2f, stroke / 2f)
            drawArc(
                color = if (c.isDark) Color.White.copy(alpha = 0.10f) else color.copy(alpha = 0.16f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (animatedProgress > 0f) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = animatedProgress * 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp
            ),
            color = c.textPrimary
        )
    }
}
