package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY triggerTimeMillis ASC")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders ORDER BY triggerTimeMillis ASC")
    suspend fun getAllOnce(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(reminder: ReminderEntity): Long

    @Update
    suspend fun update(reminder: ReminderEntity)

    @Delete
    suspend fun delete(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE reminders SET isCompleted = :completed, isMissedDismissed = 1 WHERE id = :id")
    suspend fun setCompleted(id: Long, completed: Boolean)

    @Query("UPDATE reminders SET isMissedDismissed = 1 WHERE id = :id")
    suspend fun dismissMissed(id: Long)

    @Query("UPDATE reminders SET triggerTimeMillis = :newTimeMillis, isCompleted = 0, isMissedDismissed = 0, isEnabled = 1, lastErrorMessage = '' WHERE id = :id")
    suspend fun reschedule(id: Long, newTimeMillis: Long)

    @Query(
        """
        UPDATE reminders 
        SET schedulingStatus = :status, 
            lastScheduledAtMillis = :scheduledAtMillis, 
            lastErrorMessage = :errorMessage 
        WHERE id = :id
        """
    )
    suspend fun updateSchedulingState(
        id: Long,
        status: String,
        scheduledAtMillis: Long,
        errorMessage: String
    )

    @Query(
        """
        UPDATE reminders 
        SET lastDeliveredAtMillis = :deliveredAtMillis, 
            lastDeliveredForTriggerMillis = :forTriggerMillis, 
            lastDeliveryStatus = :status 
        WHERE id = :id
        """
    )
    suspend fun updateDeliveryState(
        id: Long,
        deliveredAtMillis: Long,
        forTriggerMillis: Long,
        status: String
    )

    @Query("UPDATE reminders SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)
}
