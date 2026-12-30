package com.example.ui.viewmodel

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.EmeApplication
import com.example.analytics.EmeAnalytics
import com.example.data.LectureEntity
import com.example.data.LectureStatus
import com.example.lecture.ActiveRecordingState
import com.example.lecture.LectureAudioPlayer
import com.example.lecture.LecturePlaybackState
import com.example.lecture.LectureRecordingPolicy
import com.example.lecture.LectureRecordingService
import com.example.lecture.LectureStorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LecturePermissionState(
    val microphoneGranted: Boolean = false,
    val storageGranted: Boolean = true
) {
    val allReady: Boolean
        get() = microphoneGranted && storageGranted
}

data class LectureUiState(
    val isAddEditOpen: Boolean = false,
    val editingLecture: LectureEntity? = null,
    val permissions: LecturePermissionState = LecturePermissionState(),
    val feedbackMessage: String? = null
)

class LectureViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as EmeApplication
    private val lectureDao = app.database.lectureDao()
    private val lectureScheduler = app.lectureScheduler
    private val audioPlayer = LectureAudioPlayer(application)

    private val _uiState = MutableStateFlow(LectureUiState())
    val uiState: StateFlow<LectureUiState> = _uiState.asStateFlow()

    val lectures: StateFlow<List<LectureEntity>> = lectureDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeRecording: StateFlow<ActiveRecordingState> = LectureRecordingService.recordingState
    val playbackState: StateFlow<LecturePlaybackState> = audioPlayer.state

    init {
        refreshPermissions()
    }

    fun refreshPermissions() {
        val mic = ContextCompat.checkSelfPermission(
            app,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val storage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Android 10+ saves cleanly into Recordings/E.me/<Folder>/ via Scoped MediaStore
            true
        } else {
            ContextCompat.checkSelfPermission(
                app,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }

        _uiState.update {
            it.copy(permissions = LecturePermissionState(microphoneGranted = mic, storageGranted = storage))
        }
    }

    fun openAddLecture() {
        _uiState.update { it.copy(isAddEditOpen = true, editingLecture = null) }
    }

    fun openEditLecture(lecture: LectureEntity) {
        if (lecture.lectureStatus == LectureStatus.COMPLETED) return
        _uiState.update { it.copy(isAddEditOpen = true, editingLecture = lecture) }
    }

    fun closeAddEdit() {
        _uiState.update { it.copy(isAddEditOpen = false, editingLecture = null) }
    }

    fun saveLecture(
        existingId: Long,
        title: String,
        note: String,
        startTimeMillis: Long,
        endTimeMillis: Long
    ) {
        if (endTimeMillis <= startTimeMillis) {
            _uiState.update { it.copy(feedbackMessage = "Tugash vaqti boshlanishdan keyin bo'lishi kerak") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val cleanTitle = title.trim().ifBlank { "Ma'ruza" }
            val folderName = LectureStorageHelper.buildSafeFolderName(cleanTitle, startTimeMillis)
            val entity = LectureEntity(
                id = existingId,
                title = cleanTitle,
                note = note.trim(),
                startTimeMillis = startTimeMillis,
                endTimeMillis = endTimeMillis,
                status = LectureStatus.SCHEDULED.name,
                folderName = folderName,
                filePathDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    "Recordings/E.me/$folderName"
                } else {
                    "Music/E.me/$folderName"
                }
            )
            val savedId = lectureDao.insert(entity)
            val saved = entity.copy(id = if (existingId > 0L) existingId else savedId)
            lectureScheduler.scheduleLecture(saved)
            EmeAnalytics.logLectureScheduled(isEdit = existingId > 0L)

            _uiState.update {
                it.copy(
                    isAddEditOpen = false,
                    editingLecture = null,
                    feedbackMessage = "Ma'ruza jadvalga qo'shildi (ovozsiz)"
                )
            }
        }
    }

    fun startInstantRecording(title: String = "Ma'ruza", note: String = "") {
        refreshPermissions()
        if (!_uiState.value.permissions.microphoneGranted) {
            _uiState.update { it.copy(feedbackMessage = "Avval mikrofon ruxsatini bering") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val cleanTitle = title.trim().ifBlank { "Ma'ruza" }
            val folderName = LectureStorageHelper.buildSafeFolderName(cleanTitle, now)
            val entity = LectureEntity(
                title = cleanTitle,
                note = note.trim(),
                startTimeMillis = now,
                endTimeMillis = now + LectureRecordingPolicy.MAX_RECORDING_DURATION_MS,
                status = LectureStatus.RECORDING.name,
                folderName = folderName,
                filePathDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    "Recordings/E.me/$folderName"
                } else {
                    "Music/E.me/$folderName"
                }
            )
            val id = lectureDao.insert(entity)
            runCatching {
                LectureRecordingService.start(
                    context = app,
                    lectureId = id,
                    title = cleanTitle,
                    note = note.trim(),
                    endMillis = 0L // internal 2-hour limit applied invisibly in service
                )
                EmeAnalytics.logLectureRecordingStarted(mode = "manual")
            }
        }
    }

    fun stopActiveRecording() {
        val activeId = activeRecording.value.lectureId
        runCatching {
            LectureRecordingService.stop(app, activeId)
        }
        EmeAnalytics.logLectureRecordingStopped()
        _uiState.update { it.copy(feedbackMessage = "Yozuv saqlanmoqda") }
    }

    fun togglePlayback(lecture: LectureEntity) {
        audioPlayer.togglePlay(lecture.id, lecture.audioUriString)
    }

    fun seekPlayback(lectureId: Long, fraction: Float) {
        audioPlayer.seekTo(lectureId, fraction)
    }

    fun stopPlayback() {
        audioPlayer.stop()
    }

    fun deleteLecture(lecture: LectureEntity) {
        if (playbackState.value.playingLectureId == lecture.id) {
            audioPlayer.stop()
        }
        viewModelScope.launch(Dispatchers.IO) {
            lectureScheduler.cancelLecture(lecture.id)
            if (lecture.audioUriString.isNotBlank()) {
                LectureStorageHelper.deleteLectureAudio(app, lecture.audioUriString)
            }
            lectureDao.delete(lecture)
            EmeAnalytics.logLectureDeleted()
            _uiState.update {
                it.copy(
                    isAddEditOpen = false,
                    editingLecture = null,
                    feedbackMessage = "Ma'ruza o'chirildi"
                )
            }
        }
    }

    fun consumeFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    override fun onCleared() {
        audioPlayer.release()
        super.onCleared()
    }
}
