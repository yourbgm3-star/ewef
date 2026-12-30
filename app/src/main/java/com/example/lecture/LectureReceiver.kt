package com.example.lecture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import com.example.EmeApplication
import com.example.data.LectureStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Silent BroadcastReceiver triggered at a lecture's exact start or end time.
 * Verifies lecture state in Room before starting recording so deleted/edited lectures never trigger.
 */
class LectureReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != ACTION_START_LECTURE && action != ACTION_STOP_LECTURE) return

        val pendingResult = goAsync()
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = runCatching {
            pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Eme:LectureReceiverLock").apply {
                setReferenceCounted(false)
                acquire(10_000L)
            }
        }.getOrNull()

        val app = context.applicationContext as EmeApplication
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val lectureId = intent.getLongExtra(LectureRecordingService.EXTRA_LECTURE_ID, -1L)
                when (action) {
                    ACTION_START_LECTURE -> {
                        val now = System.currentTimeMillis()
                        if (lectureId > 0L) {
                            val entity = app.database.lectureDao().getById(lectureId)
                            if (entity == null || entity.lectureStatus != LectureStatus.SCHEDULED) {
                                Log.i(TAG, "Ignoring stale start alarm for lectureId=$lectureId")
                                app.lectureScheduler.cancelLecture(lectureId)
                                return@launch
                            }
                            if (entity.endTimeMillis <= now) {
                                Log.i(TAG, "Ignoring expired lecture start alarm for lectureId=$lectureId")
                                app.lectureScheduler.cancelLecture(lectureId)
                                return@launch
                            }
                            runCatching {
                                LectureRecordingService.start(
                                    context = context,
                                    lectureId = entity.id,
                                    title = entity.title,
                                    note = entity.note,
                                    endMillis = entity.endTimeMillis
                                )
                            }.onFailure {
                                Log.e(TAG, "Failed to start LectureRecordingService for id=$lectureId", it)
                            }
                        } else {
                            val title = intent.getStringExtra(LectureRecordingService.EXTRA_TITLE) ?: "Ma'ruza"
                            val note = intent.getStringExtra(LectureRecordingService.EXTRA_NOTE) ?: ""
                            val endMillis = intent.getLongExtra(LectureRecordingService.EXTRA_END_MILLIS, 0L)
                            if (endMillis > now) {
                                runCatching {
                                    LectureRecordingService.start(
                                        context = context,
                                        lectureId = lectureId,
                                        title = title,
                                        note = note,
                                        endMillis = endMillis
                                    )
                                }.onFailure {
                                    Log.e(TAG, "Failed to start instant LectureRecordingService", it)
                                }
                            }
                        }
                    }

                    ACTION_STOP_LECTURE -> {
                        runCatching {
                            LectureRecordingService.stop(context, lectureId)
                        }.onFailure {
                            Log.e(TAG, "Failed to stop LectureRecordingService for id=$lectureId", it)
                        }
                    }
                }
            } finally {
                runCatching {
                    if (wakeLock?.isHeld == true) wakeLock.release()
                }
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "EmeLectureReceiver"
        const val ACTION_START_LECTURE = "com.example.lecture.RECEIVER_START"
        const val ACTION_STOP_LECTURE = "com.example.lecture.RECEIVER_STOP"
    }
}
