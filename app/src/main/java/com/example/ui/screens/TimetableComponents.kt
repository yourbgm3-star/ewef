package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.TimetableEntryEntity
import com.example.timetable.WeekCycleEngine
import com.example.timetable.WeekType
import com.example.ui.components.EmeAnimatedIcon
import com.example.ui.components.EmeCard
import com.example.ui.components.EmeIconKind
import com.example.ui.components.LiquidGlassTimeWheelPopover
import com.example.ui.theme.EmeThemeTokens
import com.example.util.UzbekDateUtils
import java.util.Calendar
import java.util.Locale

private val shortDayNames = listOf("Du", "Se", "Ch", "Pa", "Ju", "Sh", "Ya")

/**
 * Exclusive optical glass 7-day calendar strip that automatically displays
 * whether the selected week is "Maxraj hafta" or "Surat hafta".
 */
@Composable
fun TimetableWeekCalendarCard(
    selectedYear: Int,
    selectedMonth: Int,
    selectedDay: Int,
    anchorMondayEpochDay: Long,
    initialWeekType: WeekType,
    entries: List<TimetableEntryEntity>,
    onSelectDate: (year: Int, monthZeroBased: Int, dayOfMonth: Int) -> Unit,
    onShiftWeek: (deltaWeeks: Int) -> Unit,
    onJumpToToday: () -> Unit
) {
    val c = EmeThemeTokens.colors
    val todayCal = remember { Calendar.getInstance() }
    val todayYear = todayCal.get(Calendar.YEAR)
    val todayMonth = todayCal.get(Calendar.MONTH)
    val todayDay = todayCal.get(Calendar.DAY_OF_MONTH)

    val resolvedWeekType = remember(selectedYear, selectedMonth, selectedDay, anchorMondayEpochDay, initialWeekType) {
        WeekCycleEngine.resolveWeekType(
            anchorMondayEpochDay = anchorMondayEpochDay,
            initialWeekType = initialWeekType,
            targetYear = selectedYear,
            targetMonthZeroBased = selectedMonth,
            targetDayOfMonth = selectedDay
        )
    }

    val weekDays = remember(selectedYear, selectedMonth, selectedDay) {
        val selectedIso = WeekCycleEngine.isoDayOfWeek(selectedYear, selectedMonth, selectedDay)
        val monday = Calendar.getInstance().apply {
            set(Calendar.YEAR, selectedYear)
            set(Calendar.MONTH, selectedMonth)
            set(Calendar.DAY_OF_MONTH, selectedDay)
            add(Calendar.DAY_OF_MONTH, -(selectedIso - 1))
        }
        (0..6).map { offset ->
            val cal = (monday.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, offset) }
            Triple(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
        }
    }

    val weekDaysWithLessons = remember(entries, resolvedWeekType) {
        (1..6).filter { iso ->
            entries.any { it.weekdayIso == iso && WeekCycleEngine.lessonAppliesToWeek(it.parsedWeekType, resolvedWeekType) }
        }.toSet()
    }

    val isTodayInSelectedWeek = weekDays.any { (y, m, d) -> y == todayYear && m == todayMonth && d == todayDay }

    EmeCard(cornerRadius = 26.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar: Month/Year + Week arrows + Clean "Maxraj hafta" / "Surat hafta" pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = UzbekDateUtils.formatMonthYear(selectedYear, selectedMonth),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.5.sp
                        ),
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(
                        onClick = { onShiftWeek(-1) },
                        modifier = Modifier.testTag("tt_prev_week")
                    ) {
                        EmeAnimatedIcon(
                            kind = EmeIconKind.CHEVRON_LEFT,
                            contentDescription = "Oldingi hafta",
                            tint = c.textSecondary,
                            size = 18.dp
                        )
                    }
                    IconButton(
                        onClick = { onShiftWeek(1) },
                        modifier = Modifier.testTag("tt_next_week")
                    ) {
                        EmeAnimatedIcon(
                            kind = EmeIconKind.CHEVRON_RIGHT,
                            contentDescription = "Keyingi hafta",
                            tint = c.textSecondary,
                            size = 18.dp
                        )
                    }
                }

                // Clean automatic week indicator pill ("Maxraj hafta" or "Surat hafta")
                Surface(
                    shape = CircleShape,
                    color = if (resolvedWeekType == WeekType.MAXRAJ) c.warningSoft else c.primaryContainer,
                    border = BorderStroke(
                        0.9.dp,
                        if (resolvedWeekType == WeekType.MAXRAJ) c.warning.copy(alpha = 0.45f) else c.primaryBorder
                    ),
                    onClick = { if (!isTodayInSelectedWeek) onJumpToToday() },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(36.dp)
                        .testTag("tt_active_week_badge")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 13.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = resolvedWeekType.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            ),
                            color = if (resolvedWeekType == WeekType.MAXRAJ) c.warning else c.primaryBright,
                            maxLines = 1
                        )
                    }
                }
            }

            // 7-day interactive optical calendar strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                weekDays.forEachIndexed { idx, (y, m, d) ->
                    val iso = idx + 1
                    val isSelected = y == selectedYear && m == selectedMonth && d == selectedDay
                    val isToday = y == todayYear && m == todayMonth && d == todayDay
                    val hasLessons = weekDaysWithLessons.contains(iso)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectDate(y, m, d) }
                            .padding(vertical = 4.dp)
                            .testTag("tt_week_day_$iso"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = shortDayNames[idx],
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = when {
                                isSelected -> c.primaryBright
                                iso == 7 -> c.textTertiary
                                else -> c.textSecondary
                            }
                        )
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .then(
                                    if (isSelected) {
                                        Modifier.shadow(
                                            elevation = 10.dp,
                                            shape = CircleShape,
                                            ambientColor = c.primary.copy(alpha = 0.45f),
                                            spotColor = c.primary.copy(alpha = 0.55f)
                                        )
                                    } else Modifier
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
                                text = d.toString(),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 15.5.sp
                                ),
                                color = when {
                                    isSelected -> Color.White
                                    isToday -> c.primaryBright
                                    iso == 7 -> c.textTertiary
                                    else -> c.textPrimary
                                }
                            )
                        }
                        // Tiny dot indicating scheduled classes on this day
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        hasLessons && isSelected -> c.primaryBright
                                        hasLessons -> c.primaryBright.copy(alpha = 0.65f)
                                        else -> Color.Transparent
                                    }
                                )
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact optical glass card to configure the daily full-screen next-day timetable reminder
 * (e.g., 19:00 opens tomorrow's automatically resolved timetable in full screen).
 */
@Composable
fun NextDayBriefingReminderCard(
    enabled: Boolean,
    hour: Int,
    minute: Int,
    onToggleEnabled: (Boolean) -> Unit,
    onPickTimeClick: () -> Unit,
    onPreviewClick: () -> Unit
) {
    val c = EmeThemeTokens.colors
    val formattedTime = remember(hour, minute) {
        String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    }

    EmeCard(cornerRadius = 22.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (enabled) c.primaryContainer else c.glassSurfaceInner),
                contentAlignment = Alignment.Center
            ) {
                EmeAnimatedIcon(
                    kind = EmeIconKind.BELL,
                    tint = if (enabled) c.primaryBright else c.textTertiary,
                    size = 20.dp,
                    active = enabled
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = "Ertangi darsni eslatish",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.5.sp
                    ),
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (enabled) "Har kuni $formattedTime da to'liq ekranda" else "O'chirilgan",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                    color = c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Preview full-screen briefing button
            IconButton(
                onClick = onPreviewClick,
                modifier = Modifier.testTag("tt_briefing_preview_button")
            ) {
                EmeAnimatedIcon(
                    kind = EmeIconKind.EYE,
                    contentDescription = "Ko'rib chiqish",
                    tint = c.textSecondary,
                    size = 20.dp
                )
            }

            // Time pill button opening the opaque frosted wheel picker
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (enabled) c.primaryContainer else c.glassSurfaceInner,
                border = BorderStroke(0.9.dp, if (enabled) c.primaryBorder else c.hairline),
                onClick = onPickTimeClick,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("tt_briefing_time_pill")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = if (enabled) c.primaryBright else c.textSecondary
                    )
                }
            }

            Switch(
                checked = enabled,
                onCheckedChange = onToggleEnabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = c.primary
                ),
                modifier = Modifier.testTag("tt_briefing_switch")
            )
        }
    }
}

/**
 * Centered optical glass dialog hosting the exact opaque frosted wheel time picker
 * so users select their next-day timetable reminder time (e.g., 19:00) cleanly with zero bleed-through.
 */
@Composable
fun BriefingTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onSave: (hour24: Int, minute: Int) -> Unit
) {
    val c = EmeThemeTokens.colors
    var pickedHour by remember { mutableIntStateOf(initialHour.coerceIn(0, 23)) }
    var pickedMinute by remember { mutableIntStateOf(initialMinute.coerceIn(0, 59)) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(30.dp))
                    .background(if (c.isDark) Color(0xF8181A22) else Color(0xFAFFFFFF))
                    .border(
                        width = 1.1.dp,
                        brush = Brush.verticalGradient(listOf(c.glassRimTop, c.glassRimBottom)),
                        shape = RoundedCornerShape(30.dp)
                    )
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EmeAnimatedIcon(
                            kind = EmeIconKind.CLOCK,
                            tint = c.primaryBright,
                            size = 20.dp
                        )
                        Text(
                            text = "Eslatma vaqti",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            ),
                            color = c.textPrimary
                        )
                    }
                    Text(
                        text = String.format(Locale.US, "%02d:%02d", pickedHour, pickedMinute),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = c.primaryBright
                    )
                }

                Text(
                    text = "Har kuni shu vaqtda ertangi dars jadvali to'liq ekranda ochiladi.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = c.textSecondary
                )

                LiquidGlassTimeWheelPopover(
                    hour24 = pickedHour,
                    minute = pickedMinute,
                    onTimeChanged = { h, m ->
                        pickedHour = h
                        pickedMinute = m
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Bekor qilish", color = c.textSecondary)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onSave(pickedHour, pickedMinute) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.primary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("tt_briefing_time_save")
                    ) {
                        Text(
                            text = "Saqlash",
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Clean, modern timeline lesson card matching E.me's Day/Night optical glass design.
 */
@Composable
fun ExclusiveDailyLessonCard(
    lesson: TimetableEntryEntity,
    onClick: () -> Unit
) {
    val c = EmeThemeTokens.colors
    val isFraction = lesson.parsedWeekType == WeekType.SURAT || lesson.parsedWeekType == WeekType.MAXRAJ
    val railColor = when {
        lesson.isAmbiguous -> c.warning
        lesson.isSpecialEvent -> c.amber
        lesson.parsedWeekType == WeekType.MAXRAJ -> c.warning
        lesson.parsedWeekType == WeekType.SURAT -> c.primaryBright
        else -> c.hairline
    }

    EmeCard(
        cornerRadius = 22.dp,
        borderColor = if (lesson.isAmbiguous) c.warning.copy(alpha = 0.55f) else null,
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag("tt_daily_lesson_${lesson.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Left Time Column
            Column(
                modifier = Modifier.width(56.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = lesson.startTime.ifBlank { "${lesson.periodNumber}-para" },
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = c.primaryBright
                )
                if (lesson.endTime.isNotBlank()) {
                    Text(
                        text = lesson.endTime,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = c.textTertiary
                    )
                }
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(c.glassSurfaceInner)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${lesson.periodNumber}-para",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = c.textSecondary
                    )
                }
            }

            // Vertical Optical Rail
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(54.dp)
                    .clip(CircleShape)
                    .background(railColor)
            )

            // Main Content
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (lesson.isSpecialEvent) {
                        EmeAnimatedIcon(
                            kind = EmeIconKind.STAR,
                            contentDescription = "Maxsus dars",
                            tint = c.amber,
                            size = 15.dp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Text(
                        text = lesson.subject,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        ),
                        color = c.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (lesson.isAmbiguous) {
                        EmeAnimatedIcon(
                            kind = EmeIconKind.EDIT,
                            contentDescription = "Tekshirish",
                            tint = c.warning,
                            size = 16.dp
                        )
                    }
                }

                // Meta tags (lesson type + subtle Surat/Maxraj ONLY when alternating)
                if (lesson.lessonType.isNotBlank() || isFraction || lesson.isAmbiguous) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (lesson.lessonType.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(c.badgePillBg)
                                    .padding(horizontal = 8.dp, vertical = 2.5.dp)
                            ) {
                                Text(
                                    text = lesson.lessonType,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = c.textSecondary
                                )
                            }
                        }
                        if (isFraction) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (lesson.parsedWeekType == WeekType.MAXRAJ) c.warningSoft else c.primaryContainer
                                    )
                                    .padding(horizontal = 8.dp, vertical = 2.5.dp)
                            ) {
                                Text(
                                    text = if (lesson.parsedWeekType == WeekType.SURAT) "Surat" else "Maxraj",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = if (lesson.parsedWeekType == WeekType.MAXRAJ) c.warning else c.primaryBright
                                )
                            }
                        }
                        if (lesson.isAmbiguous) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(c.dangerSoft)
                                    .padding(horizontal = 8.dp, vertical = 2.5.dp)
                            ) {
                                Text(
                                    text = "Tekshirish",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = c.danger
                                )
                            }
                        }
                    }
                }

                if (lesson.classroom.isNotBlank() || lesson.teacher.isNotBlank()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (lesson.classroom.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                EmeAnimatedIcon(
                                    kind = EmeIconKind.LOCATION,
                                    tint = c.textTertiary,
                                    size = 14.dp
                                )
                                Text(
                                    text = lesson.classroom,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                                    color = c.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (lesson.teacher.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                EmeAnimatedIcon(
                                    kind = EmeIconKind.PERSON,
                                    tint = c.textTertiary,
                                    size = 14.dp
                                )
                                Text(
                                    text = lesson.teacher,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                                    color = c.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
