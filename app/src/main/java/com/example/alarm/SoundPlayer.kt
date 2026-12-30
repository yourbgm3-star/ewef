package com.example.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.RawRes
import com.example.R
import com.example.data.RingtoneOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages playback of the bundled notification and ringtone assets:
 * - Soft notification sound when silent class mode is ON
 * - Radial, Silk, and Shelter ringtones when silent class mode is OFF
 */
class SoundPlayer(private val context: Context) {

    private var mediaPlayer: MediaPlayer? = null
    private val _playingId = MutableStateFlow<String?>(null)
    val playingId: StateFlow<String?> = _playingId.asStateFlow()

    private fun buildRawUri(@RawRes rawResId: Int): Uri =
        Uri.parse("android.resource://${context.packageName}/$rawResId")

    fun playRingtonePreview(option: RingtoneOption) {
        if (_playingId.value == option.id) {
            stop()
            return
        }
        playRaw(
            rawResId = option.rawResId,
            id = option.id,
            loop = false,
            isAlarmUsage = false
        )
    }

    fun playSilentNotificationPreview() {
        playRaw(
            rawResId = R.raw.ios_17,
            id = "soft_notif",
            loop = false,
            isAlarmUsage = false
        )
    }

    fun playAlarmLoop(option: RingtoneOption) {
        playRaw(
            rawResId = option.rawResId,
            id = "alarm_${option.id}",
            loop = true,
            isAlarmUsage = true
        )
        startVibration()
    }

    private fun playRaw(
        @RawRes rawResId: Int,
        id: String,
        loop: Boolean,
        isAlarmUsage: Boolean
    ) {
        stop()
        runCatching {
            val usage = if (isAlarmUsage) {
                AudioAttributes.USAGE_ALARM
            } else {
                AudioAttributes.USAGE_NOTIFICATION
            }
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .setUsage(usage)
                        .build()
                )
                setDataSource(context, buildRawUri(rawResId))
                isLooping = loop
                setOnCompletionListener {
                    if (!loop) {
                        _playingId.value = null
                        releaseSafely()
                    }
                }
                setOnErrorListener { _, _, _ ->
                    _playingId.value = null
                    releaseSafely()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _playingId.value = id
        }.onFailure {
            _playingId.value = null
        }
    }

    private fun MediaPlayer.releaseSafely() {
        runCatching {
            if (isPlaying) stop()
            reset()
            release()
        }
        if (mediaPlayer === this) {
            mediaPlayer = null
        }
    }

    fun stop() {
        mediaPlayer?.releaseSafely()
        mediaPlayer = null
        _playingId.value = null
        stopVibration()
    }

    fun startVibration() {
        runCatching {
            val vibrator = getVibrator()
            val pattern = longArrayOf(0, 450, 350, 450, 800)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        }
    }

    fun vibrateShort() {
        runCatching {
            val vibrator = getVibrator()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(180)
            }
        }
    }

    fun stopVibration() {
        runCatching { getVibrator()?.cancel() }
    }

    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}
