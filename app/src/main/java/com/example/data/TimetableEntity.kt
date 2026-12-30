package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.timetable.ExtractionConfidence
import com.example.timetable.WeekType

@Entity(tableName = "timetable_documents")
data class TimetableDocumentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val fileName: String,
    val localFilePath: String,
    val sha256Fingerprint: String,
    val groupCode: String,
    val tablesAnalyzed: Int,
    val totalLessons: Int,
    val ambiguousCount: Int,
    val processedAtMillis: Long,
    val isActive: Boolean = true,
    val initialWeekType: String = WeekType.SURAT.id,
    val anchorMondayEpochDay: Long = 0L,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 19,
    val reminderMinute: Int = 0
) {
    val parsedInitialWeekType: WeekType
        get() = if (initialWeekType == WeekType.MAXRAJ.id) WeekType.MAXRAJ else WeekType.SURAT
}

@Entity(
    tableName = "timetable_entries",
    foreignKeys = [
        ForeignKey(
            entity = TimetableDocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("documentId"), Index("weekdayIso")]
)
data class TimetableEntryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val documentId: Long,
    val weekdayIso: Int,
    val weekdayLabel: String,
    val periodNumber: Int,
    val periodLabel: String,
    val startTime: String,
    val endTime: String,
    val subject: String,
    val classroom: String,
    val teacher: String,
    val lessonType: String,
    val weekType: String,
    val confidence: String,
    val isAmbiguous: Boolean,
    val ambiguityReason: String,
    val isSpecialEvent: Boolean,
    val isUserVerified: Boolean = false,
    val sourceGroupMatch: String = "",
    val rawCellText: String = ""
) {
    val parsedWeekType: WeekType
        get() = WeekType.fromId(weekType)

    val parsedConfidence: ExtractionConfidence
        get() = ExtractionConfidence.fromId(confidence)

    val formattedTimeRange: String
        get() = when {
            startTime.isNotBlank() && endTime.isNotBlank() -> "$startTime – $endTime"
            startTime.isNotBlank() -> startTime
            else -> ""
        }
}
