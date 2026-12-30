package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ReminderEntity
import com.example.data.ReminderPriority
import com.example.data.ReminderType
import com.example.ui.components.EmeAnimatedIcon
import com.example.ui.components.EmeCard
import com.example.ui.components.EmeIconKind
import com.example.ui.components.GlassCircleButton
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.theme.BodyFontFamily
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.EmeThemeTokens
import com.example.ui.viewmodel.PermissionStatus
import com.example.util.UzbekDateUtils

@Composable
fun HomeScreen(
    reminders: List<ReminderEntity>,
    permissionStatus: PermissionStatus,
    silentDuringClass: Boolean,
    isSearchActive: Boolean,
    searchQuery: String,
    searchTypeFilter: ReminderType?,
    nowMillis: Long,
    onSearchToggle: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchTypeFilterSelect: (ReminderType?) -> Unit,
    onReliabilityClick: () -> Unit,
    onDismissMissed: (ReminderEntity) -> Unit,
    onRescheduleMissed: (ReminderEntity, Long) -> Unit,
    onSnoozeOneHour: (ReminderEntity) -> Unit,
    onToggleComplete: (ReminderEntity) -> Unit,
    onReminderClick: (ReminderEntity) -> Unit,
    onChatClick: () -> Unit = {},
    chatUnreadCount: Int = 0
) {
    val c = EmeThemeTokens.colors
    val haptics = LocalHapticFeedback.current

    val todayReminders = remember(reminders, nowMillis) {
        reminders.filter {
            UzbekDateUtils.isSameDay(it.triggerTimeMillis, nowMillis) ||
                (!it.isCompleted && it.triggerTimeMillis < nowMillis)
        }.sortedBy { it.triggerTimeMillis }
    }

    val missedAlerts = remember(todayReminders, nowMillis) {
        todayReminders.filter { it.isOverdue(nowMillis) && !it.isMissedDismissed }
    }

    val upcomingOrActive = remember(todayReminders, missedAlerts) {
        val missedIds = missedAlerts.map { it.id }.toSet()
        todayReminders.filter { !it.isCompleted && it.id !in missedIds }
    }

    val completedToday = remember(todayReminders) {
        todayReminders.filter { it.isCompleted }
    }

    val searchResults = remember(reminders, searchQuery, searchTypeFilter) {
        reminders.filter { r ->
            val matchesType = searchTypeFilter == null || r.reminderType == searchTypeFilter
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                r.title.lowercase().contains(q) ||
                r.note.lowercase().contains(q) ||
                r.reminderType.label.lowercase().contains(q) ||
                r.reminderPriority.label.lowercase().contains(q)
            matchesType && matchesQuery
        }
    }

    val suggestedNextMillis = remember(nowMillis) {
        UzbekDateUtils.suggestNextSlotMillis(nowMillis)
    }
    val suggestedLabel = remember(suggestedNextMillis) {
        UzbekDateUtils.formatTime(suggestedNextMillis)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // Liquid Glass Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(c.primary)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp,
                    color = c.textPrimary,
                    letterSpacing = (-0.4).sp
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = c.glassSurfaceHigh,
                    border = BorderStroke(
                        0.95.dp,
                        Brush.verticalGradient(listOf(c.glassRimTop, c.glassRimBottom))
                    ),
                    onClick = onReliabilityClick,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("home_dashboard_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        EmeAnimatedIcon(
                            kind = EmeIconKind.DASHBOARD,
                            contentDescription = null,
                            tint = c.primaryBright,
                            size = 18.dp
                        )
                        Text(
                            text = stringResource(R.string.dashboard_title),
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                            color = c.textPrimary
                        )
                    }
                }

                Box(contentAlignment = Alignment.TopEnd) {
                    GlassCircleButton(
                        iconKind = EmeIconKind.SEND,
                        contentDescription = if (chatUnreadCount > 0) "Aloqa, $chatUnreadCount ta o'qilmagan xabar" else "Aloqa",
                        onClick = onChatClick,
                        testTag = "home_chat_button"
                    )
                    if (chatUnreadCount > 0) {
                        val badgeLabel = com.example.chat.ChatRules.formatBadgeCount(chatUnreadCount)
                        Surface(
                            shape = CircleShape,
                            color = c.danger,
                            border = BorderStroke(1.5.dp, c.bgBase),
                            modifier = Modifier
                                .padding(top = 1.dp, end = 1.dp)
                                .testTag("home_chat_unread_badge")
                        ) {
                            Text(
                                text = badgeLabel,
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = if (badgeLabel.length == 1) 5.dp else 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                GlassCircleButton(
                    iconKind = if (isSearchActive) EmeIconKind.CLOSE else EmeIconKind.SEARCH,
                    contentDescription = "Qidirish",
                    onClick = { onSearchToggle(!isSearchActive) },
                    testTag = "home_search_button"
                )
            }
        }

        // Animated Live Search + Type Filters
        AnimatedVisibility(
            visible = isSearchActive,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiquidGlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    containerColor = c.glassSurfaceHigh,
                    elevation = if (c.isDark) 0.dp else 6.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EmeAnimatedIcon(
                            kind = EmeIconKind.SEARCH,
                            contentDescription = null,
                            tint = c.textSecondary,
                            size = 20.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Box(modifier = Modifier.weight(1f).padding(vertical = 13.dp)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.search_placeholder),
                                    color = c.textTertiary,
                                    fontSize = 15.sp
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = c.textPrimary,
                                    fontSize = 15.sp,
                                    fontFamily = BodyFontFamily
                                ),
                                cursorBrush = SolidColor(c.primaryBright),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_search_input")
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                EmeAnimatedIcon(
                                    kind = EmeIconKind.CLOSE,
                                    contentDescription = "Tozalash",
                                    tint = c.textSecondary,
                                    size = 18.dp
                                )
                            }
                        }
                    }
                }

                // Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChipPill(
                        label = stringResource(R.string.filter_all),
                        selected = searchTypeFilter == null,
                        onClick = { onSearchTypeFilterSelect(null) }
                    )
                    ReminderType.entries.forEach { type ->
                        FilterChipPill(
                            label = type.label,
                            selected = searchTypeFilter == type,
                            onClick = { onSearchTypeFilterSelect(type) }
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 8.dp,
                bottom = 118.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isSearchActive) {
                item {
                    Text(
                        text = "${searchResults.size} ta natija",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.textSecondary,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                if (searchResults.isEmpty()) {
                    item {
                        EmptyHintCard(
                            title = stringResource(R.string.search_empty),
                            subtitle = "Boshqa kalit so'z yoki tur bilan urinib ko'ring"
                        )
                    }
                } else {
                    items(searchResults, key = { "search_${it.id}" }) { reminder ->
                        ReminderRowCard(
                            reminder = reminder,
                            nowMillis = nowMillis,
                            onToggleComplete = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleComplete(reminder)
                            },
                            onSnoozeOneHour = { onSnoozeOneHour(reminder) },
                            onClick = { onReminderClick(reminder) }
                        )
                    }
                }
            } else {
                // Date Subtitle & Count Header
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = UzbekDateUtils.formatHomeSubtitle(nowMillis),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                            color = c.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "${todayReminders.size} ta eslatma",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Medium,
                                fontSize = 15.sp
                            ),
                            color = c.textPrimary.copy(alpha = 0.88f)
                        )
                    }
                }

                // Subtle Daily Progress Strip when today has reminders
                if (todayReminders.isNotEmpty()) {
                    item {
                        val doneCount = completedToday.size
                        val totalCount = todayReminders.size
                        val targetProgress = (doneCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
                        val animatedProgress by animateFloatAsState(
                            targetValue = targetProgress,
                            animationSpec = spring(stiffness = Spring.StiffnessLow),
                            label = "day_progress"
                        )

                        LiquidGlassSurface(
                            shape = RoundedCornerShape(16.dp),
                            containerColor = c.glassSurface,
                            elevation = if (c.isDark) 0.dp else 4.dp
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (doneCount == totalCount) {
                                            "Barcha eslatmalar bajarildi"
                                        } else {
                                            "Bugungi jarayon · $doneCount / $totalCount"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (doneCount == totalCount) c.success else c.textSecondary
                                    )
                                    if (silentDuringClass) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            EmeAnimatedIcon(
                                                kind = EmeIconKind.BELL_OFF,
                                                contentDescription = null,
                                                tint = c.primaryBright,
                                                size = 14.dp
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = "Dars rejimi",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = c.primaryBright
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(CircleShape)
                                        .background(c.hairline)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(animatedProgress)
                                            .fillMaxHeight()
                                            .clip(CircleShape)
                                            .background(
                                                if (doneCount == totalCount) {
                                                    Brush.horizontalGradient(listOf(c.success, c.success.copy(alpha = 0.78f)))
                                                } else {
                                                    Brush.horizontalGradient(listOf(c.primary, c.primaryBright))
                                                }
                                            )
                                    )
                                }
                            }
                        }
                    }
                } else if (silentDuringClass) {
                    item {
                        LiquidGlassSurface(
                            shape = RoundedCornerShape(12.dp),
                            containerColor = c.glassSurface
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                EmeAnimatedIcon(
                                    kind = EmeIconKind.BELL_OFF,
                                    contentDescription = null,
                                    tint = c.primaryBright,
                                    size = 15.dp
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.silent_mode_active_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textSecondary
                                )
                            }
                        }
                    }
                }

                // Missed Reminder Alert Cards
                items(missedAlerts, key = { "missed_${it.id}" }) { missed ->
                    MissedReminderCard(
                        reminder = missed,
                        suggestedTimeLabel = suggestedLabel,
                        onLater = { onDismissMissed(missed) },
                        onMove = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRescheduleMissed(missed, suggestedNextMillis)
                        },
                        onClick = { onReminderClick(missed) }
                    )
                }

                // Upcoming Today Reminders
                if (upcomingOrActive.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.section_upcoming),
                            style = MaterialTheme.typography.labelMedium,
                            color = c.textSecondary,
                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                        )
                    }
                    items(upcomingOrActive, key = { "up_${it.id}" }) { reminder ->
                        ReminderRowCard(
                            reminder = reminder,
                            nowMillis = nowMillis,
                            onToggleComplete = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleComplete(reminder)
                            },
                            onSnoozeOneHour = { onSnoozeOneHour(reminder) },
                            onClick = { onReminderClick(reminder) }
                        )
                    }
                }

                // Completed Today
                if (completedToday.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.section_completed),
                            style = MaterialTheme.typography.labelMedium,
                            color = c.textTertiary,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                        )
                    }
                    items(completedToday, key = { "done_${it.id}" }) { reminder ->
                        ReminderRowCard(
                            reminder = reminder,
                            nowMillis = nowMillis,
                            onToggleComplete = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleComplete(reminder)
                            },
                            onSnoozeOneHour = { onSnoozeOneHour(reminder) },
                            onClick = { onReminderClick(reminder) }
                        )
                    }
                }

                if (todayReminders.isEmpty()) {
                    item {
                        Spacer(Modifier.height(22.dp))
                        EmptyHintCard(
                            title = stringResource(R.string.empty_today_title),
                            subtitle = stringResource(R.string.empty_today_subtitle)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val c = EmeThemeTokens.colors
    Surface(
        shape = CircleShape,
        color = if (selected) c.primaryContainer else c.glassSurface,
        border = BorderStroke(
            0.9.dp,
            if (selected) c.primaryBorder else c.hairline
        ),
        onClick = onClick,
        modifier = Modifier.height(48.dp)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) c.primaryBright else c.textSecondary
            )
        }
    }
}

@Composable
private fun MissedReminderCard(
    reminder: ReminderEntity,
    suggestedTimeLabel: String,
    onLater: () -> Unit,
    onMove: () -> Unit,
    onClick: () -> Unit
) {
    val c = EmeThemeTokens.colors
    val missedTime = UzbekDateUtils.formatTime(reminder.triggerTimeMillis)
    EmeCard(
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag("missed_card_${reminder.id}"),
        cornerRadius = 24.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(c.dangerSoft),
                    contentAlignment = Alignment.Center
                ) {
                    EmeAnimatedIcon(
                        kind = EmeIconKind.CLOCK,
                        contentDescription = null,
                        tint = c.danger,
                        size = 21.dp
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = reminder.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = c.textPrimary,
                        maxLines = 2,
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
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "$missedTime ${stringResource(R.string.missed_at)} · $suggestedTimeLabel ${stringResource(R.string.move_suggestion)}",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 19.sp
                        ),
                        color = c.textSecondary
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onLater,
                    modifier = Modifier
                        .weight(0.85f)
                        .height(48.dp)
                        .testTag("missed_later_${reminder.id}"),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, c.hairline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = c.glassSurfaceInner,
                        contentColor = c.textPrimary
                    )
                ) {
                    Text(
                        text = stringResource(R.string.action_later),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Button(
                    onClick = onMove,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .testTag("missed_move_${reminder.id}"),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.primaryContainer,
                        contentColor = c.primaryBright
                    )
                ) {
                    Text(
                        text = "$suggestedTimeLabel ${stringResource(R.string.action_move_to)}",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun ReminderRowCard(
    reminder: ReminderEntity,
    nowMillis: Long,
    onToggleComplete: () -> Unit,
    onSnoozeOneHour: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val c = EmeThemeTokens.colors
    val isOverdue = reminder.isOverdue(nowMillis)
    val timeText = UzbekDateUtils.formatTime(reminder.triggerTimeMillis)
    val accentDotColor = when {
        reminder.isCompleted -> c.textTertiary
        isOverdue -> c.danger
        reminder.reminderType == ReminderType.EXAM -> c.warning
        else -> c.primaryBright
    }

    EmeCard(
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag("reminder_card_${reminder.id}"),
        cornerRadius = 20.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleComplete,
                    modifier = Modifier.testTag("reminder_check_${reminder.id}")
                ) {
                    EmeAnimatedIcon(
                        kind = if (reminder.isCompleted) {
                            EmeIconKind.CHECK_CIRCLE
                        } else {
                            EmeIconKind.CIRCLE_OUTLINE
                        },
                        contentDescription = "Bajarildi",
                        tint = if (reminder.isCompleted) c.success else accentDotColor,
                        size = 24.dp,
                        active = !reminder.isCompleted
                    )
                }

                Spacer(Modifier.width(2.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = reminder.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            textDecoration = if (reminder.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = if (reminder.isCompleted) c.textTertiary else c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (reminder.note.isNotBlank()) {
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = reminder.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = accentDotColor
                        )
                        Text("·", color = c.textTertiary)
                        Text(
                            text = "${reminder.reminderType.label} · ${reminder.repeat.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isOverdue) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.section_overdue),
                            style = MaterialTheme.typography.labelSmall,
                            color = c.danger
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = when (reminder.reminderPriority) {
                        ReminderPriority.ALARM -> c.primaryContainer
                        ReminderPriority.IMPORTANT -> c.warningSoft
                        ReminderPriority.NORMAL -> c.badgePillBg
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (reminder.reminderPriority == ReminderPriority.ALARM) {
                            EmeAnimatedIcon(
                                kind = EmeIconKind.ALARM,
                                contentDescription = null,
                                tint = c.primaryBright,
                                size = 13.dp
                            )
                        } else if (reminder.isCompleted) {
                            EmeAnimatedIcon(
                                kind = EmeIconKind.CHECK,
                                contentDescription = null,
                                tint = c.success,
                                size = 13.dp
                            )
                        }
                        Text(
                            text = reminder.reminderPriority.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = when (reminder.reminderPriority) {
                                ReminderPriority.ALARM -> c.primaryBright
                                ReminderPriority.IMPORTANT -> c.warning
                                ReminderPriority.NORMAL -> c.textSecondary
                            }
                        )
                    }
                }
            }

            // Optional Quick Actions Strip for overdue items or pre-reminder badges
            val hasPre = reminder.preRemindDays.isNotEmpty()
            if (hasPre || (isOverdue && onSnoozeOneHour != null)) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 50.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        reminder.preRemindDays.sortedDescending().forEach { d ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = c.primaryContainer.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    text = "-${d}k",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.primaryBright,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    if (isOverdue && onSnoozeOneHour != null) {
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onSnoozeOneHour),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = c.primaryContainer,
                                modifier = Modifier.height(34.dp)
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_plus_hour),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = c.primaryBright
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyHintCard(
    title: String,
    subtitle: String
) {
    val c = EmeThemeTokens.colors
    EmeCard(cornerRadius = 24.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 34.dp),
            horizontalAlignment = Alignment.CenterHorizontally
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
                    contentDescription = null,
                    tint = c.primaryBright,
                    size = 29.dp
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = c.textPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}
