package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.EmeApplication
import com.example.alarm.AlarmScheduleResult
import com.example.alarm.NotificationHelper
import com.example.alarm.ReminderRecoveryManager
import com.example.analytics.EmeAnalytics
import com.example.data.AppSettings
import com.example.data.AppTab
import com.example.data.ReminderEntity
import com.example.data.ReminderPriority
import com.example.data.ReminderType
import com.example.data.RepeatMode
import com.example.data.RingtoneOption
import com.example.data.SchedulingStatus
import com.example.data.ThemeMode
import com.example.util.UzbekDateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone

data class PermissionStatus(
    val notificationsEnabled: Boolean = true,
    val exactAlarmAllowed: Boolean = true,
    val batteryUnrestricted: Boolean = true,
    val overlayAllowed: Boolean = true,
    val fullScreenIntentAllowed: Boolean = true
) {
    val isFullScreenReady: Boolean
        get() = overlayAllowed && fullScreenIntentAllowed

    val isAlarmPermissionReady: Boolean
        get() = notificationsEnabled && exactAlarmAllowed

    val isFullyReliable: Boolean
        get() = notificationsEnabled && exactAlarmAllowed && overlayAllowed && fullScreenIntentAllowed
}

data class MainUiState(
    val currentTab: AppTab = AppTab.TODAY,
    val isSearchActive: Boolean = false,
    val searchQuery: String = "",
    val searchTypeFilter: ReminderType? = null,
    val isAddEditOpen: Boolean = false,
    val editingReminder: ReminderEntity? = null,
    val isDiagnosticsOpen: Boolean = false,
    val isDashboardOpen: Boolean = false,
    val isProfileOpen: Boolean = false,
    val isChatOpen: Boolean = false,
    val isRecovering: Boolean = false,
    val registeredAlarmIds: Set<Long> = emptySet(),
    val selectedYear: Int = Calendar.getInstance().get(Calendar.YEAR),
    val selectedMonth: Int = Calendar.getInstance().get(Calendar.MONTH),
    val selectedDay: Int = Calendar.getInstance().get(Calendar.DAY_OF_MONTH),
    val isRingtoneExpanded: Boolean = false,
    val permissionStatus: PermissionStatus = PermissionStatus(),
    val showFullScreenPermissionDialog: Boolean = false,
    val showExactAlarmPermissionDialog: Boolean = false,
    val showNotificationPermissionDialog: Boolean = false,
    val nowMillis: Long = System.currentTimeMillis(),
    val toastMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as EmeApplication
    private val repository = app.reminderRepository
    private val settingsStore = app.settingsStore
    private val soundPlayer = app.soundPlayer
    private val alarmScheduler = app.alarmScheduler

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    val reminders: StateFlow<List<ReminderEntity>> = repository.allReminders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val playingAudioId: StateFlow<String?> = soundPlayer.playingId

    private var lastExactAlarmAllowed: Boolean? = null

    init {
        refreshPermissions()
        refreshDiagnostics()
        viewModelScope.launch {
            while (true) {
                _uiState.update { it.copy(nowMillis = System.currentTimeMillis()) }
                delay(20_000L)
            }
        }
        viewModelScope.launch {
            reminders.collect { list ->
                refreshRegisteredAlarms(list)
            }
        }
    }

    fun selectTab(tab: AppTab) {
        if (tab != AppTab.SETTINGS) {
            soundPlayer.stop()
        }
        _uiState.update { it.copy(currentTab = tab, isSearchActive = false, searchTypeFilter = null) }
    }

    fun openAddReminder(preselectedDateMillis: Long? = null) {
        soundPlayer.stop()
        val draft = preselectedDateMillis?.let {
            ReminderEntity(
                id = 0L,
                title = "",
                triggerTimeMillis = it
            )
        }
        _uiState.update { it.copy(isAddEditOpen = true, editingReminder = draft) }
    }

    fun openEditReminder(reminder: ReminderEntity) {
        soundPlayer.stop()
        _uiState.update { it.copy(isAddEditOpen = true, editingReminder = reminder) }
    }

    fun openReminderById(reminderId: Long) {
        if (reminderId <= 0L) return
        viewModelScope.launch(Dispatchers.IO) {
            val found = repository.getById(reminderId)
            if (found != null) {
                soundPlayer.stop()
                _uiState.update {
                    it.copy(
                        isDiagnosticsOpen = false,
                        isAddEditOpen = true,
                        editingReminder = found
                    )
                }
            }
        }
    }

    fun closeAddEdit() {
        _uiState.update { it.copy(isAddEditOpen = false, editingReminder = null) }
    }

    fun openDiagnostics() {
        refreshPermissions()
        refreshDiagnostics()
        _uiState.update { it.copy(isDiagnosticsOpen = true) }
    }

    fun openDashboard() {
        soundPlayer.stop()
        _uiState.update { it.copy(isDashboardOpen = true) }
    }

    fun closeDashboard() {
        _uiState.update { it.copy(isDashboardOpen = false) }
    }

    fun openProfile() {
        soundPlayer.stop()
        _uiState.update { it.copy(isProfileOpen = true) }
    }

    fun closeProfile() {
        _uiState.update { it.copy(isProfileOpen = false) }
    }

    fun openChat() {
        soundPlayer.stop()
        _uiState.update { it.copy(isChatOpen = true) }
    }

    fun closeChat() {
        _uiState.update { it.copy(isChatOpen = false) }
    }

    fun closeDiagnostics() {
        _uiState.update { it.copy(isDiagnosticsOpen = false) }
    }

    fun toggleSearch(active: Boolean) {
        _uiState.update {
            it.copy(
                isSearchActive = active,
                searchQuery = if (!active) "" else it.searchQuery,
                searchTypeFilter = if (!active) null else it.searchTypeFilter
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectSearchTypeFilter(type: ReminderType?) {
        _uiState.update {
            it.copy(searchTypeFilter = if (it.searchTypeFilter == type) null else type)
        }
    }

    fun selectCalendarDay(year: Int, monthZeroBased: Int, dayOfMonth: Int) {
        _uiState.update {
            it.copy(
                selectedYear = year,
                selectedMonth = monthZeroBased,
                selectedDay = dayOfMonth
            )
        }
    }

    fun jumpToToday() {
        val today = Calendar.getInstance()
        _uiState.update {
            it.copy(
                selectedYear = today.get(Calendar.YEAR),
                selectedMonth = today.get(Calendar.MONTH),
                selectedDay = today.get(Calendar.DAY_OF_MONTH)
            )
        }
    }

    fun shiftMonth(delta: Int) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, _uiState.value.selectedYear)
            set(Calendar.MONTH, _uiState.value.selectedMonth)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, delta)
        }
        val maxDay = UzbekDateUtils.daysInMonth(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
        val targetDay = _uiState.value.selectedDay.coerceAtMost(maxDay)
        _uiState.update {
            it.copy(
                selectedYear = cal.get(Calendar.YEAR),
                selectedMonth = cal.get(Calendar.MONTH),
                selectedDay = targetDay
            )
        }
    }

    fun saveReminder(
        existingId: Long,
        title: String,
        note: String,
        triggerTimeMillis: Long,
        type: ReminderType,
        priority: ReminderPriority,
        repeatMode: RepeatMode,
        weeklyDays: Set<Int>,
        preRemindDays: Set<Int>
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val entity = ReminderEntity(
                id = existingId,
                title = title.trim(),
                note = note.trim(),
                triggerTimeMillis = triggerTimeMillis,
                type = type.name,
                priority = priority.name,
                repeatMode = repeatMode.name,
                weeklyDaysCsv = weeklyDays.sorted().joinToString(","),
                preRemindDaysCsv = preRemindDays.sortedDescending().joinToString(","),
                isCompleted = false,
                isMissedDismissed = false,
                isEnabled = true,
                timeZoneId = TimeZone.getDefault().id
            )
            val (_, scheduleResult) = repository.save(entity)
            EmeAnalytics.logReminderSaved(
                isEdit = existingId != 0L,
                hasRepeat = repeatMode != RepeatMode.ONCE,
                typeName = type.name,
                priorityName = priority.name
            )
            val perms = readPermissionStatus(app)
            val list = repository.getAllOnce()
            refreshRegisteredAlarms(list)

            val isInexactFallback = scheduleResult is AlarmScheduleResult.Scheduled &&
                scheduleResult.status == SchedulingStatus.SCHEDULED_INEXACT
            val isPermissionFailed = scheduleResult is AlarmScheduleResult.FailedPermission
            val isError = scheduleResult is AlarmScheduleResult.FailedError

            val needsExactPrompt = !perms.exactAlarmAllowed || isPermissionFailed || isInexactFallback
            val needsNotifPrompt = !perms.notificationsEnabled && !needsExactPrompt
            val needsFullScreenPrompt =
                !needsExactPrompt &&
                    !needsNotifPrompt &&
                    (priority == ReminderPriority.IMPORTANT || priority == ReminderPriority.ALARM) &&
                    !perms.isFullScreenReady

            // Honest user feedback: NEVER claim full success when OS permission blocks exact/notification delivery
            val message = when {
                isError -> "Saqlandi, lekin signal xatosi: ${scheduleResult.errorMessage}"
                isPermissionFailed -> "Saqlandi, lekin aniq budilnik ruxsati berilmagan"
                isInexactFallback -> "Taxminiy rejimda saqlandi — aniq budilnik ruxsatini yoqing"
                !perms.notificationsEnabled -> "Saqlandi, lekin bildirishnoma ruxsati o'chirilgan"
                scheduleResult is AlarmScheduleResult.Skipped && scheduleResult.status == SchedulingStatus.PAST_DUE ->
                    "Saqlandi (tanlangan vaqt o'tib ketgan)"
                existingId == 0L -> "Eslatma aniq rejalashtirildi"
                else -> "O'zgarishlar aniq rejalashtirildi"
            }

            _uiState.update {
                it.copy(
                    isAddEditOpen = false,
                    editingReminder = null,
                    permissionStatus = perms,
                    showExactAlarmPermissionDialog = needsExactPrompt,
                    showNotificationPermissionDialog = needsNotifPrompt,
                    showFullScreenPermissionDialog = needsFullScreenPrompt,
                    nowMillis = System.currentTimeMillis(),
                    toastMessage = message
                )
            }
        }
    }

    fun deleteReminder(reminder: ReminderEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.delete(reminder)
            EmeAnalytics.logReminderDeleted()
            refreshRegisteredAlarms(repository.getAllOnce())
            _uiState.update {
                it.copy(
                    isAddEditOpen = false,
                    editingReminder = null,
                    toastMessage = "Eslatma o'chirildi"
                )
            }
        }
    }

    fun toggleCompleted(reminder: ReminderEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val nextCompleted = !reminder.isCompleted
            repository.setCompleted(reminder.id, nextCompleted)
            EmeAnalytics.logReminderCompleted(nextCompleted)
            refreshRegisteredAlarms(repository.getAllOnce())
        }
    }

    fun toggleReminderEnabled(reminder: ReminderEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = repository.setEnabled(reminder.id, !reminder.isEnabled)
            refreshRegisteredAlarms(repository.getAllOnce())
            val msg = when {
                reminder.isEnabled -> "Eslatma vaqtincha o'chirildi"
                result is AlarmScheduleResult.Scheduled && result.status == SchedulingStatus.SCHEDULED_INEXACT ->
                    "Yoqildi (taxminiy rejim — aniq ruxsat yo'q)"
                result is AlarmScheduleResult.FailedError -> "Xatolik: ${result.error}"
                result is AlarmScheduleResult.FailedPermission -> "Aniq budilnik ruxsati berilmagan"
                else -> "Eslatma yoqildi"
            }
            _uiState.update { it.copy(toastMessage = msg) }
        }
    }

    fun rescheduleSingleReminder(reminder: ReminderEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val targetTime = if (reminder.triggerTimeMillis <= now && reminder.repeat != RepeatMode.ONCE) {
                alarmScheduler.computeNextOccurrence(reminder, now) ?: (now + 5 * 60_000L)
            } else {
                reminder.triggerTimeMillis
            }
            val result = repository.reschedule(reminder.id, targetTime)
            refreshRegisteredAlarms(repository.getAllOnce())
            val msg = when (result) {
                is AlarmScheduleResult.Scheduled ->
                    if (result.status == SchedulingStatus.SCHEDULED_INEXACT) {
                        "Taxminiy rejimda qayta rejalashtirildi"
                    } else {
                        "Signal qayta ro'yxatdan o'tkazildi"
                    }
                is AlarmScheduleResult.FailedPermission -> "Ruxsat berilmagan"
                is AlarmScheduleResult.FailedError -> "Xatolik: ${result.error}"
                is AlarmScheduleResult.Skipped -> result.reason
                null -> "Eslatma topilmadi"
            }
            _uiState.update { it.copy(toastMessage = msg, nowMillis = System.currentTimeMillis()) }
        }
    }

    fun runManualRecovery() {
        if (_uiState.value.isRecovering) return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isRecovering = true) }
            val summary = ReminderRecoveryManager.reconcileAll(app, "MANUAL")
            EmeAnalytics.logManualRecoveryTriggered()
            refreshRegisteredAlarms(repository.getAllOnce())
            val perms = readPermissionStatus(app)
            val msg = if (summary.errorCount == 0) {
                "${summary.restoredCount} ta signal qayta tiklandi"
            } else {
                "${summary.restoredCount} ta tiklandi, ${summary.errorCount} ta xatolik"
            }
            _uiState.update {
                it.copy(
                    isRecovering = false,
                    permissionStatus = perms,
                    nowMillis = System.currentTimeMillis(),
                    toastMessage = msg
                )
            }
        }
    }

    fun dismissMissedReminder(reminder: ReminderEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.dismissMissed(reminder.id)
            _uiState.update { it.copy(toastMessage = "Keyinroqqa qoldirildi") }
        }
    }

    fun rescheduleReminder(reminder: ReminderEntity, newTimeMillis: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = repository.reschedule(reminder.id, newTimeMillis)
            refreshRegisteredAlarms(repository.getAllOnce())
            val label = UzbekDateUtils.formatTime(newTimeMillis)
            val msg = if (result is AlarmScheduleResult.Scheduled &&
                result.status == SchedulingStatus.SCHEDULED_INEXACT
            ) {
                "$label ga ko'chirildi (taxminiy rejim)"
            } else {
                "$label ga ko'chirildi"
            }
            _uiState.update {
                it.copy(
                    nowMillis = System.currentTimeMillis(),
                    toastMessage = msg
                )
            }
        }
    }

    fun snoozeOneHour(reminder: ReminderEntity) {
        val base = maxOf(reminder.triggerTimeMillis, System.currentTimeMillis())
        rescheduleReminder(reminder, base + 3_600_000L)
    }

    // --- Settings Actions ---

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            settingsStore.setThemeMode(mode)
            EmeAnalytics.logThemeChanged(mode.name)
        }
    }

    fun setQuietHoursEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setQuietHoursEnabled(enabled)
            EmeAnalytics.logQuietHoursToggled(enabled)
        }
    }

    fun setQuietRange(startHour: Int, startMinute: Int, endHour: Int, endMinute: Int) {
        viewModelScope.launch {
            settingsStore.setQuietRange(startHour, startMinute, endHour, endMinute)
            _uiState.update { it.copy(toastMessage = "Tinch soatlar yangilandi") }
        }
    }

    fun setSilentDuringClass(enabled: Boolean) {
        soundPlayer.stop()
        viewModelScope.launch {
            settingsStore.setSilentDuringClass(enabled)
            EmeAnalytics.logSilentDuringClassToggled(enabled)
            val msg = if (enabled) {
                "Dars rejimi yoqildi — faqat bildirishnoma"
            } else {
                "Rington rejimi yoqildi — ${settings.value.selectedRingtone.displayName}"
            }
            _uiState.update { it.copy(toastMessage = msg) }
        }
    }

    fun toggleRingtoneExpanded() {
        _uiState.update { it.copy(isRingtoneExpanded = !it.isRingtoneExpanded) }
    }

    fun selectAndPreviewRingtone(option: RingtoneOption) {
        viewModelScope.launch {
            settingsStore.setSelectedRingtone(option)
        }
        soundPlayer.playRingtonePreview(option)
    }

    fun previewCurrentAudioMode() {
        if (playingAudioId.value != null) {
            soundPlayer.stop()
            return
        }
        val current = settings.value
        if (current.silentDuringClass) {
            soundPlayer.playSilentNotificationPreview()
        } else {
            soundPlayer.playRingtonePreview(current.selectedRingtone)
        }
    }

    fun stopAudioPreview() {
        soundPlayer.stop()
    }

    fun triggerTestSignal() {
        val startMs = System.currentTimeMillis()
        val currentSettings = settings.value
        EmeAnalytics.logTestSignalTriggered()
        viewModelScope.launch(Dispatchers.IO) {
            val modeLabel = if (currentSettings.silentDuringClass) {
                "Bildirishnoma"
            } else {
                currentSettings.selectedRingtone.displayName
            }

            val subtitle = if (currentSettings.silentDuringClass) {
                "Dars vaqtida ovozsiz rejim · Bildirishnoma"
            } else {
                "Rington rejimi · ${currentSettings.selectedRingtone.displayName}"
            }

            val posted = NotificationHelper.showReminderNotification(
                context = app,
                notificationId = 999001,
                reminderId = -1L,
                title = "E.me · Test signal",
                subtitle = subtitle,
                priority = ReminderPriority.NORMAL,
                settings = currentSettings,
                isQuietNow = false,
                isTest = true
            )

            if (currentSettings.silentDuringClass) {
                soundPlayer.playSilentNotificationPreview()
            } else {
                soundPlayer.playRingtonePreview(currentSettings.selectedRingtone)
            }
            soundPlayer.vibrateShort()

            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(100L)
            val perms = readPermissionStatus(app)
            settingsStore.saveTestSignalResult(
                timestamp = System.currentTimeMillis(),
                durationMs = elapsed,
                success = posted && perms.notificationsEnabled,
                mode = modeLabel
            )

            _uiState.update {
                it.copy(
                    permissionStatus = perms,
                    toastMessage = when {
                        !perms.notificationsEnabled -> "Bildirishnoma ruxsati o'chirilgan — test ko'rsatilmadi"
                        !posted -> "Test bildirishnomasini yuborishda xatolik"
                        currentSettings.silentDuringClass -> "Test signal: yumshoq bildirishnoma"
                        else -> "Test signal: ${currentSettings.selectedRingtone.displayName}"
                    }
                )
            }
        }
    }

    fun refreshPermissions() {
        val status = readPermissionStatus(app)
        val exactJustGranted = lastExactAlarmAllowed == false && status.exactAlarmAllowed
        lastExactAlarmAllowed = status.exactAlarmAllowed
        _uiState.update { it.copy(permissionStatus = status) }

        // Automatically upgrade all inexact/failed reminders to exact when permission is restored
        if (exactJustGranted) {
            viewModelScope.launch(Dispatchers.IO) {
                ReminderRecoveryManager.reconcileAll(app, "EXACT_ALARM_GRANTED")
                refreshRegisteredAlarms(repository.getAllOnce())
                _uiState.update { it.copy(toastMessage = "Aniq budilnik ruxsati berildi — signallar yangilandi") }
            }
        }
    }

    fun refreshDiagnostics() {
        viewModelScope.launch(Dispatchers.IO) {
            refreshRegisteredAlarms(repository.getAllOnce())
        }
    }

    private fun refreshRegisteredAlarms(list: List<ReminderEntity>) {
        val registered = list.asSequence()
            .filter { !it.isCompleted && it.isEnabled && alarmScheduler.isAlarmRegistered(it.id) }
            .map { it.id }
            .toSet()
        _uiState.update { it.copy(registeredAlarmIds = registered) }
    }

    fun dismissFullScreenPermissionDialog() {
        _uiState.update { it.copy(showFullScreenPermissionDialog = false) }
    }

    fun dismissExactAlarmPermissionDialog() {
        _uiState.update { it.copy(showExactAlarmPermissionDialog = false) }
    }

    fun dismissNotificationPermissionDialog() {
        _uiState.update { it.copy(showNotificationPermissionDialog = false) }
    }

    fun consumeToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    private fun readPermissionStatus(context: Context): PermissionStatus {
        val notifGranted = NotificationHelper.areNotificationsEnabled(context)
        val exactAlarm = alarmScheduler.canScheduleExact()
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val batteryUnrestricted = runCatching {
            pm.isIgnoringBatteryOptimizations(context.packageName)
        }.getOrDefault(false)
        val overlayAllowed = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
        val fullScreenAllowed = NotificationHelper.canUseFullScreenIntent(context)

        return PermissionStatus(
            notificationsEnabled = notifGranted,
            exactAlarmAllowed = exactAlarm,
            batteryUnrestricted = batteryUnrestricted,
            overlayAllowed = overlayAllowed,
            fullScreenIntentAllowed = fullScreenAllowed
        )
    }

    override fun onCleared() {
        soundPlayer.stop()
        super.onCleared()
    }
}
