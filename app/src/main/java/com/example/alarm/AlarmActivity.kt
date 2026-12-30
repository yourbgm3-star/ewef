package com.example.alarm

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.EmeApplication
import com.example.R
import com.example.data.AppSettings
import com.example.data.ReminderPriority
import com.example.data.RepeatMode as ReminderRepeatMode
import com.example.data.ThemeMode
import com.example.ui.components.EmeAnimatedIcon
import com.example.ui.components.EmeIconKind
import com.example.ui.components.GlassCircleButton
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.theme.EmeTheme
import com.example.ui.theme.EmeThemeTokens
import com.example.util.UzbekDateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private data class SignalDisplayState(
    val reminderId: Long = -1L,
    val notificationId: Int = -1,
    val title: String = "Eslatma",
    val note: String = "",
    val typeLabel: String = "Dars",
    val priorityLabel: String = ReminderPriority.ALARM.label,
    val repeatLabel: String = ReminderRepeatMode.ONCE.label,
    val triggerTimeMillis: Long = System.currentTimeMillis()
)

class AlarmActivity : ComponentActivity() {

    private var signalState by mutableStateOf(SignalDisplayState())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreen()

        val app = application as EmeApplication
        signalState = parseIntent(intent)
        enrichFromDatabase(app, signalState.reminderId)
        startAlarmSoundIfAllowed(app)

        setContent {
            val settings by app.settingsStore.settingsFlow.collectAsStateWithLifecycle(
                initialValue = AppSettings()
            )
            val isDark = when (settings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            EmeTheme(darkTheme = isDark) {
                FullScreenSignalContent(
                    state = signalState,
                    onBack = { closeOnly(app) },
                    onStarted = { completeAndClose(app) },
                    onSnooze = { minutes -> snoozeAndClose(app, minutes) },
                    onCancel = { cancelAndClose(app) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val app = application as EmeApplication
        val incoming = parseIntent(intent)
        val isDuplicate = incoming.reminderId == signalState.reminderId &&
            incoming.triggerTimeMillis == signalState.triggerTimeMillis &&
            incoming.reminderId > 0L
        signalState = incoming
        enrichFromDatabase(app, incoming.reminderId)
        if (!isDuplicate) {
            startAlarmSoundIfAllowed(app)
        }
    }

    override fun onDestroy() {
        (application as EmeApplication).soundPlayer.stop()
        super.onDestroy()
    }

    private fun parseIntent(intent: Intent): SignalDisplayState {
        val priorityName = intent.getStringExtra(NotificationHelper.EXTRA_REMINDER_PRIORITY)
            ?: ReminderPriority.ALARM.name
        val priority = runCatching { ReminderPriority.valueOf(priorityName) }
            .getOrDefault(ReminderPriority.ALARM)
        return SignalDisplayState(
            reminderId = intent.getLongExtra(NotificationHelper.EXTRA_REMINDER_ID, -1L),
            notificationId = intent.getIntExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, -1),
            title = intent.getStringExtra(NotificationHelper.EXTRA_REMINDER_TITLE) ?: "Eslatma",
            note = intent.getStringExtra(NotificationHelper.EXTRA_REMINDER_NOTE) ?: "",
            typeLabel = intent.getStringExtra(NotificationHelper.EXTRA_REMINDER_TYPE) ?: "Dars",
            priorityLabel = priority.label,
            repeatLabel = intent.getStringExtra(NotificationHelper.EXTRA_REMINDER_REPEAT)
                ?: ReminderRepeatMode.ONCE.label,
            triggerTimeMillis = intent.getLongExtra(
                NotificationHelper.EXTRA_REMINDER_TIME,
                System.currentTimeMillis()
            )
        )
    }

    private fun enrichFromDatabase(app: EmeApplication, reminderId: Long) {
        if (reminderId <= 0L) return
        lifecycleScope.launch(Dispatchers.IO) {
            val entity = app.database.reminderDao().getById(reminderId) ?: return@launch
            val current = signalState
            if (current.reminderId == entity.id) {
                signalState = current.copy(
                    title = entity.title.ifBlank { current.title },
                    note = entity.note.ifBlank { current.note },
                    typeLabel = entity.reminderType.label,
                    priorityLabel = entity.reminderPriority.label,
                    repeatLabel = entity.repeat.label
                )
            }
        }
    }

    private fun startAlarmSoundIfAllowed(app: EmeApplication) {
        lifecycleScope.launch(Dispatchers.IO) {
            val settings = app.settingsStore.getSettingsOnce()
            if (!settings.silentDuringClass) {
                app.soundPlayer.playAlarmLoop(settings.selectedRingtone)
            } else {
                // Obey class silent mode: no looping ringtone
                app.soundPlayer.stop()
            }
        }
    }

    private fun completeAndClose(app: EmeApplication) {
        val current = signalState
        app.soundPlayer.stop()
        if (current.notificationId >= 0) NotificationHelper.cancel(this, current.notificationId)
        lifecycleScope.launch(Dispatchers.IO) {
            if (current.reminderId > 0L) {
                val entity = app.database.reminderDao().getById(current.reminderId)
                // For one-time reminders, mark completed and cancel alarm.
                // For repeating reminders, AlarmReceiver already scheduled the next occurrence.
                if (entity == null || entity.repeat == ReminderRepeatMode.ONCE) {
                    app.database.reminderDao().setCompleted(current.reminderId, true)
                    app.database.reminderDao().updateSchedulingState(
                        id = current.reminderId,
                        status = com.example.data.SchedulingStatus.COMPLETED.id,
                        scheduledAtMillis = System.currentTimeMillis(),
                        errorMessage = ""
                    )
                    app.alarmScheduler.cancelReminder(current.reminderId)
                }
            }
            finish()
        }
    }

    private fun snoozeAndClose(app: EmeApplication, minutes: Int) {
        val current = signalState
        app.soundPlayer.stop()
        if (current.notificationId >= 0) NotificationHelper.cancel(this, current.notificationId)
        lifecycleScope.launch(Dispatchers.IO) {
            if (current.reminderId > 0L) {
                val entity = app.database.reminderDao().getById(current.reminderId)
                if (entity != null) {
                    val now = System.currentTimeMillis()
                    if (entity.repeat == ReminderRepeatMode.ONCE) {
                        val snoozedTime = now + minutes * 60_000L
                        app.database.reminderDao().reschedule(current.reminderId, snoozedTime)
                    }
                    val snoozeResult = app.alarmScheduler.scheduleSnooze(entity, minutes, now)
                    app.reminderRepository.persistSchedulingResult(current.reminderId, snoozeResult, now)
                }
            }
            finish()
        }
    }

    private fun cancelAndClose(app: EmeApplication) {
        val current = signalState
        app.soundPlayer.stop()
        if (current.notificationId >= 0) NotificationHelper.cancel(this, current.notificationId)
        lifecycleScope.launch(Dispatchers.IO) {
            if (current.reminderId > 0L) {
                app.database.reminderDao().dismissMissed(current.reminderId)
            }
            finish()
        }
    }

    private fun closeOnly(app: EmeApplication) {
        val current = signalState
        app.soundPlayer.stop()
        if (current.notificationId >= 0) NotificationHelper.cancel(this, current.notificationId)
        finish()
    }

    private fun configureLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON
        )
    }
}

@Composable
private fun FullScreenSignalContent(
    state: SignalDisplayState,
    onBack: () -> Unit,
    onStarted: () -> Unit,
    onSnooze: (Int) -> Unit,
    onCancel: () -> Unit
) {
    val c = EmeThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    val timeText = UzbekDateUtils.formatTime(state.triggerTimeMillis)
    val dateLabel = UzbekDateUtils.formatShortDateLabel(state.triggerTimeMillis)

    // Subtle breathing glow on priority pill
    val pulseTransition = rememberInfiniteTransition(label = "signal_bell_pulse")
    val bellAlpha by pulseTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bell_alpha"
    )

    val cardBgTop = if (c.isDark) Color(0xD9191B22) else Color(0xDDFDFEFF)
    val cardBgBottom = if (c.isDark) Color(0xCC12141A) else Color(0xCCF2F5FC)
    val pillBg = if (c.isDark) Color(0xCC161820) else Color(0xD9FFFFFF)

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top Header: Circular glass back button + centered "Signal"
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                GlassCircleButton(
                    iconKind = EmeIconKind.CHEVRON_LEFT,
                    contentDescription = stringResource(R.string.action_cancel),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBack()
                    },
                    testTag = "alarm_back_button",
                    modifier = Modifier.align(Alignment.CenterStart)
                )

                Text(
                    text = stringResource(R.string.alarm_screen_title),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    ),
                    color = c.textPrimary,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Center Hero Section
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(22.dp))

                // Small Priority Badge Pill (bell + "Budilnik" / "Muhim")
                Surface(
                    shape = CircleShape,
                    color = c.primaryContainer.copy(alpha = if (c.isDark) 0.50f else 0.90f),
                    border = BorderStroke(0.85.dp, c.primaryBorder.copy(alpha = 0.45f)),
                    modifier = Modifier.alpha(bellAlpha)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EmeAnimatedIcon(
                            kind = EmeIconKind.ALARM,
                            tint = c.primaryBright,
                            size = 16.dp
                        )
                        Text(
                            text = state.priorityLabel,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            ),
                            color = c.primaryBright
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Giant Bold Digital Time
                Text(
                    text = timeText,
                    fontSize = 76.sp,
                    lineHeight = 80.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = c.textPrimary,
                    letterSpacing = (-2.6).sp,
                    modifier = Modifier.testTag("alarm_time_text")
                )

                Spacer(Modifier.height(10.dp))

                // Date · Repeat Subtitle (e.g. "Bugun · Bir marta")
                Text(
                    text = "$dateLabel · ${state.repeatLabel}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 17.sp
                    ),
                    color = c.textSecondary
                )

                Spacer(Modifier.height(34.dp))

                // Translucent Glass Reminder Card (NO sound description, NO ringtone label!)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(
                            elevation = if (c.isDark) 16.dp else 10.dp,
                            shape = RoundedCornerShape(26.dp),
                            ambientColor = c.glassBarShadow,
                            spotColor = c.glassBarShadow
                        )
                        .clip(RoundedCornerShape(26.dp))
                        .background(Brush.verticalGradient(listOf(cardBgTop, cardBgBottom)))
                        .border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(listOf(c.glassRimTop, c.glassRimBottom)),
                            shape = RoundedCornerShape(26.dp)
                        )
                        .padding(horizontal = 20.dp, vertical = 20.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = c.primaryContainer.copy(alpha = if (c.isDark) 0.72f else 0.95f)
                            ) {
                                Text(
                                    text = state.typeLabel,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                    ),
                                    color = c.primaryBright,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }

                            Text(
                                text = stringResource(R.string.alarm_status_waiting),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = c.textSecondary
                            )
                        }

                        Spacer(Modifier.height(16.dp))

                        Text(
                            text = state.title,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 28.sp,
                                lineHeight = 34.sp
                            ),
                            color = c.textPrimary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("alarm_title_text")
                        )

                        if (state.note.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = state.note,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                                color = c.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Bottom Action Sheet Area with subtle top hairline divider
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (c.isDark) Color(0x6606070A) else Color(0x66FFFFFF)
                    )
            ) {
                HorizontalDivider(color = c.hairline, thickness = 0.8.dp)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Primary Glowing "Boshladim" Pill Button
                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onStarted()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .shadow(
                                elevation = 14.dp,
                                shape = CircleShape,
                                ambientColor = c.primary.copy(alpha = 0.45f),
                                spotColor = c.primary.copy(alpha = 0.55f)
                            )
                            .testTag("alarm_dismiss_button"),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.primary,
                            contentColor = Color.White
                        )
                    ) {
                        EmeAnimatedIcon(
                            kind = EmeIconKind.PLAY,
                            tint = Color.White,
                            size = 20.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.alarm_started),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 18.sp
                            )
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    Text(
                        text = stringResource(R.string.alarm_snooze_later),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = c.textSecondary
                    )

                    Spacer(Modifier.height(12.dp))

                    // 3 Snooze Pill Buttons: 10 daqiqa / 30 daqiqa / 60 daqiqa
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        listOf(10, 30, 60).forEach { minutes ->
                            Surface(
                                shape = RoundedCornerShape(28.dp),
                                color = pillBg,
                                border = BorderStroke(
                                    width = 0.9.dp,
                                    brush = Brush.verticalGradient(
                                        listOf(c.glassRimTop, c.glassRimBottom)
                                    )
                                ),
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSnooze(minutes)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(60.dp)
                                    .testTag("alarm_snooze_${minutes}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 8.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "$minutes",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 17.sp,
                                            lineHeight = 19.sp
                                        ),
                                        color = c.textPrimary,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = stringResource(R.string.alarm_minute_unit),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 14.sp,
                                            lineHeight = 16.sp
                                        ),
                                        color = c.textPrimary.copy(alpha = 0.90f),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Red "Bekor qilish" Action
                    TextButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCancel()
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("alarm_cancel_button")
                    ) {
                        EmeAnimatedIcon(
                            kind = EmeIconKind.CLOSE,
                            tint = c.danger,
                            size = 18.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_cancel),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Medium,
                                fontSize = 17.sp
                            ),
                            color = c.danger
                        )
                    }
                }
            }
        }
    }
}
