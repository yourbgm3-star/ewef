package com.example.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val reason = mapActionToReason(intent.action) ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                ReminderRecoveryManager.reconcileAll(context, reason)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun mapActionToReason(action: String?): String? = when (action) {
        Intent.ACTION_BOOT_COMPLETED -> "BOOT_COMPLETED"
        Intent.ACTION_LOCKED_BOOT_COMPLETED -> "LOCKED_BOOT_COMPLETED"
        Intent.ACTION_MY_PACKAGE_REPLACED -> "MY_PACKAGE_REPLACED"
        "android.intent.action.QUICKBOOT_POWERON" -> "QUICKBOOT_POWERON"
        Intent.ACTION_TIME_CHANGED -> "TIME_SET"
        Intent.ACTION_TIMEZONE_CHANGED -> "TIMEZONE_CHANGED"
        Intent.ACTION_DATE_CHANGED -> "DATE_CHANGED"
        AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> "EXACT_ALARM_PERMISSION_CHANGED"
        else -> null
    }
}
