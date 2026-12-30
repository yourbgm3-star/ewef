package com.example.data

import com.example.alarm.AlarmScheduleResult
import com.example.alarm.AlarmScheduler
import kotlinx.coroutines.flow.Flow
import java.util.TimeZone

class ReminderRepository(
    private val dao: ReminderDao,
    private val alarmScheduler: AlarmScheduler,
    private val settingsStore: SettingsStore? = null
) {
    val allReminders: Flow<List<ReminderEntity>> = dao.observeAll()

    suspend fun getById(id: Long): ReminderEntity? = dao.getById(id)

    suspend fun getAllOnce(): List<ReminderEntity> = dao.getAllOnce()

    suspend fun save(reminder: ReminderEntity): Pair<Long, AlarmScheduleResult> {
        val now = System.currentTimeMillis()
        val withTz = reminder.copy(
            timeZoneId = reminder.timeZoneId.ifBlank { TimeZone.getDefault().id }
        )
        if (withTz.id > 0L) {
            alarmScheduler.cancelReminder(withTz.id)
        }

        val id = if (withTz.id == 0L) {
            dao.insert(withTz)
        } else {
            dao.update(withTz)
            withTz.id
        }
        val saved = withTz.copy(id = id)
        val result = alarmScheduler.scheduleReminder(saved, now)
        persistSchedulingResult(id, result, now)
        return id to result
    }

    suspend fun delete(reminder: ReminderEntity) {
        alarmScheduler.cancelReminder(reminder.id)
        dao.delete(reminder)
    }

    suspend fun setCompleted(id: Long, completed: Boolean): AlarmScheduleResult? {
        val now = System.currentTimeMillis()
        dao.setCompleted(id, completed)
        return if (completed) {
            alarmScheduler.cancelReminder(id)
            dao.updateSchedulingState(
                id = id,
                status = SchedulingStatus.COMPLETED.id,
                scheduledAtMillis = now,
                errorMessage = ""
            )
            AlarmScheduleResult.Skipped(SchedulingStatus.COMPLETED, "Bajarilgan")
        } else {
            val entity = dao.getById(id) ?: return null
            val result = alarmScheduler.scheduleReminder(entity, now)
            persistSchedulingResult(id, result, now)
            result
        }
    }

    suspend fun setEnabled(id: Long, enabled: Boolean): AlarmScheduleResult? {
        val now = System.currentTimeMillis()
        dao.setEnabled(id, enabled)
        return if (!enabled) {
            alarmScheduler.cancelReminder(id)
            dao.updateSchedulingState(
                id = id,
                status = SchedulingStatus.DISABLED.id,
                scheduledAtMillis = now,
                errorMessage = ""
            )
            AlarmScheduleResult.Skipped(SchedulingStatus.DISABLED, "O'chirilgan")
        } else {
            val entity = dao.getById(id) ?: return null
            val result = alarmScheduler.scheduleReminder(entity, now)
            persistSchedulingResult(id, result, now)
            result
        }
    }

    suspend fun dismissMissed(id: Long) {
        dao.dismissMissed(id)
    }

    suspend fun reschedule(id: Long, newTimeMillis: Long): AlarmScheduleResult? {
        val now = System.currentTimeMillis()
        dao.reschedule(id, newTimeMillis)
        val entity = dao.getById(id) ?: return null
        val result = alarmScheduler.scheduleReminder(entity, now)
        persistSchedulingResult(id, result, now)
        return result
    }

    suspend fun persistSchedulingResult(
        id: Long,
        result: AlarmScheduleResult,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val error = result.errorMessage
        dao.updateSchedulingState(
            id = id,
            status = result.status.id,
            scheduledAtMillis = nowMillis,
            errorMessage = error
        )
        if (result is AlarmScheduleResult.FailedError || result is AlarmScheduleResult.FailedPermission) {
            settingsStore?.saveLastSchedulingError(error)
        } else if (result is AlarmScheduleResult.Scheduled &&
            (result.status == SchedulingStatus.SCHEDULED_ALARM_CLOCK ||
                result.status == SchedulingStatus.SCHEDULED_EXACT)
        ) {
            settingsStore?.saveLastSchedulingError("")
        }
    }
}
