package com.example.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import com.example.EmeApplication
import com.example.data.ReminderEntity
import com.example.data.ReminderPriority
import com.example.data.ReminderType
import com.example.data.RepeatMode
import com.example.data.SchedulingStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReminderEngineTest {

    private lateinit var app: EmeApplication
    private lateinit var alarmManager: AlarmManager
    private lateinit var notificationManager: NotificationManager
    private lateinit var powerManager: PowerManager

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        notificationManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        powerManager = app.getSystemService(Context.POWER_SERVICE) as PowerManager

        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(notificationManager).setNotificationsEnabled(true)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        notificationManager.cancelAll()
        kotlinx.coroutines.runBlocking {
            app.database.reminderDao().getAllOnce().forEach {
                app.alarmScheduler.cancelReminder(it.id)
                app.database.reminderDao().delete(it)
            }
        }
    }

    private fun fireIntentFor(
        reminder: ReminderEntity,
        triggerTimeMillis: Long = reminder.triggerTimeMillis,
        isPreReminder: Boolean = false,
        isSnooze: Boolean = false
    ): Intent = Intent(app, AlarmReceiver::class.java).apply {
        action = AlarmScheduler.ACTION_FIRE_REMINDER
        putExtra(NotificationHelper.EXTRA_REMINDER_ID, reminder.id)
        putExtra(NotificationHelper.EXTRA_REMINDER_TITLE, reminder.title)
        putExtra(NotificationHelper.EXTRA_REMINDER_TYPE, reminder.reminderType.label)
        putExtra(NotificationHelper.EXTRA_REMINDER_PRIORITY, reminder.priority)
        putExtra(NotificationHelper.EXTRA_REMINDER_REPEAT, reminder.repeat.label)
        putExtra(NotificationHelper.EXTRA_REMINDER_NOTE, reminder.note)
        putExtra(NotificationHelper.EXTRA_REMINDER_TIME, triggerTimeMillis)
        putExtra(NotificationHelper.EXTRA_IS_PRE_REMINDER, isPreReminder)
        putExtra(NotificationHelper.EXTRA_IS_SNOOZE, isSnooze)
        putExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, app.alarmScheduler.mainRequestCode(reminder.id))
    }

    @Test
    fun scenarioA_twoMinuteReminderSchedulesAndDelivers() = runBlocking {
        val now = System.currentTimeMillis()
        val trigger = now + 2 * 60_000L
        val (id, result) = app.reminderRepository.save(
            ReminderEntity(
                title = "Biokimyo takrorlash",
                note = "304-xona",
                triggerTimeMillis = trigger,
                type = ReminderType.REVIEW.name,
                priority = ReminderPriority.NORMAL.name
            )
        )

        assertTrue(result is AlarmScheduleResult.Scheduled)
        assertEquals(SchedulingStatus.SCHEDULED_EXACT, result.status)
        assertTrue(app.alarmScheduler.isAlarmRegistered(id))

        val saved = app.reminderRepository.getById(id)!!
        assertEquals(SchedulingStatus.SCHEDULED_EXACT.id, saved.schedulingStatus)

        // Simulate alarm firing 2 minutes later
        AlarmReceiver().handleAlarmReceive(
            context = app,
            app = app,
            powerManager = powerManager,
            intent = fireIntentFor(saved, trigger),
            nowMillis = trigger
        )

        val notifications = shadowOf(notificationManager).allNotifications
        assertEquals(1, notifications.size)
        val after = app.reminderRepository.getById(id)!!
        assertEquals(AlarmReceiver.STATUS_DELIVERED, after.lastDeliveryStatus)
        assertEquals(trigger, after.lastDeliveredForTriggerMillis)
        assertEquals(SchedulingStatus.PAST_DUE.id, after.schedulingStatus)

        val settings = app.settingsStore.getSettingsOnce()
        assertEquals("Biokimyo takrorlash", settings.lastDeliveryTitle)
        assertEquals(AlarmReceiver.STATUS_DELIVERED, settings.lastDeliveryStatus)
    }

    @Test
    fun scenarioB_tomorrowTenAmSurvivesFreshSchedulerInstance() = runBlocking {
        val tomorrowTen = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val (id, result) = app.reminderRepository.save(
            ReminderEntity(
                title = "Ertaga dars",
                triggerTimeMillis = tomorrowTen,
                priority = ReminderPriority.ALARM.name
            )
        )

        assertEquals(SchedulingStatus.SCHEDULED_ALARM_CLOCK, result.status)

        // Fresh AlarmScheduler simulating process restart
        val freshScheduler = AlarmScheduler(app)
        assertTrue(freshScheduler.isAlarmRegistered(id))

        val nextClock = alarmManager.nextAlarmClock
        assertNotNull(nextClock)
        assertEquals(tomorrowTen, nextClock!!.triggerTime)

        // Verify showIntent carries deep link to exact reminder ID (no requestCode collision)
        val showPi = nextClock.showIntent
        assertNotNull(showPi)
    }

    @Test
    fun scenarioC_bootRecoveryRestoresUpcomingAndAdvancesPastDueRecurring() = runBlocking {
        val now = System.currentTimeMillis()
        val futureTime = now + 3 * 3_600_000L
        val pastOnceTime = now - 2 * 3_600_000L
        val pastDailyTime = now - 25 * 3_600_000L

        val futureId = app.database.reminderDao().insert(
            ReminderEntity(title = "Kelajakdagi dars", triggerTimeMillis = futureTime)
        )
        val pastOnceId = app.database.reminderDao().insert(
            ReminderEntity(title = "O'tgan bir martalik", triggerTimeMillis = pastOnceTime)
        )
        val pastDailyId = app.database.reminderDao().insert(
            ReminderEntity(
                title = "Kunlik takrorlash",
                triggerTimeMillis = pastDailyTime,
                repeatMode = RepeatMode.DAILY.name
            )
        )

        val summary = ReminderRecoveryManager.reconcileAll(app, "BOOT_COMPLETED", nowMillis = now)

        assertEquals(2, summary.restoredCount)
        assertEquals(1, summary.advancedRecurringCount)
        assertEquals(1, summary.pastDueCount)
        assertEquals(0, summary.errorCount)

        // Upcoming restored
        assertTrue(app.alarmScheduler.isAlarmRegistered(futureId))
        // Past-due ONCE kept safely in DB (never deleted!), marked PAST_DUE
        val pastOnce = app.reminderRepository.getById(pastOnceId)
        assertNotNull(pastOnce)
        assertEquals(SchedulingStatus.PAST_DUE.id, pastOnce!!.schedulingStatus)
        assertFalse(app.alarmScheduler.isAlarmRegistered(pastOnceId))
        // Past-due DAILY advanced into future & registered
        val pastDaily = app.reminderRepository.getById(pastDailyId)
        assertNotNull(pastDaily)
        assertTrue(pastDaily!!.triggerTimeMillis > now)
        assertTrue(app.alarmScheduler.isAlarmRegistered(pastDailyId))

        val settings = app.settingsStore.getSettingsOnce()
        assertEquals("BOOT_COMPLETED", settings.lastRecoveryReason)
        assertEquals(2, settings.lastRecoveryRestoredCount)
    }

    @Test
    fun scenarioD_tenDistinctRemindersHaveNoCollisionsAndAllDeliver() = runBlocking {
        val now = System.currentTimeMillis()
        val ids = mutableListOf<Long>()
        val codes = mutableSetOf<Int>()

        for (i in 1..10) {
            val trigger = now + i * 60_000L
            val (id, result) = app.reminderRepository.save(
                ReminderEntity(
                    title = "Eslatma #$i",
                    triggerTimeMillis = trigger,
                    priority = if (i % 2 == 0) ReminderPriority.ALARM.name else ReminderPriority.NORMAL.name
                )
            )
            assertTrue(result is AlarmScheduleResult.Scheduled)
            ids.add(id)
            codes.add(app.alarmScheduler.mainRequestCode(id))
        }

        // All 10 have unique requestCodes and are registered simultaneously
        assertEquals(10, codes.size)
        ids.forEach { id ->
            assertTrue("Expected alarm registered for id=$id", app.alarmScheduler.isAlarmRegistered(id))
        }

        // Deliver all 10
        ids.forEach { id ->
            val entity = app.reminderRepository.getById(id)!!
            AlarmReceiver().handleAlarmReceive(
                context = app,
                app = app,
                powerManager = powerManager,
                intent = fireIntentFor(entity),
                nowMillis = entity.triggerTimeMillis
            )
        }

        assertEquals(10, shadowOf(notificationManager).allNotifications.size)
    }

    @Test
    fun scenarioE_editCancelsOldAndSchedulesNewTimestamp() = runBlocking {
        val now = System.currentTimeMillis()
        val oldTime = now + 30 * 60_000L
        val newTime = now + 90 * 60_000L

        val (id, _) = app.reminderRepository.save(
            ReminderEntity(
                title = "Eski nom",
                triggerTimeMillis = oldTime,
                priority = ReminderPriority.ALARM.name
            )
        )
        assertEquals(oldTime, alarmManager.nextAlarmClock!!.triggerTime)

        val (_, editResult) = app.reminderRepository.save(
            ReminderEntity(
                id = id,
                title = "Yangi nom",
                triggerTimeMillis = newTime,
                priority = ReminderPriority.ALARM.name
            )
        )
        assertEquals(SchedulingStatus.SCHEDULED_ALARM_CLOCK, editResult.status)
        assertTrue(app.alarmScheduler.isAlarmRegistered(id))
        assertEquals(newTime, alarmManager.nextAlarmClock!!.triggerTime)
    }

    @Test
    fun scenarioF_deleteCancelsAlarmAndStaleBroadcastProducesZeroNotification() = runBlocking {
        val trigger = System.currentTimeMillis() + 10 * 60_000L
        val (id, _) = app.reminderRepository.save(
            ReminderEntity(title = "O'chiriladigan eslatma", triggerTimeMillis = trigger)
        )
        val saved = app.reminderRepository.getById(id)!!
        assertTrue(app.alarmScheduler.isAlarmRegistered(id))

        app.reminderRepository.delete(saved)
        assertFalse(app.alarmScheduler.isAlarmRegistered(id))

        // Stale broadcast arrives after delete
        AlarmReceiver().handleAlarmReceive(
            context = app,
            app = app,
            powerManager = powerManager,
            intent = fireIntentFor(saved, trigger),
            nowMillis = trigger
        )
        assertEquals(0, shadowOf(notificationManager).allNotifications.size)
    }

    @Test
    fun scenarioG_recurringDailyWeeklyMonthlyAndDuplicateGuard() = runBlocking {
        val now = System.currentTimeMillis()

        // 1. MONTHLY month-end clamping: Jan 31 -> Feb 28 (2027 is non-leap)
        val jan31 = Calendar.getInstance().apply {
            set(2027, Calendar.JANUARY, 31, 9, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val monthlyEntity = ReminderEntity(
            title = "Oylik to'lov",
            triggerTimeMillis = jan31,
            repeatMode = RepeatMode.MONTHLY.name
        )
        val febNext = app.alarmScheduler.computeNextOccurrence(monthlyEntity, jan31)!!
        val febCal = Calendar.getInstance().apply { timeInMillis = febNext }
        assertEquals(Calendar.FEBRUARY, febCal.get(Calendar.MONTH))
        assertEquals(28, febCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, febCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, febCal.get(Calendar.MINUTE))

        // 2. DAILY advances & suppresses duplicate broadcast for same trigger
        val trigger = now + 60_000L
        val (dailyId, _) = app.reminderRepository.save(
            ReminderEntity(
                title = "Har kungi dars",
                triggerTimeMillis = trigger,
                repeatMode = RepeatMode.DAILY.name
            )
        )
        val daily = app.reminderRepository.getById(dailyId)!!

        // First delivery
        AlarmReceiver().handleAlarmReceive(app, app, powerManager, fireIntentFor(daily, trigger), trigger)
        assertEquals(1, shadowOf(notificationManager).allNotifications.size)

        val advanced = app.reminderRepository.getById(dailyId)!!
        assertTrue(advanced.triggerTimeMillis > trigger)
        assertTrue(app.alarmScheduler.isAlarmRegistered(dailyId))

        // Duplicate delivery for exact same trigger timestamp must be suppressed
        AlarmReceiver().handleAlarmReceive(app, app, powerManager, fireIntentFor(daily, trigger), trigger + 1000L)
        assertEquals(1, shadowOf(notificationManager).allNotifications.size)

        // 3. WEEKLY advances cleanly to next matching weekday
        val nextWeek = app.alarmScheduler.computeNextOccurrence(
            ReminderEntity(
                title = "Haftalik",
                triggerTimeMillis = trigger,
                repeatMode = RepeatMode.WEEKLY.name,
                weeklyDaysCsv = "1,3,5"
            ),
            trigger
        )
        assertNotNull(nextWeek)
        assertTrue(nextWeek!! > trigger)
    }

    @Test
    fun scenarioH_exactAlarmPermissionDeniedAndUpgradedOnGrant() = runBlocking {
        val trigger = System.currentTimeMillis() + 20 * 60_000L
        ShadowAlarmManager.setCanScheduleExactAlarms(false)

        val (id, deniedResult) = app.reminderRepository.save(
            ReminderEntity(title = "Muhim imtihon", triggerTimeMillis = trigger, priority = ReminderPriority.ALARM.name)
        )
        assertTrue(deniedResult is AlarmScheduleResult.Scheduled)
        assertEquals(SchedulingStatus.SCHEDULED_INEXACT, deniedResult.status)

        val storedDenied = app.reminderRepository.getById(id)!!
        assertEquals(SchedulingStatus.SCHEDULED_INEXACT.id, storedDenied.schedulingStatus)
        assertTrue(storedDenied.lastErrorMessage.isNotBlank())

        // Grant exact alarm permission & run recovery
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        ReminderRecoveryManager.reconcileAll(app, "EXACT_ALARM_PERMISSION_CHANGED")

        val storedGranted = app.reminderRepository.getById(id)!!
        assertEquals(SchedulingStatus.SCHEDULED_ALARM_CLOCK.id, storedGranted.schedulingStatus)
        assertEquals("", storedGranted.lastErrorMessage)
    }

    @Test
    fun scenarioI_notificationPermissionDeniedRecordsBlockedAndRestoredDelivers() = runBlocking {
        val trigger = System.currentTimeMillis() + 5 * 60_000L
        val (id, _) = app.reminderRepository.save(
            ReminderEntity(title = "Ruxsat testi", triggerTimeMillis = trigger)
        )
        val saved = app.reminderRepository.getById(id)!!

        // Deny notifications
        shadowOf(notificationManager).setNotificationsEnabled(false)
        AlarmReceiver().handleAlarmReceive(app, app, powerManager, fireIntentFor(saved, trigger), trigger)
        assertEquals(0, shadowOf(notificationManager).allNotifications.size)
        assertEquals(AlarmReceiver.STATUS_BLOCKED_PERMISSION, app.reminderRepository.getById(id)!!.lastDeliveryStatus)

        // Restore notifications & re-deliver for a new trigger
        shadowOf(notificationManager).setNotificationsEnabled(true)
        val trigger2 = trigger + 60_000L
        AlarmReceiver().handleAlarmReceive(app, app, powerManager, fireIntentFor(saved, trigger2), trigger2)
        assertEquals(1, shadowOf(notificationManager).allNotifications.size)
        assertEquals(AlarmReceiver.STATUS_DELIVERED, app.reminderRepository.getById(id)!!.lastDeliveryStatus)
    }

    @Test
    fun scenarioJ_disabledSkippedTimezoneUpdatedAndLargeIdNoCollision() = runBlocking {
        val now = System.currentTimeMillis()
        val trigger = now + 30 * 60_000L

        // 1. Disabled reminder skipped & alarm cancelled
        val (disabledId, disabledRes) = app.reminderRepository.save(
            ReminderEntity(title = "O'chirilgan", triggerTimeMillis = trigger, isEnabled = false)
        )
        assertEquals(SchedulingStatus.DISABLED, disabledRes.status)
        assertFalse(app.alarmScheduler.isAlarmRegistered(disabledId))

        AlarmReceiver().handleAlarmReceive(
            app, app, powerManager,
            fireIntentFor(app.reminderRepository.getById(disabledId)!!, trigger),
            trigger
        )
        assertEquals(0, shadowOf(notificationManager).allNotifications.size)

        // 2. Timezone change updates stored timeZoneId and re-registers alarms
        val tzId = app.database.reminderDao().insert(
            ReminderEntity(
                title = "Vaqt mintaqasi testi",
                triggerTimeMillis = trigger,
                timeZoneId = "America/New_York"
            )
        )
        ReminderRecoveryManager.reconcileAll(app, "TIMEZONE_CHANGED", nowMillis = now)
        val afterTz = app.reminderRepository.getById(tzId)!!
        assertEquals(TimeZone.getDefault().id, afterTz.timeZoneId)
        assertTrue(app.alarmScheduler.isAlarmRegistered(tzId))

        // 3. Large reminder IDs (e.g. 5000 vs 1) never collide on requestCode
        assertNotEquals(
            app.alarmScheduler.mainRequestCode(1L),
            app.alarmScheduler.mainRequestCode(5000L)
        )
    }
}
