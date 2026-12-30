package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.DailyFocusBar
import com.example.data.FocusPhase
import com.example.data.ReminderEntity
import com.example.ui.theme.BodyFontFamily
import com.example.ui.theme.EmeThemeTokens
import com.example.util.UzbekDateUtils
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * Optical liquid glass Pomodoro dial with radial tick marks, glowing sweep progress arc,
 * luminous head dot, phase badge, digital countdown, and 4-round cycle indicators.
 */
@Composable
fun PomodoroGlassDial(
    phase: FocusPhase,
    remainingSeconds: Int,
    progress: Float,
    isRunning: Boolean,
    completedCycleDots: Int,
    modifier: Modifier = Modifier
) {
    val c = EmeThemeTokens.colors
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "focus_sweep"
    )
    val accentColor by animateColorAsState(
        targetValue = when (phase) {
            FocusPhase.FOCUS -> c.primary
            FocusPhase.SHORT_BREAK -> c.success
            FocusPhase.LONG_BREAK -> c.amber
        },
        label = "focus_accent"
    )
    val accentBright by animateColorAsState(
        targetValue = when (phase) {
            FocusPhase.FOCUS -> c.primaryBright
            FocusPhase.SHORT_BREAK -> c.success
            FocusPhase.LONG_BREAK -> c.amber
        },
        label = "focus_accent_bright"
    )

    val breathing = rememberInfiniteTransition(label = "focus_breath")
    val pulse by breathing.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath_pulse"
    )

    val minutes = remainingSeconds / 60
    val seconds = remainingSeconds % 60
    val timeText = "%02d:%02d".format(Locale.US, minutes, seconds)

    Box(
        modifier = modifier.size(276.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val dialRadius = size.minDimension * 0.42f

            // Subtle breathing ambient glow while timer is running
            val glowAlpha = if (isRunning) (0.14f + pulse * 0.12f) else 0.08f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentColor.copy(alpha = glowAlpha), Color.Transparent),
                    center = center,
                    radius = size.minDimension * 0.52f
                ),
                center = center,
                radius = size.minDimension * 0.52f
            )

            // Frosted inner glass circle face
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        c.glassSurfaceHigh.copy(alpha = if (c.isDark) 0.72f else 0.85f),
                        c.glassSurface.copy(alpha = if (c.isDark) 0.55f else 0.65f)
                    ),
                    startY = center.y - dialRadius,
                    endY = center.y + dialRadius
                ),
                radius = dialRadius - 10.dp.toPx(),
                center = center
            )

            // Subtle outer rim ticks echoing the brand's dial motif
            for (i in 0 until 60) {
                val angleRad = Math.toRadians((i * 6.0) - 90.0)
                val isMajor = i % 5 == 0
                val innerR = dialRadius + if (isMajor) 8.dp.toPx() else 10.dp.toPx()
                val outerR = dialRadius + if (isMajor) 16.dp.toPx() else 13.dp.toPx()
                val passed = (i / 60f) <= animatedProgress
                drawLine(
                    color = if (passed) {
                        accentBright.copy(alpha = if (isMajor) 0.75f else 0.40f)
                    } else {
                        c.textTertiary.copy(alpha = if (isMajor) 0.35f else 0.14f)
                    },
                    start = Offset(
                        center.x + (cos(angleRad) * innerR).toFloat(),
                        center.y + (sin(angleRad) * innerR).toFloat()
                    ),
                    end = Offset(
                        center.x + (cos(angleRad) * outerR).toFloat(),
                        center.y + (sin(angleRad) * outerR).toFloat()
                    ),
                    strokeWidth = if (isMajor) 1.6.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Track ring
            drawCircle(
                color = c.hairline.copy(alpha = if (c.isDark) 0.75f else 0.90f),
                radius = dialRadius,
                center = center,
                style = Stroke(width = 7.dp.toPx())
            )

            // Active progress sweep arc
            if (animatedProgress > 0.002f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colorStops = arrayOf(
                            0f to accentColor,
                            0.5f to accentBright,
                            1f to accentColor
                        ),
                        center = center
                    ),
                    startAngle = -90f,
                    sweepAngle = animatedProgress * 360f,
                    useCenter = false,
                    topLeft = Offset(center.x - dialRadius, center.y - dialRadius),
                    size = Size(dialRadius * 2f, dialRadius * 2f),
                    style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                )

                // Luminous progress head dot
                val headRad = Math.toRadians((animatedProgress * 360.0) - 90.0)
                val headPos = Offset(
                    center.x + (cos(headRad) * dialRadius).toFloat(),
                    center.y + (sin(headRad) * dialRadius).toFloat()
                )
                drawCircle(
                    color = accentBright.copy(alpha = 0.35f),
                    radius = 10.dp.toPx(),
                    center = headPos
                )
                drawCircle(
                    color = Color.White,
                    radius = 4.5.dp.toPx(),
                    center = headPos
                )
            }

            // Inner specular hairline ring
            drawCircle(
                brush = Brush.verticalGradient(listOf(c.glassRimTop, c.glassRimBottom)),
                radius = dialRadius - 10.dp.toPx(),
                center = center,
                style = Stroke(width = 0.9.dp.toPx())
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = CircleShape,
                color = accentColor.copy(alpha = if (c.isDark) 0.22f else 0.14f)
            ) {
                Text(
                    text = phase.label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    ),
                    color = accentBright,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = timeText,
                fontSize = 56.sp,
                lineHeight = 60.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.8).sp,
                color = c.textPrimary,
                modifier = Modifier.testTag("focus_timer_text")
            )

            Spacer(Modifier.height(12.dp))

            // 4-round Pomodoro cycle dots
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(4) { idx ->
                    val filled = idx < completedCycleDots
                    Box(
                        modifier = Modifier
                            .size(if (filled) 9.dp else 8.dp)
                            .clip(CircleShape)
                            .background(
                                if (filled) accentBright else c.textTertiary.copy(alpha = 0.35f)
                            )
                    )
                }
            }
        }
    }
}

/**
 * 7-day rounded glass bar chart (Monday..Sunday in Uzbek) with interactive day selection.
 */
@Composable
fun WeeklyFocusBarChart(
    bars: List<DailyFocusBar>,
    modifier: Modifier = Modifier
) {
    val c = EmeThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    val maxMinutes = remember(bars) {
        (bars.maxOfOrNull { it.minutes } ?: 0).coerceAtLeast(30)
    }
    var selectedIdx by remember(bars) {
        mutableIntStateOf(bars.indexOfFirst { it.isToday }.coerceAtLeast(0))
    }

    val activeBar = bars.getOrNull(selectedIdx)

    Column(modifier = modifier.fillMaxWidth()) {
        if (activeBar != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (activeBar.isToday) "Bugun (${activeBar.dayShortLabel})" else activeBar.dayShortLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary
                )
                Text(
                    text = "${activeBar.minutes} daq",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = c.primaryBright
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            bars.forEachIndexed { idx, bar ->
                val isSelected = idx == selectedIdx
                val fraction = (bar.minutes.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f)
                val barFraction by animateFloatAsState(
                    targetValue = if (bar.minutes > 0) fraction.coerceAtLeast(0.08f) else 0.04f,
                    animationSpec = tween(420, easing = FastOutSlowInEasing),
                    label = "week_bar_$idx"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedIdx = idx
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Text(
                        text = if (bar.minutes > 0) "${bar.minutes}" else "",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = if (isSelected || bar.isToday) c.primaryBright else c.textTertiary,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(86.dp),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        // Subtle glass track behind each bar
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.glassSurfaceInner)
                        )
                        // Value bar
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height((86f * barFraction).dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    when {
                                        bar.minutes == 0 -> SolidColor(c.hairline.copy(alpha = 0.50f))
                                        isSelected || bar.isToday -> Brush.verticalGradient(
                                            listOf(c.primaryBright, c.primary)
                                        )
                                        else -> Brush.verticalGradient(
                                            listOf(
                                                c.primary.copy(alpha = 0.65f),
                                                c.primary.copy(alpha = 0.35f)
                                            )
                                        )
                                    }
                                )
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = bar.dayShortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (bar.isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 12.sp
                        ),
                        color = if (bar.isToday || isSelected) c.textPrimary else c.textTertiary
                    )
                }
            }
        }
    }
}

/**
 * Frosted glass dialog for configuring custom Focus, Break, and Daily Goal durations.
 */
@Composable
fun CustomFocusDurationDialog(
    initialFocusMinutes: Int,
    initialBreakMinutes: Int,
    initialDailyGoalMinutes: Int,
    onDismiss: () -> Unit,
    onSave: (focusMin: Int, breakMin: Int, dailyGoalMin: Int) -> Unit
) {
    val c = EmeThemeTokens.colors
    var focusMin by remember { mutableIntStateOf(initialFocusMinutes) }
    var breakMin by remember { mutableIntStateOf(initialBreakMinutes) }
    var goalMin by remember { mutableIntStateOf(initialDailyGoalMinutes) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .shadow(24.dp, RoundedCornerShape(30.dp), ambientColor = c.glassBarShadow, spotColor = c.glassBarShadow)
                .clip(RoundedCornerShape(30.dp))
                .background(c.dialogContainer.copy(alpha = 0.96f))
                .border(
                    1.dp,
                    Brush.verticalGradient(listOf(c.glassRimTop, c.glassRimBottom)),
                    RoundedCornerShape(30.dp)
                )
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = stringResource(R.string.focus_custom_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = c.textPrimary
                )

                DurationStepperRow(
                    label = stringResource(R.string.focus_custom_focus_label),
                    value = focusMin,
                    step = 5,
                    minValue = 5,
                    maxValue = 180,
                    onValueChange = { focusMin = it }
                )
                DurationStepperRow(
                    label = stringResource(R.string.focus_custom_break_label),
                    value = breakMin,
                    step = 1,
                    minValue = 1,
                    maxValue = 60,
                    onValueChange = { breakMin = it }
                )
                DurationStepperRow(
                    label = stringResource(R.string.focus_custom_goal_label),
                    value = goalMin,
                    step = 15,
                    minValue = 15,
                    maxValue = 480,
                    onValueChange = { goalMin = it }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_cancel), color = c.textSecondary)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onSave(focusMin, breakMin, goalMin) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.primary,
                            contentColor = Color.White
                        )
                    ) {
                        Text(stringResource(R.string.action_save), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DurationStepperRow(
    label: String,
    value: Int,
    step: Int,
    minValue: Int,
    maxValue: Int,
    onValueChange: (Int) -> Unit
) {
    val c = EmeThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = c.textPrimary,
            modifier = Modifier.weight(1f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = c.glassSurfaceInner,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onValueChange((value - step).coerceAtLeast(minValue))
                },
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    EmeAnimatedIcon(
                        kind = EmeIconKind.MINUS,
                        contentDescription = "Kamaytirish",
                        tint = c.textPrimary,
                        size = 20.dp
                    )
                }
            }
            Text(
                text = "$value",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                ),
                color = c.primaryBright,
                modifier = Modifier.width(42.dp),
                maxLines = 1
            )
            Surface(
                shape = CircleShape,
                color = c.primaryContainer,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onValueChange((value + step).coerceAtMost(maxValue))
                },
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    EmeAnimatedIcon(
                        kind = EmeIconKind.ADD,
                        contentDescription = "Ko'paytirish",
                        tint = c.primaryBright,
                        size = 20.dp
                    )
                }
            }
        }
    }
}

/**
 * Frosted glass dialog for linking the current Focus session to a reminder or custom task name.
 */
@Composable
fun FocusTaskPickerDialog(
    reminders: List<ReminderEntity>,
    currentTitle: String,
    onDismiss: () -> Unit,
    onSelectReminder: (ReminderEntity) -> Unit,
    onSelectCustom: (String) -> Unit
) {
    val c = EmeThemeTokens.colors
    var customText by remember { mutableStateOf("") }
    val activeReminders = remember(reminders) {
        reminders.filter { !it.isCompleted }.sortedBy { it.triggerTimeMillis }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .shadow(24.dp, RoundedCornerShape(30.dp), ambientColor = c.glassBarShadow, spotColor = c.glassBarShadow)
                .clip(RoundedCornerShape(30.dp))
                .background(c.dialogContainer.copy(alpha = 0.96f))
                .border(
                    1.dp,
                    Brush.verticalGradient(listOf(c.glassRimTop, c.glassRimBottom)),
                    RoundedCornerShape(30.dp)
                )
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.focus_pick_task),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = c.textPrimary
                )

                // Custom task input bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.glassSurfaceInner)
                        .border(0.8.dp, c.hairline, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (customText.isEmpty()) {
                            Text(
                                text = stringResource(R.string.focus_custom_task_hint),
                                color = c.textTertiary,
                                fontSize = 15.sp
                            )
                        }
                        BasicTextField(
                            value = customText,
                            onValueChange = { customText = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = c.textPrimary,
                                fontSize = 15.sp,
                                fontFamily = BodyFontFamily
                            ),
                            cursorBrush = SolidColor(c.primaryBright),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = c.primary,
                        onClick = { onSelectCustom(customText) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            EmeAnimatedIcon(
                                kind = EmeIconKind.CHECK,
                                contentDescription = "Tanlash",
                                tint = Color.White,
                                size = 20.dp
                            )
                        }
                    }
                }

                // Free focus option
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (currentTitle == "Erkin diqqat") c.primaryContainer else c.glassSurfaceInner,
                    onClick = { onSelectCustom("Erkin diqqat") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EmeAnimatedIcon(
                            kind = EmeIconKind.SPA,
                            tint = c.primaryBright,
                            size = 20.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.focus_free_task),
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                            color = c.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (activeReminders.isNotEmpty()) {
                    HorizontalDivider(color = c.hairline, thickness = 0.8.dp)
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(activeReminders, key = { it.id }) { reminder ->
                            val selected = reminder.title == currentTitle
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) c.primaryContainer else c.glassSurfaceInner,
                                onClick = { onSelectReminder(reminder) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = reminder.title,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 15.sp
                                            ),
                                            color = c.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "${reminder.reminderType.label} · ${
                                                UzbekDateUtils.formatDateTimeSummary(reminder.triggerTimeMillis)
                                            }",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.textSecondary
                                        )
                                    }
                                    if (selected) {
                                        EmeAnimatedIcon(
                                            kind = EmeIconKind.CHECK,
                                            tint = c.primaryBright,
                                            size = 18.dp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_cancel), color = c.textSecondary)
                    }
                }
            }
        }
    }
}
