package com.example.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class LibraryItemType(val label: String) {
    PHOTO("Rasm"),
    VIDEO("Video"),
    FILE("Fayl");

    companion object {
        fun fromMimeType(mimeType: String, displayName: String = ""): LibraryItemType {
            val mime = mimeType.lowercase()
            if (mime.startsWith("image/")) return PHOTO
            if (mime.startsWith("video/")) return VIDEO
            val ext = displayName.substringAfterLast('.', "").lowercase()
            return when (ext) {
                "jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp", "svg" -> PHOTO
                "mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v" -> VIDEO
                else -> FILE
            }
        }

        fun fromId(raw: String?): LibraryItemType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FILE
    }
}

@Entity(tableName = "library_categories")
data class LibraryCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val folderName: String,
    val accentColorIndex: Int = 0,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "library_items",
    foreignKeys = [
        ForeignKey(
            entity = LibraryCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("categoryId")]
)
data class LibraryItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val categoryId: Long,
    val displayName: String,
    val mimeType: String,
    val itemType: String,
    val storageUriString: String,
    val localFilePath: String = "",
    val fileSizeBytes: Long = 0L,
    val addedAtMillis: Long = System.currentTimeMillis()
) {
    val type: LibraryItemType
        get() = LibraryItemType.fromId(itemType)
}

data class LibraryCategorySummary(
    val id: Long,
    val name: String,
    val folderName: String,
    val accentColorIndex: Int,
    val createdAtMillis: Long,
    @ColumnInfo(name = "itemCount") val itemCount: Int,
    @ColumnInfo(name = "photoCount") val photoCount: Int,
    @ColumnInfo(name = "videoCount") val videoCount: Int,
    @ColumnInfo(name = "fileCount") val fileCount: Int
)
