package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TimetableDao {

    @Query("SELECT * FROM timetable_documents WHERE isActive = 1 ORDER BY processedAtMillis DESC LIMIT 1")
    fun observeActiveDocument(): Flow<TimetableDocumentEntity?>

    @Query("SELECT * FROM timetable_documents WHERE isActive = 1 ORDER BY processedAtMillis DESC LIMIT 1")
    suspend fun getActiveDocumentOnce(): TimetableDocumentEntity?

    @Query(
        """
        SELECT * FROM timetable_entries 
        WHERE documentId = :documentId 
        ORDER BY weekdayIso ASC, periodNumber ASC, id ASC
        """
    )
    fun observeEntriesForDocument(documentId: Long): Flow<List<TimetableEntryEntity>>

    @Query(
        """
        SELECT * FROM timetable_entries 
        WHERE documentId = :documentId 
        ORDER BY weekdayIso ASC, periodNumber ASC, id ASC
        """
    )
    suspend fun getEntriesForDocumentOnce(documentId: Long): List<TimetableEntryEntity>

    @Query("UPDATE timetable_documents SET isActive = 0")
    suspend fun deactivateAllDocuments()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocument(doc: TimetableDocumentEntity): Long

    @Update
    suspend fun updateDocument(doc: TimetableDocumentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntries(entries: List<TimetableEntryEntity>)

    @Update
    suspend fun updateEntry(entry: TimetableEntryEntity)

    @Delete
    suspend fun deleteDocument(doc: TimetableDocumentEntity)

    @Query("DELETE FROM timetable_entries WHERE documentId = :documentId")
    suspend fun deleteEntriesForDocument(documentId: Long)

    @Transaction
    suspend fun replaceActiveTimetable(
        newDoc: TimetableDocumentEntity,
        newEntries: List<TimetableEntryEntity>
    ): Long {
        deactivateAllDocuments()
        val newDocId = insertDocument(newDoc.copy(isActive = true))
        insertEntries(newEntries.map { it.copy(id = 0L, documentId = newDocId) })
        return newDocId
    }

    @Transaction
    suspend fun updateDocumentEntriesForGroup(
        document: TimetableDocumentEntity,
        newEntries: List<TimetableEntryEntity>
    ) {
        insertDocument(document)
        deleteEntriesForDocument(document.id)
        insertEntries(newEntries.map { it.copy(id = 0L, documentId = document.id) })
    }
}
