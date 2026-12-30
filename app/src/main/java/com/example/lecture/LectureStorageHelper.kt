package com.example.lecture

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SavedLectureFile(
    val folderName: String,
    val uriString: String,
    val displayPath: String,
    val fileSizeBytes: Long
)

/**
 * Saves each recorded lecture into its own dedicated subfolder inside phone storage's E.me directory:
 * - Android 10+ (API 29+): Recordings/E.me/<Title_YYYY-MM-DD_HH-mm>/<Title_HH-mm>.m4a (Scoped MediaStore, zero broad permissions!)
 * - Android 7-9 (API 24-28): Music/E.me/<Title_YYYY-MM-DD_HH-mm>/<Title_HH-mm>.m4a
 */
object LectureStorageHelper {

    fun buildSafeFolderName(title: String, startTimeMillis: Long): String {
        val cleanTitle = title
            .trim()
            .replace(Regex("[^a-zA-Z0-9\\s_-]"), "")
            .replace(Regex("\\s+"), "_")
            .take(36)
            .ifBlank { "Maruza" }
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date(startTimeMillis))
        return "${cleanTitle}_${stamp}"
    }

    fun buildSafeFileName(title: String, startTimeMillis: Long): String {
        val cleanTitle = title
            .trim()
            .replace(Regex("[^a-zA-Z0-9\\s_-]"), "")
            .replace(Regex("\\s+"), "_")
            .take(32)
            .ifBlank { "Maruza" }
        val timeStamp = SimpleDateFormat("HH-mm", Locale.US).format(Date(startTimeMillis))
        return "${cleanTitle}_${timeStamp}.m4a"
    }

    private const val STREAM_BUFFER_SIZE = 64 * 1024

    fun saveLectureRecording(
        context: Context,
        tempAudioFile: File,
        title: String,
        note: String,
        startTimeMillis: Long,
        endTimeMillis: Long,
        durationSeconds: Int = ((endTimeMillis - startTimeMillis) / 1000L).toInt().coerceAtLeast(1)
    ): SavedLectureFile {
        val folderName = buildSafeFolderName(title, startTimeMillis)
        val fileName = buildSafeFileName(title, startTimeMillis)
        val sizeBytes = tempAudioFile.length().coerceAtLeast(0L)
        val durationMs = durationSeconds.coerceAtLeast(1).toLong() * 1000L

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaMediaStore(
                context = context,
                tempAudioFile = tempAudioFile,
                folderName = folderName,
                fileName = fileName,
                title = title,
                note = note,
                startTimeMillis = startTimeMillis,
                endTimeMillis = endTimeMillis,
                durationMs = durationMs,
                sizeBytes = sizeBytes
            )
        } else {
            saveLegacyExternal(
                context = context,
                tempAudioFile = tempAudioFile,
                folderName = folderName,
                fileName = fileName,
                title = title,
                note = note,
                startTimeMillis = startTimeMillis,
                endTimeMillis = endTimeMillis,
                sizeBytes = sizeBytes
            )
        }
    }

    private fun saveViaMediaStore(
        context: Context,
        tempAudioFile: File,
        folderName: String,
        fileName: String,
        title: String,
        note: String,
        startTimeMillis: Long,
        endTimeMillis: Long,
        durationMs: Long,
        sizeBytes: Long
    ): SavedLectureFile {
        val resolver = context.contentResolver
        val baseDir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Environment.DIRECTORY_RECORDINGS
        } else {
            Environment.DIRECTORY_MUSIC
        }
        val relativePath = "$baseDir/E.me/$folderName/"

        val audioValues = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Audio.Media.TITLE, title)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
            put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Audio.Media.DURATION, durationMs)
            put(MediaStore.Audio.Media.SIZE, sizeBytes)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val insertedUri: Uri? = runCatching { resolver.insert(collection, audioValues) }.getOrNull()
        if (insertedUri != null) {
            val copySuccess = runCatching {
                var copiedBytes = 0L
                resolver.openOutputStream(insertedUri)?.use { out ->
                    FileInputStream(tempAudioFile).use { input ->
                        copiedBytes = input.copyTo(out, bufferSize = STREAM_BUFFER_SIZE)
                    }
                    out.flush()
                } ?: error("OutputStream null")
                check(copiedBytes > 0L) { "Copied 0 bytes to MediaStore" }
                val finalizeValues = ContentValues().apply {
                    put(MediaStore.Audio.Media.IS_PENDING, 0)
                    put(MediaStore.Audio.Media.SIZE, copiedBytes)
                    put(MediaStore.Audio.Media.DURATION, durationMs)
                }
                resolver.update(insertedUri, finalizeValues, null, null)
                true
            }.getOrDefault(false)

            if (copySuccess) {
                // Save accompanying info.txt inside the same E.me/<folderName>/ directory if possible
                if (note.isNotBlank()) {
                    writeCompanionNoteMediaStore(context, relativePath, title, note, startTimeMillis, endTimeMillis)
                }
                tempAudioFile.delete()
                return SavedLectureFile(
                    folderName = folderName,
                    uriString = insertedUri.toString(),
                    displayPath = relativePath.trimEnd('/'),
                    fileSizeBytes = sizeBytes
                )
            } else {
                runCatching { resolver.delete(insertedUri, null, null) }
            }
        }

        // Safe fallback into app-specific E.me/<folderName> directory if MediaStore fails
        return saveAppSpecificFallback(context, tempAudioFile, folderName, fileName, title, note, startTimeMillis, endTimeMillis, sizeBytes)
    }

    private fun writeCompanionNoteMediaStore(
        context: Context,
        relativePath: String,
        title: String,
        note: String,
        startTimeMillis: Long,
        endTimeMillis: Long
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        runCatching {
            val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            val content = buildString {
                appendLine("E.me · Ma'ruza yozuvi")
                appendLine("Nomi: $title")
                appendLine("Boshlanish: ${dateFmt.format(Date(startTimeMillis))}")
                appendLine("Tugash: ${dateFmt.format(Date(endTimeMillis))}")
                appendLine("Izoh: $note")
            }
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, "izoh.txt")
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
            }
            // Write under MediaStore.Files for Recordings/E.me/<folderName>/
            val filesUri = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val docValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "izoh.txt")
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            }
            val noteUri = context.contentResolver.insert(filesUri, docValues)
            noteUri?.let { uri ->
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacyExternal(
        context: Context,
        tempAudioFile: File,
        folderName: String,
        fileName: String,
        title: String,
        note: String,
        startTimeMillis: Long,
        endTimeMillis: Long,
        sizeBytes: Long
    ): SavedLectureFile {
        return runCatching {
            val root = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
            val targetDir = File(root, "E.me/$folderName")
            if (!targetDir.exists()) targetDir.mkdirs()
            val outFile = File(targetDir, fileName)
            var copiedBytes = 0L
            FileInputStream(tempAudioFile).use { input ->
                FileOutputStream(outFile).use { output ->
                    copiedBytes = input.copyTo(output, bufferSize = STREAM_BUFFER_SIZE)
                    output.fd.sync()
                }
            }
            check(copiedBytes > 0L && outFile.length() > 0L) { "Legacy copy produced empty file" }
            if (note.isNotBlank()) {
                val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                File(targetDir, "izoh.txt").writeText(
                    "E.me · Ma'ruza\nNomi: $title\nBoshlanish: ${dateFmt.format(Date(startTimeMillis))}\n" +
                        "Tugash: ${dateFmt.format(Date(endTimeMillis))}\nIzoh: $note\n"
                )
            }
            tempAudioFile.delete()
            SavedLectureFile(
                folderName = folderName,
                uriString = Uri.fromFile(outFile).toString(),
                displayPath = "Music/E.me/$folderName",
                fileSizeBytes = outFile.length()
            )
        }.getOrElse {
            saveAppSpecificFallback(context, tempAudioFile, folderName, fileName, title, note, startTimeMillis, endTimeMillis, sizeBytes)
        }
    }

    private fun saveAppSpecificFallback(
        context: Context,
        tempAudioFile: File,
        folderName: String,
        fileName: String,
        title: String,
        note: String,
        startTimeMillis: Long,
        endTimeMillis: Long,
        sizeBytes: Long
    ): SavedLectureFile {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
        val targetDir = File(base, "E.me/$folderName")
        if (!targetDir.exists()) targetDir.mkdirs()
        val outFile = File(targetDir, fileName)
        var copiedBytes = 0L
        FileInputStream(tempAudioFile).use { input ->
            FileOutputStream(outFile).use { output ->
                copiedBytes = input.copyTo(output, bufferSize = STREAM_BUFFER_SIZE)
                output.fd.sync()
            }
        }
        check(copiedBytes > 0L && outFile.length() > 0L) { "Fallback copy produced empty file" }
        if (note.isNotBlank()) {
            val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            File(targetDir, "izoh.txt").writeText(
                "E.me · Ma'ruza\nNomi: $title\nBoshlanish: ${dateFmt.format(Date(startTimeMillis))}\n" +
                    "Tugash: ${dateFmt.format(Date(endTimeMillis))}\nIzoh: $note\n"
            )
        }
        tempAudioFile.delete()
        return SavedLectureFile(
            folderName = folderName,
            uriString = Uri.fromFile(outFile).toString(),
            displayPath = "E.me/$folderName",
            fileSizeBytes = outFile.length().coerceAtLeast(sizeBytes)
        )
    }

    fun deleteLectureAudio(context: Context, uriString: String) {
        if (uriString.isBlank()) return
        runCatching {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "content") {
                context.contentResolver.delete(uri, null, null)
            } else if (uri.scheme == "file" && uri.path != null) {
                val file = File(uri.path!!)
                val parent = file.parentFile
                file.delete()
                // Clean up companion note & empty lecture subfolder if owned by E.me
                if (parent != null && parent.parentFile?.name == "E.me") {
                    File(parent, "izoh.txt").delete()
                    if (parent.listFiles().isNullOrEmpty()) parent.delete()
                }
            }
        }
    }

    fun formatFileSize(bytes: Long): String {
        return when {
            bytes <= 0L -> "0 KB"
            bytes < 1024L * 1024L -> "${(bytes / 1024L).coerceAtLeast(1L)} KB"
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
        }
    }
}
