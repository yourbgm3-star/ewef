package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LectureDao {

    @Query("SELECT * FROM lectures ORDER BY startTimeMillis DESC")
    fun observeAll(): Flow<List<LectureEntity>>

    @Query("SELECT * FROM lectures WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): LectureEntity?

    @Query("SELECT * FROM lectures WHERE status = 'SCHEDULED'")
    suspend fun getScheduled(): List<LectureEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(lecture: LectureEntity): Long

    @Update
    suspend fun update(lecture: LectureEntity)

    @Query("UPDATE lectures SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String)

    @Query(
        """
        UPDATE lectures
        SET status = :status,
            folderName = :folderName,
            audioUriString = :audioUriString,
            filePathDisplay = :filePathDisplay,
            durationSeconds = :durationSeconds,
            fileSizeBytes = :fileSizeBytes
        WHERE id = :id
        """
    )
    suspend fun markRecorded(
        id: Long,
        status: String,
        folderName: String,
        audioUriString: String,
        filePathDisplay: String,
        durationSeconds: Int,
        fileSizeBytes: Long
    )

    @Delete
    suspend fun delete(lecture: LectureEntity)
}
