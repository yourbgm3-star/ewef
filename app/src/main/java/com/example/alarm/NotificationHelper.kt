package com.example.alarm

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.annotation.RawRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AppSettings
import com.example.data.ReminderPriority
import com.example.data.RingtoneOption

object NotificationHelper {

    private const val TAG = "EmeNotificationHelper"

    const val CHANNEL_SILENT_NOTIF = "eme_silent_notif_v2"
    const val CHANNEL_QUIET = "eme_quiet_v2"
    const val CHANNEL_FULLSCREEN_ALARM = "eme_fullscreen_alarm_v3"
    const val CHANNEL_FULLSCREEN_ALARM_SOFT = "eme_fullscreen_alarm_soft_v3"
    const val CHANNEL_CHAT_MESSAGE = "eme_chat_messages_v1"

    const val ACTION_COMPLETE = "com.example.action.COMPLETE"
    const val ACTION_SNOOZE_5 = "com.example.action.SNOOZE_5"
    const val ACTION_DISMISS = "com.example.action.DISMISS"

    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    const val EXTRA_OPEN_REMINDER_ID = "extra_open_reminder_id"
    const val EXTRA_OPEN_CHAT = "extra_open_chat"
    const val EXTRA_OPEN_CHAT_CONVERSATION_ID = "extra_open_chat_conversation_id"
    const val EXTRA_REMINDER_TITLE = "extra_reminder_title"
    const val EXTRA_REMINDER_TYPE = "extra_reminder_type"
    const val EXTRA_REMINDER_PRIORITY = "extra_reminder_priority"
    const val EXTRA_REMINDER_REPEAT = "extra_reminder_repeat"
    const val EXTRA_REMINDER_NOTE = "extra_reminder_note"
    const val EXTRA_REMINDER_TIME = "extra_reminder_time"
    const val EXTRA_IS_PRE_REMINDER = "extra_is_pre_reminder"
    const val EXTRA_IS_SNOOZE = "extra_is_snooze"
    const val EXTRA_PRE_DAYS = "extra_pre_days"
    const val EXTRA_IS_TEST = "extra_is_test"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

    private fun rawUri(context: Context, @RawRes rawId: Int): Uri =
        Uri.parse("android.resource://${context.packageName}/$rawId")

    fun areNotificationsEnabled(context: Context): Boolean {
        val managerEnabled = runCatching {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }.getOrDefault(false)
        if (!managerEnabled) return false

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val notificationAttrs = AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .build()

        val alarmAttrs = AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .setUsage(AudioAttributes.USAGE_ALARM)
            .build()

        // Soft notification channel for class silent mode
        val silentNotifChannel = NotificationChannel(
            CHANNEL_SILENT_NOTIF,
            context.getString(R.string.notification_channel_silent_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Dars vaqtida ovozsiz rejim yoniq bo'lganda yumshoq bildirishnoma"
            setSound(rawUri(context, R.raw.ios_17), notificationAttrs)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 180, 100, 180)
        }
        manager.createNotificationChannel(silentNotifChannel)

        // 2. Three distinct ringtone channels (Radial, Silk, Shelter) when class silent mode is OFF
        RingtoneOption.entries.forEach { option ->
            val ringChannel = NotificationChannel(
                option.channelId,
                "E.me Rington — ${option.displayName}",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "${option.displayName} ringtoni bilan eslatmalar"
                setSound(rawUri(context, option.rawResId), alarmAttrs)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 350, 200, 350)
            }
            manager.createNotificationChannel(ringChannel)
        }

        // 3. Fullscreen Alarm channel (AlarmActivity handles looping selected MP3)
        val alarmChannel = NotificationChannel(
            CHANNEL_FULLSCREEN_ALARM,
            context.getString(R.string.notification_channel_alarm_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "To'liq ekranli budilnik eslatmalari"
            setSound(null, null)
            enableVibration(false)
            setBypassDnd(true)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(alarmChannel)

        // 3b. Fullscreen Alarm channel when class silent mode is ON (plays soft notification sound once)
        val alarmSoftChannel = NotificationChannel(
            CHANNEL_FULLSCREEN_ALARM_SOFT,
            "E.me Budilnik (Bildirishnoma)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Dars rejimida to'liq ekranli yumshoq bildirishnoma"
            setSound(rawUri(context, R.raw.ios_17), notificationAttrs)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 180, 100, 180)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(alarmSoftChannel)

        // 4. Quiet hours completely silent channel
        val quietChannel = NotificationChannel(
            CHANNEL_QUIET,
            "E.me Tinch soatlar",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Tinch soatlardagi ovozsiz bildirishnomalar"
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(quietChannel)

        // 5. High-priority chat messages channel with custom Message_f209b57c.mp3 sound
        val chatChannel = NotificationChannel(
            CHANNEL_CHAT_MESSAGE,
            context.getString(R.string.notification_channel_chat_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Aloqa bo'limidagi yangi xabarlar bildirishnomasi"
            setSound(rawUri(context, R.raw.message_sound), notificationAttrs)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 160, 80, 160)
            enableLights(true)
            lightColor = 0xFF3B82F6.toInt()
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            setShowBadge(true)
        }
        manager.createNotificationChannel(chatChannel)
    }

    fun showReminderNotification(
        context: Context,
        notificationId: Int,
        reminderId: Long,
        title: String,
        subtitle: String,
        priority: ReminderPriority,
        settings: AppSettings,
        isQuietNow: Boolean,
        isTest: Boolean = false,
        typeLabel: String = "Dars",
        repeatLabel: String = "Bir marta",
        note: String = "",
        triggerTimeMillis: Long = System.currentTimeMillis()
    ): Boolean {
        createChannels(context)

        if (!isTest && !areNotificationsEnabled(context)) {
            Log.w(TAG, "Notification blocked by OS or permission denied for reminderId=$reminderId")
            return false
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (reminderId > 0L) {
                data = Uri.parse("eme://open-reminder/$reminderId")
                putExtra(EXTRA_OPEN_REMINDER_ID, reminderId)
            }
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isFullScreenPriority = priority == ReminderPriority.IMPORTANT || priority == ReminderPriority.ALARM
        val useSilentNotif = settings.silentDuringClass
        val channelId = when {
            isQuietNow && !isFullScreenPriority && !isTest -> CHANNEL_QUIET
            isFullScreenPriority && !isTest && useSilentNotif -> CHANNEL_FULLSCREEN_ALARM_SOFT
            isFullScreenPriority && !isTest -> CHANNEL_FULLSCREEN_ALARM
            useSilentNotif -> CHANNEL_SILENT_NOTIF
            else -> settings.selectedRingtone.channelId
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_eme)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(subtitle))
            .setColor(0xFF2563EB.toInt())
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .setCategory(
                if (isFullScreenPriority && !isTest) {
                    NotificationCompat.CATEGORY_ALARM
                } else {
                    NotificationCompat.CATEGORY_REMINDER
                }
            )
            .setPriority(
                if (isQuietNow && !isFullScreenPriority && !isTest) {
                    NotificationCompat.PRIORITY_LOW
                } else {
                    NotificationCompat.PRIORITY_MAX
                }
            )
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        // Pre-Oreo fallback sound
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O && !isQuietNow) {
            val soundRes = if (useSilentNotif) R.raw.ios_17 else settings.selectedRingtone.rawResId
            builder.setSound(rawUri(context, soundRes))
        }

        if (!isTest && reminderId > 0L) {
            val snoozeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = ACTION_SNOOZE_5
                data = Uri.parse("eme://notif-action/snooze/$reminderId/$notificationId")
                putExtra(EXTRA_REMINDER_ID, reminderId)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            }
            val snoozePi = PendingIntent.getBroadcast(
                context,
                notificationId * 10 + 1,
                snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val doneIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = ACTION_COMPLETE
                data = Uri.parse("eme://notif-action/complete/$reminderId/$notificationId")
                putExtra(EXTRA_REMINDER_ID, reminderId)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            }
            val donePi = PendingIntent.getBroadcast(
                context,
                notificationId * 10 + 2,
                doneIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            builder.addAction(0, context.getString(R.string.alarm_snooze), snoozePi)
            builder.addAction(0, context.getString(R.string.alarm_complete), donePi)
        }

        // Full-screen Signal intent for both Muhim (IMPORTANT) and Budilnik (ALARM) priorities
        if (!isTest && isFullScreenPriority) {
            val alarmIntent = Intent(context, AlarmActivity::class.java).apply {
                data = Uri.parse("eme://alarm-fullscreen/$reminderId/$notificationId")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION
                putExtra(EXTRA_REMINDER_ID, reminderId)
                putExtra(EXTRA_REMINDER_TITLE, title)
                putExtra(EXTRA_REMINDER_TYPE, typeLabel)
                putExtra(EXTRA_REMINDER_PRIORITY, priority.name)
                putExtra(EXTRA_REMINDER_REPEAT, repeatLabel)
                putExtra(EXTRA_REMINDER_NOTE, note)
                putExtra(EXTRA_REMINDER_TIME, triggerTimeMillis)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            }
            val fullScreenPi = PendingIntent.getActivity(
                context,
                notificationId * 10 + 3,
                alarmIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.setFullScreenIntent(fullScreenPi, true)
            builder.setContentIntent(fullScreenPi)
            builder.setOngoing(true)
        }

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        } catch (se: SecurityException) {
            Log.e(TAG, "SecurityException posting notification id=$notificationId", se)
            false
        } catch (e: Exception) {
            Log.e(TAG, "Exception posting notification id=$notificationId", e)
            false
        }
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            runCatching { nm.canUseFullScreenIntent() }.getOrDefault(false)
        } else {
            true
        }
    }

    fun cancel(context: Context, notificationId: Int) {
        NotificationManagerCompat.from(context).cancel(notificationId)
    }
}
