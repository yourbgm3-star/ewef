package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.TimetableDocumentEntity
import com.example.data.TimetableEntryEntity
import com.example.timetable.IssueSeverity
import com.example.timetable.TimetableExtractionResult
import com.example.timetable.TimetableWeekdays
import com.example.timetable.WeekCycleEngine
import com.example.timetable.WeekType
import com.example.ui.components.EmeAnimatedIcon
import com.example.ui.components.EmeCard
import com.example.ui.components.EmeIconKind
import com.example.ui.components.EmeSegmentedControl
import com.example.ui.theme.EmeThemeTokens
import com.example.ui.viewmodel.TimetableUiState
import com.example.util.UzbekDateUtils
import java.util.Locale

@Composable
fun TimetableContent(
    uiState: TimetableUiState,
    activeDocument: TimetableDocumentEntity?,
    entries: List<TimetableEntryEntity>,
    onPickDocx: () -> Unit,
    onGroupCodeChange: (String) -> Unit,
    onExtractOrReprocess: () -> Unit,
    onConfirmPreview: () -> Unit,
    onCancelPreview: () -> Unit,
    onSelectDate: (Int, Int, Int) -> Unit,
    onShiftWeek: (Int) -> Unit,
    onJumpToToday: () -> Unit,
    onSetDailyView: (Boolean) -> Unit,
    onUpdateDraftReminder: (Boolean, Int, Int) -> Unit,
    onUpdateActiveReminder: (Boolean, Int, Int) -> Unit,
    onPreviewBriefing: () -> Unit,
    onVerifyEntryClick: (TimetableEntryEntity) -> Unit,
    onSaveEntryCorrection: (TimetableEntryEntity) -> Unit,
    onDismissVerification: () -> Unit,
    onDeleteDocument: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = EmeThemeTokens.colors
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showActiveTimePicker by remember { mutableStateOf(false) }
    var showDraftTimePicker by remember { mutableStateOf(false) }

    val selectedIsoWeekday = remember(uiState.selectedYear, uiState.selectedMonth, uiState.selectedDay) {
        WeekCycleEngine.isoDayOfWeek(uiState.selectedYear, uiState.selectedMonth, uiState.selectedDay)
    }

    val resolvedWeekType = remember(
        activeDocument,
        uiState.selectedYear,
        uiState.selectedMonth,
        uiState.selectedDay
    ) {
        if (activeDocument == null) WeekType.SURAT
        else WeekCycleEngine.resolveWeekType(
            anchorMondayEpochDay = activeDocument.anchorMondayEpochDay,
            initialWeekType = activeDocument.parsedInitialWeekType,
            targetYear = uiState.selectedYear,
            targetMonthZeroBased = uiState.selectedMonth,
            targetDayOfMonth = uiState.selectedDay
        )
    }

    val weekFilteredEntries = remember(entries, resolvedWeekType) {
        entries.filter { WeekCycleEngine.lessonAppliesToWeek(it.parsedWeekType, resolvedWeekType) }
    }

    val dailyLessons = remember(weekFilteredEntries, selectedIsoWeekday) {
        if (selectedIsoWeekday == 7) emptyList()
        else weekFilteredEntries.filter { it.weekdayIso == selectedIsoWeekday }
    }

    val groupedWeekByDay = remember(weekFilteredEntries) {
        weekFilteredEntries.groupBy { it.weekdayIso }
    }

    val ambiguousCount = remember(entries) { entries.count { it.isAmbiguous } }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // When no active timetable exists yet, keep upload/intro right at the top
        if (activeDocument == null) {
            item(key = "tt_doc_card_top") {
                DocumentControlCard(
                    uiState = uiState,
                    activeDocument = null,
                    onPickDocx = onPickDocx,
                    onGroupCodeChange = onGroupCodeChange,
                    onExtractOrReprocess = onExtractOrReprocess,
                    onDeleteClick = { showDeleteConfirm = true }
                )
            }
        }

        // Processing indicator
        if (uiState.isProcessing) {
            item(key = "tt_progress") {
                EmeCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = uiState.processingMessage.ifBlank { "Tahlil qilinmoqda..." },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = c.textPrimary
                        )
                        LinearProgressIndicator(
                            progress = { uiState.processingProgress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = c.primaryBright,
                            trackColor = c.hairline
                        )
                    }
                }
            }
        }

        // Non-destructive error banner
        if (!uiState.errorMessage.isNullOrBlank()) {
            item(key = "tt_error") {
                EmeCard(borderColor = c.danger.copy(alpha = 0.5f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        EmeAnimatedIcon(
                            kind = EmeIconKind.ERROR,
                            tint = c.danger,
                            size = 22.dp
                        )
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = c.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismissError) {
                            Text("OK", color = c.danger, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Preview confirmation card (shows detected Maxraj/Surat hafta + evening reminder picker)
        val preview = uiState.pendingPreview
        if (preview != null) {
            item(key = "tt_preview") {
                PreviewConfirmationCard(
                    fileName = uiState.pendingFileName ?: "jadval.docx",
                    preview = preview,
                    hasExisting = activeDocument != null,
                    reminderEnabled = uiState.draftReminderEnabled,
                    reminderHour = uiState.draftReminderHour,
                    reminderMinute = uiState.draftReminderMinute,
                    onToggleReminder = { onUpdateDraftReminder(it, uiState.draftReminderHour, uiState.draftReminderMinute) },
                    onPickReminderTime = { showDraftTimePicker = true },
                    onConfirm = onConfirmPreview,
                    onCancel = onCancelPreview
                )
            }
        }

        if (activeDocument != null) {
            // 1. Exclusive optical glass 7-day calendar strip with automatic "Maxraj hafta" / "Surat hafta" badge
            item(key = "tt_week_calendar") {
                TimetableWeekCalendarCard(
                    selectedYear = uiState.selectedYear,
                    selectedMonth = uiState.selectedMonth,
                    selectedDay = uiState.selectedDay,
                    anchorMondayEpochDay = activeDocument.anchorMondayEpochDay,
                    initialWeekType = activeDocument.parsedInitialWeekType,
                    entries = entries,
                    onSelectDate = onSelectDate,
                    onShiftWeek = onShiftWeek,
                    onJumpToToday = onJumpToToday
                )
            }

            // 2. Daily / Weekly view toggle
            item(key = "tt_view_mode") {
                EmeSegmentedControl(
                    options = listOf("Kunlik", "Haftalik"),
                    selectedIndex = if (uiState.isDailyView) 0 else 1,
                    onSelect = { onSetDailyView(it == 0) },
                    testTagPrefix = "tt_view_mode"
                )
            }

            // 3. Ambiguous entries alert if any exist
            if (ambiguousCount > 0) {
                item(key = "tt_ambiguous_banner") {
                    EmeCard(borderColor = c.warning.copy(alpha = 0.5f)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            EmeAnimatedIcon(
                                kind = EmeIconKind.WARNING,
                                tint = c.warning,
                                size = 20.dp
                            )
                            Text(
                                text = "$ambiguousCount ta darsni tekshiring — kartani bosib tasdiqlang.",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                color = c.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 4. Schedule content (Daily agenda vs Weekly overview for selected week)
            if (uiState.isDailyView) {
                item(key = "tt_daily_header") {
                    val monthName = UzbekDateUtils.monthsFull.getOrNull(uiState.selectedMonth)?.lowercase().orEmpty()
                    val dayName = TimetableWeekdays.labelForIso(selectedIsoWeekday)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$dayName, ${uiState.selectedDay}-$monthName",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = c.textPrimary
                        )
                        Text(
                            text = if (dailyLessons.isEmpty()) "Dam olish" else "${dailyLessons.size} ta dars",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                            color = c.textSecondary
                        )
                    }
                }

                if (dailyLessons.isEmpty()) {
                    item(key = "tt_daily_empty") {
                        EmeCard(cornerRadius = 24.dp) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(CircleShape)
                                        .background(c.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    EmeAnimatedIcon(
                                        kind = EmeIconKind.SUN,
                                        tint = c.primaryBright,
                                        size = 25.dp
                                    )
                                }
                                Text(
                                    text = if (selectedIsoWeekday == 7) "Yakshanba — dars yo'q" else "Bu kunda dars yo'q",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = c.textPrimary
                                )
                                Text(
                                    text = "${resolvedWeekType.label} bo'yicha dars belgilanmagan",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(dailyLessons, key = { "daily_${it.id}" }) { lesson ->
                        ExclusiveDailyLessonCard(
                            lesson = lesson,
                            onClick = { onVerifyEntryClick(lesson) }
                        )
                    }
                }
            } else {
                for (dayIso in TimetableWeekdays.orderedIso) {
                    val dayLessons = groupedWeekByDay[dayIso].orEmpty()
                    item(key = "tt_day_$dayIso") {
                        WeekdaySectionCard(
                            weekdayLabel = TimetableWeekdays.labelForIso(dayIso),
                            lessons = dayLessons,
                            onEntryClick = onVerifyEntryClick
                        )
                    }
                }
            }

            // 5. Next-day full-screen timetable briefing reminder card
            item(key = "tt_briefing_reminder") {
                NextDayBriefingReminderCard(
                    enabled = activeDocument.reminderEnabled,
                    hour = activeDocument.reminderHour,
                    minute = activeDocument.reminderMinute,
                    onToggleEnabled = { enabled ->
                        onUpdateActiveReminder(enabled, activeDocument.reminderHour, activeDocument.reminderMinute)
                    },
                    onPickTimeClick = { showActiveTimePicker = true },
                    onPreviewClick = onPreviewBriefing
                )
            }

            // 6. Document management card tucked cleanly at the bottom
            item(key = "tt_doc_card_bottom") {
                DocumentControlCard(
                    uiState = uiState,
                    activeDocument = activeDocument,
                    onPickDocx = onPickDocx,
                    onGroupCodeChange = onGroupCodeChange,
                    onExtractOrReprocess = onExtractOrReprocess,
                    onDeleteClick = { showDeleteConfirm = true }
                )
            }
        } else if (preview == null && !uiState.isProcessing) {
            item(key = "tt_empty_intro") {
                EmeCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 30.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(c.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            EmeAnimatedIcon(
                                kind = EmeIconKind.CALENDAR,
                                tint = c.primaryBright,
                                size = 28.dp
                            )
                        }
                        Text(
                            text = "Dars jadvalingizni yuklang",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            ),
                            color = c.textPrimary
                        )
                        Text(
                            text = "DOCX jadvalini tanlang va guruh kodingizni kiriting (masalan: 4D24).",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                            color = c.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }

    // Time wheel picker for active briefing reminder
    if (showActiveTimePicker && activeDocument != null) {
        BriefingTimePickerDialog(
            initialHour = activeDocument.reminderHour,
            initialMinute = activeDocument.reminderMinute,
            onDismiss = { showActiveTimePicker = false },
            onSave = { h, m ->
                showActiveTimePicker = false
                onUpdateActiveReminder(true, h, m)
            }
        )
    }

    // Time wheel picker for draft briefing reminder during upload confirmation
    if (showDraftTimePicker) {
        BriefingTimePickerDialog(
            initialHour = uiState.draftReminderHour,
            initialMinute = uiState.draftReminderMinute,
            onDismiss = { showDraftTimePicker = false },
            onSave = { h, m ->
                showDraftTimePicker = false
                onUpdateDraftReminder(true, h, m)
            }
        )
    }

    // Verification & Manual Correction Dialog
    uiState.editingEntry?.let { entry ->
        VerifyLessonDialog(
            entry = entry,
            onDismiss = onDismissVerification,
            onSave = onSaveEntryCorrection
        )
    }

    if (showDeleteConfirm && activeDocument != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = c.dialogContainer,
            title = {
                Text(
                    text = "Jadvalni o'chirish",
                    color = c.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "\"${activeDocument.fileName}\" va ajratib olingan darslar o'chirilsinmi?",
                    color = c.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteDocument()
                    }
                ) {
                    Text("O'chirish", color = c.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Bekor qilish", color = c.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun DocumentControlCard(
    uiState: TimetableUiState,
    activeDocument: TimetableDocumentEntity?,
    onPickDocx: () -> Unit,
    onGroupCodeChange: (String) -> Unit,
    onExtractOrReprocess: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val c = EmeThemeTokens.colors
    EmeCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val shownFile = uiState.pendingFileName ?: activeDocument?.fileName
            if (shownFile != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.glassSurfaceInner)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EmeAnimatedIcon(
                        kind = EmeIconKind.DOCUMENT,
                        tint = c.primaryBright,
                        size = 20.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = shownFile,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            ),
                            color = c.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = if (uiState.pendingFileName != null) {
                            "Yangi fayl · Tasdiqlash kutilmoqda"
                        } else if (activeDocument != null) {
                            val dateStr = UzbekDateUtils.formatDateTimeCompact(activeDocument.processedAtMillis)
                            "${activeDocument.groupCode} · ${activeDocument.totalLessons} dars · $dateStr"
                        } else ""
                        if (meta.isNotEmpty()) {
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                color = c.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (activeDocument != null && uiState.pendingFileName == null) {
                        IconButton(
                            onClick = onDeleteClick,
                            modifier = Modifier.testTag("tt_delete_doc_button")
                        ) {
                            EmeAnimatedIcon(
                                kind = EmeIconKind.TRASH,
                                contentDescription = "O'chirish",
                                tint = c.textTertiary,
                                size = 20.dp
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = uiState.groupCodeInput,
                    onValueChange = onGroupCodeChange,
                    placeholder = {
                        Text(
                            text = "Guruh kodi (masalan: 4D24)",
                            color = c.textTertiary,
                            fontSize = 14.sp
                        )
                    },
                    leadingIcon = {
                        EmeAnimatedIcon(
                            kind = EmeIconKind.SCHOOL,
                            tint = c.textSecondary,
                            size = 19.dp
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.primary,
                        unfocusedBorderColor = c.hairline,
                        focusedTextColor = c.textPrimary,
                        unfocusedTextColor = c.textPrimary,
                        cursorColor = c.primary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tt_group_input")
                )

                Button(
                    onClick = onExtractOrReprocess,
                    enabled = !uiState.isProcessing,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.primary,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("tt_extract_button")
                ) {
                    EmeAnimatedIcon(
                        kind = EmeIconKind.REFRESH,
                        tint = Color.White,
                        size = 18.dp,
                        active = uiState.isProcessing
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (activeDocument != null && uiState.pendingDocxBytes == null) "Yangila" else "Ajrat",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }
            }

            OutlinedButton(
                onClick = onPickDocx,
                enabled = !uiState.isProcessing,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, c.primaryBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = c.primaryContainer.copy(alpha = 0.55f),
                    contentColor = c.primaryBright
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("tt_upload_docx_button")
            ) {
                EmeAnimatedIcon(
                    kind = EmeIconKind.UPLOAD,
                    tint = c.primaryBright,
                    size = 19.dp
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (activeDocument != null) "DOCX jadvalni almashtirish" else "DOCX jadval yuklash",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.5.sp
                )
            }
        }
    }
}

@Composable
private fun PreviewConfirmationCard(
    fileName: String,
    preview: TimetableExtractionResult,
    hasExisting: Boolean,
    reminderEnabled: Boolean,
    reminderHour: Int,
    reminderMinute: Int,
    onToggleReminder: (Boolean) -> Unit,
    onPickReminderTime: () -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val c = EmeThemeTokens.colors
    val detectedWeek = preview.detectedInitialWeekType
    val timeStr = String.format(Locale.US, "%02d:%02d", reminderHour, reminderMinute)

    EmeCard(borderColor = c.success.copy(alpha = 0.5f)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    EmeAnimatedIcon(
                        kind = EmeIconKind.CHECK_CIRCLE,
                        tint = c.success,
                        size = 20.dp
                    )
                    Text(
                        text = preview.normalizedGroupCode,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        ),
                        color = c.textPrimary
                    )
                }

                // Cleanly inform user simply "Maxraj hafta" or "Surat hafta" if present in the file
                if (detectedWeek != null) {
                    Surface(
                        shape = CircleShape,
                        color = if (detectedWeek == WeekType.MAXRAJ) c.warningSoft else c.primaryContainer,
                        border = BorderStroke(
                            0.9.dp,
                            if (detectedWeek == WeekType.MAXRAJ) c.warning.copy(alpha = 0.45f) else c.primaryBorder
                        )
                    ) {
                        Text(
                            text = detectedWeek.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            ),
                            color = if (detectedWeek == WeekType.MAXRAJ) c.warning else c.primaryBright,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Text(
                text = "$fileName · ${preview.lessons.size} ta dars topildi" +
                    if (preview.ambiguousCount > 0) " · ${preview.ambiguousCount} tekshirish kerak" else "",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary
            )

            // Evening next-day timetable reminder time picker right inside acceptance flow
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.glassSurfaceInner)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EmeAnimatedIcon(
                    kind = EmeIconKind.BELL,
                    tint = if (reminderEnabled) c.primaryBright else c.textTertiary,
                    size = 19.dp,
                    active = reminderEnabled
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ertangi darsni eslatish",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        ),
                        color = c.textPrimary
                    )
                    Text(
                        text = "To'liq ekranda ochiladi",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = c.textSecondary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (reminderEnabled) c.primaryContainer else c.glassSurface,
                    border = BorderStroke(0.9.dp, if (reminderEnabled) c.primaryBorder else c.hairline),
                    onClick = onPickReminderTime,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("tt_preview_time_pill")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = timeStr,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (reminderEnabled) c.primaryBright else c.textSecondary
                        )
                    }
                }
                Switch(
                    checked = reminderEnabled,
                    onCheckedChange = onToggleReminder,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = c.primary
                    ),
                    modifier = Modifier.testTag("tt_preview_reminder_switch")
                )
            }

            preview.issues.filter { it.severity != IssueSeverity.INFO }.take(2).forEach { issue ->
                Text(
                    text = "• ${issue.message}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (issue.severity == IssueSeverity.ERROR) c.danger else c.warning
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("tt_preview_cancel")
                ) {
                    Text("Bekor qilish", color = c.textSecondary)
                }
                Button(
                    onClick = onConfirm,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.success,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .testTag("tt_preview_save")
                ) {
                    Text(
                        text = if (hasExisting) "Almashtirish" else "Saqlash",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun WeekdaySectionCard(
    weekdayLabel: String,
    lessons: List<TimetableEntryEntity>,
    onEntryClick: (TimetableEntryEntity) -> Unit
) {
    val c = EmeThemeTokens.colors
    EmeCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = weekdayLabel,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    ),
                    color = c.textPrimary
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.badgePillBg)
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (lessons.isEmpty()) "Bo'sh kun" else "${lessons.size} ta dars",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                        color = if (lessons.isEmpty()) c.textTertiary else c.textSecondary
                    )
                }
            }

            if (lessons.isEmpty()) {
                Text(
                    text = "Bu kunda dars yo'q",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = c.textTertiary
                )
            } else {
                lessons.forEach { lesson ->
                    LessonRowItem(
                        lesson = lesson,
                        onClick = { onEntryClick(lesson) }
                    )
                }
            }
        }
    }
}

@Composable
private fun LessonRowItem(
    lesson: TimetableEntryEntity,
    onClick: () -> Unit
) {
    val c = EmeThemeTokens.colors
    val weekType = lesson.parsedWeekType

    val isFraction = weekType == WeekType.SURAT || weekType == WeekType.MAXRAJ
    val badgeColor = when (weekType) {
        WeekType.SURAT -> c.primaryContainer
        WeekType.MAXRAJ -> c.warningSoft
        WeekType.UNCERTAIN -> c.dangerSoft
        WeekType.BOTH -> c.glassSurfaceInner
    }
    val badgeTextColor = when (weekType) {
        WeekType.SURAT -> c.primaryBright
        WeekType.MAXRAJ -> c.warning
        WeekType.UNCERTAIN -> c.danger
        WeekType.BOTH -> c.textSecondary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.glassSurfaceInner)
            .border(
                width = if (lesson.isAmbiguous) 1.dp else 0.6.dp,
                color = if (lesson.isAmbiguous) c.warning.copy(alpha = 0.65f) else c.hairline,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(12.dp)
            .testTag("tt_lesson_${lesson.id}"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${lesson.periodNumber}-para",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp
                    ),
                    color = c.primaryBright
                )
                if (lesson.formattedTimeRange.isNotEmpty()) {
                    Text(
                        text = lesson.formattedTimeRange,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = c.textSecondary
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (lesson.isSpecialEvent) {
                    EmeAnimatedIcon(
                        kind = EmeIconKind.STAR,
                        contentDescription = "Maxsus tadbir",
                        tint = c.amber,
                        size = 14.dp
                    )
                }
                if (isFraction || weekType == WeekType.UNCERTAIN) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(badgeColor)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = when (weekType) {
                                WeekType.SURAT -> "Surat"
                                WeekType.MAXRAJ -> "Maxraj"
                                WeekType.UNCERTAIN -> "Tekshirish"
                                WeekType.BOTH -> ""
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.5.sp
                            ),
                            color = badgeTextColor
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = lesson.subject,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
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

        if (lesson.classroom.isNotBlank() || lesson.teacher.isNotBlank() || lesson.lessonType.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (lesson.classroom.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        EmeAnimatedIcon(
                            kind = EmeIconKind.LOCATION,
                            tint = c.textTertiary,
                            size = 13.dp
                        )
                        Text(
                            text = lesson.classroom,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                            color = c.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (lesson.teacher.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        EmeAnimatedIcon(
                            kind = EmeIconKind.PERSON,
                            tint = c.textTertiary,
                            size = 13.dp
                        )
                        Text(
                            text = lesson.teacher,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                            color = c.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (lesson.lessonType.isNotBlank()) {
                    Text(
                        text = lesson.lessonType,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = c.primaryBright
                    )
                }
            }
        }
    }
}

@Composable
private fun VerifyLessonDialog(
    entry: TimetableEntryEntity,
    onDismiss: () -> Unit,
    onSave: (TimetableEntryEntity) -> Unit
) {
    val c = EmeThemeTokens.colors
    var subject by remember(entry) { mutableStateOf(entry.subject) }
    var classroom by remember(entry) { mutableStateOf(entry.classroom) }
    var teacher by remember(entry) { mutableStateOf(entry.teacher) }
    var selectedWeek by remember(entry) { mutableStateOf(entry.parsedWeekType) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.dialogContainer,
        title = {
            Text(
                text = "${entry.weekdayLabel} · ${entry.periodNumber}-para",
                color = c.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Fan nomi") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = classroom,
                    onValueChange = { classroom = it },
                    label = { Text("Xona") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = teacher,
                    onValueChange = { teacher = it },
                    label = { Text("O'qituvchi") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(WeekType.BOTH, WeekType.SURAT, WeekType.MAXRAJ).forEach { wt ->
                        val active = selectedWeek == wt
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) c.primaryContainer else c.glassSurfaceInner,
                            border = BorderStroke(1.dp, if (active) c.primaryBorder else c.hairline),
                            onClick = { selectedWeek = wt },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                Text(
                                    text = when (wt) {
                                        WeekType.BOTH -> "Har hafta"
                                        WeekType.SURAT -> "Surat"
                                        WeekType.MAXRAJ -> "Maxraj"
                                        WeekType.UNCERTAIN -> "?"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (active) c.primaryBright else c.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        entry.copy(
                            subject = subject.trim().ifBlank { entry.subject },
                            classroom = classroom.trim(),
                            teacher = teacher.trim(),
                            weekType = selectedWeek.id
                        )
                    )
                }
            ) {
                Text("Tasdiqlash", color = c.primaryBright, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Bekor qilish", color = c.textSecondary)
            }
        }
    )
}
