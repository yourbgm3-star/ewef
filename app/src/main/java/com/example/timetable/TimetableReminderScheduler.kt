package com.example.timetable

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.MainActivity
import java.util.Calendar

/**
 * Schedules the daily next-day timetable briefing at the user's chosen time (e.g., 19:00).
 * Uses AlarmManager.setAlarmClock so the full-screen briefing opens reliably even in Doze mode.
 */
object TimetableReminderScheduler {

    private const val REQUEST_CODE_BRIEFING = 74021

    fun nextTriggerTimeMillis(hour: Int, minute: Int, nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // If that time has already passed today (or within the last few seconds), schedule for tomorrow
        if (cal.timeInMillis <= nowMillis + 2_000L) {
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        return cal.timeInMillis
    }

    fun scheduleDaily(context: Context, hour: Int, minute: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = nextTriggerTimeMillis(hour, minute)

        val receiverIntent = Intent(context, TimetableReminderReceiver::class.java).apply {
            action = TimetableReminderReceiver.ACTION_TIMETABLE_BRIEFING
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_BRIEFING,
            receiverIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(TimetableBriefingActivity.EXTRA_OPEN_TIMETABLE, true)
        }
        val showPi = PendingIntent.getActivity(
            context,
            REQUEST_CODE_BRIEFING + 1,
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        runCatching {
            val info = AlarmManager.AlarmClockInfo(triggerAt, showPi)
            alarmManager.setAlarmClock(info, pi)
        }.onFailure {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                } else {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                }
            }.onFailure {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val receiverIntent = Intent(context, TimetableReminderReceiver::class.java).apply {
            action = TimetableReminderReceiver.ACTION_TIMETABLE_BRIEFING
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_BRIEFING,
            receiverIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pi)
    }
}
