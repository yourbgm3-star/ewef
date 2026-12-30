package com.example.timetable

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.TimetableDao
import com.example.data.TimetableDocumentEntity
import com.example.data.TimetableEntryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Local offline repository storing copied DOCX files inside app filesDir/timetable/,
 * managing safe atomic replacement (never destroys old valid timetable on invalid upload!),
 * and persisting verified entries + user corrections inside Room.
 */
class TimetableRepository(
    private val context: Context,
    private val dao: TimetableDao
) {

    fun observeActiveDocument(): Flow<TimetableDocumentEntity?> = dao.observeActiveDocument()

    fun observeEntries(documentId: Long): Flow<List<TimetableEntryEntity>> =
        dao.observeEntriesForDocument(documentId)

    fun resolveDisplayName(uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "jadval.docx"
    }

    suspend fun copyDocxToLocalTemp(uri: Uri): Pair<String, ByteArray> = withContext(Dispatchers.IO) {
        val fileName = resolveDisplayName(uri)
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw DocxParseException("Tanlangan faylni ochib bo'lmadi")
        fileName to bytes
    }

    suspend fun saveAndActivateExtraction(
        fileName: String,
        docxBytes: ByteArray,
        result: TimetableExtractionResult,
        reminderEnabled: Boolean = false,
        reminderHour: Int = 19,
        reminderMinute: Int = 0
    ): TimetableDocumentEntity = withContext(Dispatchers.IO) {
        val previous = dao.getActiveDocumentOnce()

        val dir = File(context.filesDir, "timetable")
        if (!dir.exists()) dir.mkdirs()
        val localFile = File(dir, "timetable_${System.currentTimeMillis()}.docx")
        localFile.writeBytes(docxBytes)

        val anchorMonday = WeekCycleEngine.mondayEpochDayFromMillis(result.processedAtMillis)
        val anchorWeek = when (result.detectedInitialWeekType) {
            WeekType.MAXRAJ -> WeekType.MAXRAJ
            WeekType.SURAT -> WeekType.SURAT
            else -> previous?.parsedInitialWeekType ?: WeekType.SURAT
        }

        val newDoc = TimetableDocumentEntity(
            fileName = fileName,
            localFilePath = localFile.absolutePath,
            sha256Fingerprint = result.sha256Fingerprint,
            groupCode = result.normalizedGroupCode.ifBlank { result.groupCode.trim().uppercase() },
            tablesAnalyzed = result.tablesAnalyzed,
            totalLessons = result.lessons.size,
            ambiguousCount = result.ambiguousCount,
            processedAtMillis = result.processedAtMillis,
            isActive = true,
            initialWeekType = anchorWeek.id,
            anchorMondayEpochDay = anchorMonday,
            reminderEnabled = reminderEnabled,
            reminderHour = reminderHour.coerceIn(0, 23),
            reminderMinute = reminderMinute.coerceIn(0, 59)
        )

        val entities = result.lessons.map { l ->
            TimetableEntryEntity(
                documentId = 0L,
                weekdayIso = l.weekdayIso,
                weekdayLabel = l.weekdayLabel,
                periodNumber = l.periodNumber,
                periodLabel = l.periodLabel,
                startTime = l.startTime,
                endTime = l.endTime,
                subject = l.subject,
                classroom = l.classroom,
                teacher = l.teacher,
                lessonType = l.lessonType,
                weekType = l.weekType.id,
                confidence = l.confidence.id,
                isAmbiguous = l.isAmbiguous,
                ambiguityReason = l.ambiguityReason,
                isSpecialEvent = l.isSpecialEvent,
                isUserVerified = false,
                sourceGroupMatch = l.sourceGroupMatch,
                rawCellText = l.rawCellText
            )
        }

        val savedId = dao.replaceActiveTimetable(newDoc, entities)

        if (reminderEnabled) {
            TimetableReminderScheduler.scheduleDaily(context, newDoc.reminderHour, newDoc.reminderMinute)
        } else {
            TimetableReminderScheduler.cancel(context)
        }

        // Safely clean up the previous local DOCX file ONLY AFTER the new timetable is persisted!
        if (previous != null && previous.localFilePath != localFile.absolutePath) {
            runCatching { File(previous.localFilePath).delete() }
        }
        newDoc.copy(id = savedId)
    }

    suspend fun reprocessExistingDocument(
        doc: TimetableDocumentEntity,
        newGroupCode: String,
        onProgress: ((String, Float) -> Unit)? = null
    ): TimetableExtractionResult = withContext(Dispatchers.IO) {
        val file = File(doc.localFilePath)
        if (!file.exists()) {
            return@withContext TimetableExtractionResult(
                success = false,
                groupCode = newGroupCode,
                normalizedGroupCode = GroupAndFieldExtractor.normalizeGroupCode(newGroupCode),
                groupFound = false,
                groupMatches = emptyList(),
                tablesAnalyzed = 0,
                weekdaysProcessed = emptyList(),
                lessons = emptyList(),
                issues = listOf(
                    ValidationIssue("FILE_MISSING", IssueSeverity.ERROR, "Saqlangan DOCX fayli topilmadi")
                ),
                sha256Fingerprint = doc.sha256Fingerprint,
                errorMessage = "Saqlangan DOCX fayli topilmadi — iltimos qaytadan yuklang"
            )
        }
        val bytes = file.readBytes()
        val result = TimetableExtractionEngine.extractFromBytes(bytes, newGroupCode, onProgress)
        if (result.success) {
            val anchorWeek = when (result.detectedInitialWeekType) {
                WeekType.MAXRAJ -> WeekType.MAXRAJ
                WeekType.SURAT -> WeekType.SURAT
                else -> doc.parsedInitialWeekType
            }
            val updatedDoc = doc.copy(
                groupCode = result.normalizedGroupCode.ifBlank { newGroupCode.trim().uppercase() },
                tablesAnalyzed = result.tablesAnalyzed,
                totalLessons = result.lessons.size,
                ambiguousCount = result.ambiguousCount,
                processedAtMillis = result.processedAtMillis,
                initialWeekType = anchorWeek.id
            )
            val entities = result.lessons.map { l ->
                TimetableEntryEntity(
                    documentId = doc.id,
                    weekdayIso = l.weekdayIso,
                    weekdayLabel = l.weekdayLabel,
                    periodNumber = l.periodNumber,
                    periodLabel = l.periodLabel,
                    startTime = l.startTime,
                    endTime = l.endTime,
                    subject = l.subject,
                    classroom = l.classroom,
                    teacher = l.teacher,
                    lessonType = l.lessonType,
                    weekType = l.weekType.id,
                    confidence = l.confidence.id,
                    isAmbiguous = l.isAmbiguous,
                    ambiguityReason = l.ambiguityReason,
                    isSpecialEvent = l.isSpecialEvent,
                    isUserVerified = false,
                    sourceGroupMatch = l.sourceGroupMatch,
                    rawCellText = l.rawCellText
                )
            }
            dao.updateDocumentEntriesForGroup(updatedDoc, entities)
        }
        result
    }

    suspend fun updateReminderSettings(
        doc: TimetableDocumentEntity,
        enabled: Boolean,
        hour: Int,
        minute: Int
    ): TimetableDocumentEntity = withContext(Dispatchers.IO) {
        val updated = doc.copy(
            reminderEnabled = enabled,
            reminderHour = hour.coerceIn(0, 23),
            reminderMinute = minute.coerceIn(0, 59)
        )
        dao.updateDocument(updated)
        if (enabled) {
            TimetableReminderScheduler.scheduleDaily(context, updated.reminderHour, updated.reminderMinute)
        } else {
            TimetableReminderScheduler.cancel(context)
        }
        updated
    }

    suspend fun saveUserCorrection(entry: TimetableEntryEntity) = withContext(Dispatchers.IO) {
        dao.updateEntry(
            entry.copy(
                isAmbiguous = false,
                isUserVerified = true,
                confidence = ExtractionConfidence.HIGH.id,
                ambiguityReason = ""
            )
        )
    }

    suspend fun deleteActiveDocument(doc: TimetableDocumentEntity) = withContext(Dispatchers.IO) {
        TimetableReminderScheduler.cancel(context)
        dao.deleteDocument(doc)
        runCatching { File(doc.localFilePath).delete() }
    }
}
