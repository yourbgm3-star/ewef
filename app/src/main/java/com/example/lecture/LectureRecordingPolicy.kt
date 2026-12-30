package com.example.lecture

/**
 * Internal duration, storage, and elapsed-time policy for E.me Lecture recordings.
 * Enforces an exact 2-hour (7,200,000 ms) maximum for both manual ("Hozir yozish")
 * and scheduled recording sessions without exposing this limit in the UI.
 */
object LectureRecordingPolicy {

    /** Exactly 2 hours (120 minutes) in milliseconds. */
    const val MAX_RECORDING_DURATION_MS: Long = 2L * 60L * 60L * 1000L // 7,200,000 ms

    /** Exactly 2 hours (120 minutes) in seconds. */
    const val MAX_RECORDING_DURATION_SECONDS: Int = 7_200

    /** Minimum free space required before starting a new lecture recording (16 MB). */
    const val MIN_FREE_STORAGE_TO_START_BYTES: Long = 16L * 1024L * 1024L

    /** Safety threshold to gracefully finalize an active recording before disk exhaustion (8 MB). */
    const val LOW_STORAGE_STOP_THRESHOLD_BYTES: Long = 8L * 1024L * 1024L

    /** Post-deadline WakeLock grace buffer for MP4 finalization and MediaStore streaming copy. */
    const val FINALIZATION_WAKELOCK_BUFFER_MS: Long = 120_000L

    /** Audio encoding configuration optimized for long 2-hour lecture sessions (~82 MB at 96 kbps). */
    const val AUDIO_SAMPLE_RATE_HZ: Int = 44_100
    const val AUDIO_BIT_RATE_BPS: Int = 96_000
    const val AUDIO_CHANNELS: Int = 1

    /**
     * Computes the effective recording duration cap in milliseconds for a session starting now.
     * - Manual recording ([scheduledEndWallMillis] <= 0L): always capped at [MAX_RECORDING_DURATION_MS].
     * - Scheduled recording: capped at min(remaining scheduled window, [MAX_RECORDING_DURATION_MS]).
     * - Already-expired scheduled window: returns 0L.
     */
    fun resolveEffectiveDurationMs(
        nowWallMillis: Long,
        scheduledEndWallMillis: Long,
        maxDurationMs: Long = MAX_RECORDING_DURATION_MS
    ): Long {
        if (maxDurationMs <= 0L) return 0L
        if (scheduledEndWallMillis <= 0L) return maxDurationMs
        val remaining = scheduledEndWallMillis - nowWallMillis
        if (remaining <= 0L) return 0L
        return remaining.coerceAtMost(maxDurationMs)
    }

    /**
     * Computes the capped stop timestamp in wall-clock milliseconds for AlarmManager scheduling.
     */
    fun resolveCappedEndWallMillis(
        startWallMillis: Long,
        scheduledEndWallMillis: Long,
        maxDurationMs: Long = MAX_RECORDING_DURATION_MS
    ): Long {
        if (scheduledEndWallMillis <= 0L) return startWallMillis + maxDurationMs
        val maxEnd = startWallMillis + maxDurationMs
        return scheduledEndWallMillis.coerceAtMost(maxEnd)
    }

    /**
     * Computes reliable elapsed seconds using monotonic timestamps (immune to wall-clock/DST shifts).
     */
    fun resolveElapsedSeconds(
        startElapsedMs: Long,
        currentElapsedMs: Long,
        maxDurationMs: Long = MAX_RECORDING_DURATION_MS
    ): Int {
        val elapsedMs = (currentElapsedMs - startElapsedMs).coerceIn(0L, maxDurationMs)
        return (elapsedMs / 1000L).toInt()
    }

    /**
     * Computes final duration in seconds (minimum 1 second for non-empty saved recordings).
     */
    fun resolveFinalDurationSeconds(
        startElapsedMs: Long,
        endElapsedMs: Long,
        effectiveDurationMs: Long = MAX_RECORDING_DURATION_MS
    ): Int {
        val maxAllowed = effectiveDurationMs.coerceIn(0L, MAX_RECORDING_DURATION_MS)
        val elapsedMs = (endElapsedMs - startElapsedMs).coerceIn(0L, maxAllowed)
        return (elapsedMs / 1000L).toInt().coerceAtLeast(1)
    }

    /**
     * Returns true once monotonic elapsed time reaches the session's effective duration limit.
     */
    fun shouldAutoStop(
        startElapsedMs: Long,
        currentElapsedMs: Long,
        effectiveDurationMs: Long
    ): Boolean {
        if (effectiveDurationMs <= 0L) return true
        val safeLimit = effectiveDurationMs.coerceAtMost(MAX_RECORDING_DURATION_MS)
        return (currentElapsedMs - startElapsedMs) >= safeLimit
    }

    /**
     * Computes WakeLock acquisition timeout matching the session limit plus finalization grace buffer.
     */
    fun resolveWakeLockTimeoutMs(effectiveDurationMs: Long): Long {
        val safeDuration = effectiveDurationMs.coerceIn(1_000L, MAX_RECORDING_DURATION_MS)
        return safeDuration + FINALIZATION_WAKELOCK_BUFFER_MS
    }

    fun hasSufficientStorageToStart(
        usableBytes: Long,
        minBytes: Long = MIN_FREE_STORAGE_TO_START_BYTES
    ): Boolean = usableBytes >= minBytes

    fun shouldStopForLowStorage(
        usableBytes: Long,
        thresholdBytes: Long = LOW_STORAGE_STOP_THRESHOLD_BYTES
    ): Boolean = usableBytes in 1L until thresholdBytes
}
