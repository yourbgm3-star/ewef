package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.TimeZone

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val note: String = "",
    val triggerTimeMillis: Long,
    val type: String = ReminderType.LESSON.name,
    val priority: String = ReminderPriority.NORMAL.name,
    val repeatMode: String = RepeatMode.ONCE.name,
    val weeklyDaysCsv: String = "",
    val preRemindDaysCsv: String = "",
    val isCompleted: Boolean = false,
    val isMissedDismissed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val isEnabled: Boolean = true,
    val timeZoneId: String = TimeZone.getDefault().id,
    val schedulingStatus: String = SchedulingStatus.PENDING.id,
    val lastScheduledAtMillis: Long = 0L,
    val lastDeliveredAtMillis: Long = 0L,
    val lastDeliveredForTriggerMillis: Long = 0L,
    val lastDeliveryStatus: String = "",
    val lastErrorMessage: String = ""
) {
    val reminderType: ReminderType
        get() = runCatching { ReminderType.valueOf(type) }.getOrDefault(ReminderType.LESSON)

    val reminderPriority: ReminderPriority
        get() = runCatching { ReminderPriority.valueOf(priority) }.getOrDefault(ReminderPriority.NORMAL)

    val repeat: RepeatMode
        get() = runCatching { RepeatMode.valueOf(repeatMode) }.getOrDefault(RepeatMode.ONCE)

    val parsedSchedulingStatus: SchedulingStatus
        get() = SchedulingStatus.fromId(schedulingStatus)

    /** 1 = Monday .. 7 = Sunday */
    val weeklyDays: Set<Int>
        get() = weeklyDaysCsv.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..7 }
            .toSet()

    /** e.g., setOf(7, 3, 1) */
    val preRemindDays: Set<Int>
        get() = preRemindDaysCsv.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in listOf(1, 3, 7) }
            .toSet()

    fun isOverdue(nowMillis: Long): Boolean =
        !isCompleted && isEnabled && triggerTimeMillis < nowMillis
}
