package com.example.ui.viewmodel

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.EmeApplication
import com.example.alarm.NotificationHelper
import com.example.analytics.EmeAnalytics
import com.example.data.FocusPhase
import com.example.data.FocusPreferences
import com.example.data.FocusPreset
import com.example.data.FocusSessionEntity
import com.example.data.FocusStats
import com.example.data.ReminderEntity
import com.example.data.ReminderPriority
import com.example.data.formatDurationUz
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FocusUiState(
    val selectedSection: Int = 0, // 0 = Taymer, 1 = Statistika
    val phase: FocusPhase = FocusPhase.FOCUS,
    val isRunning: Boolean = false,
    val totalPhaseSeconds: Int = 25 * 60,
    val remainingSeconds: Int = 25 * 60,
    val completedFocusInCycle: Int = 0, // 0..4 dots
    val linkedTaskId: Long? = null,
    val linkedTaskTitle: String = "Erkin diqqat",
    val linkedTaskType: String = "Erkin",
    val currentSessionStartedAtMillis: Long = 0L,
    val currentSessionElapsedSeconds: Int = 0,
    val dndPolicyGranted: Boolean = false,
    val dndActiveNow: Boolean = false,
    val showCustomDialog: Boolean = false,
    val showTaskPickerSheet: Boolean = false,
    val showDndPermissionDialog: Boolean = false,
    val feedbackMessage: String? = null
) {
    val progress: Float
        get() = if (totalPhaseSeconds <= 0) 0f
        else (1f - remainingSeconds.toFloat() / totalPhaseSeconds.toFloat()).coerceIn(0f, 1f)
}

class FocusViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as EmeApplication
    private val settingsStore = app.settingsStore
    private val sessionDao = app.database.focusSessionDao()
    private val dndController = app.focusDndController
    private val soundPlayer = app.soundPlayer

    private val _uiState = MutableStateFlow(FocusUiState())
    val uiState: StateFlow<FocusUiState> = _uiState.asStateFlow()

    val focusPrefs: StateFlow<FocusPreferences> = settingsStore.focusPreferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FocusPreferences())

    val sessions: StateFlow<List<FocusSessionEntity>> = sessionDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val stats: StateFlow<FocusStats> = sessions
        .map { FocusStats.compute(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FocusStats())

    private var timerJob: Job? = null
    private var phaseEndElapsedMs: Long = 0L

    init {
        refreshDndAccess()
        viewModelScope.launch {
            settingsStore.focusPreferencesFlow.collect { prefs ->
                val st = _uiState.value
                // Sync idle timer duration when preferences change
                if (!st.isRunning && st.currentSessionElapsedSeconds == 0) {
                    val secs = durationSecondsFor(st.phase, prefs)
                    _uiState.update {
                        it.copy(
                            totalPhaseSeconds = secs,
                            remainingSeconds = secs
                        )
                    }
                }
            }
        }
    }

    fun selectSection(index: Int) {
        _uiState.update { it.copy(selectedSection = index.coerceIn(0, 1)) }
    }

    fun selectPreset(preset: FocusPreset) {
        if (preset == FocusPreset.CUSTOM) {
            _uiState.update { it.copy(showCustomDialog = true) }
            return
        }
        viewModelScope.launch {
            settingsStore.setFocusPreset(preset)
        }
        stopAndResetToPhase(FocusPhase.FOCUS, focusMinutesOverride = preset.defaultFocusMinutes)
    }

    fun saveCustomDurations(focusMinutes: Int, breakMinutes: Int, dailyGoalMinutes: Int) {
        viewModelScope.launch {
            settingsStore.setCustomFocusDurations(focusMinutes, breakMinutes, dailyGoalMinutes)
        }
        _uiState.update { it.copy(showCustomDialog = false) }
        stopAndResetToPhase(FocusPhase.FOCUS, focusMinutesOverride = focusMinutes.coerceIn(5, 180))
    }

    fun dismissCustomDialog() {
        _uiState.update { it.copy(showCustomDialog = false) }
    }

    fun openTaskPicker() {
        _uiState.update { it.copy(showTaskPickerSheet = true) }
    }

    fun dismissTaskPicker() {
        _uiState.update { it.copy(showTaskPickerSheet = false) }
    }

    fun selectReminderAsTask(reminder: ReminderEntity) {
        _uiState.update {
            it.copy(
                linkedTaskId = reminder.id,
                linkedTaskTitle = reminder.title,
                linkedTaskType = reminder.reminderType.label,
                showTaskPickerSheet = false
            )
        }
    }

    fun selectCustomTask(title: String) {
        val clean = title.trim().ifEmpty { "Erkin diqqat" }
        _uiState.update {
            it.copy(
                linkedTaskId = null,
                linkedTaskTitle = clean,
                linkedTaskType = "Erkin",
                showTaskPickerSheet = false
            )
        }
    }

    fun toggleReduceDistractions(enabled: Boolean) {
        if (enabled && !dndController.hasPolicyAccess()) {
            _uiState.update {
                it.copy(
                    dndPolicyGranted = false,
                    showDndPermissionDialog = true
                )
            }
            return
        }
        viewModelScope.launch {
            settingsStore.setReduceDistractions(enabled)
        }
        val st = _uiState.value
        if (enabled && st.isRunning && st.phase == FocusPhase.FOCUS) {
            val active = dndController.activatePriorityOnly()
            _uiState.update { it.copy(dndActiveNow = active) }
        } else if (!enabled) {
            dndController.restorePreviousFilter()
            _uiState.update { it.copy(dndActiveNow = false) }
        }
    }

    fun dismissDndPermissionDialog() {
        _uiState.update { it.copy(showDndPermissionDialog = false) }
    }

    fun refreshDndAccess() {
        val granted = dndController.hasPolicyAccess()
        _uiState.update { it.copy(dndPolicyGranted = granted) }
    }

    fun togglePlayPause() {
        val st = _uiState.value
        if (st.isRunning) {
            pauseTimer()
        } else {
            startTimer()
        }
    }

    private fun startTimer() {
        val st = _uiState.value
        val nowWall = System.currentTimeMillis()
        phaseEndElapsedMs = SystemClock.elapsedRealtime() + st.remainingSeconds * 1000L

        val dndOn = if (st.phase == FocusPhase.FOCUS && focusPrefs.value.reduceDistractions) {
            dndController.activatePriorityOnly()
        } else {
            false
        }

        if (st.phase == FocusPhase.FOCUS && st.currentSessionStartedAtMillis == 0L) {
            EmeAnalytics.logFocusSessionStarted(focusPrefs.value.activePresetDisplay)
        }

        _uiState.update {
            it.copy(
                isRunning = true,
                currentSessionStartedAtMillis = if (it.currentSessionStartedAtMillis == 0L) {
                    nowWall
                } else {
                    it.currentSessionStartedAtMillis
                },
                dndActiveNow = dndOn
            )
        }

        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                val leftMs = phaseEndElapsedMs - SystemClock.elapsedRealtime()
                val leftSecs = ((leftMs + 999L) / 1000L).toInt().coerceAtLeast(0)
                val current = _uiState.value
                val elapsedSecs = if (current.phase == FocusPhase.FOCUS) {
                    (current.totalPhaseSeconds - leftSecs).coerceAtLeast(0)
                } else {
                    0
                }
                _uiState.update {
                    it.copy(
                        remainingSeconds = leftSecs,
                        currentSessionElapsedSeconds = elapsedSecs
                    )
                }
                if (leftSecs <= 0) {
                    onPhaseFinished()
                    break
                }
                delay(250L)
            }
        }
    }

    private fun pauseTimer() {
        timerJob?.cancel()
        timerJob = null
        dndController.restorePreviousFilter()
        _uiState.update {
            it.copy(
                isRunning = false,
                dndActiveNow = false
            )
        }
    }

    fun resetPhase() {
        timerJob?.cancel()
        timerJob = null
        dndController.restorePreviousFilter()
        val secs = durationSecondsFor(_uiState.value.phase, focusPrefs.value)
        _uiState.update {
            it.copy(
                isRunning = false,
                totalPhaseSeconds = secs,
                remainingSeconds = secs,
                currentSessionElapsedSeconds = 0,
                currentSessionStartedAtMillis = 0L,
                dndActiveNow = false
            )
        }
    }

    fun savePartialAndReset() {
        val st = _uiState.value
        if (st.phase == FocusPhase.FOCUS && st.currentSessionElapsedSeconds >= 60) {
            val prefs = focusPrefs.value
            val started = st.currentSessionStartedAtMillis.takeIf { it > 0L }
                ?: (System.currentTimeMillis() - st.currentSessionElapsedSeconds * 1000L)
            val savedSecs = st.currentSessionElapsedSeconds
            viewModelScope.launch(Dispatchers.IO) {
                sessionDao.insert(
                    FocusSessionEntity(
                        taskId = st.linkedTaskId,
                        taskTitle = st.linkedTaskTitle,
                        taskType = st.linkedTaskType,
                        plannedMinutes = st.totalPhaseSeconds / 60,
                        actualSeconds = savedSecs,
                        presetLabel = prefs.activePresetDisplay,
                        startedAtMillis = started,
                        completedAtMillis = System.currentTimeMillis(),
                        wasCompleted = false
                    )
                )
            }
            _uiState.update {
                it.copy(feedbackMessage = "Sessiya saqlandi: ${formatDurationUz(savedSecs)}")
            }
        }
        resetPhase()
    }

    fun skipPhase() {
        timerJob?.cancel()
        timerJob = null
        dndController.restorePreviousFilter()
        val st = _uiState.value
        val nextPhase = when (st.phase) {
            FocusPhase.FOCUS -> {
                if ((st.completedFocusInCycle + 1) >= 4) FocusPhase.LONG_BREAK
                else FocusPhase.SHORT_BREAK
            }
            FocusPhase.SHORT_BREAK, FocusPhase.LONG_BREAK -> FocusPhase.FOCUS
        }
        val nextCycle = if (st.phase == FocusPhase.LONG_BREAK) 0 else st.completedFocusInCycle
        val nextSecs = durationSecondsFor(nextPhase, focusPrefs.value)
        _uiState.update {
            it.copy(
                phase = nextPhase,
                isRunning = false,
                totalPhaseSeconds = nextSecs,
                remainingSeconds = nextSecs,
                completedFocusInCycle = nextCycle,
                currentSessionElapsedSeconds = 0,
                currentSessionStartedAtMillis = 0L,
                dndActiveNow = false
            )
        }
    }

    private fun onPhaseFinished() {
        timerJob?.cancel()
        timerJob = null
        dndController.restorePreviousFilter()

        val st = _uiState.value
        val prefs = focusPrefs.value
        val now = System.currentTimeMillis()

        // Gentle audio cue obeying silentDuringClass
        viewModelScope.launch(Dispatchers.IO) {
            val appSettings = settingsStore.getSettingsOnce()
            if (appSettings.silentDuringClass) {
                soundPlayer.playSilentNotificationPreview()
            } else {
                soundPlayer.playRingtonePreview(appSettings.selectedRingtone)
            }
            soundPlayer.vibrateShort()

            val notifTitle = when (st.phase) {
                FocusPhase.FOCUS -> "Diqqat sessiyasi yakunlandi"
                FocusPhase.SHORT_BREAK, FocusPhase.LONG_BREAK -> "Tanaffus tugadi"
            }
            val notifSub = when (st.phase) {
                FocusPhase.FOCUS -> "${st.linkedTaskTitle} · ${formatDurationUz(st.totalPhaseSeconds)}"
                else -> "Yangi diqqat bosqichiga tayyormisiz?"
            }
            NotificationHelper.showReminderNotification(
                context = app,
                notificationId = 888001,
                reminderId = -1L,
                title = notifTitle,
                subtitle = notifSub,
                priority = ReminderPriority.NORMAL,
                settings = appSettings,
                isQuietNow = false,
                isTest = false
            )
        }

        if (st.phase == FocusPhase.FOCUS) {
            val started = st.currentSessionStartedAtMillis.takeIf { it > 0L }
                ?: (now - st.totalPhaseSeconds * 1000L)
            viewModelScope.launch(Dispatchers.IO) {
                sessionDao.insert(
                    FocusSessionEntity(
                        taskId = st.linkedTaskId,
                        taskTitle = st.linkedTaskTitle,
                        taskType = st.linkedTaskType,
                        plannedMinutes = st.totalPhaseSeconds / 60,
                        actualSeconds = st.totalPhaseSeconds,
                        presetLabel = prefs.activePresetDisplay,
                        startedAtMillis = started,
                        completedAtMillis = now,
                        wasCompleted = true
                    )
                )
            }

            val updatedCycle = (st.completedFocusInCycle + 1).coerceAtMost(4)
            EmeAnalytics.logFocusSessionCompleted()
            val nextPhase = if (updatedCycle >= 4) FocusPhase.LONG_BREAK else FocusPhase.SHORT_BREAK
            val nextSecs = durationSecondsFor(nextPhase, prefs)

            _uiState.update {
                it.copy(
                    phase = nextPhase,
                    isRunning = false,
                    totalPhaseSeconds = nextSecs,
                    remainingSeconds = nextSecs,
                    completedFocusInCycle = updatedCycle,
                    currentSessionElapsedSeconds = 0,
                    currentSessionStartedAtMillis = 0L,
                    dndActiveNow = false,
                    feedbackMessage = "Ajoyib! ${formatDurationUz(st.totalPhaseSeconds)} saqlandi"
                )
            }
        } else {
            val nextCycle = if (st.phase == FocusPhase.LONG_BREAK) 0 else st.completedFocusInCycle
            val nextSecs = durationSecondsFor(FocusPhase.FOCUS, prefs)
            _uiState.update {
                it.copy(
                    phase = FocusPhase.FOCUS,
                    isRunning = false,
                    totalPhaseSeconds = nextSecs,
                    remainingSeconds = nextSecs,
                    completedFocusInCycle = nextCycle,
                    currentSessionElapsedSeconds = 0,
                    currentSessionStartedAtMillis = 0L,
                    dndActiveNow = false,
                    feedbackMessage = "Tanaffus tugadi — diqqatga qayting"
                )
            }
        }
    }

    private fun stopAndResetToPhase(phase: FocusPhase, focusMinutesOverride: Int? = null) {
        timerJob?.cancel()
        timerJob = null
        dndController.restorePreviousFilter()
        val secs = if (phase == FocusPhase.FOCUS && focusMinutesOverride != null) {
            focusMinutesOverride * 60
        } else {
            durationSecondsFor(phase, focusPrefs.value)
        }
        _uiState.update {
            it.copy(
                phase = phase,
                isRunning = false,
                totalPhaseSeconds = secs,
                remainingSeconds = secs,
                currentSessionElapsedSeconds = 0,
                currentSessionStartedAtMillis = 0L,
                dndActiveNow = false
            )
        }
    }

    private fun durationSecondsFor(phase: FocusPhase, prefs: FocusPreferences): Int {
        return when (phase) {
            FocusPhase.FOCUS -> prefs.activeFocusMinutes * 60
            FocusPhase.SHORT_BREAK -> prefs.activeBreakMinutes * 60
            FocusPhase.LONG_BREAK -> prefs.longBreakMinutes.coerceIn(10, 45) * 60
        }
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            sessionDao.deleteById(sessionId)
        }
    }

    fun consumeFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    override fun onCleared() {
        timerJob?.cancel()
        dndController.restorePreviousFilter()
        super.onCleared()
    }
}
