package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "focus_sessions")
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val taskId: Long? = null,
    val taskTitle: String,
    val taskType: String = "Erkin",
    val plannedMinutes: Int,
    val actualSeconds: Int,
    val presetLabel: String,
    val startedAtMillis: Long,
    val completedAtMillis: Long,
    val wasCompleted: Boolean = true
)
