package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.LectureEntity
import com.example.data.LectureStatus
import com.example.lecture.ActiveRecordingState
import com.example.lecture.LecturePlaybackState
import com.example.lecture.LectureStorageHelper
import com.example.ui.components.EmeAnimatedIcon
import com.example.ui.components.EmeCard
import com.example.ui.components.EmeIconKind
import com.example.ui.theme.EmeThemeTokens
import com.example.ui.viewmodel.LecturePermissionState
import com.example.ui.viewmodel.LectureUiState
import com.example.util.UzbekDateUtils
import java.util.Locale

@Composable
fun LectureScreen(
    uiState: LectureUiState,
    lectures: List<LectureEntity>,
    activeRecording: ActiveRecordingState,
    playbackState: LecturePlaybackState,
    onRequestPermissions: () -> Unit,
    onAddLecture: () -> Unit,
    onEditLecture: (LectureEntity) -> Unit,
    onStartInstantRecord: (title: String, note: String) -> Unit,
    onStopRecording: () -> Unit,
    onTogglePlayback: (LectureEntity) -> Unit,
    onSeekPlayback: (Long, Float) -> Unit,
    onShareLecture: (LectureEntity) -> Unit,
    onDeleteLecture: (LectureEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = EmeThemeTokens.colors
    var lecturePendingDelete by remember { mutableStateOf<LectureEntity?>(null) }
    var showInstantRecordDialog by remember { mutableStateOf(false) }

    val scheduledLectures = remember(lectures) {
        lectures.filter {
            it.lectureStatus == LectureStatus.SCHEDULED || it.lectureStatus == LectureStatus.RECORDING
        }.sortedBy { it.startTimeMillis }
    }
    val savedLectures = remember(lectures) {
        lectures.filter {
            it.lectureStatus == LectureStatus.COMPLETED || it.lectureStatus == LectureStatus.FAILED
        }.sortedByDescending { it.startTimeMillis }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 116.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            item(key = "lecture_header") {
                Text(
                    text = stringResource(R.string.lecture_title),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp
                    ),
                    color = c.textPrimary,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Permission onboarding card (shown when mic or storage permission missing)
            if (!uiState.permissions.allReady) {
                item(key = "lecture_perm_card") {
                    LecturePermissionCard(
                        permissions = uiState.permissions,
                        onGrantClick = onRequestPermissions
                    )
                }
            }

            // Live silent recording card
            item(key = "lecture_live_card") {
                AnimatedVisibility(
                    visible = activeRecording.isRecording,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    LiveRecordingCard(
                        state = activeRecording,
                        onStopClick = onStopRecording
                    )
                }
            }

            // Quick instant record card (when not recording)
            if (!activeRecording.isRecording) {
                item(key = "lecture_quick_card") {
                    QuickRecordCard(
                        micReady = uiState.permissions.microphoneGranted,
                        onRecordNowClick = {
                            if (uiState.permissions.microphoneGranted && uiState.permissions.storageGranted) {
                                showInstantRecordDialog = true
                            } else {
                                onRequestPermissions()
                            }
                        },
                        onScheduleClick = onAddLecture
                    )
                }
            }

            // Scheduled lectures
            if (scheduledLectures.isNotEmpty()) {
                item(key = "lecture_scheduled_header") {
                    SectionLabel(
                        title = stringResource(R.string.lecture_section_scheduled),
                        count = scheduledLectures.size
                    )
                }
                items(scheduledLectures, key = { "sched_${it.id}" }) { lecture ->
                    ScheduledLectureCard(
                        lecture = lecture,
                        onClick = { onEditLecture(lecture) },
                        onDeleteClick = { lecturePendingDelete = lecture }
                    )
                }
            }

            // Saved recordings
            if (savedLectures.isNotEmpty()) {
                item(key = "lecture_saved_header") {
                    SectionLabel(
                        title = stringResource(R.string.lecture_section_saved),
                        count = savedLectures.size
                    )
                }
                items(savedLectures, key = { "saved_${it.id}" }) { lecture ->
                    val isCurrent = playbackState.playingLectureId == lecture.id
                    SavedLectureCard(
                        lecture = lecture,
                        isPlaying = isCurrent && playbackState.isPlaying,
                        progressFraction = if (isCurrent && playbackState.durationMs > 0) {
                            (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        },
                        positionMs = if (isCurrent) playbackState.positionMs else 0,
                        durationMs = if (isCurrent && playbackState.durationMs > 0) {
                            playbackState.durationMs
                        } else {
                            lecture.durationSeconds * 1000
                        },
                        onTogglePlay = { onTogglePlayback(lecture) },
                        onSeek = { fraction -> onSeekPlayback(lecture.id, fraction) },
                        onShare = { onShareLecture(lecture) },
                        onDelete = { lecturePendingDelete = lecture }
                    )
                }
            }

            // Empty state when no scheduled and no saved lectures
            if (scheduledLectures.isEmpty() && savedLectures.isEmpty() && !activeRecording.isRecording) {
                item(key = "lecture_empty") {
                    EmeCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(c.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                EmeAnimatedIcon(
                                    kind = EmeIconKind.LECTURE_MIC,
                                    contentDescription = null,
                                    tint = c.primaryBright,
                                    size = 30.dp
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = stringResource(R.string.lecture_empty_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 17.sp
                                ),
                                color = c.textPrimary
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.lecture_empty_sub),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.5.sp,
                                    lineHeight = 19.sp
                                ),
                                color = c.textSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }

    // Confirm delete dialog
    lecturePendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { lecturePendingDelete = null },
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
                    text = "\"${target.title}\" yozuvi o'chirilsinmi?",
                    color = c.textSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteLecture(target)
                        lecturePendingDelete = null
                    },
                    modifier = Modifier.testTag("lecture_delete_confirm_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = c.danger,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { lecturePendingDelete = null }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = c.textSecondary
                    )
                }
            }
        )
    }

    // Optional lightweight dialog for instant recording name & note
    if (showInstantRecordDialog) {
        InstantRecordDialog(
            onDismiss = { showInstantRecordDialog = false },
            onStart = { title, note ->
                showInstantRecordDialog = false
                onStartInstantRecord(title, note)
            }
        )
    }
}

@Composable
private fun LecturePermissionCard(
    permissions: LecturePermissionState,
    onGrantClick: () -> Unit
) {
    val c = EmeThemeTokens.colors
    EmeCard(
        borderColor = c.warning.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.warningSoft),
                    contentAlignment = Alignment.Center
                ) {
                    EmeAnimatedIcon(
                        kind = EmeIconKind.LECTURE_MIC,
                        contentDescription = null,
                        tint = c.warning,
                        size = 22.dp,
                        active = false
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.lecture_perm_title),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        ),
                        color = c.textPrimary
                    )
                    Text(
                        text = stringResource(R.string.lecture_perm_sub),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp
                        ),
                        color = c.textSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PermissionChip(
                    label = stringResource(R.string.lecture_perm_mic),
                    granted = permissions.microphoneGranted,
                    modifier = Modifier.weight(1f)
                )
                PermissionChip(
                    label = stringResource(R.string.lecture_perm_storage),
                    granted = permissions.storageGranted,
                    modifier = Modifier.weight(1f)
                )
            }

            Button(
                onClick = onGrantClick,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.primary,
                    contentColor = c.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("lecture_grant_permissions_button")
            ) {
                Text(
                    text = stringResource(R.string.lecture_perm_grant),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
            }
        }
    }
}

@Composable
private fun PermissionChip(
    label: String,
    granted: Boolean,
    modifier: Modifier = Modifier
) {
    val c = EmeThemeTokens.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (granted) c.successSoft else c.glassSurfaceInner)
            .border(
                0.8.dp,
                if (granted) c.success.copy(alpha = 0.45f) else c.hairline,
                RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        EmeAnimatedIcon(
            kind = if (granted) EmeIconKind.CHECK_CIRCLE else EmeIconKind.WARNING,
            contentDescription = null,
            tint = if (granted) c.success else c.amber,
            size = 16.dp
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 11.5.sp
            ),
            color = if (granted) c.success else c.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LiveRecordingCard(
    state: ActiveRecordingState,
    onStopClick: () -> Unit
) {
    val c = EmeThemeTokens.colors
    val pulse = rememberInfiniteTransition(label = "rec_pulse")
    val dotAlpha by pulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rec_dot_alpha"
    )

    EmeCard(
        borderColor = c.danger.copy(alpha = 0.55f),
        containerColor = if (c.isDark) Color(0xFF231317).copy(alpha = 0.85f) else Color(0xFFFFF1F1).copy(alpha = 0.88f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .alpha(dotAlpha)
                            .clip(CircleShape)
                            .background(c.danger)
                    )
                    Text(
                        text = stringResource(R.string.lecture_recording_live),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp
                        ),
                        color = c.danger
                    )
                }
                if (state.scheduledEndMillis > 0L) {
                    Text(
                        text = "Tugash: ${UzbekDateUtils.formatTime(state.scheduledEndMillis)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.title.ifBlank { "Ma'ruza" },
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        ),
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (state.note.isNotBlank()) {
                        Text(
                            text = state.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = formatDurationClock(state.elapsedSeconds),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = c.textPrimary
                )
            }

            // Live 28-bar waveform canvas sized strictly from DrawScope
            val barColorActive = c.danger
            val barColorTrack = c.hairline
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            ) {
                val bars = state.amplitudeBars
                if (bars.isEmpty()) return@Canvas
                val count = bars.size
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.55f).coerceAtLeast(3f)
                val centerY = size.height / 2f

                bars.forEachIndexed { idx, amp ->
                    val clamped = amp.coerceIn(0.08f, 1f)
                    val barHeight = (clamped * size.height * 0.88f).coerceAtLeast(4f)
                    val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                    val y = centerY - barHeight / 2f
                    val alpha = 0.45f + (idx.toFloat() / count.toFloat()) * 0.55f
                    drawRoundRect(
                        color = if (clamped > 0.14f) barColorActive.copy(alpha = alpha) else barColorTrack,
                        topLeft = Offset(x, y),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }

            Button(
                onClick = onStopClick,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.danger,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("lecture_stop_recording_button")
            ) {
                EmeAnimatedIcon(
                    kind = EmeIconKind.STOP,
                    contentDescription = null,
                    tint = Color.White,
                    size = 19.dp
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.lecture_stop_recording),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
            }
        }
    }
}

@Composable
private fun QuickRecordCard(
    micReady: Boolean,
    onRecordNowClick: () -> Unit,
    onScheduleClick: () -> Unit
) {
    val c = EmeThemeTokens.colors
    EmeCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("lecture_record_now_button"),
                shape = RoundedCornerShape(16.dp),
                color = if (micReady) c.primary else c.glassSurfaceInner,
                border = BorderStroke(
                    0.9.dp,
                    if (micReady) Color.White.copy(alpha = 0.25f) else c.hairline
                ),
                onClick = onRecordNowClick
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                    EmeAnimatedIcon(
                        kind = EmeIconKind.LECTURE_MIC,
                        contentDescription = null,
                        tint = if (micReady) c.onPrimary else c.textSecondary,
                        size = 20.dp,
                        active = micReady
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.lecture_record_now),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.5.sp
                        ),
                        color = if (micReady) c.onPrimary else c.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("lecture_schedule_button"),
                shape = RoundedCornerShape(16.dp),
                color = c.glassSurfaceInner,
                border = BorderStroke(0.9.dp, c.hairline),
                onClick = onScheduleClick
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                    EmeAnimatedIcon(
                        kind = EmeIconKind.CLOCK,
                        contentDescription = null,
                        tint = c.textPrimary,
                        size = 19.dp
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = "Jadval qo'shish",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        ),
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(
    title: String,
    count: Int
) {
    val c = EmeThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, start = 4.dp, end = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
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
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                ),
                color = c.textSecondary
            )
        }
    }
}

@Composable
private fun ScheduledLectureCard(
    lecture: LectureEntity,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val c = EmeThemeTokens.colors
    val isLive = lecture.lectureStatus == LectureStatus.RECORDING
    EmeCard(
        borderColor = if (isLive) c.danger.copy(alpha = 0.5f) else c.glassRimTop
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 4.dp)
                .testTag("lecture_scheduled_card_${lecture.id}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isLive) c.dangerSoft else c.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                EmeAnimatedIcon(
                    kind = if (isLive) EmeIconKind.WAVEFORM else EmeIconKind.LECTURE_MIC,
                    contentDescription = null,
                    tint = if (isLive) c.danger else c.primaryBright,
                    size = 22.dp
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = lecture.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp
                    ),
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val dateLabel = UzbekDateUtils.formatShortDateLabel(lecture.startTimeMillis)
                val timeRange = "${UzbekDateUtils.formatTime(lecture.startTimeMillis)} – ${UzbekDateUtils.formatTime(lecture.endTimeMillis)}"
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "$dateLabel · $timeRange",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = c.primaryBright
                    )
                    Text(
                        text = formatDurationLabel(lecture.plannedDurationSeconds),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                        color = c.textSecondary
                    )
                }

                if (lecture.note.isNotBlank()) {
                    Text(
                        text = lecture.note,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        color = c.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.testTag("lecture_delete_sched_${lecture.id}")
            ) {
                EmeAnimatedIcon(
                    kind = EmeIconKind.TRASH,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = c.textTertiary,
                    size = 20.dp
                )
            }
        }
    }
}

@Composable
private fun SavedLectureCard(
    lecture: LectureEntity,
    isPlaying: Boolean,
    progressFraction: Float,
    positionMs: Int,
    durationMs: Int,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val c = EmeThemeTokens.colors
    val isFailed = lecture.lectureStatus == LectureStatus.FAILED

    EmeCard(
        borderColor = if (isFailed) c.danger.copy(alpha = 0.4f) else c.glassRimTop
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Play/Pause circle button (48dp touch target)
                Surface(
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("lecture_play_${lecture.id}"),
                    shape = CircleShape,
                    color = if (isFailed) c.dangerSoft else if (isPlaying) c.primary else c.primaryContainer,
                    onClick = { if (!isFailed) onTogglePlay() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        EmeAnimatedIcon(
                            kind = when {
                                isFailed -> EmeIconKind.WARNING
                                isPlaying -> EmeIconKind.PAUSE
                                else -> EmeIconKind.PLAY
                            },
                            contentDescription = if (isPlaying) "To'xtatish" else "Tinglash",
                            tint = when {
                                isFailed -> c.danger
                                isPlaying -> c.onPrimary
                                else -> c.primaryBright
                            },
                            size = 23.dp
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = lecture.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        ),
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val dateStr = UzbekDateUtils.formatDateTimeCompact(lecture.startTimeMillis)
                    val sizeStr = LectureStorageHelper.formatFileSize(lecture.fileSizeBytes)
                    Text(
                        text = if (isFailed) {
                            "$dateStr · Yozib bo'lmadi (mikrofon ruxsatini tekshiring)"
                        } else {
                            "$dateStr · ${formatDurationLabel(lecture.durationSeconds)} · $sizeStr"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        color = if (isFailed) c.danger else c.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!isFailed && lecture.audioUriString.isNotBlank()) {
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier.testTag("lecture_share_${lecture.id}")
                    ) {
                        EmeAnimatedIcon(
                            kind = EmeIconKind.SHARE,
                            contentDescription = stringResource(R.string.lecture_share),
                            tint = c.textSecondary,
                            size = 20.dp
                        )
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("lecture_delete_saved_${lecture.id}")
                ) {
                    EmeAnimatedIcon(
                        kind = EmeIconKind.TRASH,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = c.textTertiary,
                        size = 20.dp
                    )
                }
            }

            if (lecture.note.isNotBlank()) {
                Text(
                    text = lecture.note,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = c.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!isFailed && lecture.audioUriString.isNotBlank()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Slider(
                        value = progressFraction,
                        onValueChange = onSeek,
                        colors = SliderDefaults.colors(
                            thumbColor = c.primaryBright,
                            activeTrackColor = c.primary,
                            inactiveTrackColor = c.hairline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatDurationClock((positionMs / 1000).coerceAtLeast(0)),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = c.textTertiary
                        )
                        Text(
                            text = formatDurationClock((durationMs / 1000).coerceAtLeast(0)),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = c.textTertiary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InstantRecordDialog(
    onDismiss: () -> Unit,
    onStart: (title: String, note: String) -> Unit
) {
    val c = EmeThemeTokens.colors
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.dialogContainer,
        title = {
            Text(
                text = stringResource(R.string.lecture_record_now),
                color = c.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.primaryBorder,
                        unfocusedBorderColor = c.hairline,
                        focusedTextColor = c.textPrimary,
                        unfocusedTextColor = c.textPrimary,
                        cursorColor = c.primaryBright
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lecture_instant_title_input")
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
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.primaryBorder,
                        unfocusedBorderColor = c.hairline,
                        focusedTextColor = c.textPrimary,
                        unfocusedTextColor = c.textPrimary,
                        cursorColor = c.primaryBright
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lecture_instant_note_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onStart(title, note) },
                modifier = Modifier.testTag("lecture_instant_start_confirm")
            ) {
                Text(
                    text = "Boshlash",
                    color = c.primaryBright,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    color = c.textSecondary
                )
            }
        }
    )
}

private fun formatDurationClock(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

private fun formatDurationLabel(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    return when {
        h > 0 && m > 0 -> "$h s $m daq"
        h > 0 -> "$h soat"
        m > 0 -> "$m daq"
        else -> "${safe.coerceAtLeast(1)} son"
    }
}
