package com.example.lecture

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.EmeApplication
import com.example.data.LectureEntity
import com.example.data.LectureStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LectureRecordingDurationTest {

    private lateinit var app: EmeApplication
    private lateinit var alarmManager: AlarmManager
    private lateinit var notificationManager: NotificationManager

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        notificationManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    @Test
    fun maxDurationIsExactlyTwoHours() {
        assertEquals(7_200_000L, LectureRecordingPolicy.MAX_RECORDING_DURATION_MS)
        assertEquals(7_200, LectureRecordingPolicy.MAX_RECORDING_DURATION_SECONDS)
    }

    @Test
    fun manualRecordingUsesFullTwoHourInternalLimit() {
        val now = 1_700_000_000_000L
        val effective = LectureRecordingPolicy.resolveEffectiveDurationMs(
            nowWallMillis = now,
            scheduledEndWallMillis = 0L
        )
        assertEquals(7_200_000L, effective)

        // Never stops prematurely around 3.5 minutes or anywhere before 120 minutes
        val startElapsed = 100_000L
        listOf(3.5, 5.0, 30.0, 60.0, 119.0).forEach { minutes ->
            val currentElapsed = startElapsed + (minutes * 60_000.0).toLong()
            assertFalse(
                "Manual recording must not stop at $minutes minutes",
                LectureRecordingPolicy.shouldAutoStop(startElapsed, currentElapsed, effective)
            )
        }

        // Stops gracefully right at 120 minutes (7,200,000 ms)
        assertTrue(
            LectureRecordingPolicy.shouldAutoStop(
                startElapsed,
                startElapsed + 7_200_000L,
                effective
            )
        )
    }

    @Test
    fun scheduledSessionsHonorExactDurationsFor5_30_60_119_120Minutes() {
        val now = 1_700_000_000_000L
        val startElapsed = 500_000L
        val casesMinutes = listOf(5L, 30L, 60L, 119L, 120L)

        casesMinutes.forEach { minutes ->
            val durationMs = minutes * 60_000L
            val effective = LectureRecordingPolicy.resolveEffectiveDurationMs(
                nowWallMillis = now,
                scheduledEndWallMillis = now + durationMs
            )
            assertEquals("Effective duration mismatch for $minutes min", durationMs, effective)

            // Must NOT stop 1 second before deadline (and never around 3.5 min)
            assertFalse(
                "Scheduled $minutes min recording stopped 1s early",
                LectureRecordingPolicy.shouldAutoStop(startElapsed, startElapsed + durationMs - 1_000L, effective)
            )
            // Must auto-stop exactly at deadline
            assertTrue(
                "Scheduled $minutes min recording did not stop at exact deadline",
                LectureRecordingPolicy.shouldAutoStop(startElapsed, startElapsed + durationMs, effective)
            )
            assertEquals(
                (minutes * 60).toInt(),
                LectureRecordingPolicy.resolveFinalDurationSeconds(startElapsed, startElapsed + durationMs, effective)
            )
        }
    }

    @Test
    fun scheduledLectureOverTwoHoursIsInternallyCappedAt7200000Ms() {
        val now = 1_700_000_000_000L
        val threeHoursMs = 3L * 60L * 60L * 1000L

        val effective = LectureRecordingPolicy.resolveEffectiveDurationMs(
            nowWallMillis = now,
            scheduledEndWallMillis = now + threeHoursMs
        )
        assertEquals(7_200_000L, effective)

        val cappedEnd = LectureRecordingPolicy.resolveCappedEndWallMillis(
            startWallMillis = now,
            scheduledEndWallMillis = now + threeHoursMs
        )
        assertEquals(now + 7_200_000L, cappedEnd)
    }

    @Test
    fun monotonicElapsedTimeClampsSafelyAndTracksLongSessions() {
        val startElapsed = 1_000_000L
        assertEquals(210, LectureRecordingPolicy.resolveElapsedSeconds(startElapsed, startElapsed + 210_000L))
        assertEquals(300, LectureRecordingPolicy.resolveElapsedSeconds(startElapsed, startElapsed + 300_000L))
        assertEquals(1_800, LectureRecordingPolicy.resolveElapsedSeconds(startElapsed, startElapsed + 1_800_000L))
        assertEquals(3_600, LectureRecordingPolicy.resolveElapsedSeconds(startElapsed, startElapsed + 3_600_000L))
        assertEquals(7_140, LectureRecordingPolicy.resolveElapsedSeconds(startElapsed, startElapsed + 7_140_000L))
        assertEquals(7_200, LectureRecordingPolicy.resolveElapsedSeconds(startElapsed, startElapsed + 7_200_000L))
        // Clamps past 2 hours
        assertEquals(7_200, LectureRecordingPolicy.resolveElapsedSeconds(startElapsed, startElapsed + 9_000_000L))
        // Immune to negative jump
        assertEquals(0, LectureRecordingPolicy.resolveElapsedSeconds(startElapsed, startElapsed - 5_000L))
    }

    @Test
    fun wakeLockTimeoutCoversFullTwoHoursPlusFinalizationBuffer() {
        val timeout = LectureRecordingPolicy.resolveWakeLockTimeoutMs(7_200_000L)
        assertEquals(7_200_000L + LectureRecordingPolicy.FINALIZATION_WAKELOCK_BUFFER_MS, timeout)
    }

    @Test
    fun storageGuardsRejectLowDiskAndTriggerGracefulStop() {
        assertFalse(LectureRecordingPolicy.hasSufficientStorageToStart(4L * 1024L * 1024L))
        assertTrue(LectureRecordingPolicy.hasSufficientStorageToStart(64L * 1024L * 1024L))
        assertTrue(LectureRecordingPolicy.shouldStopForLowStorage(4L * 1024L * 1024L))
        assertFalse(LectureRecordingPolicy.shouldStopForLowStorage(50L * 1024L * 1024L))
    }

    @Test
    fun silentNotificationChannelHasZeroSoundAndVibrationWithLowImportance() {
        LectureRecordingService.createSilentChannel(app)
        assertNull(notificationManager.getNotificationChannel("eme_lecture_silent_v1"))
        val channel = notificationManager.getNotificationChannel(LectureRecordingService.CHANNEL_SILENT_LECTURE)
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_LOW, channel.importance)
        assertNull(channel.sound)
        assertFalse(channel.shouldVibrate())
        assertFalse(channel.shouldShowLights())
    }

    @Test
    fun schedulerCapsStopAlarmAtTwoHoursForLongScheduledLectures() {
        val now = System.currentTimeMillis()
        val start = now + 60_000L
        val end = start + 3L * 3_600_000L // 3h lecture request
        val lecture = LectureEntity(
            id = 42L,
            title = "Anatomiya",
            startTimeMillis = start,
            endTimeMillis = end,
            status = LectureStatus.SCHEDULED.name
        )

        val shadowAm = shadowOf(alarmManager)
        shadowAm.scheduledAlarms.clear()

        LectureScheduler(app).scheduleLecture(lecture)
        val lectureAlarms = shadowAm.scheduledAlarms.filter {
            val action = shadowOf(it.operation).savedIntent.action
            action == LectureReceiver.ACTION_START_LECTURE || action == LectureReceiver.ACTION_STOP_LECTURE
        }
        assertEquals(2, lectureAlarms.size)
        val startAlarm = lectureAlarms.firstOrNull {
            shadowOf(it.operation).savedIntent.action == LectureReceiver.ACTION_START_LECTURE
        }
        val stopAlarm = lectureAlarms.firstOrNull {
            shadowOf(it.operation).savedIntent.action == LectureReceiver.ACTION_STOP_LECTURE
        }
        assertNotNull(startAlarm)
        assertNotNull(stopAlarm)
        assertEquals(start, startAlarm!!.triggerAtTime)
        assertEquals(start + 7_200_000L, stopAlarm!!.triggerAtTime)
    }

    @Test
    fun storageHelperStreamsFileCleanlyAndRemovesTempOnlyAfterSuccess() {
        val tmp = File(app.filesDir, "test_lecture_stream.m4a")
        val payload = ByteArray(256 * 1024) { (it % 127).toByte() }
        tmp.writeBytes(payload)

        val saved = LectureStorageHelper.saveLectureRecording(
            context = app,
            tempAudioFile = tmp,
            title = "Anatomiya",
            note = "2 soatlik sinov",
            startTimeMillis = 1_700_000_000_000L,
            endTimeMillis = 1_700_007_200_000L,
            durationSeconds = 7_200
        )

        assertTrue(saved.fileSizeBytes >= payload.size.toLong())
        assertTrue(saved.uriString.isNotBlank())
        assertFalse("Temp file should be deleted after verified copy", tmp.exists())
        LectureStorageHelper.deleteLectureAudio(app, saved.uriString)
    }
}
