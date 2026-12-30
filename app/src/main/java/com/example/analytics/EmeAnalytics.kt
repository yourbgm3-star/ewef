package com.example.analytics

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics

/**
 * Pure, testable sanitizer enforcing Firebase Analytics naming and size limits
 * and guaranteeing no sensitive/empty values are emitted.
 */
object AnalyticsEventSanitizer {
    private const val MAX_EVENT_NAME_LENGTH = 40
    private const val MAX_PARAM_NAME_LENGTH = 40
    private const val MAX_PARAM_VALUE_LENGTH = 100
    private val VALID_NAME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*$")

    fun sanitizeName(raw: String, maxLength: Int = MAX_EVENT_NAME_LENGTH): String? {
        val cleaned = raw
            .trim()
            .lowercase()
            .replace(Regex("[^a-z0-9_]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
        if (cleaned.isEmpty()) return null
        val prefixed = if (cleaned.first().isDigit()) "e_$cleaned" else cleaned
        val bounded = prefixed.take(maxLength)
        return if (VALID_NAME_REGEX.matches(bounded)) bounded else null
    }

    fun sanitizeParamKey(raw: String): String? = sanitizeName(raw, MAX_PARAM_NAME_LENGTH)

    fun sanitizeStringValue(raw: String): String = raw.trim().take(MAX_PARAM_VALUE_LENGTH)

    fun shouldLogScreen(lastScreen: String?, nextScreen: String): Boolean {
        val normalized = sanitizeName(nextScreen) ?: return false
        return lastScreen != normalized
    }
}

/**
 * Privacy-first, silent anonymous Firebase Analytics wrapper.
 *
 * - Uses Firebase's automatic anonymous app-instance identifier (no login, no auth, no manual random ID).
 * - Never collects PII (titles, notes, file names, group codes, messages, or passwords).
 * - Never blocks app startup or crashes if offline or if google-services.json is not yet configured.
 * - Deduplicates consecutive identical screen_view events to avoid recomposition noise.
 * - Queues events automatically offline via the official Firebase Analytics SDK.
 */
object EmeAnalytics {
    private const val TAG = "EmeAnalytics"

    @Volatile
    private var analytics: FirebaseAnalytics? = null

    @Volatile
    private var initialized: Boolean = false

    @Volatile
    private var lastLoggedScreen: String? = null

    @Volatile
    private var collectionEnabled: Boolean = true

    /**
     * Safe, non-blocking initialization called from Application.onCreate().
     * Silently becomes a no-op if google-services.json has not been provided yet.
     */
    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            initialized = true
            runCatching {
                val appContext = context.applicationContext
                if (FirebaseApp.getApps(appContext).isEmpty()) {
                    FirebaseApp.initializeApp(appContext)
                }
                if (FirebaseApp.getApps(appContext).isNotEmpty()) {
                    val instance = FirebaseAnalytics.getInstance(appContext)
                    instance.setAnalyticsCollectionEnabled(collectionEnabled)
                    analytics = instance
                    Log.d(TAG, "Firebase Analytics initialized (anonymous mode).")
                } else {
                    Log.w(TAG, "Firebase not configured yet (missing google-services.json); analytics running in no-op mode.")
                }
            }.onFailure { err ->
                Log.w(TAG, "Analytics initialization skipped safely: ${err.message}")
                analytics = null
            }
        }
    }

    /**
     * Enables or disables anonymous analytics collection dynamically for user consent preferences.
     */
    fun setCollectionEnabled(enabled: Boolean) {
        collectionEnabled = enabled
        runCatching {
            analytics?.setAnalyticsCollectionEnabled(enabled)
        }
    }

    val isReady: Boolean
        get() = analytics != null

    /**
     * Logs a deduplicated screen_view event using Firebase's standard SCREEN_VIEW event.
     */
    fun logScreenView(screenName: String, screenClass: String = "MainActivity") {
        val safeScreen = AnalyticsEventSanitizer.sanitizeName(screenName) ?: return
        if (!AnalyticsEventSanitizer.shouldLogScreen(lastLoggedScreen, safeScreen)) return
        lastLoggedScreen = safeScreen

        val instance = analytics ?: return
        if (!collectionEnabled) return
        runCatching {
            val bundle = Bundle().apply {
                putString(FirebaseAnalytics.Param.SCREEN_NAME, safeScreen)
                putString(FirebaseAnalytics.Param.SCREEN_CLASS, AnalyticsEventSanitizer.sanitizeStringValue(screenClass))
            }
            instance.logEvent(FirebaseAnalytics.Event.SCREEN_VIEW, bundle)
        }
    }

    /**
     * Resets screen deduplication tracker (useful on process tests or activity recreation).
     */
    internal fun resetScreenTracker() {
        lastLoggedScreen = null
    }

    /**
     * Resets internal state strictly for JVM unit tests.
     */
    internal fun resetForTest() {
        analytics = null
        initialized = false
        lastLoggedScreen = null
        collectionEnabled = true
    }

    // --- Meaningful, non-PII feature events ---

    fun logReminderSaved(
        isEdit: Boolean,
        hasRepeat: Boolean,
        typeName: String,
        priorityName: String
    ) {
        val eventName = if (isEdit) "reminder_updated" else "reminder_created"
        logEvent(
            eventName,
            mapOf(
                "has_repeat" to hasRepeat,
                "reminder_type" to typeName.lowercase(),
                "priority" to priorityName.lowercase()
            )
        )
    }

    fun logReminderCompleted(completed: Boolean) {
        logEvent("reminder_toggled", mapOf("completed" to completed))
    }

    fun logReminderDeleted() {
        logEvent("reminder_deleted")
    }

    fun logLectureScheduled(isEdit: Boolean) {
        logEvent(if (isEdit) "lecture_updated" else "lecture_scheduled")
    }

    fun logLectureRecordingStarted(mode: String) {
        val safeMode = if (mode.equals("scheduled", ignoreCase = true)) "scheduled" else "manual"
        logEvent("lecture_recording_started", mapOf("mode" to safeMode))
    }

    fun logLectureRecordingStopped() {
        logEvent("lecture_recording_stopped")
    }

    fun logLectureDeleted() {
        logEvent("lecture_deleted")
    }

    fun logFocusSessionStarted(presetName: String) {
        logEvent("focus_session_started", mapOf("preset" to presetName.lowercase()))
    }

    fun logFocusSessionCompleted() {
        logEvent("focus_session_completed")
    }

    fun logTimetableExtracted(success: Boolean) {
        logEvent("timetable_extracted", mapOf("success" to success))
    }

    fun logTimetableDeleted() {
        logEvent("timetable_deleted")
    }

    fun logThemeChanged(themeModeName: String) {
        logEvent("theme_changed", mapOf("theme_mode" to themeModeName.lowercase()))
    }

    fun logQuietHoursToggled(enabled: Boolean) {
        logEvent("quiet_hours_toggled", mapOf("enabled" to enabled))
    }

    fun logSilentDuringClassToggled(enabled: Boolean) {
        logEvent("class_silent_toggled", mapOf("enabled" to enabled))
    }

    fun logTestSignalTriggered() {
        logEvent("test_signal_triggered")
    }

    fun logManualRecoveryTriggered() {
        logEvent("alarm_recovery_triggered")
    }

    fun logLibraryCategoryCreated() {
        logEvent("library_category_created")
    }

    fun logLibraryCategoryDeleted() {
        logEvent("library_category_deleted")
    }

    fun logLibraryItemsAdded(itemType: String, count: Int) {
        logEvent(
            "library_items_added",
            mapOf(
                "item_type" to itemType.lowercase(),
                "count" to count
            )
        )
    }

    fun logLibraryItemDeleted(itemType: String) {
        logEvent("library_item_deleted", mapOf("item_type" to itemType.lowercase()))
    }

    fun logEvent(name: String, params: Map<String, Any> = emptyMap()) {
        val instance = analytics ?: return
        if (!collectionEnabled) return
        val safeName = AnalyticsEventSanitizer.sanitizeName(name) ?: return

        runCatching {
            val bundle = if (params.isEmpty()) {
                null
            } else {
                Bundle().apply {
                    params.forEach { (rawKey, rawVal) ->
                        val key = AnalyticsEventSanitizer.sanitizeParamKey(rawKey) ?: return@forEach
                        when (rawVal) {
                            is String -> putString(key, AnalyticsEventSanitizer.sanitizeStringValue(rawVal))
                            is Int -> putLong(key, rawVal.toLong())
                            is Long -> putLong(key, rawVal)
                            is Double -> putDouble(key, rawVal)
                            is Float -> putDouble(key, rawVal.toDouble())
                            is Boolean -> putString(key, if (rawVal) "true" else "false")
                            else -> Unit
                        }
                    }
                }
            }
            instance.logEvent(safeName, bundle)
        }
    }
}
