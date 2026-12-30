package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.FocusPreferences
import com.example.data.FocusPreset
import com.example.data.FocusSessionEntity
import com.example.data.FocusStats
import com.example.data.ReminderEntity
import com.example.data.formatDurationUz
import com.example.ui.components.CustomFocusDurationDialog
import com.example.ui.components.EmeAnimatedIcon
import com.example.ui.components.EmeAnimatedIconBadge
import com.example.ui.components.EmeCard
import com.example.ui.components.EmeIconKind
import com.example.ui.components.EmeSegmentedControl
import com.example.ui.components.EmeToggleSwitch
import com.example.ui.components.FocusTaskPickerDialog
import com.example.ui.components.PomodoroGlassDial
import com.example.ui.components.WeeklyFocusBarChart
import com.example.ui.theme.EmeThemeTokens
import com.example.ui.viewmodel.FocusUiState
import com.example.util.UzbekDateUtils

@Composable
fun FocusScreen(
    uiState: FocusUiState,
    prefs: FocusPreferences,
    stats: FocusStats,
    sessions: List<FocusSessionEntity>,
    reminders: List<ReminderEntity>,
    onSelectSection: (Int) -> Unit,
    onSelectPreset: (FocusPreset) -> Unit,
    onSaveCustomDurations: (Int, Int, Int) -> Unit,
    onDismissCustomDialog: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onReset: () -> Unit,
    onSkip: () -> Unit,
    onSavePartial: () -> Unit,
    onOpenTaskPicker: () -> Unit,
    onDismissTaskPicker: () -> Unit,
    onSelectReminderAsTask: (ReminderEntity) -> Unit,
    onSelectCustomTask: (String) -> Unit,
    onToggleReduceDistractions: (Boolean) -> Unit,
    onOpenDndSettings: () -> Unit,
    onDismissDndDialog: () -> Unit,
    onDeleteSession: (Long) -> Unit
) {
    val c = EmeThemeTokens.colors
    val haptics = LocalHapticFeedback.current

    // Total accumulated time for currently linked task (past sessions + active live seconds)
    val taskPastSeconds = remember(sessions, uiState.linkedTaskTitle) {
        sessions.filter { it.taskTitle == uiState.linkedTaskTitle }.sumOf { it.actualSeconds }
    }
    val taskTotalSeconds = taskPastSeconds + uiState.currentSessionElapsedSeconds

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 18.dp,
                bottom = 124.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.focus_title),
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 36.sp),
                        color = c.textPrimary
                    )

                    if (uiState.dndActiveNow) {
                        Surface(
                            shape = CircleShape,
                            color = c.success.copy(alpha = if (c.isDark) 0.18f else 0.13f),
                            border = BorderStroke(0.8.dp, c.success.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                EmeAnimatedIcon(
                                    kind = EmeIconKind.MOON,
                                    contentDescription = null,
                                    tint = c.success,
                                    size = 15.dp
                                )
                                Text(
                                    text = "Tinch",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = c.success
                                )
                            }
                        }
                    }
                }
            }

            // Section Toggle: Taymer | Statistika
            item {
                EmeSegmentedControl(
                    options = listOf(
                        stringResource(R.string.focus_tab_timer),
                        stringResource(R.string.focus_tab_stats)
                    ),
                    animatedIcons = listOf(EmeIconKind.FOCUS_TIMER, EmeIconKind.DIAGNOSTICS),
                    selectedIndex = uiState.selectedSection,
                    onSelect = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectSection(it)
                    },
                    testTagPrefix = "focus_section"
                )
            }

            item {
                AnimatedContent(
                    targetState = uiState.selectedSection,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "focus_section_body"
                ) { section ->
                    if (section == 0) {
                        FocusTimerBody(
                            uiState = uiState,
                            prefs = prefs,
                            taskTotalSeconds = taskTotalSeconds,
                            onSelectPreset = onSelectPreset,
                            onTogglePlayPause = onTogglePlayPause,
                            onReset = onReset,
                            onSkip = onSkip,
                            onSavePartial = onSavePartial,
                            onOpenTaskPicker = onOpenTaskPicker,
                            onToggleReduceDistractions = onToggleReduceDistractions,
                            onOpenDndSettings = onOpenDndSettings
                        )
                    } else {
                        FocusStatsBody(
                            prefs = prefs,
                            stats = stats,
                            sessions = sessions,
                            onDeleteSession = onDeleteSession
                        )
                    }
                }
            }
        }
    }

    if (uiState.showCustomDialog) {
        CustomFocusDurationDialog(
            initialFocusMinutes = prefs.customFocusMinutes,
            initialBreakMinutes = prefs.customBreakMinutes,
            initialDailyGoalMinutes = prefs.dailyGoalMinutes,
            onDismiss = onDismissCustomDialog,
            onSave = onSaveCustomDurations
        )
    }

    if (uiState.showTaskPickerSheet) {
        FocusTaskPickerDialog(
            reminders = reminders,
            currentTitle = uiState.linkedTaskTitle,
            onDismiss = onDismissTaskPicker,
            onSelectReminder = onSelectReminderAsTask,
            onSelectCustom = onSelectCustomTask
        )
    }

    if (uiState.showDndPermissionDialog) {
        AlertDialog(
            onDismissRequest = onDismissDndDialog,
            containerColor = c.dialogContainer,
            title = {
                Text(
                    text = stringResource(R.string.focus_reduce_distractions),
                    color = c.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Diqqat paytida bezovta qiluvchi bildirishnomalarni vaqtincha kamaytirish uchun tizim sozlamalaridan «Bezovta qilmang» ruxsatini yoqing.",
                    color = c.textSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDismissDndDialog()
                        onOpenDndSettings()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.perm_dialog_enable),
                        color = c.primaryBright,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDndDialog) {
                    Text(
                        text = stringResource(R.string.perm_dialog_later),
                        color = c.textSecondary
                    )
                }
            }
        )
    }
}

@Composable
private fun FocusTimerBody(
    uiState: FocusUiState,
    prefs: FocusPreferences,
    taskTotalSeconds: Int,
    onSelectPreset: (FocusPreset) -> Unit,
    onTogglePlayPause: () -> Unit,
    onReset: () -> Unit,
    onSkip: () -> Unit,
    onSavePartial: () -> Unit,
    onOpenTaskPicker: () -> Unit,
    onToggleReduceDistractions: (Boolean) -> Unit,
    onOpenDndSettings: () -> Unit
) {
    val c = EmeThemeTokens.colors
    val haptics = LocalHapticFeedback.current

    val presetLabels = listOf(
        FocusPreset.CLASSIC_25_5.label,
        FocusPreset.DEEP_50_10.label,
        if (prefs.selectedPreset == FocusPreset.CUSTOM) {
            prefs.activePresetDisplay
        } else {
            stringResource(R.string.focus_preset_custom)
        }
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Preset Selector: 25/5 | 50/10 | Maxsus
        EmeSegmentedControl(
            options = presetLabels,
            selectedIndex = FocusPreset.entries.indexOf(prefs.selectedPreset),
            onSelect = { idx ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectPreset(FocusPreset.entries[idx])
            },
            testTagPrefix = "focus_preset"
        )

        Spacer(Modifier.height(2.dp))

        // Optical Glass Pomodoro Dial
        PomodoroGlassDial(
            phase = uiState.phase,
            remainingSeconds = uiState.remainingSeconds,
            progress = uiState.progress,
            isRunning = uiState.isRunning,
            completedCycleDots = uiState.completedFocusInCycle
        )

        // Tactile Timer Controls Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = c.glassSurfaceHigh,
                border = BorderStroke(0.9.dp, Brush.verticalGradient(listOf(c.glassRimTop, c.glassRimBottom))),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onReset()
                },
                modifier = Modifier
                    .size(54.dp)
                    .testTag("focus_reset_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    EmeAnimatedIcon(
                        kind = EmeIconKind.REFRESH,
                        contentDescription = stringResource(R.string.focus_reset),
                        tint = c.textPrimary,
                        size = 22.dp,
                        active = uiState.isRunning
                    )
                }
            }

            Spacer(Modifier.width(24.dp))

            Surface(
                shape = CircleShape,
                color = c.primary,
                border = BorderStroke(
                    1.dp,
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent))
                ),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onTogglePlayPause()
                },
                modifier = Modifier
                    .size(76.dp)
                    .shadow(
                        elevation = 18.dp,
                        shape = CircleShape,
                        ambientColor = c.primary.copy(alpha = 0.50f),
                        spotColor = c.primary.copy(alpha = 0.55f)
                    )
                    .testTag("focus_play_pause_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    EmeAnimatedIcon(
                        kind = if (uiState.isRunning) EmeIconKind.PAUSE else EmeIconKind.PLAY,
                        contentDescription = stringResource(
                            if (uiState.isRunning) R.string.focus_pause else R.string.focus_start
                        ),
                        tint = Color.White,
                        size = 34.dp
                    )
                }
            }

            Spacer(Modifier.width(24.dp))

            Surface(
                shape = CircleShape,
                color = c.glassSurfaceHigh,
                border = BorderStroke(0.9.dp, Brush.verticalGradient(listOf(c.glassRimTop, c.glassRimBottom))),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSkip()
                },
                modifier = Modifier
                    .size(54.dp)
                    .testTag("focus_skip_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    EmeAnimatedIcon(
                        kind = EmeIconKind.SKIP,
                        contentDescription = stringResource(R.string.focus_skip),
                        tint = c.textPrimary,
                        size = 22.dp
                    )
                }
            }
        }

        // Optional partial save pill when paused mid-session (>= 60 seconds elapsed)
        AnimatedVisibility(
            visible = !uiState.isRunning && uiState.currentSessionElapsedSeconds >= 60
        ) {
            Surface(
                shape = CircleShape,
                color = c.primaryContainer,
                border = BorderStroke(0.9.dp, c.primaryBorder.copy(alpha = 0.6f)),
                onClick = onSavePartial,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("focus_save_partial_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EmeAnimatedIcon(
                        kind = EmeIconKind.CHECK,
                        contentDescription = null,
                        tint = c.primaryBright,
                        size = 18.dp
                    )
                    Text(
                        text = "${stringResource(R.string.focus_save_partial)} (+${
                            formatDurationUz(uiState.currentSessionElapsedSeconds)
                        })",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = c.primaryBright
                    )
                }
            }
        }

        // Linked Task & Accumulated Duration Card
        EmeCard(
            cornerRadius = 24.dp,
            modifier = Modifier
                .clickable(onClick = onOpenTaskPicker)
                .testTag("focus_task_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EmeAnimatedIconBadge(
                    kind = EmeIconKind.DOCUMENT,
                    backgroundColor = c.primary
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.focus_current_task),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = uiState.linkedTaskTitle,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 17.sp
                        ),
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "${uiState.linkedTaskType} · Jami sarflangan: ${formatDurationUz(taskTotalSeconds)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = c.primaryBright
                    )
                }
                EmeAnimatedIcon(
                    kind = EmeIconKind.CHEVRON_RIGHT,
                    contentDescription = null,
                    tint = c.textTertiary,
                    size = 20.dp
                )
            }
        }

        // Distraction Reduction (Android DND) Card
        EmeCard(cornerRadius = 24.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (!uiState.dndPolicyGranted) onOpenDndSettings()
                    }
                    .padding(horizontal = 16.dp, vertical = 13.dp)
                    .testTag("focus_dnd_card"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EmeAnimatedIconBadge(
                    kind = EmeIconKind.MOON,
                    backgroundColor = when {
                        uiState.dndActiveNow -> c.success
                        uiState.dndPolicyGranted -> c.primary
                        else -> c.amber
                    }
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.focus_reduce_distractions),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            lineHeight = 20.sp
                        ),
                        color = c.textPrimary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = when {
                            uiState.dndActiveNow -> stringResource(R.string.focus_dnd_active)
                            !uiState.dndPolicyGranted -> stringResource(R.string.focus_dnd_needs_access)
                            prefs.reduceDistractions -> stringResource(R.string.focus_dnd_ready)
                            else -> stringResource(R.string.focus_reduce_distractions_sub)
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = when {
                            uiState.dndActiveNow -> c.success
                            !uiState.dndPolicyGranted -> c.amber
                            else -> c.textSecondary
                        }
                    )
                }
                Spacer(Modifier.width(8.dp))
                EmeToggleSwitch(
                    checked = prefs.reduceDistractions && uiState.dndPolicyGranted,
                    onCheckedChange = onToggleReduceDistractions,
                    testTag = "switch_focus_dnd"
                )
            }
        }
    }
}

@Composable
private fun FocusStatsBody(
    prefs: FocusPreferences,
    stats: FocusStats,
    sessions: List<FocusSessionEntity>,
    onDeleteSession: (Long) -> Unit
) {
    val c = EmeThemeTokens.colors
    val goalProgress = (stats.todayMinutes.toFloat() / prefs.dailyGoalMinutes.coerceAtLeast(15)).coerceIn(0f, 1f)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Daily Goal Progress Card
        EmeCard(cornerRadius = 24.dp) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.focus_daily_goal),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = c.textPrimary
                    )
                    Text(
                        text = "${stats.todayMinutes} / ${prefs.dailyGoalMinutes} daq",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.primaryBright
                    )
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(c.glassSurfaceInner)
                ) {
                    if (goalProgress > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(goalProgress)
                                .height(10.dp)
                                .clip(CircleShape)
                                .background(Brush.horizontalGradient(listOf(c.primary, c.primaryBright)))
                        )
                    }
                }
            }
        }

        // 3 Metric Cards Row: Bugun / Ketma-ket / Jami
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FocusMetricCard(
                label = stringResource(R.string.focus_stat_today),
                value = "${stats.todayMinutes} daq",
                sub = "${stats.todaySessions} sessiya",
                accent = c.primaryBright,
                modifier = Modifier.weight(1f)
            )
            FocusMetricCard(
                label = stringResource(R.string.focus_stat_streak),
                value = "${stats.streakDays} kun",
                sub = "uzluksiz",
                accent = c.amber,
                showFlame = stats.streakDays > 0,
                modifier = Modifier.weight(1f)
            )
            FocusMetricCard(
                label = stringResource(R.string.focus_stat_total),
                value = formatDurationUz(stats.totalMinutes * 60),
                sub = "${stats.totalSessions} sessiya",
                accent = c.success,
                modifier = Modifier.weight(1f)
            )
        }

        // Weekly Activity Bar Chart
        EmeCard(cornerRadius = 24.dp) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = stringResource(R.string.focus_weekly_activity),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    ),
                    color = c.textPrimary
                )
                Spacer(Modifier.height(6.dp))
                WeeklyFocusBarChart(bars = stats.weeklyBars)
            }
        }

        if (sessions.isEmpty()) {
            EmeCard(cornerRadius = 24.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    EmeAnimatedIcon(
                        kind = EmeIconKind.FOCUS_TIMER,
                        contentDescription = null,
                        tint = c.textTertiary,
                        size = 40.dp
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.focus_empty_stats),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = c.textPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.focus_empty_stats_sub),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary
                    )
                }
            }
        } else {
            // Task Duration Ranking Card
            EmeCard(cornerRadius = 24.dp) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = stringResource(R.string.focus_by_task),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        ),
                        color = c.textPrimary
                    )
                    Spacer(Modifier.height(12.dp))
                    val maxTaskSecs = stats.taskSummaries.maxOfOrNull { it.totalSeconds }?.coerceAtLeast(1) ?: 1
                    stats.taskSummaries.take(6).forEachIndexed { idx, summary ->
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = summary.taskTitle,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                    color = c.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${formatDurationUz(summary.totalSeconds)} · ${summary.sessionCount}x",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.primaryBright
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(c.glassSurfaceInner)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(
                                            (summary.totalSeconds.toFloat() / maxTaskSecs).coerceIn(0.06f, 1f)
                                        )
                                        .height(6.dp)
                                        .clip(CircleShape)
                                        .background(c.primary)
                                )
                            }
                        }
                        if (idx < stats.taskSummaries.take(6).lastIndex) {
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }
            }

            // Recent Sessions History Card
            EmeCard(cornerRadius = 24.dp) {
                Column(modifier = Modifier.padding(vertical = 14.dp)) {
                    Text(
                        text = stringResource(R.string.focus_recent_sessions),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        ),
                        color = c.textPrimary,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    sessions.take(12).forEachIndexed { idx, session ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = session.taskTitle,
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
                                    text = "${UzbekDateUtils.formatDateTimeSummary(session.completedAtMillis)} · ${session.presetLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = c.primaryContainer
                            ) {
                                Text(
                                    text = formatDurationUz(session.actualSeconds),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = c.primaryBright,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteSession(session.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                EmeAnimatedIcon(
                                    kind = EmeIconKind.TRASH,
                                    contentDescription = stringResource(R.string.action_delete),
                                    tint = c.textTertiary,
                                    size = 19.dp
                                )
                            }
                        }
                        if (idx < sessions.take(12).lastIndex) {
                            HorizontalDivider(
                                color = c.hairline,
                                thickness = 0.8.dp,
                                modifier = Modifier.padding(horizontal = 18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusMetricCard(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier,
    showFlame: Boolean = false
) {
    val c = EmeThemeTokens.colors
    EmeCard(cornerRadius = 20.dp, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = c.textSecondary,
                maxLines = 1
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showFlame) {
                    EmeAnimatedIcon(
                        kind = EmeIconKind.STAR,
                        contentDescription = null,
                        tint = accent,
                        size = 16.dp
                    )
                    Spacer(Modifier.width(3.dp))
                }
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    ),
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = c.textTertiary,
                maxLines = 1
            )
        }
    }
}
