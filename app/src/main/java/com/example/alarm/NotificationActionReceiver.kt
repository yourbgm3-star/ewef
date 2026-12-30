package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.EmeApplication
import com.example.data.RepeatMode
import com.example.data.SchedulingStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val app = context.applicationContext as EmeApplication
        val reminderId = intent.getLongExtra(NotificationHelper.EXTRA_REMINDER_ID, -1L)
        val notificationId = intent.getIntExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, -1)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.soundPlayer.stop()
                if (notificationId >= 0) {
                    NotificationHelper.cancel(context, notificationId)
                }

                if (reminderId > 0L) {
                    when (intent.action) {
                        NotificationHelper.ACTION_COMPLETE -> {
                            app.database.reminderDao().setCompleted(reminderId, true)
                            app.database.reminderDao().updateSchedulingState(
                                id = reminderId,
                                status = SchedulingStatus.COMPLETED.id,
                                scheduledAtMillis = System.currentTimeMillis(),
                                errorMessage = ""
                            )
                            app.alarmScheduler.cancelReminder(reminderId)
                        }
                        NotificationHelper.ACTION_SNOOZE_5 -> {
                            val entity = app.database.reminderDao().getById(reminderId)
                            if (entity != null && !entity.isCompleted && entity.isEnabled) {
                                val now = System.currentTimeMillis()
                                val snoozedTime = now + 5 * 60_000L
                                if (entity.repeat == RepeatMode.ONCE) {
                                    app.database.reminderDao().reschedule(reminderId, snoozedTime)
                                }
                                val snoozeResult = app.alarmScheduler.scheduleSnooze(entity, minutes = 5, nowMillis = now)
                                app.reminderRepository.persistSchedulingResult(reminderId, snoozeResult, now)
                            }
                        }
                        NotificationHelper.ACTION_DISMISS -> {
                            app.database.reminderDao().dismissMissed(reminderId)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
