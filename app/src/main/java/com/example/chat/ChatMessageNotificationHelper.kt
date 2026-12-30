package com.example.chat

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.alarm.NotificationHelper

/**
 * Tracks whether the app and which specific chat conversation are currently visible in foreground,
 * so we never spam a heads-up notification for the exact chat the user is actively reading.
 */
object ChatForegroundTracker {
    @Volatile
    var isAppForeground: Boolean = false

    @Volatile
    var isChatScreenOpen: Boolean = false

    @Volatile
    var activeConversationId: String? = null

    fun isViewingConversation(conversationId: String): Boolean {
        return isAppForeground && isChatScreenOpen && activeConversationId == conversationId
    }
}

/**
 * Posts high-priority, reminder-style incoming chat notifications playing the bundled
 * R.raw.message_sound (Message_f209b57c.mp3) and supports direct deep-linking into the chat.
 */
object ChatMessageNotificationHelper {

    private const val TAG = "EmeChatNotifHelper"
    private const val BASE_NOTIFICATION_ID = 42_000
    private var foregroundPlayer: MediaPlayer? = null

    fun notificationIdForConversation(conversationId: String): Int {
        return BASE_NOTIFICATION_ID + (conversationId.hashCode() and 0x0FFF)
    }

    private fun messageSoundUri(context: Context): Uri =
        Uri.parse("android.resource://${context.packageName}/${R.raw.message_sound}")

    /**
     * Plays the custom Message_f209b57c.mp3 notification sound directly in foreground
     * when a message arrives outside the currently opened conversation.
     */
    fun playMessageSound(context: Context) {
        runCatching {
            foregroundPlayer?.let { prev ->
                runCatching {
                    if (prev.isPlaying) prev.stop()
                    prev.release()
                }
            }
            val attrs = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .build()
            val player = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(context.applicationContext, messageSoundUri(context))
                setOnCompletionListener { mp ->
                    runCatching { mp.release() }
                    if (foregroundPlayer === mp) foregroundPlayer = null
                }
                setOnErrorListener { mp, _, _ ->
                    runCatching { mp.release() }
                    if (foregroundPlayer === mp) foregroundPlayer = null
                    true
                }
                prepare()
                start()
            }
            foregroundPlayer = player
        }.onFailure {
            Log.w(TAG, "Unable to play foreground message sound: ${it.message}")
        }
    }

    fun showIncomingMessageNotification(
        context: Context,
        conversationId: String,
        title: String,
        body: String,
        unreadCount: Int,
        timestampMillis: Long = System.currentTimeMillis()
    ): Boolean {
        NotificationHelper.createChannels(context)

        if (!NotificationHelper.areNotificationsEnabled(context)) {
            Log.w(TAG, "Chat notification blocked: permission disabled for conversationId=$conversationId")
            return false
        }

        val notifId = notificationIdForConversation(conversationId)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            data = Uri.parse("eme://open-chat/$conversationId")
            putExtra(NotificationHelper.EXTRA_OPEN_CHAT, true)
            putExtra(NotificationHelper.EXTRA_OPEN_CHAT_CONVERSATION_ID, conversationId)
        }
        val contentPi = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val displayBody = if (unreadCount > 1) {
            "$body ($unreadCount ta yangi xabar)"
        } else {
            body
        }

        val builder = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_CHAT_MESSAGE)
            .setSmallIcon(R.drawable.ic_stat_eme)
            .setContentTitle(title.ifBlank { "Yangi xabar" })
            .setContentText(displayBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(displayBody))
            .setColor(0xFF2563EB.toInt())
            .setAutoCancel(true)
            .setWhen(timestampMillis)
            .setShowWhen(true)
            .setNumber(unreadCount.coerceAtLeast(1))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(false)
            .setContentIntent(contentPi)

        // Pre-Oreo fallback sound (Oreo+ uses NotificationChannel with R.raw.message_sound)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            builder.setSound(messageSoundUri(context))
            builder.setVibrate(longArrayOf(0, 160, 80, 160))
        }

        return try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
            true
        } catch (se: SecurityException) {
            Log.e(TAG, "SecurityException posting chat notification", se)
            false
        } catch (e: Exception) {
            Log.e(TAG, "Exception posting chat notification", e)
            false
        }
    }

    fun cancelConversationNotification(context: Context, conversationId: String) {
        if (conversationId.isBlank()) return
        runCatching {
            NotificationManagerCompat.from(context).cancel(notificationIdForConversation(conversationId))
        }
    }
}
