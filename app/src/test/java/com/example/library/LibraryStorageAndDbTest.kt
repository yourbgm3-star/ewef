package com.example.library

import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.EmeApplication
import com.example.R
import com.example.data.AppTab
import com.example.data.EmeDatabase
import com.example.data.LibraryCategoryEntity
import com.example.data.LibraryItemEntity
import com.example.data.LibraryItemType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LibraryStorageAndDbTest {

    private lateinit var app: EmeApplication
    private lateinit var db: EmeDatabase

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(app, EmeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun libraryTabIsPlacedStrictlyBetweenFocusAndSettings() {
        val tabs = AppTab.entries
        val focusIndex = tabs.indexOf(AppTab.FOCUS)
        val libraryIndex = tabs.indexOf(AppTab.LIBRARY)
        val settingsIndex = tabs.indexOf(AppTab.SETTINGS)
        assertTrue(focusIndex >= 0)
        assertEquals(focusIndex + 1, libraryIndex)
        assertEquals(libraryIndex + 1, settingsIndex)
    }

    @Test
    fun itemTypeClassificationHandlesPhotosVideosAndFiles() {
        assertEquals(LibraryItemType.PHOTO, LibraryItemType.fromMimeType("image/jpeg", "img.bin"))
        assertEquals(LibraryItemType.VIDEO, LibraryItemType.fromMimeType("video/mp4", "clip.bin"))
        assertEquals(LibraryItemType.PHOTO, LibraryItemType.fromMimeType("application/octet-stream", "scan.PNG"))
        assertEquals(LibraryItemType.VIDEO, LibraryItemType.fromMimeType("application/octet-stream", "lesson.mkv"))
        assertEquals(LibraryItemType.FILE, LibraryItemType.fromMimeType("application/pdf", "notes.pdf"))
        assertEquals(LibraryItemType.FILE, LibraryItemType.fromMimeType("application/octet-stream", "archive.zip"))
    }

    @Test
    fun safeFolderAndFileNamesHandleSpecialCharsAndDuplicates() {
        val folder = LibraryStorageHelper.buildSafeCategoryFolderName("Fizika / Laboratoriya #1!", 12345L)
        assertTrue(folder.startsWith("Fizika_Laboratoriya_1"))
        assertFalse(folder.contains("/"))
        assertFalse(folder.contains("!"))

        val tempDir = File(app.cacheDir, "lib_unique_test").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            File(tempDir, "notes.pdf").writeText("a")
            assertEquals("notes_1.pdf", LibraryStorageHelper.makeUniqueFileName(tempDir, "notes.pdf"))
            File(tempDir, "notes_1.pdf").writeText("b")
            assertEquals("notes_2.pdf", LibraryStorageHelper.makeUniqueFileName(tempDir, "notes.pdf"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun saveAndDeleteStoresInsideEmeLibraryCategoryFolderAndCleansUp() {
        val source = File(app.cacheDir, "sample_doc.pdf").apply {
            writeBytes("E.me library payload".toByteArray())
        }
        val categoryFolder = LibraryStorageHelper.buildSafeCategoryFolderName("Kimyo", 777L)
        val saved = LibraryStorageHelper.saveImportedUri(
            context = app,
            sourceUri = Uri.fromFile(source),
            categoryFolderName = categoryFolder
        )
        assertNotNull(saved)
        assertEquals(LibraryItemType.FILE, saved!!.itemType)
        assertTrue(saved.fileSizeBytes > 0L)

        // When saved to file:// fallback in Robolectric, path must be under E.me/Kutubxona/<categoryFolder>/
        if (saved.localFilePath.isNotBlank()) {
            val savedFile = File(saved.localFilePath)
            assertTrue(savedFile.exists())
            assertEquals(categoryFolder, savedFile.parentFile?.name)
            assertEquals("Kutubxona", savedFile.parentFile?.parentFile?.name)
            assertEquals("E.me", savedFile.parentFile?.parentFile?.parentFile?.name)
        }

        val entity = LibraryItemEntity(
            categoryId = 1L,
            displayName = saved.displayName,
            mimeType = saved.mimeType,
            itemType = saved.itemType.name,
            storageUriString = saved.storageUriString,
            localFilePath = saved.localFilePath,
            fileSizeBytes = saved.fileSizeBytes
        )
        LibraryStorageHelper.deleteStoredItem(app, entity)
        if (saved.localFilePath.isNotBlank()) {
            assertFalse(File(saved.localFilePath).exists())
        }
        source.delete()
    }

    @Test
    fun roomDaoTracksCategorySummariesAndCascadesDeletes() = runBlocking {
        val dao = db.libraryDao()
        val catId = dao.insertCategory(
            LibraryCategoryEntity(
                name = "Matematika",
                folderName = "Matematika_101",
                accentColorIndex = 1,
                createdAtMillis = 1000L
            )
        )
        dao.insertItems(
            listOf(
                LibraryItemEntity(
                    categoryId = catId,
                    displayName = "doska.jpg",
                    mimeType = "image/jpeg",
                    itemType = LibraryItemType.PHOTO.name,
                    storageUriString = "content://test/1",
                    fileSizeBytes = 1024L
                ),
                LibraryItemEntity(
                    categoryId = catId,
                    displayName = "dars.mp4",
                    mimeType = "video/mp4",
                    itemType = LibraryItemType.VIDEO.name,
                    storageUriString = "content://test/2",
                    fileSizeBytes = 4096L
                ),
                LibraryItemEntity(
                    categoryId = catId,
                    displayName = "konspekt.pdf",
                    mimeType = "application/pdf",
                    itemType = LibraryItemType.FILE.name,
                    storageUriString = "content://test/3",
                    fileSizeBytes = 2048L
                )
            )
        )

        val summaries = dao.observeCategorySummaries().first()
        assertEquals(1, summaries.size)
        assertEquals(3, summaries[0].itemCount)
        assertEquals(1, summaries[0].photoCount)
        assertEquals(1, summaries[0].videoCount)
        assertEquals(1, summaries[0].fileCount)

        dao.deleteCategoryById(catId)
        assertTrue(dao.observeCategorySummaries().first().isEmpty())
        assertTrue(dao.observeItemsByCategory(catId).first().isEmpty())
    }

    @Test
    fun libraryStringsNeverDiscloseStorageFolderOrEmePath() {
        val uiStrings = listOf(
            app.getString(R.string.nav_library),
            app.getString(R.string.library_title),
            app.getString(R.string.library_add),
            app.getString(R.string.library_new_category),
            app.getString(R.string.library_empty_categories_title),
            app.getString(R.string.library_empty_categories_sub),
            app.getString(R.string.library_empty_items_title),
            app.getString(R.string.library_empty_items_sub),
            app.getString(R.string.library_added_success),
            app.getString(R.string.library_pick_media),
            app.getString(R.string.library_pick_files)
        )
        uiStrings.forEach { text ->
            val lower = text.lowercase()
            assertFalse("UI must not disclose E.me path: $text", lower.contains("e.me"))
            assertFalse("UI must not mention folder path: $text", lower.contains("papka"))
            assertFalse("UI must not mention Download path: $text", lower.contains("download"))
            assertFalse("UI must not mention Documents path: $text", lower.contains("documents"))
        }
        assertEquals("Qo'shish", app.getString(R.string.library_add))
    }
}
