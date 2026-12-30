package com.example.util

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CleanApkSharerTest {

    private fun writeZip(target: File, entries: Map<String, ByteArray>) {
        ZipOutputStream(FileOutputStream(target)).use { zos ->
            entries.forEach { (name, bytes) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
    }

    @Test
    fun safeApkFileNameSanitizesVersionName() {
        assertEquals("E.me_v1.0.apk", CleanApkSharer.buildSafeApkFileName("1.0"))
        assertEquals("E.me_v2.3_beta.apk", CleanApkSharer.buildSafeApkFileName("2.3/beta"))
        assertEquals("E.me_v1.0.apk", CleanApkSharer.buildSafeApkFileName("   "))
    }

    @Test
    fun archiveValidationAcceptsCleanApkAndRejectsCorruptOrDirtyArchives() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val cleanApk = File(ctx.cacheDir, "clean_valid.apk")
        val missingDexApk = File(ctx.cacheDir, "missing_dex.apk")
        val dirtyApk = File(ctx.cacheDir, "dirty_data.apk")
        val garbageFile = File(ctx.cacheDir, "garbage.apk")
        try {
            writeZip(
                cleanApk,
                mapOf(
                    "AndroidManifest.xml" to "manifest".toByteArray(),
                    "classes.dex" to "dex-bytecode-payload-padding-to-exceed-64-bytes-check".toByteArray(),
                    "resources.arsc" to "default-resources".toByteArray()
                )
            )
            assertTrue(CleanApkSharer.validateCleanApkArchive(cleanApk).isValid)

            writeZip(
                missingDexApk,
                mapOf(
                    "AndroidManifest.xml" to "manifest-without-dex-padding-bytes-for-size-check".toByteArray()
                )
            )
            assertFalse(CleanApkSharer.validateCleanApkArchive(missingDexApk).isValid)

            writeZip(
                dirtyApk,
                mapOf(
                    "AndroidManifest.xml" to "manifest".toByteArray(),
                    "classes.dex" to "dex-bytecode".toByteArray(),
                    "databases/eme_reminders.db" to "private-user-data".toByteArray()
                )
            )
            assertFalse(CleanApkSharer.validateCleanApkArchive(dirtyApk).isValid)

            garbageFile.writeBytes("not a valid apk zip file at all - random bytes".toByteArray())
            assertFalse(CleanApkSharer.validateCleanApkArchive(garbageFile).isValid)
        } finally {
            listOf(cleanApk, missingDexApk, dirtyApk, garbageFile).forEach { it.delete() }
        }
    }

    @Test
    fun splitApkInstallationReturnsSplitApkUnsupported() = runBlocking<Unit> {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val fakeInfo = ApplicationInfo(base.applicationInfo).apply {
            sourceDir = File(base.cacheDir, "base.apk").absolutePath
            splitSourceDirs = arrayOf(File(base.cacheDir, "split_config.arm64_v8a.apk").absolutePath)
        }
        val wrapped = object : ContextWrapper(base) {
            override fun getApplicationInfo(): ApplicationInfo = fakeInfo
        }
        val result = CleanApkSharer.prepareCleanApkShare(wrapped)
        assertTrue(result is ShareApkResult.SplitApkUnsupported)
        assertEquals(1, (result as ShareApkResult.SplitApkUnsupported).splitCount)
    }

    @Test
    fun missingSourceApkReturnsUnavailableWithoutTouchingUserFiles() = runBlocking<Unit> {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val userMarker = File(base.filesDir, "sender_private_marker.txt").apply {
            writeText("keep-intact")
        }
        val fakeInfo = ApplicationInfo(base.applicationInfo).apply {
            sourceDir = File(base.cacheDir, "does_not_exist_app.apk").absolutePath
            splitSourceDirs = null
        }
        val wrapped = object : ContextWrapper(base) {
            override fun getApplicationInfo(): ApplicationInfo = fakeInfo
        }
        val result = CleanApkSharer.prepareCleanApkShare(wrapped)
        assertTrue(result is ShareApkResult.Unavailable)
        assertTrue(userMarker.exists())
        assertEquals("keep-intact", userMarker.readText())
        userMarker.delete()
    }

    @Test
    fun validSourceApkProducesReadOnlyFileProviderChooserIntentAndPreservesSenderData() = runBlocking<Unit> {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val userMarker = File(base.filesDir, "sender_reminders_marker.txt").apply {
            writeText("private")
        }
        val sourceApk = File(base.cacheDir, "signed_release_source.apk")
        try {
            writeZip(
                sourceApk,
                mapOf(
                    "AndroidManifest.xml" to "clean-manifest".toByteArray(),
                    "classes.dex" to "clean-dex-bytecode-padding-payload-for-valid-zip-size".toByteArray(),
                    "resources.arsc" to "clean-resources".toByteArray()
                )
            )
            val fakeInfo = ApplicationInfo(base.applicationInfo).apply {
                sourceDir = sourceApk.absolutePath
                splitSourceDirs = null
            }
            val wrapped = object : ContextWrapper(base) {
                override fun getApplicationInfo(): ApplicationInfo = fakeInfo
            }

            val result = CleanApkSharer.prepareCleanApkShare(wrapped)
            assertTrue("Expected Success, got $result", result is ShareApkResult.Success)
            val success = result as ShareApkResult.Success
            assertEquals(Intent.ACTION_CHOOSER, success.chooserIntent.action)
            assertTrue((success.chooserIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
            @Suppress("DEPRECATION")
            val sendIntent = success.chooserIntent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
            assertEquals(Intent.ACTION_SEND, sendIntent?.action)
            assertEquals("application/vnd.android.package-archive", sendIntent?.type)
            assertTrue(sendIntent?.clipData != null)
            assertTrue(success.apkFile.exists())
            assertEquals(sourceApk.length(), success.fileSizeBytes)

            // Sender data remains completely untouched
            assertTrue(userMarker.exists())
            assertEquals("private", userMarker.readText())
            success.apkFile.delete()
        } finally {
            sourceApk.delete()
            userMarker.delete()
        }
    }
}
