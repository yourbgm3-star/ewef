package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.EmeApplication
import com.example.analytics.EmeAnalytics
import com.example.data.TimetableDocumentEntity
import com.example.data.TimetableEntryEntity
import com.example.timetable.TimetableBriefingActivity
import com.example.timetable.TimetableExtractionEngine
import com.example.timetable.TimetableExtractionResult
import com.example.timetable.TimetableRepository
import com.example.timetable.ValidationIssue
import com.example.timetable.WeekType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

data class TimetableUiState(
    val groupCodeInput: String = "",
    val selectedWeekFilter: WeekType? = null, // retained for optional manual inspection in weekly view
    val isDailyView: Boolean = true, // true = calendar-driven Daily agenda, false = Weekly overview
    val selectedYear: Int = Calendar.getInstance().get(Calendar.YEAR),
    val selectedMonth: Int = Calendar.getInstance().get(Calendar.MONTH),
    val selectedDay: Int = Calendar.getInstance().get(Calendar.DAY_OF_MONTH),
    val draftReminderEnabled: Boolean = true,
    val draftReminderHour: Int = 19,
    val draftReminderMinute: Int = 0,
    val isProcessing: Boolean = false,
    val processingMessage: String = "",
    val processingProgress: Float = 0f,
    val pendingFileName: String? = null,
    val pendingDocxBytes: ByteArray? = null,
    val pendingPreview: TimetableExtractionResult? = null,
    val lastIssues: List<ValidationIssue> = emptyList(),
    val editingEntry: TimetableEntryEntity? = null,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class TimetableViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as EmeApplication
    private val repository = TimetableRepository(app, app.database.timetableDao())

    private val _uiState = MutableStateFlow(TimetableUiState())
    val uiState: StateFlow<TimetableUiState> = _uiState.asStateFlow()

    val activeDocument: StateFlow<TimetableDocumentEntity?> = repository.observeActiveDocument()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val entries: StateFlow<List<TimetableEntryEntity>> = activeDocument
        .flatMapLatest { doc ->
            if (doc != null) repository.observeEntries(doc.id) else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            activeDocument.collect { doc ->
                if (doc != null) {
                    _uiState.update { state ->
                        state.copy(
                            groupCodeInput = state.groupCodeInput.ifBlank { doc.groupCode }
                        )
                    }
                }
            }
        }
    }

    fun updateGroupCodeInput(value: String) {
        _uiState.update { it.copy(groupCodeInput = value, errorMessage = null) }
    }

    fun selectWeekFilter(weekType: WeekType?) {
        _uiState.update { it.copy(selectedWeekFilter = weekType) }
    }

    fun setDailyView(daily: Boolean) {
        _uiState.update { it.copy(isDailyView = daily) }
    }

    fun selectDate(year: Int, monthZeroBased: Int, dayOfMonth: Int) {
        _uiState.update {
            it.copy(selectedYear = year, selectedMonth = monthZeroBased, selectedDay = dayOfMonth)
        }
    }

    fun shiftWeek(deltaWeeks: Int) {
        val state = _uiState.value
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, state.selectedYear)
            set(Calendar.MONTH, state.selectedMonth)
            set(Calendar.DAY_OF_MONTH, state.selectedDay)
            add(Calendar.DAY_OF_MONTH, deltaWeeks * 7)
        }
        _uiState.update {
            it.copy(
                selectedYear = cal.get(Calendar.YEAR),
                selectedMonth = cal.get(Calendar.MONTH),
                selectedDay = cal.get(Calendar.DAY_OF_MONTH)
            )
        }
    }

    fun jumpToToday() {
        val cal = Calendar.getInstance()
        _uiState.update {
            it.copy(
                selectedYear = cal.get(Calendar.YEAR),
                selectedMonth = cal.get(Calendar.MONTH),
                selectedDay = cal.get(Calendar.DAY_OF_MONTH)
            )
        }
    }

    fun updateDraftReminder(enabled: Boolean, hour: Int, minute: Int) {
        _uiState.update {
            it.copy(
                draftReminderEnabled = enabled,
                draftReminderHour = hour.coerceIn(0, 23),
                draftReminderMinute = minute.coerceIn(0, 59)
            )
        }
    }

    fun updateActiveReminder(enabled: Boolean, hour: Int, minute: Int) {
        val doc = activeDocument.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val updated = repository.updateReminderSettings(doc, enabled, hour, minute)
            val timeStr = String.format(Locale.US, "%02d:%02d", updated.reminderHour, updated.reminderMinute)
            _uiState.update {
                it.copy(
                    feedbackMessage = if (updated.reminderEnabled) {
                        "Ertangi jadval har kuni $timeStr da ochiladi"
                    } else {
                        "Ertangi jadval eslatmasi o'chirildi"
                    }
                )
            }
        }
    }

    fun previewNextDayBriefing() {
        val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, 1) }
        val intent = Intent(app, TimetableBriefingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(TimetableBriefingActivity.EXTRA_TARGET_YEAR, tomorrow.get(Calendar.YEAR))
            putExtra(TimetableBriefingActivity.EXTRA_TARGET_MONTH, tomorrow.get(Calendar.MONTH))
            putExtra(TimetableBriefingActivity.EXTRA_TARGET_DAY, tomorrow.get(Calendar.DAY_OF_MONTH))
            putExtra(TimetableBriefingActivity.EXTRA_IS_PREVIEW, true)
        }
        runCatching { app.startActivity(intent) }
    }

    fun onDocxPicked(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    processingMessage = "Fayl o'qilmoqda...",
                    processingProgress = 0.08f,
                    errorMessage = null
                )
            }
            val loaded = runCatching { repository.copyDocxToLocalTemp(uri) }
            if (loaded.isFailure) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        processingProgress = 0f,
                        errorMessage = "Faylni o'qib bo'lmadi: ${loaded.exceptionOrNull()?.message}"
                    )
                }
                return@launch
            }
            val (fileName, bytes) = loaded.getOrThrow()
            val group = _uiState.value.groupCodeInput.trim()
                .ifBlank { activeDocument.value?.groupCode.orEmpty() }

            if (group.isBlank()) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        processingProgress = 0f,
                        pendingFileName = fileName,
                        pendingDocxBytes = bytes,
                        pendingPreview = null,
                        feedbackMessage = "Fayl yuklandi. Endi guruh kodini kiriting (masalan: 4D24)"
                    )
                }
                return@launch
            }

            runExtractionOnPendingBytes(fileName, bytes, group)
        }
    }

    fun extractOrReprocess() {
        val state = _uiState.value
        val group = state.groupCodeInput.trim()
        if (group.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Iltimos, guruh kodini kiriting (masalan: 4D24)") }
            return
        }

        val pendingBytes = state.pendingDocxBytes
        val pendingName = state.pendingFileName
        if (pendingBytes != null && pendingName != null) {
            viewModelScope.launch(Dispatchers.IO) {
                runExtractionOnPendingBytes(pendingName, pendingBytes, group)
            }
            return
        }

        val currentDoc = activeDocument.value
        if (currentDoc == null) {
            _uiState.update { it.copy(errorMessage = "Avval DOCX dars jadvalini yuklang") }
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    processingMessage = "Qayta tahlil qilinmoqda...",
                    processingProgress = 0.12f,
                    errorMessage = null
                )
            }
            val result = repository.reprocessExistingDocument(currentDoc, group) { msg, prog ->
                _uiState.update { it.copy(processingMessage = msg, processingProgress = prog) }
            }
            if (result.success) {
                EmeAnalytics.logTimetableExtracted(success = true)
                val weekNote = result.detectedInitialWeekType?.let { " · ${it.label}" }.orEmpty()
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        processingProgress = 1f,
                        lastIssues = result.issues,
                        groupCodeInput = result.normalizedGroupCode.ifBlank { group.uppercase() },
                        feedbackMessage = "${result.lessons.size} ta dars topildi$weekNote"
                    )
                }
            } else {
                EmeAnalytics.logTimetableExtracted(success = false)
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        processingProgress = 0f,
                        lastIssues = result.issues,
                        errorMessage = result.errorMessage ?: "Guruh topilmadi — eski jadval saqlab qolindi"
                    )
                }
            }
        }
    }

    private suspend fun runExtractionOnPendingBytes(fileName: String, bytes: ByteArray, group: String) {
        _uiState.update {
            it.copy(
                isProcessing = true,
                processingMessage = "DOCX tahlil qilinmoqda...",
                processingProgress = 0.12f,
                pendingFileName = fileName,
                pendingDocxBytes = bytes,
                errorMessage = null
            )
        }
        val result = TimetableExtractionEngine.extractFromBytes(bytes, group) { msg, prog ->
            _uiState.update { it.copy(processingMessage = msg, processingProgress = prog) }
        }
        if (result.success) {
            EmeAnalytics.logTimetableExtracted(success = true)
            val prev = activeDocument.value
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    processingProgress = 1f,
                    pendingPreview = result,
                    lastIssues = result.issues,
                    groupCodeInput = result.normalizedGroupCode.ifBlank { group.uppercase() },
                    draftReminderEnabled = prev?.reminderEnabled ?: true,
                    draftReminderHour = prev?.reminderHour ?: 19,
                    draftReminderMinute = prev?.reminderMinute ?: 0,
                    errorMessage = null
                )
            }
        } else {
            EmeAnalytics.logTimetableExtracted(success = false)
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    processingProgress = 0f,
                    pendingPreview = null,
                    lastIssues = result.issues,
                    errorMessage = result.errorMessage ?: "Jadvalni o'qib bo'lmadi — eski jadval saqlab qolindi"
                )
            }
        }
    }

    fun confirmAndSavePreview() {
        val state = _uiState.value
        val preview = state.pendingPreview ?: return
        val bytes = state.pendingDocxBytes ?: return
        val fileName = state.pendingFileName ?: "jadval.docx"

        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                repository.saveAndActivateExtraction(
                    fileName = fileName,
                    docxBytes = bytes,
                    result = preview,
                    reminderEnabled = state.draftReminderEnabled,
                    reminderHour = state.draftReminderHour,
                    reminderMinute = state.draftReminderMinute
                )
            }.onSuccess { savedDoc ->
                val reminderNote = if (savedDoc.reminderEnabled) {
                    val t = String.format(Locale.US, "%02d:%02d", savedDoc.reminderHour, savedDoc.reminderMinute)
                    " · $t eslatma yoqildi"
                } else ""
                _uiState.update {
                    it.copy(
                        pendingFileName = null,
                        pendingDocxBytes = null,
                        pendingPreview = null,
                        lastIssues = preview.issues,
                        groupCodeInput = savedDoc.groupCode,
                        feedbackMessage = "${savedDoc.parsedInitialWeekType.label}$reminderNote"
                    )
                }
            }.onFailure { e ->
                _uiState.update {
                    it.copy(errorMessage = "Saqlashda xatolik: ${e.message}")
                }
            }
        }
    }

    fun cancelPendingUpload() {
        _uiState.update {
            it.copy(
                pendingFileName = null,
                pendingDocxBytes = null,
                pendingPreview = null,
                errorMessage = null
            )
        }
    }

    fun openEntryVerification(entry: TimetableEntryEntity) {
        _uiState.update { it.copy(editingEntry = entry) }
    }

    fun dismissEntryVerification() {
        _uiState.update { it.copy(editingEntry = null) }
    }

    fun saveEntryCorrection(entry: TimetableEntryEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveUserCorrection(entry)
            _uiState.update {
                it.copy(
                    editingEntry = null,
                    feedbackMessage = "Dars ma'lumotlari tasdiqlandi"
                )
            }
        }
    }

    fun deleteActiveTimetable() {
        val doc = activeDocument.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteActiveDocument(doc)
            EmeAnalytics.logTimetableDeleted()
            _uiState.update {
                it.copy(
                    pendingFileName = null,
                    pendingDocxBytes = null,
                    pendingPreview = null,
                    lastIssues = emptyList(),
                    feedbackMessage = "Yuklangan jadval o'chirildi"
                )
            }
        }
    }

    fun consumeFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
