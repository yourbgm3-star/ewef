package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ReminderEntity
import com.example.data.ReminderPriority
import com.example.data.ReminderType
import com.example.data.RepeatMode
import com.example.ui.components.EmeCard
import com.example.ui.components.EmeSegmentedControl
import com.example.ui.components.EmeAnimatedIcon
import com.example.ui.components.EmeIconKind
import com.example.ui.components.GlassCircleButton
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassCalendarPopover
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.LiquidGlassTimeWheelPopover
import com.example.ui.theme.BodyFontFamily
import com.example.ui.theme.EmeThemeTokens
import com.example.util.UzbekDateUtils
import com.example.util.UzbekNaturalParser
import java.util.Calendar

private enum class ActiveDateTimePopover {
    NONE, DATE, TIME
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditScreen(
    existingReminder: ReminderEntity?,
    onBack: () -> Unit,
    onSave: (
        existingId: Long,
        title: String,
        note: String,
        triggerTimeMillis: Long,
        type: ReminderType,
        priority: ReminderPriority,
        repeatMode: RepeatMode,
        weeklyDays: Set<Int>,
        preRemindDays: Set<Int>
    ) -> Unit,
    onDelete: (ReminderEntity) -> Unit,
    onStartFocus: ((ReminderEntity) -> Unit)? = null
) {
    val c = EmeThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    val isEditing = existingReminder != null && existingReminder.id > 0L

    var rawInput by remember(existingReminder) {
        mutableStateOf(existingReminder?.title ?: "")
    }
    var noteInput by remember(existingReminder) {
        mutableStateOf(existingReminder?.note ?: "")
    }
    var manualDateTimeMillis by remember(existingReminder) {
        mutableStateOf(existingReminder?.triggerTimeMillis)
    }
    var isDateTimeExpanded by remember(existingReminder) {
        mutableStateOf(existingReminder != null)
    }
    var activePopover by remember { mutableStateOf(ActiveDateTimePopover.NONE) }

    var selectedType by remember(existingReminder) {
        mutableStateOf(existingReminder?.reminderType ?: ReminderType.LESSON)
    }
    var userTouchedType by remember(existingReminder) {
        mutableStateOf(isEditing)
    }
    var selectedPriority by remember(existingReminder) {
        mutableStateOf(existingReminder?.reminderPriority ?: ReminderPriority.NORMAL)
    }
    var selectedRepeat by remember(existingReminder) {
        mutableStateOf(existingReminder?.repeat ?: RepeatMode.ONCE)
    }
    var weeklyDays by remember(existingReminder) {
        mutableStateOf(
            existingReminder?.weeklyDays?.takeIf { it.isNotEmpty() }
                ?: setOf(UzbekDateUtils.isoDayOfWeek(Calendar.getInstance()))
        )
    }
    var preRemindDays by remember(existingReminder) {
        mutableStateOf(existingReminder?.preRemindDays ?: emptySet())
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    BackHandler {
        if (activePopover != ActiveDateTimePopover.NONE) {
            activePopover = ActiveDateTimePopover.NONE
        } else {
            onBack()
        }
    }

    val parsed = remember(rawInput) { UzbekNaturalParser.parse(rawInput) }
    val defaultSlotMillis = remember { UzbekDateUtils.suggestNextSlotMillis() }
    val effectiveDateTimeMillis = manualDateTimeMillis ?: parsed.triggerTimeMillis
    val resolvedMillisForPicker = effectiveDateTimeMillis ?: defaultSlotMillis
    val effectiveType = if (!userTouchedType && parsed.detectedType != null) {
        parsed.detectedType
    } else {
        selectedType
    }
    val canSave = rawInput.trim().isNotEmpty()

    val chevronRotation by animateFloatAsState(
        targetValue = if (isDateTimeExpanded) 90f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "dt_chevron"
    )

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header Bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    GlassCircleButton(
                        iconKind = EmeIconKind.CHEVRON_LEFT,
                        contentDescription = "Orqaga",
                        onClick = onBack,
                        testTag = "add_back_button",
                        modifier = Modifier.align(Alignment.CenterStart)
                    )

                    Text(
                        text = stringResource(if (isEditing) R.string.title_edit else R.string.title_add),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        ),
                        color = c.textPrimary,
                        modifier = Modifier.align(Alignment.Center)
                    )

                    if (isEditing) {
                        GlassCircleButton(
                            iconKind = EmeIconKind.TRASH,
                            contentDescription = stringResource(R.string.action_delete),
                            onClick = { showDeleteConfirm = true },
                            testTag = "edit_delete_button",
                            modifier = Modifier.align(Alignment.CenterEnd)
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 8.dp,
                        bottom = 116.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // Smart Input + Note + Inline Date & Time Pills Card
                    item {
                        EmeCard(cornerRadius = 24.dp) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 16.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    EmeAnimatedIcon(
                                        kind = EmeIconKind.EDIT,
                                        tint = c.primaryBright,
                                        size = 22.dp,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Box {
                                            if (rawInput.isEmpty()) {
                                                Text(
                                                    text = stringResource(R.string.input_placeholder),
                                                    color = c.textSecondary.copy(alpha = 0.72f),
                                                    fontSize = 20.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                            BasicTextField(
                                                value = rawInput,
                                                onValueChange = { rawInput = it },
                                                textStyle = TextStyle(
                                                    color = c.textPrimary,
                                                    fontSize = 20.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    fontFamily = BodyFontFamily
                                                ),
                                                cursorBrush = SolidColor(c.primaryBright),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("add_title_input")
                                            )
                                        }

                                        Spacer(Modifier.height(8.dp))

                                        if (parsed.triggerTimeMillis != null && manualDateTimeMillis == null) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = c.primaryContainer,
                                                onClick = {
                                                    manualDateTimeMillis = parsed.triggerTimeMillis
                                                    rawInput = parsed.cleanTitle
                                                    parsed.detectedType?.let {
                                                        selectedType = it
                                                        userTouchedType = true
                                                    }
                                                }
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                ) {
                                                    EmeAnimatedIcon(
                                                        kind = EmeIconKind.STAR,
                                                        tint = c.primaryBright,
                                                        size = 13.dp
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        text = "${parsed.cleanTitle} · ${UzbekDateUtils.formatDateTimeSummary(parsed.triggerTimeMillis)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = c.primaryBright
                                                    )
                                                }
                                            }
                                        } else {
                                            Text(
                                                text = stringResource(R.string.input_helper),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = c.textSecondary
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(color = c.hairline, thickness = 0.8.dp)

                                // Optional Note Field
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    EmeAnimatedIcon(
                                        kind = EmeIconKind.NOTES,
                                        tint = c.textTertiary,
                                        size = 19.dp
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Box(modifier = Modifier.weight(1f)) {
                                        if (noteInput.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.note_placeholder),
                                                color = c.textTertiary,
                                                fontSize = 15.sp
                                            )
                                        }
                                        BasicTextField(
                                            value = noteInput,
                                            onValueChange = { noteInput = it },
                                            singleLine = true,
                                            textStyle = TextStyle(
                                                color = c.textPrimary,
                                                fontSize = 15.sp,
                                                fontFamily = BodyFontFamily
                                            ),
                                            cursorBrush = SolidColor(c.primaryBright),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("add_note_input")
                                        )
                                    }
                                }

                                HorizontalDivider(color = c.hairline, thickness = 0.8.dp)

                                // Sana va vaqt Header Row (matching screenshots 165630 & 165621)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (!isDateTimeExpanded) {
                                                if (manualDateTimeMillis == null) {
                                                    manualDateTimeMillis = resolvedMillisForPicker
                                                }
                                                isDateTimeExpanded = true
                                                activePopover = ActiveDateTimePopover.DATE
                                            } else {
                                                if (activePopover != ActiveDateTimePopover.NONE) {
                                                    activePopover = ActiveDateTimePopover.NONE
                                                } else {
                                                    isDateTimeExpanded = false
                                                }
                                            }
                                        }
                                        .padding(horizontal = 16.dp, vertical = 15.dp)
                                        .testTag("add_datetime_row"),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.label_date_time),
                                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                                        color = c.textPrimary
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = if (effectiveDateTimeMillis != null) {
                                                UzbekDateUtils.formatDateTimeSummary(effectiveDateTimeMillis)
                                            } else {
                                                stringResource(R.string.label_not_selected)
                                            },
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontWeight = if (effectiveDateTimeMillis != null) {
                                                    FontWeight.Medium
                                                } else {
                                                    FontWeight.Normal
                                                }
                                            ),
                                            color = if (effectiveDateTimeMillis != null) c.primaryBright else c.textSecondary
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        EmeAnimatedIcon(
                                            kind = EmeIconKind.CHEVRON_RIGHT,
                                            tint = if (effectiveDateTimeMillis != null) c.primaryBright else c.textTertiary,
                                            size = 18.dp,
                                            modifier = Modifier.rotate(chevronRotation)
                                        )
                                    }
                                }

                                // Expandable Inline Pill Row: [Bugun]   [5:00 PM]
                                AnimatedVisibility(
                                    visible = isDateTimeExpanded,
                                    enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                                    exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            // Date Pill (Left)
                                            val isDateOpen = activePopover == ActiveDateTimePopover.DATE
                                            DateTimeTriggerPill(
                                                text = UzbekDateUtils.formatShortDateLabel(resolvedMillisForPicker),
                                                isActive = isDateOpen,
                                                testTag = "pill_date_picker",
                                                onClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (manualDateTimeMillis == null) {
                                                        manualDateTimeMillis = resolvedMillisForPicker
                                                    }
                                                    activePopover = if (isDateOpen) {
                                                        ActiveDateTimePopover.NONE
                                                    } else {
                                                        ActiveDateTimePopover.DATE
                                                    }
                                                }
                                            )

                                            // Time Pill (Right) — 12h AM/PM pill matching screenshot
                                            val isTimeOpen = activePopover == ActiveDateTimePopover.TIME
                                            DateTimeTriggerPill(
                                                text = UzbekDateUtils.formatTime12Hour(resolvedMillisForPicker),
                                                isActive = isTimeOpen,
                                                testTag = "pill_time_picker",
                                                onClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (manualDateTimeMillis == null) {
                                                        manualDateTimeMillis = resolvedMillisForPicker
                                                    }
                                                    activePopover = if (isTimeOpen) {
                                                        ActiveDateTimePopover.NONE
                                                    } else {
                                                        ActiveDateTimePopover.TIME
                                                    }
                                                }
                                            )
                                        }

                                        // Quick One-Tap Time Suggestion Chips
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            QuickTimeChip(stringResource(R.string.quick_30m)) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                manualDateTimeMillis = System.currentTimeMillis() + 30 * 60_000L
                                                activePopover = ActiveDateTimePopover.NONE
                                            }
                                            QuickTimeChip(stringResource(R.string.quick_1h)) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                manualDateTimeMillis = System.currentTimeMillis() + 60 * 60_000L
                                                activePopover = ActiveDateTimePopover.NONE
                                            }
                                            QuickTimeChip(stringResource(R.string.quick_tmr_morning)) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                manualDateTimeMillis = tomorrowAt(9, 0)
                                                activePopover = ActiveDateTimePopover.NONE
                                            }
                                            QuickTimeChip(stringResource(R.string.quick_tmr_evening)) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                manualDateTimeMillis = tomorrowAt(19, 0)
                                                activePopover = ActiveDateTimePopover.NONE
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Turi
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = stringResource(R.string.label_type),
                                style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp),
                                color = c.textPrimary
                            )
                            EmeSegmentedControl(
                                options = ReminderType.entries.map { it.label },
                                selectedIndex = ReminderType.entries.indexOf(effectiveType),
                                onSelect = { idx ->
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedType = ReminderType.entries[idx]
                                    userTouchedType = true
                                },
                                testTagPrefix = "type_segment"
                            )
                        }
                    }

                    // Muhimlik
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = stringResource(R.string.label_priority),
                                style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp),
                                color = c.textPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ReminderPriority.entries.forEach { priority ->
                                    val selected = priority == selectedPriority
                                    val borderColor by animateColorAsState(
                                        targetValue = if (selected) c.primaryBorder else c.hairline,
                                        label = "prio_border"
                                    )
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("priority_${priority.name.lowercase()}"),
                                        shape = RoundedCornerShape(20.dp),
                                        color = if (selected) c.primaryContainer else c.glassSurface,
                                        border = BorderStroke(if (selected) 1.5.dp else 0.9.dp, borderColor),
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedPriority = priority
                                        }
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp)
                                        ) {
                                            Text(
                                                text = priority.label,
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 16.sp
                                                ),
                                                color = if (selected) c.primaryBright else c.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = priority.subtitle,
                                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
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

                    // Takrorlanish
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = stringResource(R.string.label_repeat),
                                style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp),
                                color = c.textPrimary
                            )

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RepeatMode.entries.forEachIndexed { idx, mode ->
                                    val selected = mode == selectedRepeat
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = if (selected) c.primaryContainer else c.glassSurface,
                                        border = BorderStroke(
                                            if (selected) 1.4.dp else 0.9.dp,
                                            if (selected) c.primaryBorder else c.hairline
                                        ),
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedRepeat = mode
                                        },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("repeat_segment_$idx")
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = mode.label,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                    fontSize = 14.sp
                                                ),
                                                color = if (selected) c.primaryBright else c.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(visible = selectedRepeat == RepeatMode.WEEKLY) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    UzbekDateUtils.weekDaysShort.forEachIndexed { idx, label ->
                                        val isoDay = idx + 1
                                        val checked = isoDay in weeklyDays
                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("weekday_chip_$isoDay"),
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (checked) c.primary else c.glassSurface,
                                            border = BorderStroke(
                                                0.9.dp,
                                                if (checked) c.primary else c.hairline
                                            ),
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                weeklyDays = if (checked && weeklyDays.size > 1) {
                                                    weeklyDays - isoDay
                                                } else {
                                                    weeklyDays + isoDay
                                                }
                                            }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontWeight = FontWeight.SemiBold
                                                    ),
                                                    color = if (checked) Color.White else c.textSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Oldindan eslatish
                    item {
                        EmeCard(cornerRadius = 24.dp) {
                            Column {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                                    Text(
                                        text = stringResource(R.string.label_pre_reminder),
                                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                                        color = c.textPrimary
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = stringResource(R.string.sub_pre_reminder),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = c.textSecondary
                                    )
                                }

                                HorizontalDivider(color = c.hairline, thickness = 0.8.dp)

                                FlowRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        7 to stringResource(R.string.pre_7_days),
                                        3 to stringResource(R.string.pre_3_days),
                                        1 to stringResource(R.string.pre_1_day)
                                    ).forEach { (days, label) ->
                                        val selected = days in preRemindDays
                                        Surface(
                                            shape = RoundedCornerShape(22.dp),
                                            color = if (selected) c.primaryContainer else c.badgePillBg,
                                            border = BorderStroke(
                                                1.dp,
                                                if (selected) c.primaryBorder else Color.Transparent
                                            ),
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                preRemindDays = if (selected) {
                                                    preRemindDays - days
                                                } else {
                                                    preRemindDays + days
                                                }
                                            },
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("preremind_$days")
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(horizontal = 18.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                        fontSize = 14.sp
                                                    ),
                                                    color = if (selected) c.primaryBright else c.textPrimary.copy(alpha = 0.82f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (isEditing && onStartFocus != null) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = c.primaryContainer,
                                border = BorderStroke(1.dp, c.primaryBorder.copy(alpha = 0.55f)),
                                onClick = { onStartFocus(existingReminder) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("edit_start_focus_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    EmeAnimatedIcon(
                                        kind = EmeIconKind.FOCUS_TIMER,
                                        tint = c.primaryBright,
                                        size = 20.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.focus_start_from_reminder),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp
                                        ),
                                        color = c.primaryBright
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Sticky Bottom Glass Save Capsule
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                LiquidGlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    containerColor = c.glassBarBgTop,
                    elevation = if (c.isDark) 12.dp else 10.dp
                ) {
                    Button(
                        onClick = {
                            val finalTitle = if (manualDateTimeMillis == null && parsed.triggerTimeMillis != null) {
                                parsed.cleanTitle
                            } else {
                                rawInput.trim()
                            }
                            val finalTime = effectiveDateTimeMillis ?: resolvedMillisForPicker
                            onSave(
                                existingReminder?.id ?: 0L,
                                finalTitle,
                                noteInput.trim(),
                                finalTime,
                                effectiveType,
                                selectedPriority,
                                selectedRepeat,
                                weeklyDays,
                                preRemindDays
                            )
                        },
                        enabled = canSave,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(6.dp)
                            .height(54.dp)
                            .testTag("add_save_button"),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.primary,
                            contentColor = c.onPrimary,
                            disabledContainerColor = c.switchTrackOff,
                            disabledContentColor = c.textDisabled
                        )
                    ) {
                        EmeAnimatedIcon(
                            kind = EmeIconKind.CHECK,
                            tint = if (canSave) c.onPrimary else c.textDisabled,
                            size = 20.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_save),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            // Floating Frosted Glass Date Calendar & 3D Drum Wheel Time Popover Overlay
            // Matching reference screenshots 165630 & 165621!
            AnimatedVisibility(
                visible = activePopover != ActiveDateTimePopover.NONE,
                enter = fadeIn() + scaleIn(
                    initialScale = 0.90f,
                    transformOrigin = TransformOrigin(0.5f, 0.25f),
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ),
                exit = fadeOut() + scaleOut(
                    targetScale = 0.92f,
                    transformOrigin = TransformOrigin(0.5f, 0.25f)
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = if (c.isDark) 0.76f else 0.45f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            activePopover = ActiveDateTimePopover.NONE
                        }
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { /* consume tap inside popover */ },
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Floating Date / Time Switcher Pill Bar directly above the popover
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DateTimeTriggerPill(
                                text = UzbekDateUtils.formatShortDateLabel(resolvedMillisForPicker),
                                isActive = activePopover == ActiveDateTimePopover.DATE,
                                testTag = "overlay_pill_date",
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    activePopover = ActiveDateTimePopover.DATE
                                }
                            )
                            DateTimeTriggerPill(
                                text = UzbekDateUtils.formatTime12Hour(resolvedMillisForPicker),
                                isActive = activePopover == ActiveDateTimePopover.TIME,
                                testTag = "overlay_pill_time",
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    activePopover = ActiveDateTimePopover.TIME
                                }
                            )
                        }

                        AnimatedContent(
                            targetState = activePopover,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "popover_switch"
                        ) { mode ->
                            when (mode) {
                                ActiveDateTimePopover.DATE -> {
                                    LiquidGlassCalendarPopover(
                                        selectedMillis = resolvedMillisForPicker,
                                        onDateSelected = { year, month, day ->
                                            val cal = Calendar.getInstance().apply {
                                                timeInMillis = resolvedMillisForPicker
                                                set(Calendar.YEAR, year)
                                                set(Calendar.MONTH, month)
                                                set(Calendar.DAY_OF_MONTH, day)
                                                set(Calendar.SECOND, 0)
                                                set(Calendar.MILLISECOND, 0)
                                            }
                                            manualDateTimeMillis = cal.timeInMillis
                                        }
                                    )
                                }
                                ActiveDateTimePopover.TIME -> {
                                    val cal = remember(resolvedMillisForPicker) {
                                        Calendar.getInstance().apply { timeInMillis = resolvedMillisForPicker }
                                    }
                                    LiquidGlassTimeWheelPopover(
                                        hour24 = cal.get(Calendar.HOUR_OF_DAY),
                                        minute = cal.get(Calendar.MINUTE),
                                        onTimeChanged = { newHour24, newMinute ->
                                            val updated = Calendar.getInstance().apply {
                                                timeInMillis = resolvedMillisForPicker
                                                set(Calendar.HOUR_OF_DAY, newHour24)
                                                set(Calendar.MINUTE, newMinute)
                                                set(Calendar.SECOND, 0)
                                                set(Calendar.MILLISECOND, 0)
                                            }
                                            manualDateTimeMillis = updated.timeInMillis
                                        }
                                    )
                                }
                                ActiveDateTimePopover.NONE -> Unit
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && existingReminder != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = c.dialogContainer,
            title = { Text(stringResource(R.string.delete_confirm_title), color = c.textPrimary) },
            text = { Text(stringResource(R.string.delete_confirm_message), color = c.textSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(existingReminder)
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = c.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel), color = c.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun DateTimeTriggerPill(
    text: String,
    isActive: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val c = EmeThemeTokens.colors
    Surface(
        shape = CircleShape,
        color = if (c.isDark) {
            if (isActive) Color(0xFF282B36) else Color(0xFF23242A)
        } else {
            if (isActive) c.primaryContainer else Color.White.copy(alpha = 0.85f)
        },
        border = BorderStroke(
            width = 0.9.dp,
            color = if (isActive) c.primaryBorder.copy(alpha = 0.55f) else c.glassRimTop
        ),
        onClick = onClick,
        modifier = Modifier
            .height(48.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 16.sp
                ),
                color = if (isActive) c.primaryBright else c.textPrimary
            )
        }
    }
}

@Composable
private fun QuickTimeChip(
    label: String,
    onClick: () -> Unit
) {
    val c = EmeThemeTokens.colors
    Surface(
        shape = CircleShape,
        color = c.glassSurfaceInner,
        border = BorderStroke(0.8.dp, c.hairline),
        onClick = onClick,
        modifier = Modifier.height(48.dp)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium, fontSize = 12.sp),
                color = c.textSecondary
            )
        }
    }
}

private fun tomorrowAt(hour: Int, minute: Int): Long {
    return Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, 1)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}
