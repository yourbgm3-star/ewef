package com.example.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Native client-side avatar compressor & square cropper.
 * Center-crops any picked image (JPEG, PNG, WebP, HEIC/HEIF) to 300x300 px and compresses to
 * WebP (quality 75), automatically falling back to JPEG (quality 75) if WebP encoding fails.
 */
object AvatarImageProcessor {
    private const val TARGET_SIZE_PX = 300
    private const val DEFAULT_QUALITY = 75
    private const val MIN_QUALITY = 50
    private const val TARGET_SOFT_MAX_BYTES = 85 * 1024
    private const val AVATAR_DIR_NAME = "profile_avatar"
    private const val GROUP_AVATAR_DIR_NAME = "group_avatars"

    private data class EncodedImage(
        val bytes: ByteArray,
        val mimeType: String,
        val extension: String
    )

    suspend fun processAvatar(context: Context, sourceUri: Uri): Result<CompressedAvatar> =
        processSquareAvatar(
            context = context,
            sourceUri = sourceUri,
            destinationResolver = { ext -> resolveConfinedAvatarFile(context, ext) }
        )

    suspend fun processGroupAvatar(
        context: Context,
        sourceUri: Uri,
        groupKey: String
    ): Result<CompressedAvatar> {
        val safeKey = groupKey.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(48).ifBlank { "draft" }
        return processSquareAvatar(
            context = context,
            sourceUri = sourceUri,
            destinationResolver = { ext -> resolveConfinedGroupAvatarFile(context, safeKey, ext) }
        )
    }

    private suspend fun processSquareAvatar(
        context: Context,
        sourceUri: Uri,
        destinationResolver: (extension: String) -> File
    ): Result<CompressedAvatar> = withContext(Dispatchers.IO) {
        runCatching {
            val decoded = decodeBitmapCompat(context, sourceUri)
                ?: error("Rasmni ochib bo'lmadi")

            val cropped = centerCropSquare(decoded)
            if (cropped !== decoded) decoded.recycle()

            val scaled = if (cropped.width != TARGET_SIZE_PX || cropped.height != TARGET_SIZE_PX) {
                Bitmap.createScaledBitmap(cropped, TARGET_SIZE_PX, TARGET_SIZE_PX, true).also {
                    if (it !== cropped) cropped.recycle()
                }
            } else {
                cropped
            }

            val encoded = try {
                compressWebpWithJpegFallback(scaled)
            } finally {
                scaled.recycle()
            }

            require(encoded.bytes.isNotEmpty() && encoded.bytes.size <= ProfileValidator.MAX_AVATAR_BYTES) {
                "Rasm hajmi ruxsat etilgan chegaradan oshdi"
            }

            val targetFile = destinationResolver(encoded.extension)
            targetFile.parentFile?.mkdirs()
            FileOutputStream(targetFile).use { out ->
                out.write(encoded.bytes)
                out.flush()
            }

            CompressedAvatar(
                bytes = encoded.bytes,
                sizeKb = ProfileValidator.formatSizeKb(encoded.bytes.size),
                localFile = targetFile,
                mimeType = encoded.mimeType,
                extension = encoded.extension
            )
        }
    }

    private fun decodeBitmapCompat(context: Context, sourceUri: Uri): Bitmap? {
        // Primary on API 28+: ImageDecoder supports HEIC/HEIF/AVIF/WebP/PNG/JPEG and EXIF automatically.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, sourceUri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                    val minSide = minOf(info.size.width, info.size.height)
                    if (minSide > TARGET_SIZE_PX * 2) {
                        val factor = (minSide / (TARGET_SIZE_PX * 2)).coerceAtLeast(1)
                        decoder.setTargetSampleSize(factor)
                    }
                }
            }.getOrNull()
            if (decoded != null) return decoded
        }

        // Fallback (API 24-27 or if ImageDecoder rejects a stream): BitmapFactory + EXIF orientation.
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(sourceUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: error("Faylni o'qib bo'lmadi")

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            error("Tanlangan fayl yaroqli rasm emas")
        }

        val sampleSize = computeInSampleSize(
            width = bounds.outWidth,
            height = bounds.outHeight,
            reqSize = TARGET_SIZE_PX * 2
        )
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = resolver.openInputStream(sourceUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val orientation = runCatching {
            resolver.openInputStream(sourceUri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val oriented = applyExifOrientation(bitmap, orientation)
        if (oriented !== bitmap) bitmap.recycle()
        return oriented
    }

    fun resolveConfinedAvatarFile(context: Context, extension: String = "webp"): File {
        val safeExt = if (extension == "jpg") "jpg" else "webp"
        val baseDir = File(context.filesDir, AVATAR_DIR_NAME).canonicalFile
        val target = File(baseDir, "avatar.$safeExt").canonicalFile
        check(target.path.startsWith(baseDir.path + File.separator)) {
            "Invalid avatar destination path"
        }
        return target
    }

    fun resolveConfinedGroupAvatarFile(
        context: Context,
        safeKey: String,
        extension: String = "webp"
    ): File {
        val safeExt = if (extension == "jpg") "jpg" else "webp"
        val baseDir = File(context.filesDir, GROUP_AVATAR_DIR_NAME).canonicalFile
        val target = File(baseDir, "${safeKey}_${System.currentTimeMillis()}.$safeExt").canonicalFile
        check(target.path.startsWith(baseDir.path + File.separator)) {
            "Invalid group avatar destination path"
        }
        return target
    }

    private fun computeInSampleSize(width: Int, height: Int, reqSize: Int): Int {
        var inSampleSize = 1
        val minSide = minOf(width, height)
        if (minSide > reqSize) {
            val halfMin = minSide / 2
            while (halfMin / inSampleSize >= reqSize) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun centerCropSquare(source: Bitmap): Bitmap {
        val side = minOf(source.width, source.height)
        val x = (source.width - side) / 2
        val y = (source.height - side) / 2
        if (x == 0 && y == 0 && source.width == side && source.height == side) {
            return source
        }
        return Bitmap.createBitmap(source, x, y, side, side)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    @Suppress("DEPRECATION")
    private fun compressWebpWithJpegFallback(bitmap: Bitmap): EncodedImage {
        val webpFormat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }

        val webpBytes = encodeWithAdaptiveQuality(bitmap, webpFormat)
        if (webpBytes.isNotEmpty()) {
            return EncodedImage(
                bytes = webpBytes,
                mimeType = "image/webp",
                extension = "webp"
            )
        }

        // Automatic fallback to JPEG (quality 75) if WebP encoder is unavailable or fails.
        val jpegBytes = encodeWithAdaptiveQuality(bitmap, Bitmap.CompressFormat.JPEG)
        if (jpegBytes.isNotEmpty()) {
            return EncodedImage(
                bytes = jpegBytes,
                mimeType = "image/jpeg",
                extension = "jpg"
            )
        }

        error("Siqib bo'lmadi")
    }

    private fun encodeWithAdaptiveQuality(bitmap: Bitmap, format: Bitmap.CompressFormat): ByteArray {
        var quality = DEFAULT_QUALITY
        var output = encodeOnce(bitmap, format, quality)
        if (output.isEmpty()) return ByteArray(0)
        while (output.size > TARGET_SOFT_MAX_BYTES && quality > MIN_QUALITY) {
            quality -= 8
            val next = encodeOnce(bitmap, format, quality.coerceAtLeast(MIN_QUALITY))
            if (next.isEmpty()) break
            output = next
        }
        return output
    }

    private fun encodeOnce(bitmap: Bitmap, format: Bitmap.CompressFormat, quality: Int): ByteArray {
        return runCatching {
            val stream = ByteArrayOutputStream()
            val ok = bitmap.compress(format, quality, stream)
            if (ok) stream.toByteArray() else ByteArray(0)
        }.getOrDefault(ByteArray(0))
    }
}
