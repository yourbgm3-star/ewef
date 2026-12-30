package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class LectureStatus(val label: String) {
    SCHEDULED("Rejalashtirilgan"),
    RECORDING("Yozilmoqda"),
    COMPLETED("Saqlangan"),
    CANCELLED("Bekor qilingan"),
    FAILED("Xatolik");

    companion object {
        fun fromName(name: String?): LectureStatus =
            entries.firstOrNull { it.name == name } ?: SCHEDULED
    }
}

@Entity(tableName = "lectures")
data class LectureEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val note: String = "",
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val status: String = LectureStatus.SCHEDULED.name,
    val folderName: String = "",
    val audioUriString: String = "",
    val filePathDisplay: String = "",
    val durationSeconds: Int = 0,
    val fileSizeBytes: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val lectureStatus: LectureStatus
        get() = LectureStatus.fromName(status)

    val plannedDurationSeconds: Int
        get() = ((endTimeMillis - startTimeMillis) / 1000L).toInt().coerceAtLeast(0)
}
