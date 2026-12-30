package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ReminderEntity::class,
        FocusSessionEntity::class,
        LectureEntity::class,
        TimetableDocumentEntity::class,
        TimetableEntryEntity::class,
        LibraryCategoryEntity::class,
        LibraryItemEntity::class
    ],
    version = 8,
    exportSchema = false
)
abstract class EmeDatabase : RoomDatabase() {
    abstract fun reminderDao(): ReminderDao
    abstract fun focusSessionDao(): FocusSessionDao
    abstract fun lectureDao(): LectureDao
    abstract fun timetableDao(): TimetableDao
    abstract fun libraryDao(): LibraryDao

    companion object {
        @Volatile
        private var INSTANCE: EmeDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE reminders ADD COLUMN note TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS focus_sessions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        taskId INTEGER,
                        taskTitle TEXT NOT NULL,
                        taskType TEXT NOT NULL,
                        plannedMinutes INTEGER NOT NULL,
                        actualSeconds INTEGER NOT NULL,
                        presetLabel TEXT NOT NULL,
                        startedAtMillis INTEGER NOT NULL,
                        completedAtMillis INTEGER NOT NULL,
                        wasCompleted INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS lectures (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        note TEXT NOT NULL,
                        startTimeMillis INTEGER NOT NULL,
                        endTimeMillis INTEGER NOT NULL,
                        status TEXT NOT NULL,
                        folderName TEXT NOT NULL,
                        audioUriString TEXT NOT NULL,
                        filePathDisplay TEXT NOT NULL,
                        durationSeconds INTEGER NOT NULL,
                        fileSizeBytes INTEGER NOT NULL,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS timetable_documents (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        fileName TEXT NOT NULL,
                        localFilePath TEXT NOT NULL,
                        sha256Fingerprint TEXT NOT NULL,
                        groupCode TEXT NOT NULL,
                        tablesAnalyzed INTEGER NOT NULL,
                        totalLessons INTEGER NOT NULL,
                        ambiguousCount INTEGER NOT NULL,
                        processedAtMillis INTEGER NOT NULL,
                        isActive INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS timetable_entries (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        documentId INTEGER NOT NULL,
                        weekdayIso INTEGER NOT NULL,
                        weekdayLabel TEXT NOT NULL,
                        periodNumber INTEGER NOT NULL,
                        periodLabel TEXT NOT NULL,
                        startTime TEXT NOT NULL,
                        endTime TEXT NOT NULL,
                        subject TEXT NOT NULL,
                        classroom TEXT NOT NULL,
                        teacher TEXT NOT NULL,
                        lessonType TEXT NOT NULL,
                        weekType TEXT NOT NULL,
                        confidence TEXT NOT NULL,
                        isAmbiguous INTEGER NOT NULL,
                        ambiguityReason TEXT NOT NULL,
                        isSpecialEvent INTEGER NOT NULL,
                        isUserVerified INTEGER NOT NULL,
                        sourceGroupMatch TEXT NOT NULL,
                        rawCellText TEXT NOT NULL,
                        FOREIGN KEY(documentId) REFERENCES timetable_documents(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_timetable_entries_documentId ON timetable_entries(documentId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_timetable_entries_weekdayIso ON timetable_entries(weekdayIso)")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE timetable_documents ADD COLUMN initialWeekType TEXT NOT NULL DEFAULT 'SURAT'")
                db.execSQL("ALTER TABLE timetable_documents ADD COLUMN anchorMondayEpochDay INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE timetable_documents ADD COLUMN reminderEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE timetable_documents ADD COLUMN reminderHour INTEGER NOT NULL DEFAULT 19")
                db.execSQL("ALTER TABLE timetable_documents ADD COLUMN reminderMinute INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE reminders ADD COLUMN isEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE reminders ADD COLUMN timeZoneId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE reminders ADD COLUMN schedulingStatus TEXT NOT NULL DEFAULT 'PENDING'")
                db.execSQL("ALTER TABLE reminders ADD COLUMN lastScheduledAtMillis INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE reminders ADD COLUMN lastDeliveredAtMillis INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE reminders ADD COLUMN lastDeliveredForTriggerMillis INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE reminders ADD COLUMN lastDeliveryStatus TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE reminders ADD COLUMN lastErrorMessage TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS library_categories (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        folderName TEXT NOT NULL,
                        accentColorIndex INTEGER NOT NULL DEFAULT 0,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS library_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        categoryId INTEGER NOT NULL,
                        displayName TEXT NOT NULL,
                        mimeType TEXT NOT NULL,
                        itemType TEXT NOT NULL,
                        storageUriString TEXT NOT NULL,
                        localFilePath TEXT NOT NULL DEFAULT '',
                        fileSizeBytes INTEGER NOT NULL DEFAULT 0,
                        addedAtMillis INTEGER NOT NULL,
                        FOREIGN KEY(categoryId) REFERENCES library_categories(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_library_items_categoryId ON library_items(categoryId)")
            }
        }

        fun getInstance(context: Context): EmeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    EmeDatabase::class.java,
                    "eme_reminders.db"
                ).addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
