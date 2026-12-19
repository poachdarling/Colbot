package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.BookmarkEntity
import com.example.data.model.BrowserProfile
import com.example.data.model.CraftChecklistEntity
import com.example.data.model.CraftEvidenceEntity
import com.example.data.model.CraftProjectEntity
import com.example.data.model.DownloadEntity
import com.example.data.model.ExtensionEntity
import com.example.data.model.ExtensionStorageEntity
import com.example.data.model.HistoryEntity
import com.example.data.model.ProxyConfigEntity
import com.example.data.model.SessionSnapshotEntity

@Database(
    entities = [
        BrowserProfile::class,
        ProxyConfigEntity::class,
        ExtensionEntity::class,
        ExtensionStorageEntity::class,
        BookmarkEntity::class,
        HistoryEntity::class,
        SessionSnapshotEntity::class,
        DownloadEntity::class,
        CraftProjectEntity::class,
        CraftEvidenceEntity::class,
        CraftChecklistEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class CobaltDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun proxyDao(): ProxyDao
    abstract fun extensionDao(): ExtensionDao
    abstract fun extensionStorageDao(): ExtensionStorageDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun historyDao(): HistoryDao
    abstract fun sessionSnapshotDao(): SessionSnapshotDao
    abstract fun downloadDao(): DownloadDao
    abstract fun craftProjectDao(): CraftProjectDao
    abstract fun craftEvidenceDao(): CraftEvidenceDao
    abstract fun craftChecklistDao(): CraftChecklistDao

    companion object {
        @Volatile
        private var INSTANCE: CobaltDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `craft_projects` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `targetUrl` TEXT NOT NULL,
                        `stage` TEXT NOT NULL,
                        `brief` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `craft_evidence` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `projectId` INTEGER NOT NULL,
                        `kind` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `summary` TEXT NOT NULL,
                        `jsonPayload` TEXT NOT NULL,
                        `imagePath` TEXT,
                        `widthPx` INTEGER NOT NULL,
                        `tags` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        FOREIGN KEY(`projectId`) REFERENCES `craft_projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_craft_evidence_projectId` ON `craft_evidence` (`projectId`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `craft_checklist` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `projectId` INTEGER NOT NULL,
                        `stage` TEXT NOT NULL,
                        `label` TEXT NOT NULL,
                        `isDone` INTEGER NOT NULL,
                        `evidenceId` INTEGER,
                        `createdAt` INTEGER NOT NULL,
                        FOREIGN KEY(`projectId`) REFERENCES `craft_projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_craft_checklist_projectId` ON `craft_checklist` (`projectId`)")
            }
        }

        fun getInstance(context: Context): CobaltDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CobaltDatabase::class.java,
                    "cobalt_browser.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
