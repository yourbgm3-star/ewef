package com.example.lecture

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.data.LectureEntity
import com.example.data.LectureStatus

/**
 * Schedules exact silent start and stop alarms for student lectures.
 * Uses explicit action + unique data URI so edit/delete cancellation always matches reliably.
 * Never plays any ringtone, alarm sound, or heads-up notification.
 */
class LectureScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun canScheduleExact(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { alarmManager.canScheduleExactAlarms() }.getOrDefault(false)
        } else {
            true
        }
    }

    fun scheduleLecture(lecture: LectureEntity) {
        cancelLecture(lecture.id)
        if (lecture.lectureStatus != LectureStatus.SCHEDULED) return
        val now = System.currentTimeMillis()
        if (lecture.endTimeMillis <= now) return

        // If start time already passed slightly but end time is in future, start immediately via receiver
        val startAt = if (lecture.startTimeMillis > now) lecture.startTimeMillis else now + 1000L
        val cappedStopAt = LectureRecordingPolicy.resolveCappedEndWallMillis(
            startWallMillis = startAt,
            scheduledEndWallMillis = lecture.endTimeMillis
        )

        scheduleIntent(
            requestCode = startCode(lecture.id),
            triggerAtMillis = startAt,
            action = LectureReceiver.ACTION_START_LECTURE,
            kind = "start",
            lecture = lecture
        )
        scheduleIntent(
            requestCode = stopCode(lecture.id),
            triggerAtMillis = cappedStopAt,
            action = LectureReceiver.ACTION_STOP_LECTURE,
            kind = "stop",
            lecture = lecture
        )
    }

    fun cancelLecture(lectureId: Long) {
        if (lectureId <= 0L) return
        cancelSlot(startCode(lectureId), lectureId, LectureReceiver.ACTION_START_LECTURE, "start")
        cancelSlot(stopCode(lectureId), lectureId, LectureReceiver.ACTION_STOP_LECTURE, "stop")
        // Safe upgrade fallback for legacy intents registered without action/data
        cancelLegacyCode(startCode(lectureId))
        cancelLegacyCode(stopCode(lectureId))
    }

    private fun buildBaseIntent(lectureId: Long, action: String, kind: String): Intent {
        return Intent(context, LectureReceiver::class.java).apply {
            this.action = action
            data = Uri.parse("eme://lecture/$lectureId/$kind")
        }
    }

    private fun scheduleIntent(
        requestCode: Int,
        triggerAtMillis: Long,
        action: String,
        kind: String,
        lecture: LectureEntity
    ) {
        val intent = buildBaseIntent(lecture.id, action, kind).apply {
            putExtra(LectureRecordingService.EXTRA_LECTURE_ID, lecture.id)
            putExtra(LectureRecordingService.EXTRA_TITLE, lecture.title)
            putExtra(LectureRecordingService.EXTRA_NOTE, lecture.note)
            putExtra(LectureRecordingService.EXTRA_END_MILLIS, lecture.endTimeMillis)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (canScheduleExact()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        } catch (se: SecurityException) {
            Log.e(TAG, "SecurityException scheduling lecture id=${lecture.id} ($kind)", se)
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error scheduling lecture id=${lecture.id} ($kind)", e)
        }
    }

    private fun cancelSlot(requestCode: Int, lectureId: Long, action: String, kind: String) {
        val intent = buildBaseIntent(lectureId, action, kind)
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

    private fun cancelLegacyCode(requestCode: Int) {
        val intent = Intent(context, LectureReceiver::class.java)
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

    private fun startCode(id: Long): Int = 300_000 + (((id xor (id ushr 32)).toInt() and 0x07FFFFFF) * 2)
    private fun stopCode(id: Long): Int = startCode(id) + 1

    companion object {
        private const val TAG = "EmeLectureScheduler"
    }
}
