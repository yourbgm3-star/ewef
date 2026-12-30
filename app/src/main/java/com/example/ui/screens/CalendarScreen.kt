package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ReminderEntity
import com.example.data.ReminderType
import com.example.data.TimetableDocumentEntity
import com.example.data.TimetableEntryEntity
import com.example.timetable.WeekType
import com.example.ui.components.EmeAnimatedIcon
import com.example.ui.components.EmeCard
import com.example.ui.components.EmeIconKind
import com.example.ui.components.EmeSegmentedControl
import com.example.ui.theme.EmeThemeTokens
import com.example.ui.viewmodel.TimetableUiState
import com.example.util.UzbekDateUtils
import java.util.Calendar

@Composable
fun CalendarScreen(
    reminders: List<ReminderEntity>,
    selectedYear: Int,
    selectedMonth: Int,
    selectedDay: Int,
    nowMillis: Long,
    onJumpToToday: () -> Unit,
    onShiftMonth: (Int) -> Unit,
    onSelectDay: (Int, Int, Int) -> Unit,
    onReminderClick: (ReminderEntity) -> Unit,
    timetableUiState: TimetableUiState = TimetableUiState(),
    activeTimetableDoc: TimetableDocumentEntity? = null,
    timetableEntries: List<TimetableEntryEntity> = emptyList(),
    onPickTimetableDocx: () -> Unit = {},
    onTimetableGroupCodeChange: (String) -> Unit = {},
    onTimetableExtractOrReprocess: () -> Unit = {},
    onTimetableConfirmPreview: () -> Unit = {},
    onTimetableCancelPreview: () -> Unit = {},
    onTimetableSelectDate: (Int, Int, Int) -> Unit = { _, _, _ -> },
    onTimetableShiftWeek: (Int) -> Unit = {},
    onTimetableJumpToToday: () -> Unit = {},
    onTimetableSetDailyView: (Boolean) -> Unit = {},
    onTimetableUpdateDraftReminder: (Boolean, Int, Int) -> Unit = { _, _, _ -> },
    onTimetableUpdateActiveReminder: (Boolean, Int, Int) -> Unit = { _, _, _ -> },
    onTimetablePreviewBriefing: () -> Unit = {},
    onTimetableVerifyEntry: (TimetableEntryEntity) -> Unit = {},
    onTimetableSaveCorrection: (TimetableEntryEntity) -> Unit = {},
    onTimetableDismissVerification: () -> Unit = {},
    onTimetableDeleteDoc: () -> Unit = {},
    onTimetableDismissError: () -> Unit = {},
    initialSection: Int = 0
) {
    val c = EmeThemeTokens.colors
    val todayCal = remember(nowMillis) { Calendar.getInstance().apply { timeInMillis = nowMillis } }
    var slideDirection by remember { mutableIntStateOf(1) }
    var accumulatedDrag by remember { mutableFloatStateOf(0f) }
    var selectedSection by remember(initialSection) { mutableIntStateOf(initialSection) } // 0 = Kalendar, 1 = Jadval

    val selectedDayReminders = remember(reminders, selectedYear, selectedMonth, selectedDay) {
        reminders.filter {
            UzbekDateUtils.isSameDay(it.triggerTimeMillis, selectedYear, selectedMonth, selectedDay)
        }.sortedBy { it.triggerTimeMillis }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // Header + Bugun pill + Kalendar/Jadval switcher
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (selectedSection == 0) {
                        stringResource(R.string.nav_calendar)
                    } else {
                        stringResource(R.string.tab_timetable)
                    },
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 36.sp),
                    color = c.textPrimary
                )
                if (selectedSection == 0) {
                    Surface(
                        shape = CircleShape,
                        color = c.glassSurfaceHigh,
                        border = BorderStroke(
                            0.95.dp,
                            Brush.verticalGradient(listOf(c.glassRimTop, c.glassRimBottom))
                        ),
                        onClick = {
                            slideDirection = -1
                            onJumpToToday()
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .shadow(
                                elevation = if (c.isDark) 0.dp else 6.dp,
                                shape = CircleShape,
                                ambientColor = c.shadowAmbient,
                                spotColor = c.shadowAmbient
                            )
                            .testTag("calendar_today_pill")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 22.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.nav_today),
                                style = MaterialTheme.typography.titleSmall,
                                color = c.textPrimary
                            )
                        }
                    }
                }
            }

            EmeSegmentedControl(
                options = listOf(
                    stringResource(R.string.nav_calendar),
                    stringResource(R.string.tab_timetable)
                ),
                animatedIcons = listOf(EmeIconKind.CALENDAR, EmeIconKind.DOCUMENT),
                selectedIndex = selectedSection,
                onSelect = { selectedSection = it },
                testTagPrefix = "calendar_section_tab"
            )
        }

        if (selectedSection == 1) {
            TimetableContent(
                uiState = timetableUiState,
                activeDocument = activeTimetableDoc,
                entries = timetableEntries,
                onPickDocx = onPickTimetableDocx,
                onGroupCodeChange = onTimetableGroupCodeChange,
                onExtractOrReprocess = onTimetableExtractOrReprocess,
                onConfirmPreview = onTimetableConfirmPreview,
                onCancelPreview = onTimetableCancelPreview,
                onSelectDate = onTimetableSelectDate,
                onShiftWeek = onTimetableShiftWeek,
                onJumpToToday = onTimetableJumpToToday,
                onSetDailyView = onTimetableSetDailyView,
                onUpdateDraftReminder = onTimetableUpdateDraftReminder,
                onUpdateActiveReminder = onTimetableUpdateActiveReminder,
                onPreviewBriefing = onTimetablePreviewBriefing,
                onVerifyEntryClick = onTimetableVerifyEntry,
                onSaveEntryCorrection = onTimetableSaveCorrection,
                onDismissVerification = onTimetableDismissVerification,
                onDeleteDocument = onTimetableDeleteDoc,
                onDismissError = onTimetableDismissError,
                modifier = Modifier.weight(1f)
            )
        } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 118.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Month Liquid Glass Card with Horizontal Swipe
            item {
                EmeCard(
                    cornerRadius = 26.dp,
                    modifier = Modifier.pointerInput(selectedYear, selectedMonth) {
                        detectHorizontalDragGestures(
                            onDragStart = { accumulatedDrag = 0f },
                            onHorizontalDrag = { _, dragAmount -> accumulatedDrag += dragAmount },
                            onDragEnd = {
                                when {
                                    accumulatedDrag < -80f -> {
                                        slideDirection = 1
                                        onShiftMonth(1)
                                    }
                                    accumulatedDrag > 80f -> {
                                        slideDirection = -1
                                        onShiftMonth(-1)
                                    }
                                }
                                accumulatedDrag = 0f
                            }
                        )
                    }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = UzbekDateUtils.formatMonthYear(selectedYear, selectedMonth),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp
                                    ),
                                    color = c.textPrimary
                                )
                                IconButton(
                                    onClick = {
                                        slideDirection = -1
                                        onShiftMonth(-1)
                                    },
                                    modifier = Modifier.testTag("calendar_prev_month")
                                ) {
                                    EmeAnimatedIcon(
                                        kind = EmeIconKind.CHEVRON_LEFT,
                                        contentDescription = "Oldingi oy",
                                        tint = c.textSecondary,
                                        size = 20.dp
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        slideDirection = 1
                                        onShiftMonth(1)
                                    },
                                    modifier = Modifier.testTag("calendar_next_month")
                                ) {
                                    EmeAnimatedIcon(
                                        kind = EmeIconKind.CHEVRON_RIGHT,
                                        contentDescription = "Keyingi oy",
                                        tint = c.textSecondary,
                                        size = 20.dp
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                LegendDot(color = c.primary, label = stringResource(R.string.legend_reminder))
                                LegendDot(color = c.warning, label = stringResource(R.string.legend_exam))
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        Row(modifier = Modifier.fillMaxWidth()) {
                            UzbekDateUtils.weekDaysShort.forEach { dayName ->
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = dayName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = c.textSecondary
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        AnimatedContent(
                            targetState = Pair(selectedYear, selectedMonth),
                            transitionSpec = {
                                (slideInHorizontally { w -> slideDirection * (w / 5) } + fadeIn()) togetherWith
                                    (slideOutHorizontally { w -> -slideDirection * (w / 5) } + fadeOut())
                            },
                            label = "calendar_month_grid"
                        ) { (year, month) ->
                            val daysCount = remember(year, month) { UzbekDateUtils.daysInMonth(year, month) }
                            val offset = remember(year, month) { UzbekDateUtils.firstDayOffsetMondayBased(year, month) }
                            val dayMarkers = remember(reminders, year, month) {
                                val map = mutableMapOf<Int, Pair<Boolean, Boolean>>()
                                reminders.forEach { reminder ->
                                    val cal = Calendar.getInstance().apply { timeInMillis = reminder.triggerTimeMillis }
                                    if (cal.get(Calendar.YEAR) == year && cal.get(Calendar.MONTH) == month) {
                                        val d = cal.get(Calendar.DAY_OF_MONTH)
                                        val prev = map[d] ?: (false to false)
                                        if (reminder.reminderType == ReminderType.EXAM) {
                                            map[d] = prev.first to true
                                        } else {
                                            map[d] = true to prev.second
                                        }
                                    }
                                }
                                map
                            }

                            Column {
                                val totalCells = offset + daysCount
                                val rows = (totalCells + 6) / 7
                                for (row in 0 until rows) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp)
                                    ) {
                                        for (col in 0 until 7) {
                                            val cellIndex = row * 7 + col
                                            val dayNumber = cellIndex - offset + 1
                                            if (dayNumber in 1..daysCount) {
                                                val isSelected = dayNumber == selectedDay &&
                                                    year == selectedYear && month == selectedMonth
                                                val isToday = todayCal.get(Calendar.YEAR) == year &&
                                                    todayCal.get(Calendar.MONTH) == month &&
                                                    todayCal.get(Calendar.DAY_OF_MONTH) == dayNumber
                                                val marker = dayMarkers[dayNumber]

                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .aspectRatio(0.88f)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .clickable {
                                                            onSelectDay(year, month, dayNumber)
                                                        }
                                                        .testTag("calendar_day_$dayNumber"),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.Center
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(38.dp)
                                                            .then(
                                                                if (isSelected) {
                                                                    Modifier.shadow(
                                                                        elevation = 10.dp,
                                                                        shape = CircleShape,
                                                                        ambientColor = c.primary.copy(alpha = 0.45f),
                                                                        spotColor = c.primary.copy(alpha = 0.50f)
                                                                    )
                                                                } else {
                                                                    Modifier
                                                                }
                                                            )
                                                            .clip(CircleShape)
                                                            .background(
                                                                when {
                                                                    isSelected -> c.primary
                                                                    isToday -> c.primaryContainer
                                                                    else -> Color.Transparent
                                                                }
                                                            ),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = dayNumber.toString(),
                                                            style = MaterialTheme.typography.titleSmall.copy(
                                                                fontWeight = if (isSelected || isToday) {
                                                                    FontWeight.Bold
                                                                } else {
                                                                    FontWeight.Medium
                                                                },
                                                                fontSize = 16.sp
                                                            ),
                                                            color = when {
                                                                isSelected -> Color.White
                                                                isToday -> c.primaryBright
                                                                else -> c.textPrimary
                                                            }
                                                        )
                                                    }
                                                    Spacer(Modifier.height(3.dp))
                                                    Row(
                                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier.height(6.dp)
                                                    ) {
                                                        if (marker?.first == true) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(5.dp)
                                                                    .clip(CircleShape)
                                                                    .background(c.primaryBright)
                                                            )
                                                        }
                                                        if (marker?.second == true) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(5.dp)
                                                                    .clip(CircleShape)
                                                                    .background(c.warning)
                                                            )
                                                        }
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

            // Selected Day Heading
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = UzbekDateUtils.formatSelectedDayHeader(
                            selectedYear, selectedMonth, selectedDay
                        ),
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp),
                        color = c.textPrimary
                    )
                    Text(
                        text = "${selectedDayReminders.size} ta eslatma",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                        color = c.textSecondary
                    )
                }
            }

            if (selectedDayReminders.isEmpty()) {
                item {
                    EmptyHintCard(
                        title = stringResource(R.string.empty_day_title),
                        subtitle = stringResource(R.string.empty_day_subtitle)
                    )
                }
            } else {
                items(selectedDayReminders, key = { "cal_${it.id}" }) { reminder ->
                    CalendarReminderCard(
                        reminder = reminder,
                        nowMillis = nowMillis,
                        onClick = { onReminderClick(reminder) }
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    val c = EmeThemeTokens.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
            color = c.textSecondary
        )
    }
}

@Composable
private fun CalendarReminderCard(
    reminder: ReminderEntity,
    nowMillis: Long,
    onClick: () -> Unit
) {
    val c = EmeThemeTokens.colors
    val isOverdue = reminder.isOverdue(nowMillis)
    val timeColor = when {
        reminder.isCompleted -> c.textTertiary
        isOverdue -> c.danger
        reminder.reminderType == ReminderType.EXAM -> c.warning
        else -> c.primaryBright
    }

    EmeCard(
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag("calendar_reminder_${reminder.id}"),
        cornerRadius = 22.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = UzbekDateUtils.formatTime(reminder.triggerTimeMillis),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                ),
                color = timeColor,
                modifier = Modifier.width(62.dp)
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = reminder.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp
                    ),
                    color = if (reminder.isCompleted) c.textTertiary else c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (reminder.note.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = reminder.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${reminder.reminderType.label} · ${reminder.repeat.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary
                )
                if (isOverdue) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = stringResource(R.string.section_overdue),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp
                        ),
                        color = c.danger
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.badgePillBg
            ) {
                Text(
                    text = reminder.reminderPriority.label,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                    color = c.textSecondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
    }
}
