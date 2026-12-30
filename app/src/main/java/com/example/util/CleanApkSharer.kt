package com.example.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.core.content.FileProvider
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipFile

sealed class ShareApkResult {
    data class Success(
        val chooserIntent: Intent,
        val apkFile: File,
        val fileSizeBytes: Long
    ) : ShareApkResult()

    data class SplitApkUnsupported(val splitCount: Int) : ShareApkResult()
    data class Unavailable(val message: String) : ShareApkResult()
    data class InvalidArchive(val message: String) : ShareApkResult()
}

data class ApkValidationResult(
    val isValid: Boolean,
    val errorReason: String = ""
)

/**
 * Prepares and shares a completely clean, standalone installation APK via FileProvider
 * and the native Android Sharesheet.
 *
 * Security & privacy guarantees:
 * - Reads strictly from the read-only signed installation package (`applicationInfo.sourceDir`).
 * - NEVER reads, bundles, exports, modifies, or resets private app data directories
 *   (filesDir, databases, shared_prefs, datastore, no_backup, or user media folders).
 * - Rejects incomplete split-APK base packages so recipients never receive an un-installable APK.
 * - Verifies archive integrity (ZIP header, AndroidManifest.xml, classes*.dex, zero private data entries).
 */
object CleanApkSharer {

    private const val SHARE_CACHE_DIR = "share"
    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
    private const val STREAM_BUFFER_SIZE = 64 * 1024

    private val FORBIDDEN_PRIVATE_MARKERS = listOf(
        "eme_reminders.db",
        "shared_prefs/",
        "datastore/",
        "no_backup/",
        "kutubxona/"
    )

    fun buildSafeApkFileName(versionName: String?): String {
        val cleanVersion = (versionName ?: "1.0")
            .trim()
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_', '.')
            .take(24)
            .ifBlank { "1.0" }
        return "E.me_v${cleanVersion}.apk"
    }

    fun validateCleanApkArchive(apkFile: File): ApkValidationResult {
        if (!apkFile.exists() || !apkFile.isFile) {
            return ApkValidationResult(false, "APK fayli topilmadi")
        }
        if (apkFile.length() < 64L) {
            return ApkValidationResult(false, "APK fayli bo'sh yoki shikastlangan")
        }

        val magic = ByteArray(4)
        val readMagic = runCatching {
            FileInputStream(apkFile).use { it.read(magic) }
        }.getOrDefault(0)
        if (
            readMagic < 4 ||
            magic[0] != 0x50.toByte() || // 'P'
            magic[1] != 0x4B.toByte() || // 'K'
            magic[2] != 0x03.toByte() ||
            magic[3] != 0x04.toByte()
        ) {
            return ApkValidationResult(false, "APK formati noto'g'ri")
        }

        return runCatching {
            ZipFile(apkFile).use { zip ->
                var hasManifest = false
                var hasDex = false
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entryName = entries.nextElement().name
                    val lower = entryName.lowercase()
                    if (entryName == "AndroidManifest.xml") hasManifest = true
                    if (lower.startsWith("classes") && lower.endsWith(".dex")) hasDex = true
                    if (FORBIDDEN_PRIVATE_MARKERS.any { marker -> lower.contains(marker) }) {
                        return@use ApkValidationResult(
                            false,
                            "APK ichida shaxsiy ma'lumot belgisi aniqlandi"
                        )
                    }
                }
                when {
                    !hasManifest -> ApkValidationResult(false, "AndroidManifest.xml topilmadi")
                    !hasDex -> ApkValidationResult(false, "Ilova kodi (DEX) topilmadi")
                    else -> ApkValidationResult(true)
                }
            }
        }.getOrElse {
            ApkValidationResult(false, "APK arxivini tekshirib bo'lmadi")
        }
    }

    suspend fun prepareCleanApkShare(context: Context): ShareApkResult = withContext(Dispatchers.IO) {
        val appInfo: ApplicationInfo = context.applicationInfo
        val splitDirs = appInfo.splitSourceDirs
        if (!splitDirs.isNullOrEmpty()) {
            return@withContext ShareApkResult.SplitApkUnsupported(splitDirs.size)
        }

        val sourcePath = appInfo.sourceDir
        if (sourcePath.isNullOrBlank()) {
            return@withContext ShareApkResult.Unavailable(
                context.getString(R.string.share_app_unavailable)
            )
        }

        val sourceFile = File(sourcePath)
        if (!sourceFile.exists() || !sourceFile.canRead() || sourceFile.length() <= 0L) {
            return@withContext ShareApkResult.Unavailable(
                context.getString(R.string.share_app_unavailable)
            )
        }

        val versionName = runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()

        val shareDir = File(context.cacheDir, SHARE_CACHE_DIR)
        if (!shareDir.exists() && !shareDir.mkdirs()) {
            return@withContext ShareApkResult.Unavailable(
                context.getString(R.string.share_app_unavailable)
            )
        }

        // Clean any stale cached APK copies so storage stays lean
        shareDir.listFiles()?.forEach { oldFile ->
            if (oldFile.isFile && oldFile.name.endsWith(".apk", ignoreCase = true)) {
                runCatching { oldFile.delete() }
            }
        }

        val targetFile = File(shareDir, buildSafeApkFileName(versionName))
        val copyOk = runCatching {
            var copied = 0L
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(STREAM_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        copied += read
                    }
                    output.flush()
                }
            }
            copied > 0L && targetFile.length() == sourceFile.length()
        }.getOrDefault(false)

        if (!copyOk) {
            runCatching { targetFile.delete() }
            return@withContext ShareApkResult.Unavailable(
                context.getString(R.string.share_app_copy_failed)
            )
        }

        val validation = validateCleanApkArchive(targetFile)
        if (!validation.isValid) {
            runCatching { targetFile.delete() }
            return@withContext ShareApkResult.InvalidArchive(validation.errorReason)
        }

        val shareUri = runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                targetFile
            )
        }.getOrNull() ?: return@withContext ShareApkResult.Unavailable(
            context.getString(R.string.share_app_unavailable)
        )

        val appTitle = context.getString(R.string.app_name)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = APK_MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_SUBJECT, appTitle)
            clipData = ClipData.newRawUri(appTitle, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chooser = Intent.createChooser(
            sendIntent,
            context.getString(R.string.share_app_chooser_title)
        ).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        ShareApkResult.Success(
            chooserIntent = chooser,
            apkFile = targetFile,
            fileSizeBytes = targetFile.length()
        )
    }
}
