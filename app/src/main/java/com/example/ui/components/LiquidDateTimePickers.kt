package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.EmeThemeTokens
import com.example.util.UzbekDateUtils
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

/**
 * Floating frosted optical glass calendar popover matching reference screenshot 165630.
 * Features Uzbek month names, clickable Month/Year wheel switcher, swipeable months,
 * and glowing circular active date selection in both Light and Dark themes.
 */
@Composable
fun LiquidGlassCalendarPopover(
    selectedMillis: Long,
    onDateSelected: (year: Int, monthZeroBased: Int, dayOfMonth: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = EmeThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    val initialCal = remember(selectedMillis) {
        Calendar.getInstance().apply { timeInMillis = selectedMillis }
    }
    val todayCal = remember { Calendar.getInstance() }

    var displayYear by remember(selectedMillis) { mutableIntStateOf(initialCal.get(Calendar.YEAR)) }
    var displayMonth by remember(selectedMillis) { mutableIntStateOf(initialCal.get(Calendar.MONTH)) }
    var slideDirection by remember { mutableIntStateOf(1) }
    var showMonthYearWheel by remember { mutableStateOf(false) }
    var accumulatedDrag by remember { mutableFloatStateOf(0f) }

    val selectedYear = initialCal.get(Calendar.YEAR)
    val selectedMonth = initialCal.get(Calendar.MONTH)
    val selectedDay = initialCal.get(Calendar.DAY_OF_MONTH)

    val popoverBgTop = if (c.isDark) Color(0xFA1E2028) else Color(0xFCFFFFFF)
    val popoverBgBottom = if (c.isDark) Color(0xFC121318) else Color(0xFCEEF2FA)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (c.isDark) 26.dp else 18.dp,
                shape = RoundedCornerShape(30.dp),
                ambientColor = c.glassBarShadow,
                spotColor = c.glassBarShadow
            )
            .clip(RoundedCornerShape(30.dp))
            .background(
                Brush.verticalGradient(colors = listOf(popoverBgTop, popoverBgBottom))
            )
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (c.isDark) 0.09f else 0.55f),
                        Color.Transparent
                    )
                )
            )
            .border(
                width = 1.1.dp,
                brush = Brush.verticalGradient(listOf(c.glassRimTop, c.glassRimBottom)),
                shape = RoundedCornerShape(30.dp)
            )
            .pointerInput(displayYear, displayMonth, showMonthYearWheel) {
                if (!showMonthYearWheel) {
                    detectHorizontalDragGestures(
                        onDragStart = { accumulatedDrag = 0f },
                        onHorizontalDrag = { _, drag -> accumulatedDrag += drag },
                        onDragEnd = {
                            when {
                                accumulatedDrag < -70f -> {
                                    slideDirection = 1
                                    val cal = Calendar.getInstance().apply {
                                        set(displayYear, displayMonth, 1)
                                        add(Calendar.MONTH, 1)
                                    }
                                    displayYear = cal.get(Calendar.YEAR)
                                    displayMonth = cal.get(Calendar.MONTH)
                                }
                                accumulatedDrag > 70f -> {
                                    slideDirection = -1
                                    val cal = Calendar.getInstance().apply {
                                        set(displayYear, displayMonth, 1)
                                        add(Calendar.MONTH, -1)
                                    }
                                    displayYear = cal.get(Calendar.YEAR)
                                    displayMonth = cal.get(Calendar.MONTH)
                                }
                            }
                            accumulatedDrag = 0f
                        }
                    )
                }
            }
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top bar: "Dekabr 2026 >" + "<  >"
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showMonthYearWheel = !showMonthYearWheel
                        }
                        .padding(horizontal = 6.dp, vertical = 8.dp)
                        .testTag("calendar_popover_month_toggle"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = UzbekDateUtils.formatMonthYear(displayYear, displayMonth),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        ),
                        color = if (showMonthYearWheel) c.primaryBright else c.textPrimary
                    )
                    Spacer(Modifier.width(4.dp))
                    EmeAnimatedIcon(
                        kind = EmeIconKind.CHEVRON_RIGHT,
                        contentDescription = "Oy va yilni tanlash",
                        tint = c.primaryBright,
                        size = 20.dp,
                        modifier = Modifier.rotate(if (showMonthYearWheel) 90f else 0f)
                    )
                }

                if (!showMonthYearWheel) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                slideDirection = -1
                                val cal = Calendar.getInstance().apply {
                                    set(displayYear, displayMonth, 1)
                                    add(Calendar.MONTH, -1)
                                }
                                displayYear = cal.get(Calendar.YEAR)
                                displayMonth = cal.get(Calendar.MONTH)
                            },
                            modifier = Modifier.testTag("calendar_popover_prev")
                        ) {
                            EmeAnimatedIcon(
                                kind = EmeIconKind.CHEVRON_LEFT,
                                contentDescription = "Oldingi oy",
                                tint = c.textPrimary.copy(alpha = 0.85f),
                                size = 22.dp
                            )
                        }
                        IconButton(
                            onClick = {
                                slideDirection = 1
                                val cal = Calendar.getInstance().apply {
                                    set(displayYear, displayMonth, 1)
                                    add(Calendar.MONTH, 1)
                                }
                                displayYear = cal.get(Calendar.YEAR)
                                displayMonth = cal.get(Calendar.MONTH)
                            },
                            modifier = Modifier.testTag("calendar_popover_next")
                        ) {
                            EmeAnimatedIcon(
                                kind = EmeIconKind.CHEVRON_RIGHT,
                                contentDescription = "Keyingi oy",
                                tint = c.textPrimary.copy(alpha = 0.85f),
                                size = 22.dp
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            AnimatedContent(
                targetState = showMonthYearWheel,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "calendar_or_month_wheel"
            ) { showingWheel ->
                if (showingWheel) {
                    val years = remember { (2024..2035).toList() }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        // Centered glass selection capsule
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(
                                    if (c.isDark) Color.White.copy(alpha = 0.12f)
                                    else Color(0xFF566CEB).copy(alpha = 0.12f)
                                )
                                .border(
                                    0.8.dp,
                                    Color.White.copy(alpha = if (c.isDark) 0.20f else 0.78f),
                                    RoundedCornerShape(22.dp)
                                )
                        )
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CylinderWheelColumn(
                                items = UzbekDateUtils.monthsFull,
                                initialIndex = displayMonth,
                                infinite = true,
                                modifier = Modifier.weight(1.4f),
                                textAlign = TextAlign.Center,
                                onSelectedIndexChanged = { displayMonth = it }
                            )
                            CylinderWheelColumn(
                                items = years.map { it.toString() },
                                initialIndex = years.indexOf(displayYear).coerceAtLeast(0),
                                infinite = false,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                onSelectedIndexChanged = { displayYear = years[it] }
                            )
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Uzbek weekday header row
                        Row(modifier = Modifier.fillMaxWidth()) {
                            UzbekDateUtils.weekDaysShort.forEach { day ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = day.uppercase(Locale.ROOT),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.sp,
                                            letterSpacing = 0.4.sp
                                        ),
                                        color = c.textTertiary
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(4.dp))

                        AnimatedContent(
                            targetState = Pair(displayYear, displayMonth),
                            transitionSpec = {
                                (slideInHorizontally { w -> slideDirection * (w / 5) } + fadeIn()) togetherWith
                                    (slideOutHorizontally { w -> -slideDirection * (w / 5) } + fadeOut())
                            },
                            label = "popover_month_grid"
                        ) { (year, month) ->
                            val daysCount = remember(year, month) { UzbekDateUtils.daysInMonth(year, month) }
                            val offset = remember(year, month) { UzbekDateUtils.firstDayOffsetMondayBased(year, month) }

                            Column(modifier = Modifier.fillMaxWidth()) {
                                val totalCells = offset + daysCount
                                val rows = (totalCells + 6) / 7
                                for (row in 0 until rows) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp)
                                    ) {
                                        for (col in 0 until 7) {
                                            val cellIdx = row * 7 + col
                                            val dayNum = cellIdx - offset + 1
                                            if (dayNum in 1..daysCount) {
                                                val isSelected = year == selectedYear &&
                                                    month == selectedMonth &&
                                                    dayNum == selectedDay
                                                val isToday = year == todayCal.get(Calendar.YEAR) &&
                                                    month == todayCal.get(Calendar.MONTH) &&
                                                    dayNum == todayCal.get(Calendar.DAY_OF_MONTH)

                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .aspectRatio(1f)
                                                        .clip(CircleShape)
                                                        .clickable {
                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            onDateSelected(year, month, dayNum)
                                                        }
                                                        .testTag("popover_day_$dayNum"),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(40.dp)
                                                            .then(
                                                                if (isSelected) {
                                                                    Modifier.shadow(
                                                                        elevation = 10.dp,
                                                                        shape = CircleShape,
                                                                        ambientColor = c.primary.copy(alpha = 0.45f),
                                                                        spotColor = c.primary.copy(alpha = 0.55f)
                                                                    )
                                                                } else {
                                                                    Modifier
                                                                }
                                                            )
                                                            .clip(CircleShape)
                                                            .background(
                                                                if (isSelected) c.primary else Color.Transparent
                                                            ),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = dayNum.toString(),
                                                            style = MaterialTheme.typography.titleMedium.copy(
                                                                fontSize = 18.sp,
                                                                fontWeight = if (isSelected || isToday) {
                                                                    FontWeight.Bold
                                                                } else {
                                                                    FontWeight.Medium
                                                                }
                                                            ),
                                                            color = when {
                                                                isSelected -> Color.White
                                                                isToday -> c.primaryBright
                                                                else -> c.textPrimary
                                                            }
                                                        )
                                                    }
                                                }
                                            } else {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Floating frosted optical glass 3D cylindrical drum wheel time picker
 * matching reference screenshot 165621 (Hour 1..12 | Minute 00..59 | AM / PM).
 */
@Composable
fun LiquidGlassTimeWheelPopover(
    hour24: Int,
    minute: Int,
    onTimeChanged: (hour24: Int, minute: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = EmeThemeTokens.colors
    val initialIsPm = hour24 >= 12
    val initialHour12 = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }

    var selectedHour12 by remember { mutableIntStateOf(initialHour12) }
    var selectedMinute by remember { mutableIntStateOf(minute.coerceIn(0, 59)) }
    var selectedIsPm by remember { mutableStateOf(initialIsPm) }

    val hoursList = remember { (1..12).toList().map { it.toString() } }
    val minutesList = remember { (0..59).toList().map { "%02d".format(Locale.US, it) } }
    val periodList = remember { listOf("AM", "PM") }

    fun emitChange() {
        val h24 = when {
            !selectedIsPm && selectedHour12 == 12 -> 0
            selectedIsPm && selectedHour12 < 12 -> selectedHour12 + 12
            else -> selectedHour12
        }
        onTimeChanged(h24, selectedMinute)
    }

    val popoverBgTop = if (c.isDark) Color(0xFA1E2028) else Color(0xFCFFFFFF)
    val popoverBgBottom = if (c.isDark) Color(0xFC121318) else Color(0xFCEEF2FA)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(244.dp)
            .shadow(
                elevation = if (c.isDark) 26.dp else 18.dp,
                shape = RoundedCornerShape(30.dp),
                ambientColor = c.glassBarShadow,
                spotColor = c.glassBarShadow
            )
            .clip(RoundedCornerShape(30.dp))
            .background(Brush.verticalGradient(listOf(popoverBgTop, popoverBgBottom)))
            .border(
                width = 1.1.dp,
                brush = Brush.verticalGradient(listOf(c.glassRimTop, c.glassRimBottom)),
                shape = RoundedCornerShape(30.dp)
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        // Horizontal centered frosted selection bar spanning all 3 wheels
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(
                    if (c.isDark) Color.White.copy(alpha = 0.12f)
                    else Color(0xFF566CEB).copy(alpha = 0.11f)
                )
                .border(
                    width = 0.8.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (c.isDark) 0.22f else 0.90f),
                            Color.Transparent
                        )
                    ),
                    shape = RoundedCornerShape(22.dp)
                )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CylinderWheelColumn(
                items = hoursList,
                initialIndex = (initialHour12 - 1).coerceIn(0, 11),
                infinite = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("wheel_hour"),
                textAlign = TextAlign.Center,
                onSelectedIndexChanged = { idx ->
                    selectedHour12 = idx + 1
                    emitChange()
                }
            )
            CylinderWheelColumn(
                items = minutesList,
                initialIndex = minute.coerceIn(0, 59),
                infinite = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("wheel_minute"),
                textAlign = TextAlign.Center,
                onSelectedIndexChanged = { idx ->
                    selectedMinute = idx
                    emitChange()
                }
            )
            CylinderWheelColumn(
                items = periodList,
                initialIndex = if (initialIsPm) 1 else 0,
                infinite = false,
                modifier = Modifier
                    .weight(1f)
                    .testTag("wheel_period"),
                textAlign = TextAlign.Center,
                onSelectedIndexChanged = { idx ->
                    selectedIsPm = idx == 1
                    emitChange()
                }
            )
        }

        // Top & bottom soft opaque masks so wheel rows fade cleanly without edge gaps
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(44.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(popoverBgTop, Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(44.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, popoverBgBottom)
                    )
                )
        )
    }
}

/**
 * 24-hour frosted glass drum wheel dialog used for Settings Quiet Hours (Vaqt oralig'i).
 */
@Composable
fun LiquidGlassQuietHoursDialog(
    initialStartHour: Int,
    initialStartMinute: Int,
    initialEndHour: Int,
    initialEndMinute: Int,
    onDismiss: () -> Unit,
    onSave: (Int, Int, Int, Int) -> Unit
) {
    val c = EmeThemeTokens.colors
    var editingEnd by remember { mutableStateOf(false) }
    var startHour by remember { mutableIntStateOf(initialStartHour) }
    var startMinute by remember { mutableIntStateOf(initialStartMinute) }
    var endHour by remember { mutableIntStateOf(initialEndHour) }
    var endMinute by remember { mutableIntStateOf(initialEndMinute) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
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
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = if (!editingEnd) c.primaryContainer else c.glassSurfaceInner,
                        border = BorderStroke(
                            1.dp,
                            if (!editingEnd) c.primaryBorder else Color.Transparent
                        ),
                        onClick = { editingEnd = false }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${stringResource(R.string.quiet_start_label)}: %02d:%02d".format(
                                    startHour, startMinute
                                ),
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                                color = if (!editingEnd) c.primaryBright else c.textSecondary
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = if (editingEnd) c.primaryContainer else c.glassSurfaceInner,
                        border = BorderStroke(
                            1.dp,
                            if (editingEnd) c.primaryBorder else Color.Transparent
                        ),
                        onClick = { editingEnd = true }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${stringResource(R.string.quiet_end_label)}: %02d:%02d".format(
                                    endHour, endMinute
                                ),
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                                color = if (editingEnd) c.primaryBright else c.textSecondary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                AnimatedContent(
                    targetState = editingEnd,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "quiet_wheel_switch"
                ) { isEnd ->
                    key(isEnd) {
                        LiquidGlassTimeWheelPopover(
                            hour24 = if (isEnd) endHour else startHour,
                            minute = if (isEnd) endMinute else startMinute,
                            onTimeChanged = { h, m ->
                                if (isEnd) {
                                    endHour = h
                                    endMinute = m
                                } else {
                                    startHour = h
                                    startMinute = m
                                }
                            }
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_cancel), color = c.textSecondary)
                    }
                    Spacer(Modifier.width(6.dp))
                    TextButton(onClick = { onSave(startHour, startMinute, endHour, endMinute) }) {
                        Text(
                            stringResource(R.string.action_save),
                            color = c.primaryBright,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Reusable 3D cylindrical snapping drum wheel column using LazyColumn + rotationX perspective.
 */
@Composable
private fun CylinderWheelColumn(
    items: List<String>,
    initialIndex: Int,
    infinite: Boolean,
    modifier: Modifier = Modifier,
    itemHeight: Dp = 44.dp,
    visibleRowCount: Int = 5,
    textAlign: TextAlign = TextAlign.Center,
    contentStartPadding: Dp = 0.dp,
    contentEndPadding: Dp = 0.dp,
    onSelectedIndexChanged: (Int) -> Unit
) {
    val c = EmeThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val currentOnSelected by rememberUpdatedState(onSelectedIndexChanged)
    val itemHeightPx = with(density) { itemHeight.toPx() }
    val halfVisible = visibleRowCount / 2

    val totalCount = if (infinite && items.isNotEmpty()) 10_000 else items.size
    val startIndex = remember(items, initialIndex, infinite) {
        if (infinite && items.isNotEmpty()) {
            val base = (totalCount / 2) - ((totalCount / 2) % items.size)
            base + initialIndex.coerceIn(0, items.lastIndex)
        } else {
            initialIndex.coerceIn(0, items.lastIndex.coerceAtLeast(0))
        }
    }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = startIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    // Ensure exact alignment so the initial item sits dead-center inside the highlight capsule
    LaunchedEffect(startIndex) {
        listState.scrollToItem(index = startIndex, scrollOffset = 0)
    }

    val centerIndex by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
            layoutInfo.visibleItemsInfo.minByOrNull { item ->
                abs((item.offset + item.size / 2f) - viewportCenter)
            }?.index ?: startIndex
        }
    }

    LaunchedEffect(Unit) {
        snapshotFlow { centerIndex }
            .distinctUntilChanged()
            .drop(1)
            .collect { rawIdx ->
                if (items.isNotEmpty()) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val mapped = if (infinite) ((rawIdx % items.size) + items.size) % items.size else rawIdx
                    currentOnSelected(mapped.coerceIn(0, items.lastIndex))
                }
            }
    }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(vertical = itemHeight * halfVisible),
        modifier = modifier.height(itemHeight * visibleRowCount),
        horizontalAlignment = when (textAlign) {
            TextAlign.Start -> Alignment.Start
            TextAlign.End -> Alignment.End
            else -> Alignment.CenterHorizontally
        }
    ) {
        items(count = totalCount) { rawIdx ->
            val label = if (infinite) {
                items[((rawIdx % items.size) + items.size) % items.size]
            } else {
                items[rawIdx]
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(itemHeight)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        scope.launch { listState.animateScrollToItem(rawIdx, 0) }
                    }
                    .padding(start = contentStartPadding, end = contentEndPadding)
                    .graphicsLayer {
                        val layoutInfo = listState.layoutInfo
                        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == rawIdx }
                        if (itemInfo != null) {
                            val viewportCenter =
                                (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
                            val itemCenter = itemInfo.offset + itemInfo.size / 2f
                            val distanceRatio = ((itemCenter - viewportCenter) / (itemHeightPx * halfVisible))
                                .coerceIn(-1.1f, 1.1f)
                            val absDist = abs(distanceRatio)

                            // Crisp cylindrical perspective keeping every row readable & evenly spaced
                            rotationX = -distanceRatio * 34f
                            cameraDistance = 16f * density.density
                            val s = (1f - absDist * 0.14f).coerceIn(0.78f, 1f)
                            scaleX = s
                            scaleY = s
                            alpha = (1f - absDist * 0.56f).coerceIn(0.32f, 1f)
                        }
                    },
                contentAlignment = when (textAlign) {
                    TextAlign.Start -> Alignment.CenterStart
                    TextAlign.End -> Alignment.CenterEnd
                    else -> Alignment.Center
                }
            ) {
                val isCentered = rawIdx == centerIndex
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = if (isCentered) 24.sp else 20.sp,
                        fontWeight = if (isCentered) FontWeight.SemiBold else FontWeight.Normal,
                        fontFeatureSettings = "tnum",
                        letterSpacing = 0.2.sp
                    ),
                    color = if (isCentered) c.textPrimary else c.textSecondary,
                    maxLines = 1,
                    textAlign = textAlign
                )
            }
        }
    }
}
