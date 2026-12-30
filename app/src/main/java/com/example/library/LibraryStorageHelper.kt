package com.example.library

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.data.LibraryItemEntity
import com.example.data.LibraryItemType
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.UUID

data class SavedLibraryFile(
    val displayName: String,
    val mimeType: String,
    val itemType: LibraryItemType,
    val storageUriString: String,
    val localFilePath: String,
    val fileSizeBytes: Long
)

/**
 * Persists imported library photos, videos, and documents silently inside a dedicated
 * subfolder under E.me on device storage using zero-permission Scoped MediaStore APIs.
 */
object LibraryStorageHelper {

    private const val STREAM_BUFFER_SIZE = 64 * 1024
    internal const val ROOT_FOLDER = "E.me"
    internal const val LIBRARY_SUBFOLDER = "Kutubxona"

    fun buildSafeCategoryFolderName(categoryName: String, uniqueSeed: Long = System.currentTimeMillis()): String {
        val cleaned = categoryName
            .trim()
            .replace(Regex("[^\\p{L}\\p{N}\\s_-]"), "")
            .replace(Regex("\\s+"), "_")
            .replace(Regex("_+"), "_")
            .trim('_', '-')
            .take(40)
            .ifBlank { "Kategoriya" }
        val asciiSafe = cleaned
            .replace(Regex("[^a-zA-Z0-9_-]"), "")
            .trim('_', '-')
            .ifBlank { "Kategoriya" }
        val suffix = (uniqueSeed % 100_000L).toString()
        return "${asciiSafe}_${suffix}"
    }

    fun buildSafeFileName(rawName: String, mimeType: String): String {
        val cleaned = rawName
            .trim()
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
        val hasExt = cleaned.contains('.') && cleaned.substringAfterLast('.').length in 1..8
        val baseWithExt = when {
            cleaned.isBlank() -> {
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "bin"
                "fayl_${UUID.randomUUID().toString().take(8)}.$ext"
            }
            hasExt -> cleaned
            else -> {
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
                if (!ext.isNullOrBlank()) "$cleaned.$ext" else cleaned
            }
        }
        return if (baseWithExt.length <= 120) {
            baseWithExt
        } else {
            val ext = baseWithExt.substringAfterLast('.', "")
            val stem = baseWithExt.substringBeforeLast('.')
            if (ext.isNotEmpty() && ext.length <= 8) {
                stem.take(120 - ext.length - 1) + "." + ext
            } else {
                baseWithExt.take(120)
            }
        }
    }

    fun makeUniqueFileName(targetDir: File, desiredName: String): String {
        if (!File(targetDir, desiredName).exists()) return desiredName
        val dot = desiredName.lastIndexOf('.')
        val stem = if (dot > 0) desiredName.substring(0, dot) else desiredName
        val ext = if (dot > 0) desiredName.substring(dot) else ""
        var index = 1
        while (index < 10_000) {
            val candidate = "${stem}_$index$ext"
            if (!File(targetDir, candidate).exists()) return candidate
            index++
        }
        return "${stem}_${System.currentTimeMillis()}$ext"
    }

    fun saveImportedUri(
        context: Context,
        sourceUri: Uri,
        categoryFolderName: String
    ): SavedLibraryFile? {
        val resolver = context.contentResolver
        val rawName = queryDisplayName(context, sourceUri)
        val rawMime = resolver.getType(sourceUri)?.takeIf { it.isNotBlank() }
            ?: guessMimeTypeFromName(rawName)
        val displayName = rawName.ifBlank { buildSafeFileName("", rawMime) }
        val safeFileName = buildSafeFileName(displayName, rawMime)
        val itemType = LibraryItemType.fromMimeType(rawMime, safeFileName)
        val reportedSize = queryFileSize(context, sourceUri)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val savedMediaStore = runCatching {
                saveViaMediaStoreDownloads(
                    context = context,
                    sourceUri = sourceUri,
                    categoryFolderName = categoryFolderName,
                    safeFileName = safeFileName,
                    displayName = displayName,
                    mimeType = rawMime,
                    itemType = itemType,
                    reportedSize = reportedSize
                )
            }.getOrNull()
            if (savedMediaStore != null) return savedMediaStore
        } else {
            val savedLegacy = runCatching {
                saveLegacyExternal(
                    context = context,
                    sourceUri = sourceUri,
                    categoryFolderName = categoryFolderName,
                    safeFileName = safeFileName,
                    displayName = displayName,
                    mimeType = rawMime,
                    itemType = itemType
                )
            }.getOrNull()
            if (savedLegacy != null) return savedLegacy
        }

        return runCatching {
            saveAppSpecificFallback(
                context = context,
                sourceUri = sourceUri,
                categoryFolderName = categoryFolderName,
                safeFileName = safeFileName,
                displayName = displayName,
                mimeType = rawMime,
                itemType = itemType
            )
        }.getOrNull()
    }

    private fun saveViaMediaStoreDownloads(
        context: Context,
        sourceUri: Uri,
        categoryFolderName: String,
        safeFileName: String,
        displayName: String,
        mimeType: String,
        itemType: LibraryItemType,
        reportedSize: Long
    ): SavedLibraryFile? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val resolver = context.contentResolver
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$ROOT_FOLDER/$LIBRARY_SUBFOLDER/$categoryFolderName/"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, safeFileName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
            if (reportedSize > 0L) {
                put(MediaStore.Downloads.SIZE, reportedSize)
            }
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val insertedUri = resolver.insert(collection, values) ?: return null

        return try {
            var copiedBytes = 0L
            resolver.openInputStream(sourceUri)?.use { input ->
                resolver.openOutputStream(insertedUri)?.use { output ->
                    copiedBytes = copyStream(input, output)
                    output.flush()
                } ?: error("OutputStream null")
            } ?: error("InputStream null")

            if (copiedBytes <= 0L) {
                resolver.delete(insertedUri, null, null)
                return null
            }

            val finalizeValues = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
                put(MediaStore.Downloads.SIZE, copiedBytes)
            }
            resolver.update(insertedUri, finalizeValues, null, null)

            SavedLibraryFile(
                displayName = displayName.ifBlank { safeFileName },
                mimeType = mimeType,
                itemType = itemType,
                storageUriString = insertedUri.toString(),
                localFilePath = "",
                fileSizeBytes = copiedBytes
            )
        } catch (_: Throwable) {
            runCatching { resolver.delete(insertedUri, null, null) }
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacyExternal(
        context: Context,
        sourceUri: Uri,
        categoryFolderName: String,
        safeFileName: String,
        displayName: String,
        mimeType: String,
        itemType: LibraryItemType
    ): SavedLibraryFile? {
        val root = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val targetDir = File(root, "$ROOT_FOLDER/$LIBRARY_SUBFOLDER/$categoryFolderName")
        if (!targetDir.exists() && !targetDir.mkdirs()) return null
        return writeIntoDirectory(
            context = context,
            sourceUri = sourceUri,
            targetDir = targetDir,
            safeFileName = safeFileName,
            displayName = displayName,
            mimeType = mimeType,
            itemType = itemType
        )
    }

    private fun saveAppSpecificFallback(
        context: Context,
        sourceUri: Uri,
        categoryFolderName: String,
        safeFileName: String,
        displayName: String,
        mimeType: String,
        itemType: LibraryItemType
    ): SavedLibraryFile? {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
        val targetDir = File(base, "$ROOT_FOLDER/$LIBRARY_SUBFOLDER/$categoryFolderName")
        if (!targetDir.exists() && !targetDir.mkdirs()) return null
        return writeIntoDirectory(
            context = context,
            sourceUri = sourceUri,
            targetDir = targetDir,
            safeFileName = safeFileName,
            displayName = displayName,
            mimeType = mimeType,
            itemType = itemType
        )
    }

    private fun writeIntoDirectory(
        context: Context,
        sourceUri: Uri,
        targetDir: File,
        safeFileName: String,
        displayName: String,
        mimeType: String,
        itemType: LibraryItemType
    ): SavedLibraryFile? {
        val uniqueName = makeUniqueFileName(targetDir, safeFileName)
        val outFile = File(targetDir, uniqueName)
        return try {
            var copiedBytes = 0L
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    copiedBytes = copyStream(input, output)
                    runCatching { output.fd.sync() }
                }
            } ?: return null

            if (copiedBytes <= 0L) {
                outFile.delete()
                return null
            }

            SavedLibraryFile(
                displayName = displayName.ifBlank { uniqueName },
                mimeType = mimeType,
                itemType = itemType,
                storageUriString = Uri.fromFile(outFile).toString(),
                localFilePath = outFile.absolutePath,
                fileSizeBytes = copiedBytes
            )
        } catch (_: Throwable) {
            runCatching { outFile.delete() }
            null
        }
    }

    private fun copyStream(input: InputStream, output: java.io.OutputStream): Long {
        val buffer = ByteArray(STREAM_BUFFER_SIZE)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            output.write(buffer, 0, read)
            total += read
        }
        return total
    }

    fun deleteStoredItem(context: Context, item: LibraryItemEntity) {
        runCatching {
            if (item.localFilePath.isNotBlank()) {
                val file = File(item.localFilePath)
                val parent = file.parentFile
                file.delete()
                if (parent != null && parent.parentFile?.name == LIBRARY_SUBFOLDER) {
                    if (parent.listFiles().isNullOrEmpty()) parent.delete()
                }
            }
            if (item.storageUriString.isNotBlank()) {
                val uri = Uri.parse(item.storageUriString)
                if (uri.scheme == "content") {
                    context.contentResolver.delete(uri, null, null)
                } else if (uri.scheme == "file" && uri.path != null) {
                    val file = File(uri.path!!)
                    val parent = file.parentFile
                    file.delete()
                    if (parent != null && parent.parentFile?.name == LIBRARY_SUBFOLDER) {
                        if (parent.listFiles().isNullOrEmpty()) parent.delete()
                    }
                }
            }
        }
    }

    fun resolveShareableUri(context: Context, item: LibraryItemEntity): Uri? {
        return runCatching {
            if (item.localFilePath.isNotBlank()) {
                val file = File(item.localFilePath)
                if (file.exists()) {
                    return@runCatching FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file
                    )
                }
            }
            val parsed = Uri.parse(item.storageUriString)
            if (parsed.scheme == "file" && parsed.path != null) {
                val file = File(parsed.path!!)
                if (file.exists()) {
                    return@runCatching FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file
                    )
                }
            }
            parsed
        }.getOrNull()
    }

    fun queryDisplayName(context: Context, uri: Uri): String {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: ""
    }

    fun queryFileSize(context: Context, uri: Uri): Long {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else 0L
                } else 0L
            }
        }.getOrNull() ?: 0L
    }

    fun guessMimeTypeFromName(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext.isBlank()) return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: when (ext) {
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "webp" -> "image/webp"
                "gif" -> "image/gif"
                "heic" -> "image/heic"
                "mp4" -> "video/mp4"
                "mkv" -> "video/x-matroska"
                "mov" -> "video/quicktime"
                "pdf" -> "application/pdf"
                "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                "doc" -> "application/msword"
                "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                "txt" -> "text/plain"
                "zip" -> "application/zip"
                else -> "application/octet-stream"
            }
    }

    fun formatFileSize(bytes: Long): String {
        return when {
            bytes <= 0L -> "—"
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "${(bytes / 1024L).coerceAtLeast(1L)} KB"
            bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
            else -> String.format(Locale.US, "%.2f GB", bytes / (1024f * 1024f * 1024f))
        }
    }
}
