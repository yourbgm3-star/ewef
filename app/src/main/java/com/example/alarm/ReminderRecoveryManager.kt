package com.example.alarm

import android.content.Context
import android.os.Build
import android.os.UserManager
import android.util.Log
import com.example.EmeApplication
import com.example.data.RepeatMode
import com.example.data.SchedulingStatus
import com.example.lecture.LectureRecordingService
import com.example.timetable.TimetableReminderScheduler
import java.util.TimeZone

data class RecoverySummary(
    val reason: String,
    val timestampMillis: Long,
    val restoredCount: Int,
    val advancedRecurringCount: Int,
    val pastDueCount: Int,
    val disabledCount: Int,
    val errorCount: Int,
    val lastError: String = ""
)

object ReminderRecoveryManager {

    private const val TAG = "EmeRecoveryManager"

    suspend fun reconcileAll(
        context: Context,
        reason: String,
        nowMillis: Long = System.currentTimeMillis()
    ): RecoverySummary {
        // Avoid crashing during Direct Boot before credential-encrypted storage is unlocked
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val um = context.getSystemService(Context.USER_SERVICE) as? UserManager
            if (um != null && !um.isUserUnlocked) {
                Log.i(TAG, "Skipping recovery ($reason): device still locked")
                return RecoverySummary(
                    reason = reason,
                    timestampMillis = nowMillis,
                    restoredCount = 0,
                    advancedRecurringCount = 0,
                    pastDueCount = 0,
                    disabledCount = 0,
                    errorCount = 0
                )
            }
        }

        val app = context.applicationContext as EmeApplication
        var restoredCount = 0
        var advancedRecurringCount = 0
        var pastDueCount = 0
        var disabledCount = 0
        var errorCount = 0
        var lastError = ""
        val currentTz = TimeZone.getDefault().id

        runCatching {
            NotificationHelper.createChannels(context)
            LectureRecordingService.createSilentChannel(context)
        }

        try {
            val reminders = app.database.reminderDao().getAllOnce()
            for (reminder in reminders) {
                when {
                    reminder.isCompleted -> {
                        app.alarmScheduler.cancelReminder(reminder.id)
                        if (reminder.schedulingStatus != SchedulingStatus.COMPLETED.id) {
                            app.database.reminderDao().updateSchedulingState(
                                id = reminder.id,
                                status = SchedulingStatus.COMPLETED.id,
                                scheduledAtMillis = nowMillis,
                                errorMessage = ""
                            )
                        }
                    }

                    !reminder.isEnabled -> {
                        app.alarmScheduler.cancelReminder(reminder.id)
                        disabledCount++
                        if (reminder.schedulingStatus != SchedulingStatus.DISABLED.id) {
                            app.database.reminderDao().updateSchedulingState(
                                id = reminder.id,
                                status = SchedulingStatus.DISABLED.id,
                                scheduledAtMillis = nowMillis,
                                errorMessage = ""
                            )
                        }
                    }

                    reminder.triggerTimeMillis <= nowMillis -> {
                        if (reminder.repeat != RepeatMode.ONCE) {
                            // Past-due recurring reminder: advance to next future occurrence & reschedule
                            val nextTime = app.alarmScheduler.computeNextOccurrence(reminder, nowMillis)
                            if (nextTime != null) {
                                val updated = reminder.copy(
                                    triggerTimeMillis = nextTime,
                                    timeZoneId = currentTz,
                                    isMissedDismissed = false
                                )
                                app.database.reminderDao().update(updated)
                                val result = app.alarmScheduler.scheduleReminder(updated, nowMillis)
                                app.reminderRepository.persistSchedulingResult(updated.id, result, nowMillis)
                                when (result) {
                                    is AlarmScheduleResult.Scheduled -> {
                                        advancedRecurringCount++
                                        restoredCount++
                                    }
                                    is AlarmScheduleResult.FailedError,
                                    is AlarmScheduleResult.FailedPermission -> {
                                        errorCount++
                                        lastError = result.errorMessage
                                    }
                                    is AlarmScheduleResult.Skipped -> Unit
                                }
                            } else {
                                app.database.reminderDao().updateSchedulingState(
                                    id = reminder.id,
                                    status = SchedulingStatus.PAST_DUE.id,
                                    scheduledAtMillis = nowMillis,
                                    errorMessage = "Keyingi takrorlanish vaqti topilmadi"
                                )
                                pastDueCount++
                            }
                        } else {
                            // Never silently delete past-due one-time reminders!
                            app.alarmScheduler.cancelReminder(reminder.id)
                            app.database.reminderDao().updateSchedulingState(
                                id = reminder.id,
                                status = SchedulingStatus.PAST_DUE.id,
                                scheduledAtMillis = nowMillis,
                                errorMessage = ""
                            )
                            pastDueCount++
                        }
                    }

                    else -> {
                        // Future active reminder: re-register with OS and keep timezone in sync
                        val target = if (reminder.timeZoneId != currentTz) {
                            reminder.copy(timeZoneId = currentTz).also {
                                app.database.reminderDao().update(it)
                            }
                        } else {
                            reminder
                        }
                        val result = app.alarmScheduler.scheduleReminder(target, nowMillis)
                        app.reminderRepository.persistSchedulingResult(target.id, result, nowMillis)
                        when (result) {
                            is AlarmScheduleResult.Scheduled -> restoredCount++
                            is AlarmScheduleResult.FailedError,
                            is AlarmScheduleResult.FailedPermission -> {
                                errorCount++
                                lastError = result.errorMessage
                            }
                            is AlarmScheduleResult.Skipped -> Unit
                        }
                    }
                }
            }

            // Reconcile scheduled lecture recordings
            runCatching {
                val scheduledLectures = app.database.lectureDao().getScheduled()
                scheduledLectures.filter { it.endTimeMillis > nowMillis }
                    .forEach { app.lectureScheduler.scheduleLecture(it) }
            }.onFailure {
                Log.w(TAG, "Lecture recovery skipped: ${it.message}")
            }

            // Reconcile evening timetable briefing alarm
            runCatching {
                val activeTimetable = app.database.timetableDao().getActiveDocumentOnce()
                if (activeTimetable != null && activeTimetable.reminderEnabled) {
                    TimetableReminderScheduler.scheduleDaily(
                        context = context,
                        hour = activeTimetable.reminderHour,
                        minute = activeTimetable.reminderMinute
                    )
                }
            }.onFailure {
                Log.w(TAG, "Timetable briefing recovery skipped: ${it.message}")
            }

            // Reconcile reboot-resilient chat message notifications & unread badge sync
            runCatching {
                com.example.chat.ChatSyncScheduler.ensureScheduledAndSync(context, reason)
            }.onFailure {
                Log.w(TAG, "Chat sync recovery skipped: ${it.message}")
            }
        } catch (e: Exception) {
            errorCount++
            lastError = e.message ?: "Tiklashda xatolik"
            Log.e(TAG, "Recovery failed ($reason)", e)
        }

        app.settingsStore.saveRecoveryLog(
            timestamp = nowMillis,
            reason = reason,
            restoredCount = restoredCount,
            errorCount = errorCount
        )
        if (lastError.isNotBlank()) {
            app.settingsStore.saveLastSchedulingError(lastError)
        }

        Log.i(
            TAG,
            "Recovery done ($reason): restored=$restoredCount, advanced=$advancedRecurringCount, pastDue=$pastDueCount, disabled=$disabledCount, errors=$errorCount"
        )

        return RecoverySummary(
            reason = reason,
            timestampMillis = nowMillis,
            restoredCount = restoredCount,
            advancedRecurringCount = advancedRecurringCount,
            pastDueCount = pastDueCount,
            disabledCount = disabledCount,
            errorCount = errorCount,
            lastError = lastError
        )
    }

    fun formatReasonLabel(reason: String): String = when (reason) {
        "BOOT_COMPLETED", "LOCKED_BOOT_COMPLETED", "QUICKBOOT_POWERON" -> "Telefon qayta yoqilgandan keyin"
        "MY_PACKAGE_REPLACED" -> "Ilova yangilangandan keyin"
        "TIME_SET", "DATE_CHANGED" -> "Sana/vaqt o'zgargandan keyin"
        "TIMEZONE_CHANGED" -> "Vaqt mintaqasi o'zgargandan keyin"
        "EXACT_ALARM_PERMISSION_CHANGED", "EXACT_ALARM_GRANTED" -> "Aniq budilnik ruxsati berilgandan keyin"
        "APP_START" -> "Ilova ishga tushganda"
        "MANUAL" -> "Qo'lda tiklash"
        else -> reason.ifBlank { "Hali bajarilmagan" }
    }
}
