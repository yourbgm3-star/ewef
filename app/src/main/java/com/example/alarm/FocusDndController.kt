package com.example.alarm

import android.app.NotificationManager
import android.content.Context
import android.os.Build

/**
 * Manages Android Do Not Disturb (Interruption Filter) during active Focus sessions.
 * Preserves the user's previous filter and restores it cleanly when Focus pauses or ends.
 */
class FocusDndController(private val context: Context) {

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private var savedInterruptionFilter: Int? = null
    private var appliedByFocus: Boolean = false

    fun hasPolicyAccess(): Boolean {
        return notificationManager.isNotificationPolicyAccessGranted
    }

    fun activatePriorityOnly(): Boolean {
        if (!hasPolicyAccess()) return false
        return runCatching {
            if (!appliedByFocus) {
                savedInterruptionFilter = notificationManager.currentInterruptionFilter
            }
            if (notificationManager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_PRIORITY) {
                notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            }
            appliedByFocus = true
            true
        }.getOrDefault(false)
    }

    fun restorePreviousFilter() {
        if (!appliedByFocus) return
        if (!hasPolicyAccess()) {
            appliedByFocus = false
            savedInterruptionFilter = null
            return
        }
        runCatching {
            val target = savedInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
            notificationManager.setInterruptionFilter(target)
        }
        appliedByFocus = false
        savedInterruptionFilter = null
    }
}
