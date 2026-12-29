package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DriverProfileEntity::class,
        BluetoothTriggerRuleEntity::class,
        TrackEntity::class,
        TrackTelemetryEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        ProfilePlaylistCrossRef::class,
        ProfileFavoriteCrossRef::class,
        ProfileFolderOwnershipEntity::class,
        ProfileTrackRatingEntity::class,
        ProfileArtistPreferenceEntity::class,
        ProfileBlockRuleEntity::class,
        TrainingSessionEntity::class,
        TrackLyricOffsetEntity::class
    ],
    version = 8,
    exportSchema = false
)
abstract class DashBeatDatabase : RoomDatabase() {
    abstract fun dashBeatDao(): DashBeatDao

    companion object {
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN genre TEXT")
                db.execSQL("ALTER TABLE tracks ADD COLUMN releaseYear INTEGER")
                db.execSQL("ALTER TABLE tracks ADD COLUMN bpm INTEGER")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `track_telemetry` (
                        `trackId` INTEGER NOT NULL,
                        `playCount` INTEGER NOT NULL DEFAULT 0,
                        `skipCount` INTEGER NOT NULL DEFAULT 0,
                        `lastPlayedAt` INTEGER NOT NULL DEFAULT 0,
                        `lastCompletedAt` INTEGER NOT NULL DEFAULT 0,
                        `morningPlays` INTEGER NOT NULL DEFAULT 0,
                        `afternoonPlays` INTEGER NOT NULL DEFAULT 0,
                        `nightPlays` INTEGER NOT NULL DEFAULT 0,
                        `highSpeedPlays` INTEGER NOT NULL DEFAULT 0,
                        `userRating` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`trackId`),
                        FOREIGN KEY(`trackId`) REFERENCES `tracks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_track_telemetry_lastPlayedAt` ON `track_telemetry` (`lastPlayedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_track_telemetry_userRating` ON `track_telemetry` (`userRating`)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `profile_folder_ownership` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `profileId` INTEGER NOT NULL,
                        `folderKey` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `relativePathPrefix` TEXT NOT NULL DEFAULT '',
                        `treeUri` TEXT,
                        `isExclusive` INTEGER NOT NULL DEFAULT 1,
                        `createdAt` INTEGER NOT NULL DEFAULT 0,
                        FOREIGN KEY(`profileId`) REFERENCES `driver_profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_profile_folder_ownership_profileId` ON `profile_folder_ownership` (`profileId`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_profile_folder_ownership_folderKey` ON `profile_folder_ownership` (`folderKey`)")

                // Backfill existing profile boundFolderHint values cleanly as folder ownership rules
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `profile_folder_ownership` (`profileId`, `folderKey`, `displayName`, `relativePathPrefix`, `treeUri`, `isExclusive`, `createdAt`)
                    SELECT `id`, LOWER(TRIM(`boundFolderHint`)), TRIM(`boundFolderHint`), TRIM(`boundFolderHint`), NULL, 1, `createdAt`
                    FROM `driver_profiles`
                    WHERE TRIM(`boundFolderHint`) != ''
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `profile_folder_ownership_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `profileId` INTEGER NOT NULL,
                        `folderKey` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `relativePathPrefix` TEXT NOT NULL DEFAULT '',
                        `treeUri` TEXT,
                        `isExclusive` INTEGER NOT NULL DEFAULT 1,
                        `createdAt` INTEGER NOT NULL DEFAULT 0,
                        FOREIGN KEY(`profileId`) REFERENCES `driver_profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `profile_folder_ownership_new` (`id`, `profileId`, `folderKey`, `displayName`, `relativePathPrefix`, `treeUri`, `isExclusive`, `createdAt`)
                    SELECT `id`, `profileId`, `folderKey`, `displayName`, `relativePathPrefix`, `treeUri`, `isExclusive`, `createdAt`
                    FROM `profile_folder_ownership`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `profile_folder_ownership`")
                db.execSQL("ALTER TABLE `profile_folder_ownership_new` RENAME TO `profile_folder_ownership`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_profile_folder_ownership_profileId` ON `profile_folder_ownership` (`profileId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_profile_folder_ownership_folderKey` ON `profile_folder_ownership` (`folderKey`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_profile_folder_ownership_profileId_folderKey` ON `profile_folder_ownership` (`profileId`, `folderKey`)")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN replayGainDb REAL")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `profile_track_ratings` (
                        `profileId` INTEGER NOT NULL,
                        `trackId` INTEGER NOT NULL,
                        `rating` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`profileId`, `trackId`),
                        FOREIGN KEY(`profileId`) REFERENCES `driver_profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`trackId`) REFERENCES `tracks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_profile_track_ratings_trackId` ON `profile_track_ratings` (`trackId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_profile_track_ratings_rating` ON `profile_track_ratings` (`rating`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `profile_artist_prefs` (
                        `profileId` INTEGER NOT NULL,
                        `scopeType` TEXT NOT NULL,
                        `normalizedKey` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `sentiment` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`profileId`, `scopeType`, `normalizedKey`),
                        FOREIGN KEY(`profileId`) REFERENCES `driver_profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_profile_artist_prefs_profileId` ON `profile_artist_prefs` (`profileId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `profile_blocklist` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `profileId` INTEGER NOT NULL,
                        `targetType` TEXT NOT NULL,
                        `normalizedKey` TEXT NOT NULL,
                        `displayLabel` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        FOREIGN KEY(`profileId`) REFERENCES `driver_profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_profile_blocklist_profileId` ON `profile_blocklist` (`profileId`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_profile_blocklist_profileId_targetType_normalizedKey` ON `profile_blocklist` (`profileId`, `targetType`, `normalizedKey`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `training_sessions` (
                        `profileId` INTEGER NOT NULL,
                        `orderedTrackIdsCsv` TEXT NOT NULL,
                        `currentIndex` INTEGER NOT NULL,
                        `reviewedTrackIdsCsv` TEXT NOT NULL,
                        `likedCount` INTEGER NOT NULL,
                        `dislikedCount` INTEGER NOT NULL,
                        `skippedCount` INTEGER NOT NULL,
                        `previewSeconds` INTEGER NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`profileId`),
                        FOREIGN KEY(`profileId`) REFERENCES `driver_profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `track_lyric_offsets` (
                        `trackKey` TEXT NOT NULL,
                        `offsetMs` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`trackKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun build(context: Context): DashBeatDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                DashBeatDatabase::class.java,
                "dashbeat_cockpit.db"
            )
                .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
        }
    }
}
