package com.example.lecture

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.EmeApplication
import com.example.MainActivity
import com.example.R
import com.example.data.LectureEntity
import com.example.data.LectureStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File

data class ActiveRecordingState(
    val isRecording: Boolean = false,
    val lectureId: Long = -1L,
    val title: String = "",
    val note: String = "",
    val startedAtMillis: Long = 0L,
    val scheduledEndMillis: Long = 0L,
    val elapsedSeconds: Int = 0,
    val amplitudeBars: List<Float> = List(28) { 0.12f }
)

/**
 * Completely silent foreground service (zero sound, zero vibration, zero heads-up banner)
 * that records lectures incrementally to persistent storage for up to exactly 2 hours
 * (7,200,000 ms) for both manual ("Hozir yozish") and scheduled sessions.
 * The 2-hour maximum is strictly internal and never exposed in the UI.
 */
class LectureRecordingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val finalizeLock = Any()

    @Volatile
    private var mediaRecorder: MediaRecorder? = null
    @Volatile
    private var tempFile: File? = null
    private var tickerJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    @Volatile
    private var activeLectureId: Long = -1L
    @Volatile
    private var activeTitle: String = ""
    @Volatile
    private var activeNote: String = ""
    @Volatile
    private var activeStartWallMillis: Long = 0L
    @Volatile
    private var activeStartElapsedMillis: Long = 0L
    @Volatile
    private var activeScheduledEndWallMillis: Long = 0L
    @Volatile
    private var activeEffectiveDurationMs: Long = LectureRecordingPolicy.MAX_RECORDING_DURATION_MS
    @Volatile
    private var activeSafetyStopLectureId: Long = -1L
    @Volatile
    private var isFinalizing: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val lectureId = intent.getLongExtra(EXTRA_LECTURE_ID, -1L)
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "Ma'ruza"
                val note = intent.getStringExtra(EXTRA_NOTE) ?: ""
                val endMillis = intent.getLongExtra(EXTRA_END_MILLIS, 0L)
                startRecordingSession(lectureId, title, note, endMillis)
            }
            ACTION_STOP -> {
                val targetId = intent.getLongExtra(EXTRA_LECTURE_ID, -1L)
                if (targetId <= 0L || targetId == activeLectureId) {
                    stopAndSaveRecording(reason = "manual_or_scheduled_stop")
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun startRecordingSession(
        lectureId: Long,
        title: String,
        note: String,
        scheduledEndWallMillis: Long
    ) {
        if (mediaRecorder != null && !isFinalizing) {
            if (activeLectureId == lectureId && lectureId > 0L) return
            stopAndSaveSync(reason = "replaced_by_new_session")
        }

        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            markFailedAsync(lectureId)
            stopSelf()
            return
        }

        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val effectiveDurationMs = LectureRecordingPolicy.resolveEffectiveDurationMs(
            nowWallMillis = nowWall,
            scheduledEndWallMillis = scheduledEndWallMillis
        )
        if (effectiveDurationMs <= 0L) {
            markFailedAsync(lectureId)
            stopSelf()
            return
        }

        val recordingDir = resolvePersistentTempDir()
        if (!LectureRecordingPolicy.hasSufficientStorageToStart(queryUsableBytes(recordingDir))) {
            Log.w(TAG, "Insufficient storage to start lecture recording id=$lectureId")
            markFailedAsync(lectureId)
            stopSelf()
            return
        }

        createSilentChannel(this)
        val notification = buildSilentForegroundNotification(title)
        val foregroundOk = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        }.getOrElse {
            Log.e(TAG, "startForeground failed for lecture id=$lectureId", it)
            false
        }
        if (!foregroundOk) {
            markFailedAsync(lectureId)
            stopSelf()
            return
        }

        acquireRecordingWakeLock(effectiveDurationMs)

        // Write incrementally directly to persistent internal storage (never RAM or volatile cacheDir)
        val output = File(recordingDir, "lecture_${lectureId}_${nowWall}.m4a")
        tempFile = output

        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(this)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        val maxDurationInt = effectiveDurationMs
            .coerceIn(1_000L, LectureRecordingPolicy.MAX_RECORDING_DURATION_MS)
            .toInt()

        val startedOk = runCatching {
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(LectureRecordingPolicy.AUDIO_SAMPLE_RATE_HZ)
                setAudioEncodingBitRate(LectureRecordingPolicy.AUDIO_BIT_RATE_BPS)
                setAudioChannels(LectureRecordingPolicy.AUDIO_CHANNELS)
                setMaxDuration(maxDurationInt)
                setOutputFile(output.absolutePath)
                setOnInfoListener { _, what, _ ->
                    if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                        Log.i(TAG, "Internal max duration reached for lectureId=$activeLectureId")
                        stopAndSaveRecording(reason = "max_duration_reached")
                    } else if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED) {
                        Log.w(TAG, "Max file size reached for lectureId=$activeLectureId")
                        stopAndSaveRecording(reason = "max_filesize_reached")
                    }
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "MediaRecorder error what=$what extra=$extra id=$activeLectureId")
                    stopAndSaveRecording(reason = "recorder_error_$what")
                }
                prepare()
                start()
            }
            true
        }.getOrElse {
            Log.e(TAG, "Failed to start MediaRecorder for lecture id=$lectureId", it)
            false
        }

        if (!startedOk) {
            runCatching { recorder.release() }
            if (output.exists()) output.delete()
            tempFile = null
            releaseWakeLock()
            markFailedAsync(lectureId)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        mediaRecorder = recorder
        activeLectureId = lectureId
        activeTitle = title
        activeNote = note
        activeStartWallMillis = nowWall
        activeStartElapsedMillis = nowElapsed
        activeScheduledEndWallMillis = scheduledEndWallMillis
        activeEffectiveDurationMs = effectiveDurationMs
        isFinalizing = false

        // Backup native ELAPSED_REALTIME_WAKEUP alarm guarantees stop even during deep Doze
        scheduleInternalSafetyStop(lectureId, nowElapsed + effectiveDurationMs)

        val app = application as EmeApplication
        if (lectureId > 0L) {
            serviceScope.launch {
                runCatching {
                    app.database.lectureDao().updateStatus(lectureId, LectureStatus.RECORDING.name)
                }
            }
        }

        // Keep scheduledEndMillis strictly as user-scheduled end (0L for manual) so UI stays clean
        _recordingState.value = ActiveRecordingState(
            isRecording = true,
            lectureId = lectureId,
            title = title,
            note = note,
            startedAtMillis = nowWall,
            scheduledEndMillis = scheduledEndWallMillis,
            elapsedSeconds = 0,
            amplitudeBars = List(28) { 0.12f }
        )

        tickerJob?.cancel()
        tickerJob = serviceScope.launch {
            var lastStorageCheckElapsed = nowElapsed
            while (mediaRecorder != null && !isFinalizing) {
                val currentElapsed = SystemClock.elapsedRealtime()
                val elapsed = LectureRecordingPolicy.resolveElapsedSeconds(
                    startElapsedMs = activeStartElapsedMillis,
                    currentElapsedMs = currentElapsed,
                    maxDurationMs = activeEffectiveDurationMs
                )
                val rawAmp = runCatching { mediaRecorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                val normAmp = (rawAmp / 16000f).coerceIn(0.08f, 1f)

                _recordingState.update { st ->
                    val nextBars = st.amplitudeBars.drop(1) + normAmp
                    st.copy(elapsedSeconds = elapsed, amplitudeBars = nextBars)
                }

                // Periodic storage safety check every 15 seconds so long recordings never corrupt at 0 bytes free
                if (currentElapsed - lastStorageCheckElapsed >= 15_000L) {
                    lastStorageCheckElapsed = currentElapsed
                    val usable = queryUsableBytes(recordingDir)
                    if (LectureRecordingPolicy.shouldStopForLowStorage(usable)) {
                        Log.w(TAG, "Low storage ($usable bytes) — gracefully finalizing lectureId=$activeLectureId")
                        stopAndSaveRecording(reason = "low_storage")
                        break
                    }
                }

                if (LectureRecordingPolicy.shouldAutoStop(
                        startElapsedMs = activeStartElapsedMillis,
                        currentElapsedMs = currentElapsed,
                        effectiveDurationMs = activeEffectiveDurationMs
                    )
                ) {
                    stopAndSaveRecording(reason = "monotonic_deadline_reached")
                    break
                }
                delay(250L)
            }
        }
    }

    private fun stopAndSaveRecording(reason: String) {
        synchronized(finalizeLock) {
            if (isFinalizing) return
            isFinalizing = true
        }
        tickerJob?.cancel()
        tickerJob = null

        serviceScope.launch {
            withContext(NonCancellable) {
                stopAndSaveSync(reason = reason)
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun stopAndSaveSync(reason: String) {
        val recorder: MediaRecorder?
        val recordedFile: File?
        val lectureId: Long
        val title: String
        val note: String
        val startWallMillis: Long
        val startElapsedMillis: Long
        val effectiveDurationMs: Long

        synchronized(finalizeLock) {
            recorder = mediaRecorder
            mediaRecorder = null
            recordedFile = tempFile
            tempFile = null
            lectureId = activeLectureId
            title = activeTitle.ifBlank { "Ma'ruza" }
            note = activeNote
            startWallMillis = activeStartWallMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
            startElapsedMillis = activeStartElapsedMillis.takeIf { it > 0L } ?: SystemClock.elapsedRealtime()
            effectiveDurationMs = activeEffectiveDurationMs
        }

        if (recorder == null && recordedFile == null) {
            cancelInternalSafetyStop()
            releaseWakeLock()
            return
        }

        val endElapsedMillis = SystemClock.elapsedRealtime()
        val endWallMillis = System.currentTimeMillis()
        val durationSecs = LectureRecordingPolicy.resolveFinalDurationSeconds(
            startElapsedMs = startElapsedMillis,
            endElapsedMs = endElapsedMillis,
            effectiveDurationMs = effectiveDurationMs
        )

        var stopThrew = false
        if (recorder != null) {
            runCatching { recorder.stop() }.onFailure {
                stopThrew = true
                Log.w(TAG, "MediaRecorder.stop() threw ($reason) id=$lectureId", it)
            }
            runCatching { recorder.reset() }
            runCatching { recorder.release() }
        }

        cancelInternalSafetyStop()
        _recordingState.value = ActiveRecordingState()

        val app = application as EmeApplication
        val hasAudioData = recordedFile != null && recordedFile.exists() && recordedFile.length() > 0L

        if (hasAudioData && recordedFile != null) {
            val savedResult = runCatching {
                LectureStorageHelper.saveLectureRecording(
                    context = this,
                    tempAudioFile = recordedFile,
                    title = title,
                    note = note,
                    startTimeMillis = startWallMillis,
                    endTimeMillis = endWallMillis,
                    durationSeconds = durationSecs
                )
            }

            savedResult.onSuccess { saved ->
                Log.i(
                    TAG,
                    "Lecture finalized ok id=$lectureId reason=$reason duration=${durationSecs}s size=${saved.fileSizeBytes} stopThrew=$stopThrew"
                )
                persistCompletedMetadata(
                    app = app,
                    lectureId = lectureId,
                    title = title,
                    note = note,
                    startWallMillis = startWallMillis,
                    endWallMillis = endWallMillis,
                    saved = saved,
                    durationSecs = durationSecs
                )
            }.onFailure { err ->
                // Preserve temp file in persistent filesDir so recorded audio is never silently discarded
                Log.e(TAG, "Failed saving lecture audio id=$lectureId; preserving ${recordedFile.absolutePath}", err)
                markFailedBlocking(app, lectureId)
            }
        } else {
            recordedFile?.delete()
            Log.w(TAG, "Lecture recording had no audio bytes id=$lectureId reason=$reason")
            markFailedBlocking(app, lectureId)
        }

        releaseWakeLock()
        synchronized(finalizeLock) {
            activeLectureId = -1L
            activeTitle = ""
            activeNote = ""
            activeStartWallMillis = 0L
            activeStartElapsedMillis = 0L
            activeScheduledEndWallMillis = 0L
            activeEffectiveDurationMs = LectureRecordingPolicy.MAX_RECORDING_DURATION_MS
            isFinalizing = false
        }
    }

    private fun persistCompletedMetadata(
        app: EmeApplication,
        lectureId: Long,
        title: String,
        note: String,
        startWallMillis: Long,
        endWallMillis: Long,
        saved: SavedLectureFile,
        durationSecs: Int
    ) {
        runCatching {
            val dao = app.database.lectureDao()
            runBlocking(Dispatchers.IO) {
                val existing = if (lectureId > 0L) dao.getById(lectureId) else null
                if (existing != null) {
                    dao.markRecorded(
                        id = lectureId,
                        status = LectureStatus.COMPLETED.name,
                        folderName = saved.folderName,
                        audioUriString = saved.uriString,
                        filePathDisplay = saved.displayPath,
                        durationSeconds = durationSecs,
                        fileSizeBytes = saved.fileSizeBytes
                    )
                    app.lectureScheduler.cancelLecture(lectureId)
                } else {
                    dao.insert(
                        LectureEntity(
                            title = title,
                            note = note,
                            startTimeMillis = startWallMillis,
                            endTimeMillis = endWallMillis,
                            status = LectureStatus.COMPLETED.name,
                            folderName = saved.folderName,
                            audioUriString = saved.uriString,
                            filePathDisplay = saved.displayPath,
                            durationSeconds = durationSecs,
                            fileSizeBytes = saved.fileSizeBytes
                        )
                    )
                }
            }
        }.onFailure {
            Log.e(TAG, "Failed persisting lecture metadata for id=$lectureId", it)
        }
    }

    private fun markFailedAsync(lectureId: Long) {
        if (lectureId <= 0L) return
        val app = application as EmeApplication
        serviceScope.launch {
            runCatching {
                app.database.lectureDao().updateStatus(lectureId, LectureStatus.FAILED.name)
            }
        }
    }

    private fun markFailedBlocking(app: EmeApplication, lectureId: Long) {
        if (lectureId <= 0L) return
        runCatching {
            runBlocking(Dispatchers.IO) {
                app.database.lectureDao().updateStatus(lectureId, LectureStatus.FAILED.name)
            }
        }
    }

    private fun resolvePersistentTempDir(): File {
        val dir = File(filesDir, "lecture_recordings_tmp")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun queryUsableBytes(dir: File): Long {
        return runCatching {
            val stat = StatFs(dir.absolutePath)
            stat.availableBytes
        }.getOrElse { dir.usableSpace }
    }

    private fun scheduleInternalSafetyStop(lectureId: Long, deadlineElapsedMs: Long) {
        cancelInternalSafetyStop()
        activeSafetyStopLectureId = lectureId
        val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, LectureReceiver::class.java).apply {
            action = LectureReceiver.ACTION_STOP_LECTURE
            data = Uri.parse("eme://lecture/internal_cap/$lectureId")
            putExtra(EXTRA_LECTURE_ID, lectureId)
        }
        val pi = PendingIntent.getBroadcast(
            this,
            SAFETY_STOP_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.canScheduleExactAlarms()
            } else {
                true
            }
            if (canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadlineElapsedMs, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadlineElapsedMs, pi)
            }
        }.onFailure {
            Log.w(TAG, "Unable to schedule internal safety stop alarm", it)
        }
    }

    private fun cancelInternalSafetyStop() {
        val targetId = activeSafetyStopLectureId
        activeSafetyStopLectureId = -1L
        runCatching {
            val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(this, LectureReceiver::class.java).apply {
                action = LectureReceiver.ACTION_STOP_LECTURE
                if (targetId != -1L || activeLectureId != -1L) {
                    data = Uri.parse("eme://lecture/internal_cap/${if (targetId != -1L) targetId else activeLectureId}")
                }
            }
            val pi = PendingIntent.getBroadcast(
                this,
                SAFETY_STOP_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                am.cancel(pi)
                pi.cancel()
            }
        }
    }

    private fun acquireRecordingWakeLock(effectiveDurationMs: Long) {
        releaseWakeLock()
        val timeoutMs = LectureRecordingPolicy.resolveWakeLockTimeoutMs(effectiveDurationMs)
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Eme:LectureMicLock").apply {
                setReferenceCounted(false)
                acquire(timeoutMs)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun buildSilentForegroundNotification(title: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_SILENT_LECTURE)
            .setSmallIcon(R.drawable.ic_stat_eme)
            .setContentTitle(title)
            .setContentText("Yozilmoqda")
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setSilent(true)
            .setSound(null)
            .setVibrate(null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(pi)
            .build()
    }

    override fun onDestroy() {
        tickerJob?.cancel()
        if (mediaRecorder != null && !isFinalizing) {
            synchronized(finalizeLock) { isFinalizing = true }
            stopAndSaveSync(reason = "service_destroyed")
        } else {
            cancelInternalSafetyStop()
            releaseWakeLock()
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "EmeLectureService"
        private const val LEGACY_CHANNEL_ID = "eme_lecture_silent_v1"
        const val CHANNEL_SILENT_LECTURE = "eme_lecture_silent_v2"
        const val NOTIFICATION_ID = 777001
        private const val SAFETY_STOP_REQUEST_CODE = 777002

        const val ACTION_START = "com.example.lecture.ACTION_START"
        const val ACTION_STOP = "com.example.lecture.ACTION_STOP"

        const val EXTRA_LECTURE_ID = "extra_lecture_id"
        const val EXTRA_TITLE = "extra_lecture_title"
        const val EXTRA_NOTE = "extra_lecture_note"
        const val EXTRA_END_MILLIS = "extra_lecture_end_millis"

        private val _recordingState = MutableStateFlow(ActiveRecordingState())
        val recordingState: StateFlow<ActiveRecordingState> = _recordingState.asStateFlow()

        fun createSilentChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            runCatching { nm.deleteNotificationChannel(LEGACY_CHANNEL_ID) }
            val channel = NotificationChannel(
                CHANNEL_SILENT_LECTURE,
                "E.me Lecture (Ovozsiz)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ma'ruza yozish vaqtida butunlay ovozsiz tizim xizmati"
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                setShowBadge(false)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            }
            nm.createNotificationChannel(channel)
        }

        fun start(
            context: Context,
            lectureId: Long,
            title: String,
            note: String,
            endMillis: Long
        ) {
            val intent = Intent(context, LectureRecordingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_LECTURE_ID, lectureId)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_NOTE, note)
                putExtra(EXTRA_END_MILLIS, endMillis)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context, lectureId: Long = -1L) {
            val intent = Intent(context, LectureRecordingService::class.java).apply {
                action = ACTION_STOP
                putExtra(EXTRA_LECTURE_ID, lectureId)
            }
            context.startService(intent)
        }
    }
}
