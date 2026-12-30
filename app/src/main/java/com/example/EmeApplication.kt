package com.example

import android.app.Application
import com.example.alarm.AlarmScheduler
import com.example.alarm.FocusDndController
import com.example.alarm.NotificationHelper
import com.example.alarm.ReminderRecoveryManager
import com.example.alarm.SoundPlayer
import com.example.analytics.EmeAnalytics
import com.example.data.EmeDatabase
import com.example.data.ReminderRepository
import com.example.data.SettingsStore
import com.example.lecture.LectureRecordingService
import com.example.lecture.LectureScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class EmeApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: EmeDatabase
        private set

    lateinit var settingsStore: SettingsStore
        private set

    lateinit var alarmScheduler: AlarmScheduler
        private set

    lateinit var lectureScheduler: LectureScheduler
        private set

    lateinit var soundPlayer: SoundPlayer
        private set

    lateinit var focusDndController: FocusDndController
        private set

    lateinit var reminderRepository: ReminderRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = EmeDatabase.getInstance(this)
        settingsStore = SettingsStore(this)
        alarmScheduler = AlarmScheduler(this)
        lectureScheduler = LectureScheduler(this)
        soundPlayer = SoundPlayer(this)
        focusDndController = FocusDndController(this)
        reminderRepository = ReminderRepository(
            dao = database.reminderDao(),
            alarmScheduler = alarmScheduler,
            settingsStore = settingsStore
        )
        NotificationHelper.createChannels(this)
        LectureRecordingService.createSilentChannel(this)
        EmeAnalytics.init(this)

        // Cold-start reconciliation ensures alarms are restored after force-stop/reopen/update
        appScope.launch {
            runCatching {
                ReminderRecoveryManager.reconcileAll(this@EmeApplication, "APP_START")
            }
        }
    }
}
