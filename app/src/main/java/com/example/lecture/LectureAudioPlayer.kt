package com.example.lecture

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LecturePlaybackState(
    val playingLectureId: Long = -1L,
    val isPlaying: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0
)

class LectureAudioPlayer(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(LecturePlaybackState())
    val state: StateFlow<LecturePlaybackState> = _state.asStateFlow()

    fun togglePlay(lectureId: Long, uriString: String) {
        val current = _state.value
        if (current.playingLectureId == lectureId && mediaPlayer != null) {
            if (current.isPlaying) {
                runCatching { mediaPlayer?.pause() }
                progressJob?.cancel()
                _state.update { it.copy(isPlaying = false) }
            } else {
                runCatching { mediaPlayer?.start() }
                _state.update { it.copy(isPlaying = true) }
                startProgressLoop()
            }
            return
        }

        stop()
        if (uriString.isBlank()) return

        runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(context, Uri.parse(uriString))
                setOnCompletionListener {
                    progressJob?.cancel()
                    _state.update { it.copy(isPlaying = false, positionMs = 0) }
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _state.value = LecturePlaybackState(
                playingLectureId = lectureId,
                isPlaying = true,
                positionMs = 0,
                durationMs = player.duration.coerceAtLeast(1)
            )
            startProgressLoop()
        }.onFailure {
            stop()
        }
    }

    fun seekTo(lectureId: Long, fraction: Float) {
        val player = mediaPlayer ?: return
        if (_state.value.playingLectureId != lectureId) return
        val targetMs = (fraction.coerceIn(0f, 1f) * _state.value.durationMs).toInt()
        runCatching { player.seekTo(targetMs) }
        _state.update { it.copy(positionMs = targetMs) }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (mediaPlayer != null && _state.value.isPlaying) {
                val pos = runCatching { mediaPlayer?.currentPosition ?: 0 }.getOrDefault(0)
                _state.update { it.copy(positionMs = pos) }
                delay(250L)
            }
        }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        val player = mediaPlayer
        mediaPlayer = null
        if (player != null) {
            runCatching {
                if (player.isPlaying) player.stop()
                player.reset()
                player.release()
            }
        }
        _state.value = LecturePlaybackState()
    }

    fun release() {
        stop()
        scope.cancel()
    }
}
