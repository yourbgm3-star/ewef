package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.MainActivity
import com.example.data.ReminderEntity
import com.example.data.ReminderPriority
import com.example.data.RepeatMode
import com.example.data.SchedulingStatus
import com.example.util.UzbekDateUtils
import java.util.Calendar

sealed class AlarmScheduleResult {
    abstract val status: SchedulingStatus

    data class Scheduled(
        override val status: SchedulingStatus,
        val triggerAtMillis: Long
    ) : AlarmScheduleResult()

    data class Skipped(
        override val status: SchedulingStatus,
        val reason: String
    ) : AlarmScheduleResult()

    data class FailedPermission(
        val error: String
    ) : AlarmScheduleResult() {
        override val status: SchedulingStatus = SchedulingStatus.FAILED_PERMISSION
    }

    data class FailedError(
        val error: String
    ) : AlarmScheduleResult() {
        override val status: SchedulingStatus = SchedulingStatus.FAILED_ERROR
    }

    val errorMessage: String
        get() = when (this) {
            is Scheduled -> if (status == SchedulingStatus.SCHEDULED_INEXACT) {
                "Aniq budilnik ruxsati berilmagan — taxminiy rejimda rejalashtirildi"
            } else {
                ""
            }
            is Skipped -> if (status == SchedulingStatus.PAST_DUE) reason else ""
            is FailedPermission -> error
            is FailedError -> error
        }
}

class AlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExact(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { alarmManager.canScheduleExactAlarms() }.getOrDefault(false)
        } else {
            true
        }
    }

    fun isAlarmRegistered(reminderId: Long): Boolean {
        if (reminderId <= 0L) return false
        val pi = PendingIntent.getBroadcast(
            context,
            mainRequestCode(reminderId),
            buildBaseFireIntent(reminderId, SLOT_MAIN),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        return pi != null
    }

    fun isSnoozeRegistered(reminderId: Long): Boolean {
        if (reminderId <= 0L) return false
        val pi = PendingIntent.getBroadcast(
            context,
            snoozeRequestCode(reminderId),
            buildBaseFireIntent(reminderId, SLOT_SNOOZE),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        return pi != null
    }

    fun scheduleReminder(
        reminder: ReminderEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): AlarmScheduleResult {
        cancelReminder(reminder.id)

        if (reminder.isCompleted) {
            return AlarmScheduleResult.Skipped(SchedulingStatus.COMPLETED, "Bajarilgan")
        }
        if (!reminder.isEnabled) {
            return AlarmScheduleResult.Skipped(SchedulingStatus.DISABLED, "O'chirilgan")
        }
        if (reminder.triggerTimeMillis <= nowMillis) {
            return AlarmScheduleResult.Skipped(SchedulingStatus.PAST_DUE, "Belgilangan vaqt o'tib ketgan")
        }

        val mainResult = scheduleExactInternal(
            requestCode = mainRequestCode(reminder.id),
            slot = SLOT_MAIN,
            triggerAtMillis = reminder.triggerTimeMillis,
            reminder = reminder,
            isPreReminder = false,
            isSnooze = false,
            preDays = 0
        )

        // Schedule pre-reminders (7, 3, 1 days before) if still in the future
        reminder.preRemindDays.forEach { daysBefore ->
            val preTime = reminder.triggerTimeMillis - daysBefore * 86_400_000L
            if (preTime > nowMillis) {
                val preResult = scheduleExactInternal(
                    requestCode = preRequestCode(reminder.id, daysBefore),
                    slot = "pre_$daysBefore",
                    triggerAtMillis = preTime,
                    reminder = reminder,
                    isPreReminder = true,
                    isSnooze = false,
                    preDays = daysBefore
                )
                if (preResult is AlarmScheduleResult.FailedError ||
                    preResult is AlarmScheduleResult.FailedPermission
                ) {
                    Log.w(TAG, "Pre-reminder ($daysBefore d) failed for id=${reminder.id}: ${preResult.errorMessage}")
                }
            }
        }

        return mainResult
    }

    fun scheduleSnooze(
        reminder: ReminderEntity,
        minutes: Int = 5,
        nowMillis: Long = System.currentTimeMillis()
    ): AlarmScheduleResult {
        cancelSlot(snoozeRequestCode(reminder.id), reminder.id, SLOT_SNOOZE)
        val snoozeTime = nowMillis + minutes.coerceAtLeast(1) * 60_000L
        return scheduleExactInternal(
            requestCode = snoozeRequestCode(reminder.id),
            slot = SLOT_SNOOZE,
            triggerAtMillis = snoozeTime,
            reminder = reminder,
            isPreReminder = false,
            isSnooze = true,
            preDays = 0
        )
    }

    fun cancelReminder(reminderId: Long) {
        if (reminderId <= 0L) return
        cancelSlot(mainRequestCode(reminderId), reminderId, SLOT_MAIN)
        cancelSlot(snoozeRequestCode(reminderId), reminderId, SLOT_SNOOZE)
        listOf(1, 3, 7).forEach { days ->
            cancelSlot(preRequestCode(reminderId, days), reminderId, "pre_$days")
        }
        // Cancel alarm-clock show PendingIntent if any
        val showIntent = buildShowIntent(reminderId)
        val showPi = PendingIntent.getActivity(
            context,
            showRequestCode(reminderId),
            showIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (showPi != null) {
            showPi.cancel()
        }
        // Also cancel any legacy intent created without explicit action/URI (safe upgrade path)
        cancelLegacySlot(mainRequestCode(reminderId))
        cancelLegacySlot(snoozeRequestCode(reminderId))
        listOf(1, 3, 7).forEach { days ->
            cancelLegacySlot(preRequestCode(reminderId, days))
        }
    }

    private fun cancelSlot(requestCode: Int, reminderId: Long, slot: String) {
        val intent = buildBaseFireIntent(reminderId, slot)
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            runCatching { alarmManager.cancel(pi) }
            pi.cancel()
        }
    }

    private fun cancelLegacySlot(requestCode: Int) {
        val legacyIntent = Intent(context, AlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            legacyIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            runCatching { alarmManager.cancel(pi) }
            pi.cancel()
        }
    }

    private fun buildBaseFireIntent(reminderId: Long, slot: String): Intent {
        return Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_FIRE_REMINDER
            data = Uri.parse("eme://alarm/$reminderId/$slot")
        }
    }

    private fun buildShowIntent(reminderId: Long): Intent {
        return Intent(context, MainActivity::class.java).apply {
            action = ACTION_SHOW_REMINDER
            data = Uri.parse("eme://alarm-show/$reminderId")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(NotificationHelper.EXTRA_OPEN_REMINDER_ID, reminderId)
        }
    }

    private fun scheduleExactInternal(
        requestCode: Int,
        slot: String,
        triggerAtMillis: Long,
        reminder: ReminderEntity,
        isPreReminder: Boolean,
        isSnooze: Boolean,
        preDays: Int
    ): AlarmScheduleResult {
        val intent = buildBaseFireIntent(reminder.id, slot).apply {
            putExtra(NotificationHelper.EXTRA_REMINDER_ID, reminder.id)
            putExtra(NotificationHelper.EXTRA_REMINDER_TITLE, reminder.title)
            putExtra(NotificationHelper.EXTRA_REMINDER_TYPE, reminder.reminderType.label)
            putExtra(NotificationHelper.EXTRA_REMINDER_PRIORITY, reminder.priority)
            putExtra(NotificationHelper.EXTRA_REMINDER_REPEAT, reminder.repeat.label)
            putExtra(NotificationHelper.EXTRA_REMINDER_NOTE, reminder.note)
            putExtra(NotificationHelper.EXTRA_REMINDER_TIME, triggerAtMillis)
            putExtra(NotificationHelper.EXTRA_IS_PRE_REMINDER, isPreReminder)
            putExtra(NotificationHelper.EXTRA_IS_SNOOZE, isSnooze)
            putExtra(NotificationHelper.EXTRA_PRE_DAYS, preDays)
            putExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, requestCode)
        }

        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isFullScreenPriority = reminder.reminderPriority == ReminderPriority.IMPORTANT ||
            reminder.reminderPriority == ReminderPriority.ALARM
        val exactAllowed = canScheduleExact()

        return try {
            if (isFullScreenPriority && !isPreReminder && exactAllowed) {
                val showPi = PendingIntent.getActivity(
                    context,
                    showRequestCode(reminder.id),
                    buildShowIntent(reminder.id),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAtMillis, showPi),
                    pi
                )
                AlarmScheduleResult.Scheduled(SchedulingStatus.SCHEDULED_ALARM_CLOCK, triggerAtMillis)
            } else if (exactAllowed) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pi
                )
                AlarmScheduleResult.Scheduled(SchedulingStatus.SCHEDULED_EXACT, triggerAtMillis)
            } else {
                // Exact alarm permission denied: fallback honestly and report SCHEDULED_INEXACT
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pi
                )
                AlarmScheduleResult.Scheduled(SchedulingStatus.SCHEDULED_INEXACT, triggerAtMillis)
            }
        } catch (se: SecurityException) {
            Log.e(TAG, "SecurityException scheduling reminder id=${reminder.id}", se)
            // Try inexact fallback so the reminder isn't completely lost, while honestly reporting permission issue
            val fallbackOk = runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }.isSuccess
            if (fallbackOk) {
                AlarmScheduleResult.Scheduled(SchedulingStatus.SCHEDULED_INEXACT, triggerAtMillis)
            } else {
                AlarmScheduleResult.FailedPermission(
                    se.message ?: "Aniq budilnik ruxsati berilmagan"
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to schedule reminder id=${reminder.id}", e)
            AlarmScheduleResult.FailedError(
                e.message ?: "Signalni rejalashtirishda xatolik yuz berdi"
            )
        }
    }

    fun computeNextOccurrence(
        reminder: ReminderEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        val base = Calendar.getInstance().apply {
            timeInMillis = reminder.triggerTimeMillis
        }
        return when (reminder.repeat) {
            RepeatMode.ONCE -> null
            RepeatMode.DAILY -> {
                val cal = base.clone() as Calendar
                var guard = 0
                do {
                    cal.add(Calendar.DAY_OF_YEAR, 1)
                    guard++
                } while (cal.timeInMillis <= nowMillis && guard < 3650)
                if (cal.timeInMillis > nowMillis) cal.timeInMillis else null
            }
            RepeatMode.WEEKLY -> {
                val targetDays = reminder.weeklyDays.ifEmpty { setOf(UzbekDateUtils.isoDayOfWeek(base)) }
                val cal = base.clone() as Calendar
                if (cal.timeInMillis < nowMillis) {
                    // Jump quickly to one day before now preserving wall-clock time-of-day
                    val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
                    cal.set(Calendar.YEAR, nowCal.get(Calendar.YEAR))
                    cal.set(Calendar.DAY_OF_YEAR, nowCal.get(Calendar.DAY_OF_YEAR))
                    cal.add(Calendar.DAY_OF_YEAR, -1)
                }
                repeat(60) {
                    cal.add(Calendar.DAY_OF_YEAR, 1)
                    if (cal.timeInMillis > nowMillis && UzbekDateUtils.isoDayOfWeek(cal) in targetDays) {
                        return cal.timeInMillis
                    }
                }
                null
            }
            RepeatMode.MONTHLY -> {
                val anchorDay = base.get(Calendar.DAY_OF_MONTH)
                val hour = base.get(Calendar.HOUR_OF_DAY)
                val minute = base.get(Calendar.MINUTE)
                val second = base.get(Calendar.SECOND)
                val ms = base.get(Calendar.MILLISECOND)
                for (monthsAhead in 1..240) {
                    val candidate = Calendar.getInstance().apply {
                        set(Calendar.YEAR, base.get(Calendar.YEAR))
                        set(Calendar.MONTH, base.get(Calendar.MONTH))
                        set(Calendar.DAY_OF_MONTH, 1)
                        add(Calendar.MONTH, monthsAhead)
                        val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
                        set(Calendar.DAY_OF_MONTH, minOf(anchorDay, maxDay))
                        set(Calendar.HOUR_OF_DAY, hour)
                        set(Calendar.MINUTE, minute)
                        set(Calendar.SECOND, second)
                        set(Calendar.MILLISECOND, ms)
                    }
                    if (candidate.timeInMillis > nowMillis) {
                        return candidate.timeInMillis
                    }
                }
                null
            }
        }
    }

    fun mainRequestCode(id: Long): Int = stableBaseCode(id)
    private fun snoozeRequestCode(id: Long): Int = stableBaseCode(id) + 1
    private fun preRequestCode(id: Long, days: Int): Int = stableBaseCode(id) + 2 + days
    private fun showRequestCode(id: Long): Int = stableBaseCode(id) + 5

    private fun stableBaseCode(id: Long): Int {
        val folded = (id xor (id ushr 32)).toInt() and 0x07FFFFFF
        return folded * 10
    }

    companion object {
        private const val TAG = "EmeAlarmScheduler"
        const val ACTION_FIRE_REMINDER = "com.example.action.FIRE_REMINDER"
        const val ACTION_SHOW_REMINDER = "com.example.action.SHOW_REMINDER"
        const val SLOT_MAIN = "main"
        const val SLOT_SNOOZE = "snooze"
    }
}
