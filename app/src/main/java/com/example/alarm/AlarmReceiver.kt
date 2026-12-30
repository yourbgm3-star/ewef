package com.example.alarm

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import com.example.EmeApplication
import com.example.data.ReminderPriority
import com.example.data.RepeatMode
import com.example.data.SchedulingStatus
import com.example.util.UzbekDateUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // Accept explicit action, plus null action for safe upgrade compatibility with legacy alarms
        if (intent.action != null && intent.action != AlarmScheduler.ACTION_FIRE_REMINDER) {
            return
        }

        val pendingResult = goAsync()
        val app = context.applicationContext as EmeApplication

        // Hold a short partial wake lock so the CPU stays awake until delivery finishes
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val partialLock = runCatching {
            powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "Eme:AlarmReceiverLock"
            ).apply {
                setReferenceCounted(false)
                acquire(15_000L)
            }
        }.getOrNull()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                handleAlarmReceive(context, app, powerManager, intent)
            } catch (e: Exception) {
                Log.e(TAG, "Unhandled error in AlarmReceiver", e)
            } finally {
                runCatching {
                    if (partialLock?.isHeld == true) partialLock.release()
                }
                pendingResult.finish()
            }
        }
    }

    internal suspend fun handleAlarmReceive(
        context: Context,
        app: EmeApplication,
        powerManager: PowerManager,
        intent: Intent,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val reminderId = intent.getLongExtra(NotificationHelper.EXTRA_REMINDER_ID, -1L)
        val isPreReminder = intent.getBooleanExtra(NotificationHelper.EXTRA_IS_PRE_REMINDER, false)
        val isSnooze = intent.getBooleanExtra(NotificationHelper.EXTRA_IS_SNOOZE, false)
        val preDays = intent.getIntExtra(NotificationHelper.EXTRA_PRE_DAYS, 0)
        val notificationId = intent.getIntExtra(
            NotificationHelper.EXTRA_NOTIFICATION_ID,
            ((nowMillis % 100000L).toInt()).coerceAtLeast(1)
        )
        val triggerTimeMillis = intent.getLongExtra(
            NotificationHelper.EXTRA_REMINDER_TIME,
            nowMillis
        )

        // Authoritative Room check: never deliver deleted, completed, disabled, or duplicate alarms
        val entity = if (reminderId > 0L) {
            app.database.reminderDao().getById(reminderId)
        } else {
            null
        }

        if (reminderId > 0L) {
            if (entity == null) {
                Log.i(TAG, "Ignoring stale alarm for deleted reminderId=$reminderId")
                app.alarmScheduler.cancelReminder(reminderId)
                return
            }
            if (entity.isCompleted) {
                Log.i(TAG, "Ignoring alarm for completed reminderId=$reminderId")
                app.alarmScheduler.cancelReminder(reminderId)
                app.database.reminderDao().updateSchedulingState(
                    id = reminderId,
                    status = SchedulingStatus.COMPLETED.id,
                    scheduledAtMillis = entity.lastScheduledAtMillis,
                    errorMessage = ""
                )
                return
            }
            if (!entity.isEnabled) {
                Log.i(TAG, "Ignoring alarm for disabled reminderId=$reminderId")
                app.alarmScheduler.cancelReminder(reminderId)
                app.database.reminderDao().updateSchedulingState(
                    id = reminderId,
                    status = SchedulingStatus.DISABLED.id,
                    scheduledAtMillis = entity.lastScheduledAtMillis,
                    errorMessage = ""
                )
                return
            }
            if (!isPreReminder && !isSnooze && entity.lastDeliveredForTriggerMillis == triggerTimeMillis) {
                Log.i(TAG, "Ignoring duplicate delivery for reminderId=$reminderId trigger=$triggerTimeMillis")
                return
            }
        }

        // Prefer latest DB values if available so edited reminders always display fresh content
        val title = entity?.title?.ifBlank { null }
            ?: intent.getStringExtra(NotificationHelper.EXTRA_REMINDER_TITLE)
            ?: "Eslatma"
        val typeLabel = entity?.reminderType?.label
            ?: intent.getStringExtra(NotificationHelper.EXTRA_REMINDER_TYPE)
            ?: "Dars"
        val priority = entity?.reminderPriority
            ?: runCatching {
                ReminderPriority.valueOf(
                    intent.getStringExtra(NotificationHelper.EXTRA_REMINDER_PRIORITY)
                        ?: ReminderPriority.NORMAL.name
                )
            }.getOrDefault(ReminderPriority.NORMAL)
        val repeatLabel = entity?.repeat?.label
            ?: intent.getStringExtra(NotificationHelper.EXTRA_REMINDER_REPEAT)
            ?: "Bir marta"
        val note = entity?.note
            ?: intent.getStringExtra(NotificationHelper.EXTRA_REMINDER_NOTE)
            ?: ""

        val settings = app.settingsStore.getSettingsOnce()
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val isQuietNow = settings.isWithinQuietHours(
            nowCal.get(Calendar.HOUR_OF_DAY),
            nowCal.get(Calendar.MINUTE)
        )

        val subtitle = if (isPreReminder) {
            "$typeLabel · $preDays kun qoldi"
        } else {
            val timeText = UzbekDateUtils.formatTime(triggerTimeMillis)
            val soundLabel = if (settings.silentDuringClass) {
                "Bildirishnoma"
            } else {
                settings.selectedRingtone.displayName
            }
            "$typeLabel · $timeText · $soundLabel"
        }

        val isFullScreenPriority = !isPreReminder &&
            (priority == ReminderPriority.IMPORTANT || priority == ReminderPriority.ALARM)

        if (isFullScreenPriority) {
            wakeScreenBriefly(powerManager)
        }

        val posted = NotificationHelper.showReminderNotification(
            context = context,
            notificationId = notificationId,
            reminderId = reminderId,
            title = title,
            subtitle = subtitle,
            priority = if (isPreReminder) ReminderPriority.NORMAL else priority,
            settings = settings,
            isQuietNow = isQuietNow,
            typeLabel = typeLabel,
            repeatLabel = repeatLabel,
            note = note,
            triggerTimeMillis = triggerTimeMillis
        )

        val deliveryStatus = when {
            posted -> STATUS_DELIVERED
            !NotificationHelper.areNotificationsEnabled(context) -> STATUS_BLOCKED_PERMISSION
            else -> STATUS_ERROR
        }

        app.settingsStore.saveDeliveryLog(
            timestamp = nowMillis,
            title = title,
            status = deliveryStatus
        )

        if (entity != null) {
            val recordedTrigger = if (!isPreReminder && !isSnooze) {
                triggerTimeMillis
            } else {
                entity.lastDeliveredForTriggerMillis
            }
            app.database.reminderDao().updateDeliveryState(
                id = entity.id,
                deliveredAtMillis = nowMillis,
                forTriggerMillis = recordedTrigger,
                status = deliveryStatus
            )
        }

        // Launch full-screen AlarmActivity immediately over other apps and lock screen
        if (isFullScreenPriority) {
            launchFullScreenAlarm(
                context = context,
                notificationId = notificationId,
                reminderId = reminderId,
                title = title,
                typeLabel = typeLabel,
                priority = priority,
                repeatLabel = repeatLabel,
                note = note,
                triggerTimeMillis = triggerTimeMillis
            )
        }

        // Update scheduling state or advance recurring reminders automatically
        if (entity != null && !isPreReminder) {
            if (!isSnooze && entity.repeat != RepeatMode.ONCE) {
                val baseNow = maxOf(nowMillis, triggerTimeMillis)
                val nextTime = app.alarmScheduler.computeNextOccurrence(entity, baseNow)
                if (nextTime != null) {
                    val updated = entity.copy(
                        triggerTimeMillis = nextTime,
                        isMissedDismissed = false,
                        timeZoneId = TimeZone.getDefault().id,
                        lastDeliveredAtMillis = nowMillis,
                        lastDeliveredForTriggerMillis = triggerTimeMillis,
                        lastDeliveryStatus = deliveryStatus
                    )
                    app.database.reminderDao().update(updated)
                    val scheduleResult = app.alarmScheduler.scheduleReminder(updated, nowMillis)
                    app.reminderRepository.persistSchedulingResult(updated.id, scheduleResult, nowMillis)
                }
            } else if (entity.repeat == RepeatMode.ONCE) {
                // One-time alarm just fired; no longer registered with AlarmManager
                app.database.reminderDao().updateSchedulingState(
                    id = entity.id,
                    status = SchedulingStatus.PAST_DUE.id,
                    scheduledAtMillis = entity.lastScheduledAtMillis,
                    errorMessage = ""
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun wakeScreenBriefly(powerManager: PowerManager) {
        if (powerManager.isInteractive) return
        runCatching {
            val screenLock = powerManager.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "Eme:AlarmScreenWake"
            )
            screenLock.acquire(5_000L)
        }
    }

    private fun launchFullScreenAlarm(
        context: Context,
        notificationId: Int,
        reminderId: Long,
        title: String,
        typeLabel: String,
        priority: ReminderPriority,
        repeatLabel: String,
        note: String,
        triggerTimeMillis: Long
    ) {
        val alarmIntent = Intent(context, AlarmActivity::class.java).apply {
            data = Uri.parse("eme://alarm-fullscreen/$reminderId/$notificationId")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_NO_USER_ACTION
            putExtra(NotificationHelper.EXTRA_REMINDER_ID, reminderId)
            putExtra(NotificationHelper.EXTRA_REMINDER_TITLE, title)
            putExtra(NotificationHelper.EXTRA_REMINDER_TYPE, typeLabel)
            putExtra(NotificationHelper.EXTRA_REMINDER_PRIORITY, priority.name)
            putExtra(NotificationHelper.EXTRA_REMINDER_REPEAT, repeatLabel)
            putExtra(NotificationHelper.EXTRA_REMINDER_NOTE, note)
            putExtra(NotificationHelper.EXTRA_REMINDER_TIME, triggerTimeMillis)
            putExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, notificationId)
        }

        val directStarted = runCatching {
            val opts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                @Suppress("DEPRECATION")
                ActivityOptions.makeBasic()
                    .setPendingIntentCreatorBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                    .toBundle()
            } else {
                null
            }
            if (opts != null) {
                context.startActivity(alarmIntent, opts)
            } else {
                context.startActivity(alarmIntent)
            }
            true
        }.getOrDefault(false)

        val canOverlay = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
        if (!directStarted || canOverlay) {
            runCatching {
                val pi = PendingIntent.getActivity(
                    context,
                    notificationId * 10 + 4,
                    alarmIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    @Suppress("DEPRECATION")
                    val opts = ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                        )
                        .toBundle()
                    pi.send(context, 0, null, null, null, null, opts)
                } else {
                    pi.send()
                }
            }
        }
    }

    companion object {
        private const val TAG = "EmeAlarmReceiver"
        const val STATUS_DELIVERED = "DELIVERED"
        const val STATUS_BLOCKED_PERMISSION = "BLOCKED_PERMISSION"
        const val STATUS_ERROR = "ERROR"
    }
}
