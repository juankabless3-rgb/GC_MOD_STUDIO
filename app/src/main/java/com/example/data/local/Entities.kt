package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Core imported GameCube ISO/GCM disc record.
 */
@Entity(
    tableName = "games",
    indices = [
        Index("gameId"),
        Index(value = ["safUri"], unique = true),
        Index("sha256Hex")
    ]
)
data class GameEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val internalTitle: String,
    val gameId: String,
    val makerCode: String,
    val publisherName: String,
    val regionCode: String,
    val regionLabel: String,
    val discNumber: Int,
    val version: Int,
    val fileName: String,
    val safUri: String,
    val fileSizeBytes: Long,
    val magicWordHex: String,
    val isValidGameCubeIso: Boolean,
    val dolOffset: Long,
    val dolSizeBytes: Long,
    val dolEntryPointHex: String,
    val fstOffset: Long,
    val fstSizeBytes: Long,
    val fstMaxSizeBytes: Long,
    val totalFolders: Int,
    val totalFiles: Int,
    val crc32Hex: String?,
    val sha256Hex: String?,
    val audioStreamingEnabled: Boolean,
    val recognizedProfile: String,
    val engineBackendUsed: String,
    val importedAt: Long,
    val lastAnalyzedAt: Long
)

/**
 * Extended metadata & Game Recognition Engine profile linked 1:1 to a GameEntity.
 */
@Entity(
    tableName = "game_metadata",
    foreignKeys = [
        ForeignKey(
            entity = GameEntity::class,
            parentColumns = ["id"],
            childColumns = ["gameDbId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["gameDbId"], unique = true), Index("catalogKey")]
)
data class GameMetadataEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameDbId: Long,
    val catalogKey: String,
    val recognizedTitle: String,
    val isKnownGame: Boolean,
    val revisionLabel: String,
    val formatExtension: String,
    val isStandardSize: Boolean,
    val hasValidFst: Boolean,
    val hasValidDol: Boolean,
    val corruptEntryCount: Int,
    val outOfBoundsCount: Int,
    val duplicateResourceCount: Int,
    val compatibleResourceCount: Int,
    val characterAdapterId: String?,
    val warningsSummary: String,
    val updatedAt: Long
)

/**
 * Real FST inventory entry + Resource Detection Engine classification.
 */
@Entity(
    tableName = "game_files",
    foreignKeys = [
        ForeignKey(
            entity = GameEntity::class,
            parentColumns = ["id"],
            childColumns = ["gameDbId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("gameDbId"),
        Index("parentPath"),
        Index("name"),
        Index("extension"),
        Index("resourceCategory")
    ]
)
data class GameFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameDbId: Long,
    val indexInFst: Int,
    val name: String,
    val extension: String,
    val fullPath: String,
    val parentPath: String,
    val isDirectory: Boolean,
    val fileOffset: Long,
    val fileSize: Long,
    val isOutOfBounds: Boolean = false,
    val isCorrupt: Boolean = false,
    val detectedFormat: String = "DESCONOCIDO",
    val resourceCategory: String = "DESCONOCIDO",
    val compatibilityStatus: String = "DESCONOCIDO",
    val compatibleTool: String = "",
    val signatureHex: String = "",
    val isDuplicate: Boolean = false
)

/**
 * Mod Manager package manifest entry (Fase 12).
 */
@Entity(
    tableName = "modifications",
    indices = [Index("packageId"), Index("targetGameId"), Index("category")]
)
data class ModificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageId: String,
    val name: String,
    val version: String,
    val author: String,
    val category: String,
    val description: String,
    val targetGameId: String,
    val targetRegion: String,
    val targetRevision: String,
    val affectedFilesJson: String,
    val fileHashesJson: String,
    val dependenciesJson: String,
    val requiredTools: String,
    val installInstructions: String,
    val manifestJson: String,
    val enabled: Boolean = true,
    val profileName: String = "Default",
    val createdAt: Long,
    val updatedAt: Long
)

/**
 * Universal Patch Engine package (IPS, BPS, UPS, PPF, xdelta, JSON Byte-Diff, Header).
 */
@Entity(
    tableName = "patch_packages",
    indices = [Index("targetGameId"), Index("format")]
)
data class PatchPackageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    val targetGameId: String,
    val format: String,
    val operationsJson: String,
    val operationCount: Int,
    val expectedInputSha256: String?,
    val expectedInputSize: Long?,
    val sourceUri: String?,
    val author: String,
    val createdAt: Long,
    val lastAppliedAt: Long?
)

/**
 * Record of a modification or patch applied to a game copy.
 */
@Entity(
    tableName = "applied_mods",
    foreignKeys = [
        ForeignKey(
            entity = GameEntity::class,
            parentColumns = ["id"],
            childColumns = ["gameDbId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("gameDbId"), Index("appliedAt")]
)
data class AppliedModEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameDbId: Long,
    val modName: String,
    val patchPackageId: Long?,
    val modificationId: Long?,
    val backupId: Long?,
    val outputUri: String?,
    val outputFileName: String,
    val outputCrc32Hex: String,
    val outputSha256Hex: String,
    val operationsApplied: Int,
    val status: String,
    val appliedAt: Long
)

/**
 * Audit & scan history log entry.
 */
@Entity(
    tableName = "scan_history",
    indices = [Index("category"), Index("timestamp")]
)
data class ScanHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val severity: String,
    val title: String,
    val details: String,
    val gameIdRef: String?,
    val durationMs: Long,
    val timestamp: Long
)

/**
 * Backup & restore reference point before applying patches/mods.
 */
@Entity(
    tableName = "backups",
    foreignKeys = [
        ForeignKey(
            entity = GameEntity::class,
            parentColumns = ["id"],
            childColumns = ["gameDbId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("gameDbId"), Index("createdAt")]
)
data class BackupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameDbId: Long,
    val label: String,
    val originalUri: String,
    val originalFileName: String,
    val originalSizeBytes: Long,
    val originalCrc32Hex: String?,
    val originalSha256Hex: String?,
    val restoredAt: Long?,
    val createdAt: Long
)

/**
 * Structured technical error log entry.
 */
@Entity(
    tableName = "error_logs",
    indices = [Index("resolved"), Index("timestamp")]
)
data class ErrorLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val moduleTag: String,
    val message: String,
    val stackSummary: String,
    val gameIdRef: String?,
    val resolved: Boolean = false,
    val timestamp: Long
)
