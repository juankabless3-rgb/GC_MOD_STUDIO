package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Query("SELECT * FROM games ORDER BY lastAnalyzedAt DESC")
    fun observeAll(): Flow<List<GameEntity>>

    @Query("SELECT * FROM games WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): GameEntity?

    @Query("SELECT * FROM games WHERE safUri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): GameEntity?

    @Query("SELECT * FROM games WHERE sha256Hex = :sha256 LIMIT 1")
    suspend fun getBySha256(sha256: String): GameEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(game: GameEntity): Long

    @Update
    suspend fun update(game: GameEntity)

    @Query("DELETE FROM games WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM games")
    fun observeCount(): Flow<Int>
}

@Dao
interface GameMetadataDao {
    @Query("SELECT * FROM game_metadata WHERE gameDbId = :gameDbId LIMIT 1")
    fun observeForGame(gameDbId: Long): Flow<GameMetadataEntity?>

    @Query("SELECT * FROM game_metadata WHERE gameDbId = :gameDbId LIMIT 1")
    suspend fun getForGame(gameDbId: Long): GameMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(metadata: GameMetadataEntity): Long
}

@Dao
interface GameFileDao {
    @Query("SELECT * FROM game_files WHERE gameDbId = :gameDbId ORDER BY indexInFst ASC")
    fun observeForGame(gameDbId: Long): Flow<List<GameFileEntity>>

    @Query("SELECT * FROM game_files WHERE gameDbId = :gameDbId ORDER BY indexInFst ASC")
    suspend fun getAllForGame(gameDbId: Long): List<GameFileEntity>

    @Query("SELECT * FROM game_files WHERE gameDbId = :gameDbId AND parentPath = :parentPath ORDER BY isDirectory DESC, name ASC")
    fun observeChildren(gameDbId: Long, parentPath: String): Flow<List<GameFileEntity>>

    @Query(
        "SELECT * FROM game_files WHERE gameDbId = :gameDbId " +
            "AND (:extension = '' OR LOWER(extension) = LOWER(:extension)) " +
            "AND (name LIKE '%' || :query || '%' OR fullPath LIKE '%' || :query || '%' OR resourceCategory LIKE '%' || :query || '%') " +
            "ORDER BY isDirectory DESC, fullPath ASC LIMIT 250"
    )
    suspend fun search(gameDbId: Long, query: String, extension: String = ""): List<GameFileEntity>

    @Query("SELECT * FROM game_files WHERE gameDbId = :gameDbId AND resourceCategory = :category AND isDirectory = 0 ORDER BY fileSize DESC LIMIT 200")
    fun observeByCategory(gameDbId: Long, category: String): Flow<List<GameFileEntity>>

    @Query("SELECT DISTINCT extension FROM game_files WHERE gameDbId = :gameDbId AND isDirectory = 0 AND extension != '' ORDER BY extension ASC LIMIT 40")
    fun observeExtensions(gameDbId: Long): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<GameFileEntity>)

    @Update
    suspend fun updateAll(entries: List<GameFileEntity>)

    @Query("DELETE FROM game_files WHERE gameDbId = :gameDbId")
    suspend fun deleteForGame(gameDbId: Long)

    @Query("DELETE FROM game_files")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM game_files")
    fun observeTotalCount(): Flow<Int>
}

@Dao
interface ModificationDao {
    @Query("SELECT * FROM modifications ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ModificationEntity>>

    @Query("SELECT * FROM modifications WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ModificationEntity?

    @Query("SELECT * FROM modifications WHERE packageId = :packageId LIMIT 1")
    suspend fun getByPackageId(packageId: String): ModificationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(mod: ModificationEntity): Long

    @Update
    suspend fun update(mod: ModificationEntity)

    @Query("UPDATE modifications SET enabled = :enabled, updatedAt = :timestamp WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean, timestamp: Long)

    @Query("DELETE FROM modifications WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM modifications")
    fun observeCount(): Flow<Int>
}

@Dao
interface PatchPackageDao {
    @Query("SELECT * FROM patch_packages ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<PatchPackageEntity>>

    @Query("SELECT * FROM patch_packages WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PatchPackageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(patch: PatchPackageEntity): Long

    @Update
    suspend fun update(patch: PatchPackageEntity)

    @Query("DELETE FROM patch_packages WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM patch_packages")
    fun observeCount(): Flow<Int>
}

@Dao
interface AppliedModDao {
    @Query("SELECT * FROM applied_mods ORDER BY appliedAt DESC")
    fun observeAll(): Flow<List<AppliedModEntity>>

    @Query("SELECT * FROM applied_mods WHERE gameDbId = :gameDbId ORDER BY appliedAt DESC")
    fun observeForGame(gameDbId: Long): Flow<List<AppliedModEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: AppliedModEntity): Long

    @Query("DELETE FROM applied_mods WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ScanHistoryDao {
    @Query("SELECT * FROM scan_history ORDER BY timestamp DESC LIMIT 300")
    fun observeAll(): Flow<List<ScanHistoryEntity>>

    @Insert
    suspend fun insert(log: ScanHistoryEntity): Long

    @Query("DELETE FROM scan_history")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM scan_history")
    fun observeCount(): Flow<Int>
}

@Dao
interface BackupDao {
    @Query("SELECT * FROM backups ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BackupEntity>>

    @Query("SELECT * FROM backups WHERE gameDbId = :gameDbId ORDER BY createdAt DESC")
    fun observeForGame(gameDbId: Long): Flow<List<BackupEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(backup: BackupEntity): Long

    @Query("UPDATE backups SET restoredAt = :timestamp WHERE id = :id")
    suspend fun markRestored(id: Long, timestamp: Long)

    @Query("DELETE FROM backups WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ErrorLogDao {
    @Query("SELECT * FROM error_logs ORDER BY timestamp DESC LIMIT 200")
    fun observeAll(): Flow<List<ErrorLogEntity>>

    @Query("SELECT COUNT(*) FROM error_logs WHERE resolved = 0")
    fun observeUnresolvedCount(): Flow<Int>

    @Insert
    suspend fun insert(error: ErrorLogEntity): Long

    @Query("UPDATE error_logs SET resolved = 1 WHERE id = :id")
    suspend fun markResolved(id: Long)

    @Query("DELETE FROM error_logs WHERE resolved = 1")
    suspend fun clearResolved()

    @Query("DELETE FROM error_logs")
    suspend fun clearAll()
}
