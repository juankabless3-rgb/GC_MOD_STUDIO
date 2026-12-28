package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        GameEntity::class,
        GameMetadataEntity::class,
        GameFileEntity::class,
        ModificationEntity::class,
        PatchPackageEntity::class,
        AppliedModEntity::class,
        ScanHistoryEntity::class,
        BackupEntity::class,
        ErrorLogEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao
    abstract fun gameMetadataDao(): GameMetadataDao
    abstract fun gameFileDao(): GameFileDao
    abstract fun modificationDao(): ModificationDao
    abstract fun patchPackageDao(): PatchPackageDao
    abstract fun appliedModDao(): AppliedModDao
    abstract fun scanHistoryDao(): ScanHistoryDao
    abstract fun backupDao(): BackupDao
    abstract fun errorLogDao(): ErrorLogDao

    companion object {
        /**
         * Preserves all Phase 1 user data when upgrading local database schema from v1 -> v2.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_games_gameId ON games(gameId)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_games_safUri ON games(safUri)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_games_sha256Hex ON games(sha256Hex)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS game_metadata (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        gameDbId INTEGER NOT NULL,
                        catalogKey TEXT NOT NULL,
                        recognizedTitle TEXT NOT NULL,
                        isKnownGame INTEGER NOT NULL,
                        revisionLabel TEXT NOT NULL,
                        formatExtension TEXT NOT NULL,
                        isStandardSize INTEGER NOT NULL,
                        hasValidFst INTEGER NOT NULL,
                        hasValidDol INTEGER NOT NULL,
                        corruptEntryCount INTEGER NOT NULL,
                        outOfBoundsCount INTEGER NOT NULL,
                        duplicateResourceCount INTEGER NOT NULL,
                        compatibleResourceCount INTEGER NOT NULL,
                        characterAdapterId TEXT,
                        warningsSummary TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        FOREIGN KEY(gameDbId) REFERENCES games(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_game_metadata_gameDbId ON game_metadata(gameDbId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_game_metadata_catalogKey ON game_metadata(catalogKey)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS game_files (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        gameDbId INTEGER NOT NULL,
                        indexInFst INTEGER NOT NULL,
                        name TEXT NOT NULL,
                        extension TEXT NOT NULL,
                        fullPath TEXT NOT NULL,
                        parentPath TEXT NOT NULL,
                        isDirectory INTEGER NOT NULL,
                        fileOffset INTEGER NOT NULL,
                        fileSize INTEGER NOT NULL,
                        isOutOfBounds INTEGER NOT NULL,
                        isCorrupt INTEGER NOT NULL,
                        detectedFormat TEXT NOT NULL,
                        resourceCategory TEXT NOT NULL,
                        compatibilityStatus TEXT NOT NULL,
                        compatibleTool TEXT NOT NULL,
                        signatureHex TEXT NOT NULL,
                        isDuplicate INTEGER NOT NULL,
                        FOREIGN KEY(gameDbId) REFERENCES games(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_game_files_gameDbId ON game_files(gameDbId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_game_files_parentPath ON game_files(parentPath)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_game_files_name ON game_files(name)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_game_files_extension ON game_files(extension)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_game_files_resourceCategory ON game_files(resourceCategory)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS modifications (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        packageId TEXT NOT NULL,
                        name TEXT NOT NULL,
                        version TEXT NOT NULL,
                        author TEXT NOT NULL,
                        category TEXT NOT NULL,
                        description TEXT NOT NULL,
                        targetGameId TEXT NOT NULL,
                        targetRegion TEXT NOT NULL,
                        targetRevision TEXT NOT NULL,
                        affectedFilesJson TEXT NOT NULL,
                        fileHashesJson TEXT NOT NULL,
                        dependenciesJson TEXT NOT NULL,
                        requiredTools TEXT NOT NULL,
                        installInstructions TEXT NOT NULL,
                        manifestJson TEXT NOT NULL,
                        enabled INTEGER NOT NULL,
                        profileName TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_modifications_packageId ON modifications(packageId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_modifications_targetGameId ON modifications(targetGameId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_modifications_category ON modifications(category)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS patch_packages (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        description TEXT NOT NULL,
                        targetGameId TEXT NOT NULL,
                        format TEXT NOT NULL,
                        operationsJson TEXT NOT NULL,
                        operationCount INTEGER NOT NULL,
                        expectedInputSha256 TEXT,
                        expectedInputSize INTEGER,
                        sourceUri TEXT,
                        author TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        lastAppliedAt INTEGER
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_patch_packages_targetGameId ON patch_packages(targetGameId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_patch_packages_format ON patch_packages(format)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS applied_mods (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        gameDbId INTEGER NOT NULL,
                        modName TEXT NOT NULL,
                        patchPackageId INTEGER,
                        modificationId INTEGER,
                        backupId INTEGER,
                        outputUri TEXT,
                        outputFileName TEXT NOT NULL,
                        outputCrc32Hex TEXT NOT NULL,
                        outputSha256Hex TEXT NOT NULL,
                        operationsApplied INTEGER NOT NULL,
                        status TEXT NOT NULL,
                        appliedAt INTEGER NOT NULL,
                        FOREIGN KEY(gameDbId) REFERENCES games(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_applied_mods_gameDbId ON applied_mods(gameDbId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_applied_mods_appliedAt ON applied_mods(appliedAt)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS scan_history (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        category TEXT NOT NULL,
                        severity TEXT NOT NULL,
                        title TEXT NOT NULL,
                        details TEXT NOT NULL,
                        gameIdRef TEXT,
                        durationMs INTEGER NOT NULL,
                        timestamp INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_scan_history_category ON scan_history(category)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_scan_history_timestamp ON scan_history(timestamp)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS backups (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        gameDbId INTEGER NOT NULL,
                        label TEXT NOT NULL,
                        originalUri TEXT NOT NULL,
                        originalFileName TEXT NOT NULL,
                        originalSizeBytes INTEGER NOT NULL,
                        originalCrc32Hex TEXT,
                        originalSha256Hex TEXT,
                        restoredAt INTEGER,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(gameDbId) REFERENCES games(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_backups_gameDbId ON backups(gameDbId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_backups_createdAt ON backups(createdAt)")

                // Migrate existing v1 data cleanly if old tables exist
                db.execSQL(
                    """
                    INSERT INTO scan_history (category, severity, title, details, gameIdRef, durationMs, timestamp)
                    SELECT category, severity, title, details, gameIdRef, durationMs, timestamp FROM history_logs
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO patch_packages (name, description, targetGameId, format, operationsJson, operationCount, expectedInputSha256, expectedInputSize, sourceUri, author, createdAt, lastAppliedAt)
                    SELECT name, description, targetGameId, format, operationsJson, operationCount, NULL, NULL, sourceUri, author, createdAt, lastAppliedAt FROM patches
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO game_files (gameDbId, indexInFst, name, extension, fullPath, parentPath, isDirectory, fileOffset, fileSize, isOutOfBounds, isCorrupt, detectedFormat, resourceCategory, compatibilityStatus, compatibleTool, signatureHex, isDuplicate)
                    SELECT gameDbId, indexInFst, name, '', fullPath, parentPath, isDirectory, fileOffset, fileSize, 0, 0, 'DESCONOCIDO', 'DESCONOCIDO', 'DESCONOCIDO', '', '', 0 FROM fst_entries
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE IF EXISTS history_logs")
                db.execSQL("DROP TABLE IF EXISTS patches")
                db.execSQL("DROP TABLE IF EXISTS fst_entries")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_error_logs_resolved ON error_logs(resolved)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_error_logs_timestamp ON error_logs(timestamp)")
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "gc_mod_studio.db"
                ).addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
