package com.example.timetable

import android.app.ActivityOptions
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.EmeApplication
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Fires daily at the user's chosen time (e.g., 19:00), re-schedules the next day,
 * automatically computes tomorrow's SURAT / MAXRAJ calendar week parity,
 * and opens the full-screen TimetableBriefingActivity over apps & lockscreen.
 */
class TimetableReminderReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_TIMETABLE_BRIEFING = "com.example.ACTION_TIMETABLE_BRIEFING"
        private const val CHANNEL_ID = "eme_timetable_briefing"
        private const val NOTIFICATION_ID = 74030
    }

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val app = context.applicationContext as EmeApplication

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = app.database.timetableDao()
                val doc = dao.getActiveDocumentOnce() ?: return@launch
                if (!doc.reminderEnabled) return@launch

                // Immediately reschedule for tomorrow at the exact same hour & minute
                TimetableReminderScheduler.scheduleDaily(context, doc.reminderHour, doc.reminderMinute)

                // Compute tomorrow's date & automatic SURAT/MAXRAJ week parity
                val tomorrowCal = Calendar.getInstance().apply {
                    add(Calendar.DAY_OF_MONTH, 1)
                }
                val tYear = tomorrowCal.get(Calendar.YEAR)
                val tMonth = tomorrowCal.get(Calendar.MONTH)
                val tDay = tomorrowCal.get(Calendar.DAY_OF_MONTH)
                val tIsoWeekday = WeekCycleEngine.isoDayOfWeek(tYear, tMonth, tDay)
                val tomorrowWeek = WeekCycleEngine.resolveWeekType(
                    anchorMondayEpochDay = doc.anchorMondayEpochDay,
                    initialWeekType = doc.parsedInitialWeekType,
                    targetYear = tYear,
                    targetMonthZeroBased = tMonth,
                    targetDayOfMonth = tDay
                )

                val allEntries = dao.getEntriesForDocumentOnce(doc.id)
                val tomorrowLessons = allEntries.filter {
                    it.weekdayIso == tIsoWeekday &&
                        WeekCycleEngine.lessonAppliesToWeek(it.parsedWeekType, tomorrowWeek)
                }

                // Skip disturbing the student automatically when tomorrow has zero classes (e.g., Sunday)
                if (tomorrowLessons.isEmpty()) return@launch

                val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeScreenBriefly(pm)
                ensureChannel(context)

                val activityIntent = Intent(context, TimetableBriefingActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_USER_ACTION
                    putExtra(TimetableBriefingActivity.EXTRA_TARGET_YEAR, tYear)
                    putExtra(TimetableBriefingActivity.EXTRA_TARGET_MONTH, tMonth)
                    putExtra(TimetableBriefingActivity.EXTRA_TARGET_DAY, tDay)
                    putExtra(TimetableBriefingActivity.EXTRA_IS_PREVIEW, false)
                    putExtra(TimetableBriefingActivity.EXTRA_NOTIFICATION_ID, NOTIFICATION_ID)
                }

                val fullScreenPi = PendingIntent.getActivity(
                    context,
                    NOTIFICATION_ID,
                    activityIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val firstTime = tomorrowLessons.firstOrNull { it.startTime.isNotBlank() }?.startTime
                val summaryText = if (firstTime != null) {
                    "${tomorrowLessons.size} ta dars · ${tomorrowWeek.label} · Birinchi: $firstTime"
                } else {
                    "${tomorrowLessons.size} ta dars · ${tomorrowWeek.label}"
                }

                val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_eme)
                    .setContentTitle("Ertangi dars jadvali")
                    .setContentText(summaryText)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setAutoCancel(true)
                    .setContentIntent(fullScreenPi)
                    .setFullScreenIntent(fullScreenPi, true)
                    .build()

                if (com.example.alarm.NotificationHelper.areNotificationsEnabled(context)) {
                    runCatching {
                        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notif)
                    }
                }

                launchFullScreen(context, activityIntent)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java)
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Ertangi dars jadvali",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Keyingi kun dars jadvalini to'liq ekranda ko'rsatish"
                    enableVibration(true)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    setSound(null, null)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun wakeScreenBriefly(powerManager: PowerManager) {
        if (powerManager.isInteractive) return
        runCatching {
            val lock = powerManager.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "Eme:TimetableBriefingWake"
            )
            lock.acquire(5_000L)
        }
    }

    private fun launchFullScreen(context: Context, activityIntent: Intent) {
        val directStarted = runCatching {
            val opts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                @Suppress("DEPRECATION")
                ActivityOptions.makeBasic()
                    .setPendingIntentCreatorBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                    .toBundle()
            } else null
            if (opts != null) {
                context.startActivity(activityIntent, opts)
            } else {
                context.startActivity(activityIntent)
            }
            true
        }.getOrDefault(false)

        val canOverlay = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
        if (!directStarted || canOverlay) {
            runCatching {
                val pi = PendingIntent.getActivity(
                    context,
                    NOTIFICATION_ID + 1,
                    activityIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    @Suppress("DEPRECATION")
                    val opts = ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                        )
                        .toBundle()
                    pi.send(context, 0, null, null, null, null, opts)
                } else {
                    pi.send()
                }
            }
        }
    }
}
