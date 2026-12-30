package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.LectureEntity
import com.example.ui.components.EmeAnimatedIcon
import com.example.ui.components.EmeCard
import com.example.ui.components.EmeIconKind
import com.example.ui.components.GlassCircleButton
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassCalendarPopover
import com.example.ui.components.LiquidGlassTimeWheelPopover
import com.example.ui.theme.EmeThemeTokens
import com.example.util.UzbekDateUtils
import java.util.Calendar
import java.util.Locale

private enum class LecturePickerMode {
    NONE, DATE, START_TIME, END_TIME
}

@Composable
fun LectureAddEditScreen(
    existingLecture: LectureEntity?,
    onBack: () -> Unit,
    onSave: (existingId: Long, title: String, note: String, startTimeMillis: Long, endTimeMillis: Long) -> Unit,
    onDelete: (LectureEntity) -> Unit
) {
    BackHandler { onBack() }

    val c = EmeThemeTokens.colors
    val isEditing = existingLecture != null

    val defaultStartCal = remember(existingLecture) {
        if (existingLecture != null) {
            Calendar.getInstance().apply { timeInMillis = existingLecture.startTimeMillis }
        } else {
            Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 8)
                set(Calendar.MINUTE, 30)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        }
    }
    val defaultEndCal = remember(existingLecture) {
        if (existingLecture != null) {
            Calendar.getInstance().apply { timeInMillis = existingLecture.endTimeMillis }
        } else {
            Calendar.getInstance().apply {
                timeInMillis = defaultStartCal.timeInMillis
                add(Calendar.MINUTE, 90) // 08:30 -> 10:00 default lecture slot
            }
        }
    }

    var title by remember(existingLecture) { mutableStateOf(existingLecture?.title ?: "") }
    var note by remember(existingLecture) { mutableStateOf(existingLecture?.note ?: "") }
    var selectedYear by remember(existingLecture) { mutableIntStateOf(defaultStartCal.get(Calendar.YEAR)) }
    var selectedMonth by remember(existingLecture) { mutableIntStateOf(defaultStartCal.get(Calendar.MONTH)) }
    var selectedDay by remember(existingLecture) { mutableIntStateOf(defaultStartCal.get(Calendar.DAY_OF_MONTH)) }
    var startHour by remember(existingLecture) { mutableIntStateOf(defaultStartCal.get(Calendar.HOUR_OF_DAY)) }
    var startMinute by remember(existingLecture) { mutableIntStateOf(defaultStartCal.get(Calendar.MINUTE)) }
    var endHour by remember(existingLecture) { mutableIntStateOf(defaultEndCal.get(Calendar.HOUR_OF_DAY)) }
    var endMinute by remember(existingLecture) { mutableIntStateOf(defaultEndCal.get(Calendar.MINUTE)) }
    var activePicker by remember { mutableStateOf(LecturePickerMode.NONE) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val startMillis = remember(selectedYear, selectedMonth, selectedDay, startHour, startMinute) {
        Calendar.getInstance().apply {
            set(selectedYear, selectedMonth, selectedDay, startHour, startMinute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val endMillis = remember(selectedYear, selectedMonth, selectedDay, endHour, endMinute) {
        Calendar.getInstance().apply {
            set(selectedYear, selectedMonth, selectedDay, endHour, endMinute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val isTimeRangeValid = endMillis > startMillis
    val durationMinutes = ((endMillis - startMillis) / 60_000L).toInt().coerceAtLeast(0)

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .imePadding()
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GlassCircleButton(
                            iconKind = EmeIconKind.CHEVRON_LEFT,
                            contentDescription = "Ortga",
                            onClick = onBack,
                            testTag = "lecture_add_back_button"
                        )
                        Text(
                            text = stringResource(
                                if (isEditing) R.string.lecture_edit_title else R.string.lecture_add_title
                            ),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 24.sp
                            ),
                            color = c.textPrimary
                        )
                    }

                    if (existingLecture != null) {
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("lecture_edit_delete_button")
                        ) {
                            EmeAnimatedIcon(
                                kind = EmeIconKind.TRASH,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = c.danger,
                                size = 22.dp
                            )
                        }
                    }
                }

                // Scrollable body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Name & Note card
                    EmeCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Ma'ruza nomi",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                ),
                                color = c.textSecondary
                            )
                            OutlinedTextField(
                                value = title,
                                onValueChange = { title = it },
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.lecture_name_placeholder),
                                        color = c.textTertiary
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = c.glassSurfaceInner,
                                    unfocusedContainerColor = c.glassSurfaceInner,
                                    focusedBorderColor = c.primaryBorder,
                                    unfocusedBorderColor = c.hairline,
                                    focusedTextColor = c.textPrimary,
                                    unfocusedTextColor = c.textPrimary,
                                    cursorColor = c.primaryBright
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("lecture_name_input")
                            )

                            OutlinedTextField(
                                value = note,
                                onValueChange = { note = it },
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.lecture_note_placeholder),
                                        color = c.textTertiary
                                    )
                                },
                                singleLine = false,
                                maxLines = 3,
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = c.glassSurfaceInner,
                                    unfocusedContainerColor = c.glassSurfaceInner,
                                    focusedBorderColor = c.primaryBorder,
                                    unfocusedBorderColor = c.hairline,
                                    focusedTextColor = c.textPrimary,
                                    unfocusedTextColor = c.textPrimary,
                                    cursorColor = c.primaryBright
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("lecture_note_input")
                            )
                        }
                    }

                    // Date, Start Time, End Time card
                    EmeCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Date row
                            PickerPillRow(
                                iconKind = EmeIconKind.CALENDAR,
                                label = stringResource(R.string.lecture_date_label),
                                value = UzbekDateUtils.formatSelectedDayHeader(selectedYear, selectedMonth, selectedDay),
                                active = activePicker == LecturePickerMode.DATE,
                                testTag = "lecture_date_pill",
                                onClick = {
                                    activePicker = if (activePicker == LecturePickerMode.DATE) {
                                        LecturePickerMode.NONE
                                    } else {
                                        LecturePickerMode.DATE
                                    }
                                }
                            )

                            AnimatedVisibility(
                                visible = activePicker == LecturePickerMode.DATE,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                LiquidGlassCalendarPopover(
                                    selectedMillis = startMillis,
                                    onDateSelected = { year, monthZero, day ->
                                        selectedYear = year
                                        selectedMonth = monthZero
                                        selectedDay = day
                                        activePicker = LecturePickerMode.NONE
                                    }
                                )
                            }

                            // Start & End Time pills
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                TimePillBox(
                                    label = stringResource(R.string.lecture_start_time),
                                    value = String.format(Locale.US, "%02d:%02d", startHour, startMinute),
                                    active = activePicker == LecturePickerMode.START_TIME,
                                    modifier = Modifier.weight(1f),
                                    testTag = "lecture_start_time_pill",
                                    onClick = {
                                        activePicker = if (activePicker == LecturePickerMode.START_TIME) {
                                            LecturePickerMode.NONE
                                        } else {
                                            LecturePickerMode.START_TIME
                                        }
                                    }
                                )
                                TimePillBox(
                                    label = stringResource(R.string.lecture_end_time),
                                    value = String.format(Locale.US, "%02d:%02d", endHour, endMinute),
                                    active = activePicker == LecturePickerMode.END_TIME,
                                    modifier = Modifier.weight(1f),
                                    testTag = "lecture_end_time_pill",
                                    onClick = {
                                        activePicker = if (activePicker == LecturePickerMode.END_TIME) {
                                            LecturePickerMode.NONE
                                        } else {
                                            LecturePickerMode.END_TIME
                                        }
                                    }
                                )
                            }

                            AnimatedVisibility(
                                visible = activePicker == LecturePickerMode.START_TIME,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                LiquidGlassTimeWheelPopover(
                                    hour24 = startHour,
                                    minute = startMinute,
                                    onTimeChanged = { h, m ->
                                        startHour = h
                                        startMinute = m
                                    }
                                )
                            }

                            AnimatedVisibility(
                                visible = activePicker == LecturePickerMode.END_TIME,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                LiquidGlassTimeWheelPopover(
                                    hour24 = endHour,
                                    minute = endMinute,
                                    onTimeChanged = { h, m ->
                                        endHour = h
                                        endMinute = m
                                    }
                                )
                            }

                            // Duration summary or warning
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isTimeRangeValid) c.primaryContainer else c.dangerSoft)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    EmeAnimatedIcon(
                                        kind = if (isTimeRangeValid) EmeIconKind.CLOCK else EmeIconKind.WARNING,
                                        contentDescription = null,
                                        tint = if (isTimeRangeValid) c.primaryBright else c.danger,
                                        size = 18.dp
                                    )
                                    Text(
                                        text = if (isTimeRangeValid) {
                                            val h = durationMinutes / 60
                                            val m = durationMinutes % 60
                                            val label = when {
                                                h > 0 && m > 0 -> "$h s $m daq"
                                                h > 0 -> "$h soat"
                                                else -> "$m daq"
                                            }
                                            "${stringResource(R.string.lecture_duration_label)}: $label"
                                        } else {
                                            stringResource(R.string.lecture_invalid_time)
                                        },
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp
                                        ),
                                        color = if (isTimeRangeValid) c.primaryBright else c.danger
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                }

                // Sticky bottom save capsule
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Button(
                        onClick = {
                            if (isTimeRangeValid) {
                                onSave(
                                    existingLecture?.id ?: 0L,
                                    title,
                                    note,
                                    startMillis,
                                    endMillis
                                )
                            }
                        },
                        enabled = isTimeRangeValid,
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.primary,
                            contentColor = c.onPrimary,
                            disabledContainerColor = c.switchTrackOff,
                            disabledContentColor = c.textDisabled
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .shadow(
                                elevation = if (isTimeRangeValid) 12.dp else 0.dp,
                                shape = RoundedCornerShape(28.dp),
                                ambientColor = c.primary.copy(alpha = 0.45f),
                                spotColor = c.primary.copy(alpha = 0.45f)
                            )
                            .testTag("lecture_save_button")
                    ) {
                        Text(
                            text = stringResource(R.string.action_save),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && existingLecture != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = c.dialogContainer,
            title = {
                Text(
                    text = "Ma'ruzani o'chirish",
                    color = c.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "\"${existingLecture.title}\" jadvaldan o'chirilsinmi?",
                    color = c.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(existingLecture)
                    }
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = c.danger,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = c.textSecondary
                    )
                }
            }
        )
    }
}

@Composable
private fun PickerPillRow(
    iconKind: EmeIconKind,
    label: String,
    value: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val c = EmeThemeTokens.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = if (active) c.primaryContainer else c.glassSurfaceInner,
        border = BorderStroke(1.dp, if (active) c.primaryBorder else c.hairline),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EmeAnimatedIcon(
                    kind = iconKind,
                    contentDescription = null,
                    tint = if (active) c.primaryBright else c.textSecondary,
                    size = 19.dp
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = c.textSecondary
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.5.sp
                ),
                color = if (active) c.primaryBright else c.textPrimary
            )
        }
    }
}

@Composable
private fun TimePillBox(
    label: String,
    value: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit
) {
    val c = EmeThemeTokens.colors
    Surface(
        modifier = modifier
            .height(74.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        color = if (active) c.primaryContainer else c.glassSurfaceInner,
        border = BorderStroke(1.dp, if (active) c.primaryBorder else c.hairline),
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                color = if (active) c.primaryBright else c.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = if (active) c.primaryBright else c.textPrimary
            )
        }
    }
}
