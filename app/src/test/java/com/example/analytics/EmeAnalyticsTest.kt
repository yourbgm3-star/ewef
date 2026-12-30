package com.example.analytics

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EmeAnalyticsTest {

    @Before
    fun setUp() {
        EmeAnalytics.resetForTest()
    }

    @Test
    fun sanitizeName_normalizesAndEnforcesFirebaseLimits() {
        assertEquals("reminder_created", AnalyticsEventSanitizer.sanitizeName("Reminder Created!"))
        assertEquals("e_123_event", AnalyticsEventSanitizer.sanitizeName("123 event"))
        assertNull(AnalyticsEventSanitizer.sanitizeName("   ___   "))
        val longName = "a".repeat(60)
        assertEquals(40, AnalyticsEventSanitizer.sanitizeName(longName)?.length)
    }

    @Test
    fun sanitizeStringValue_trimsAndCapsAt100Chars() {
        val longValue = "  " + "x".repeat(140) + "  "
        val sanitized = AnalyticsEventSanitizer.sanitizeStringValue(longValue)
        assertEquals(100, sanitized.length)
    }

    @Test
    fun shouldLogScreen_deduplicatesConsecutiveIdenticalScreens() {
        assertTrue(AnalyticsEventSanitizer.shouldLogScreen(null, "today"))
        assertFalse(AnalyticsEventSanitizer.shouldLogScreen("today", "today"))
        assertFalse(AnalyticsEventSanitizer.shouldLogScreen("today", "TODAY"))
        assertTrue(AnalyticsEventSanitizer.shouldLogScreen("today", "settings"))
    }

    @Test
    fun initWithoutGoogleServices_succeedsSilentlyWithoutCrashing() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        EmeAnalytics.init(context)
        // Must never crash when google-services.json is absent; all calls are safe no-ops
        EmeAnalytics.logScreenView("today")
        EmeAnalytics.logScreenView("today")
        EmeAnalytics.logReminderSaved(
            isEdit = false,
            hasRepeat = true,
            typeName = "TASK",
            priorityName = "IMPORTANT"
        )
        EmeAnalytics.logReminderCompleted(true)
        EmeAnalytics.logReminderDeleted()
        EmeAnalytics.logLectureScheduled(false)
        EmeAnalytics.logLectureRecordingStarted("manual")
        EmeAnalytics.logLectureRecordingStopped()
        EmeAnalytics.logLectureDeleted()
        EmeAnalytics.logFocusSessionStarted("CLASSIC")
        EmeAnalytics.logFocusSessionCompleted()
        EmeAnalytics.logTimetableExtracted(true)
        EmeAnalytics.logTimetableDeleted()
        EmeAnalytics.logThemeChanged("DARK")
        EmeAnalytics.logQuietHoursToggled(true)
        EmeAnalytics.logSilentDuringClassToggled(false)
        EmeAnalytics.logTestSignalTriggered()
        EmeAnalytics.logManualRecoveryTriggered()
        EmeAnalytics.setCollectionEnabled(false)
        EmeAnalytics.setCollectionEnabled(true)
    }
}
