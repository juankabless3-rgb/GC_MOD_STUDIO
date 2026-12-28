package com.example.data.repository

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import com.example.core.BinaryDiffSummary
import com.example.core.BinaryUtils
import com.example.core.DolHeaderInfo
import com.example.core.IsoAnalysisReport
import com.example.core.IsoBinaryParser
import com.example.core.ModEngineDescriptor
import com.example.core.PatchApplySummary
import com.example.core.PatchByteOp
import com.example.core.PatchEngine
import com.example.core.PatchFormat
import com.example.core.audio.AudioEngine
import com.example.core.audio.DecodedAudio
import com.example.core.builder.IsoBuildResult
import com.example.core.builder.IsoBuilderEngine
import com.example.core.character.CharacterAssetGroup
import com.example.core.character.CharacterModEngine
import com.example.core.editor.FileReplacementStage
import com.example.core.editor.InternalFileEditorEngine
import com.example.core.fst.FstAnalyzerEngine
import com.example.core.model3d.Model3DEngine
import com.example.core.model3d.ModelMeshData
import com.example.core.mods.ModConflictReport
import com.example.core.mods.ModManager
import com.example.core.mods.ModManifest
import com.example.core.nintendont.NintendontEngine
import com.example.core.nintendont.NintendontExportResult
import com.example.core.texture.DecodedTexture
import com.example.core.texture.GcTextureFormat
import com.example.core.texture.TextureEngine
import com.example.core.wii.DiscPlatform
import com.example.core.wii.WiiDiscAnalyzer
import com.example.core.wii.WiiDiscReport
import com.example.core.wii.WiiPartitionInfo
import com.example.data.local.AppDatabase
import com.example.data.local.AppliedModEntity
import com.example.data.local.BackupEntity
import com.example.data.local.ErrorLogEntity
import com.example.data.local.GameEntity
import com.example.data.local.GameFileEntity
import com.example.data.local.GameMetadataEntity
import com.example.data.local.ModificationEntity
import com.example.data.local.PatchPackageEntity
import com.example.data.local.ScanHistoryEntity
import com.example.data.local.StudioPreferences
import com.example.data.local.StudioSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.IOException

class StudioRepository(
    private val contentResolver: ContentResolver,
    private val database: AppDatabase,
    val preferences: StudioPreferences,
    val parser: IsoBinaryParser,
    val patchEngine: PatchEngine
) {
    private val gameDao = database.gameDao()
    private val metadataDao = database.gameMetadataDao()
    private val fileDao = database.gameFileDao()
    private val modificationDao = database.modificationDao()
    private val patchDao = database.patchPackageDao()
    private val appliedModDao = database.appliedModDao()
    private val historyDao = database.scanHistoryDao()
    private val backupDao = database.backupDao()
    private val errorDao = database.errorLogDao()

    val games: Flow<List<GameEntity>> = gameDao.observeAll()
    val modifications: Flow<List<ModificationEntity>> = modificationDao.observeAll()
    val patches: Flow<List<PatchPackageEntity>> = patchDao.observeAll()
    val appliedMods: Flow<List<AppliedModEntity>> = appliedModDao.observeAll()
    val backups: Flow<List<BackupEntity>> = backupDao.observeAll()
    val historyLogs: Flow<List<ScanHistoryEntity>> = historyDao.observeAll()
    val errorLogs: Flow<List<ErrorLogEntity>> = errorDao.observeAll()
    val unresolvedErrorCount: Flow<Int> = errorDao.observeUnresolvedCount()
    val totalFilesCount: Flow<Int> = fileDao.observeTotalCount()
    val settings: Flow<StudioSettings> = preferences.settings

    val modEngines: List<ModEngineDescriptor>
        get() = patchEngine.registeredEngines

    fun observeMetadata(gameDbId: Long): Flow<GameMetadataEntity?> = metadataDao.observeForGame(gameDbId)
    fun observeChildren(gameDbId: Long, parentPath: String): Flow<List<GameFileEntity>> = fileDao.observeChildren(gameDbId, parentPath)
    fun observeExtensions(gameDbId: Long): Flow<List<String>> = fileDao.observeExtensions(gameDbId)
    fun observeFilesForGame(gameDbId: Long): Flow<List<GameFileEntity>> = fileDao.observeForGame(gameDbId)

    suspend fun searchFiles(gameDbId: Long, query: String, extension: String): List<GameFileEntity> =
        fileDao.search(gameDbId, query, extension)

    suspend fun getAllFilesForGame(gameDbId: Long): List<GameFileEntity> =
        fileDao.getAllForGame(gameDbId)

    suspend fun analyzeCharacterGroups(gameDbId: Long): List<CharacterAssetGroup> = withContext(Dispatchers.IO) {
        val meta = metadataDao.getForGame(gameDbId) ?: return@withContext emptyList()
        val files = fileDao.getAllForGame(gameDbId)
        CharacterModEngine.groupRealCharacterAssets(meta.catalogKey, files)
    }

    fun analyzeModConflicts(mods: List<ModificationEntity>): ModConflictReport =
        ModManager.analyzeConflicts(mods)

    fun persistReadPermission(uri: Uri) {
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
            // Provider issued temporary grant only
        }
    }

    /**
     * Fase 4 + 5 + 6 + 7 + 8 + 10: Real strict .iso/.gcm importer with duplicate detection,
     * streaming SHA-256, FST inventory, resource signature detection, and Room v2 persistence.
     */
    suspend fun importAndAnalyzeIso(
        uri: Uri,
        computeChecksums: Boolean,
        cacheFst: Boolean,
        bufferSizeKb: Int,
        onProgress: (String, Float) -> Unit
    ): Result<Pair<GameEntity, IsoAnalysisReport>> = withContext(Dispatchers.IO) {
        try {
            persistReadPermission(uri)
            val report = parser.analyzeIso(
                uri = uri,
                computeChecksums = computeChecksums,
                bufferSizeKb = bufferSizeKb,
                requireStrictExtension = true,
                onProgress = onProgress
            )

            // Reject invalid GameCube files from being saved as valid games (Fase 4 rule)
            if (!report.header.isValidMagic) {
                logHistory(
                    category = "IMPORT",
                    severity = "ERROR",
                    title = "Importación rechazada: firma inválida",
                    details = "${report.fileName} • Magic leído ${BinaryUtils.formatHex(report.header.magicWord)} (no es ISO GameCube).",
                    gameIdRef = null,
                    durationMs = report.durationMs
                )
                return@withContext Result.failure(
                    IOException(
                        "Archivo rechazado: no contiene la firma DVD Magic 0xC2339F3D de GameCube " +
                            "(encontrado ${BinaryUtils.formatHex(report.header.magicWord)})."
                    )
                )
            }

            // Duplicate detection by URI or real SHA-256
            val existingByUri = gameDao.getByUri(uri.toString())
            val duplicateBySha = report.sha256Hex?.let { gameDao.getBySha256(it) }
            if (existingByUri == null && duplicateBySha != null) {
                logHistory(
                    category = "IMPORT",
                    severity = "WARN",
                    title = "Duplicado detectado: ${duplicateBySha.gameId}",
                    details = "${report.fileName} coincide en SHA-256 con '${duplicateBySha.fileName}'. Se actualizó su referencia.",
                    gameIdRef = duplicateBySha.gameId,
                    durationMs = report.durationMs
                )
                return@withContext Result.failure(
                    IOException(
                        "ISO duplicado: este archivo tiene el mismo SHA-256 que '${duplicateBySha.displayName}' " +
                            "(${duplicateBySha.fileName})."
                    )
                )
            }

            val now = System.currentTimeMillis()
            val displayName = if (report.recognition.isKnownGame) {
                report.recognition.recognizedTitle
            } else {
                report.header.internalTitle.ifBlank { report.fileName }
            }

            val entity = GameEntity(
                id = existingByUri?.id ?: 0L,
                displayName = displayName,
                internalTitle = report.header.internalTitle,
                gameId = report.header.gameId,
                makerCode = report.header.makerCode,
                publisherName = report.recognition.publisherName,
                regionCode = report.recognition.regionCode,
                regionLabel = report.recognition.regionLabel,
                discNumber = report.header.discNumber,
                version = report.header.version,
                fileName = report.fileName,
                safUri = uri.toString(),
                fileSizeBytes = report.fileSizeBytes,
                magicWordHex = BinaryUtils.formatHex(report.header.magicWord),
                isValidGameCubeIso = true,
                dolOffset = report.header.dolOffset,
                dolSizeBytes = report.dolInfo?.computedTotalSize ?: 0L,
                dolEntryPointHex = report.dolInfo?.let { BinaryUtils.formatHex(it.entryPoint) } ?: "N/A",
                fstOffset = report.header.fstOffset,
                fstSizeBytes = report.header.fstSize,
                fstMaxSizeBytes = report.header.fstMaxSize,
                totalFolders = report.totalFolders,
                totalFiles = report.totalFiles,
                crc32Hex = report.crc32Hex,
                sha256Hex = report.sha256Hex,
                audioStreamingEnabled = report.header.audioStreaming,
                recognizedProfile = report.recognition.profileSummary,
                engineBackendUsed = report.backendUsed.badge,
                importedAt = existingByUri?.importedAt ?: now,
                lastAnalyzedAt = now
            )

            val dbId = if (existingByUri == null) {
                gameDao.insert(entity)
            } else {
                gameDao.update(entity)
                existingByUri.id
            }
            val savedEntity = entity.copy(id = dbId)

            metadataDao.upsert(
                GameMetadataEntity(
                    gameDbId = dbId,
                    catalogKey = report.recognition.catalogKey,
                    recognizedTitle = report.recognition.recognizedTitle,
                    isKnownGame = report.recognition.isKnownGame,
                    revisionLabel = report.recognition.revisionLabel,
                    formatExtension = report.fileExtension,
                    isStandardSize = report.fileSizeBytes == com.example.core.GameCubeSpec.STANDARD_GCM_SIZE,
                    hasValidFst = report.totalFiles > 0 && report.corruptEntryCount == 0,
                    hasValidDol = report.dolInfo != null,
                    corruptEntryCount = report.corruptEntryCount,
                    outOfBoundsCount = report.outOfBoundsCount,
                    duplicateResourceCount = report.duplicateResourceCount,
                    compatibleResourceCount = report.compatibleResourceCount,
                    characterAdapterId = report.recognition.characterAdapterId,
                    warningsSummary = report.warnings.joinToString(" | "),
                    updatedAt = now
                )
            )

            if (cacheFst && report.fstEntries.isNotEmpty()) {
                fileDao.deleteForGame(dbId)
                val keyedEntries = report.fstEntries.map { it.copy(gameDbId = dbId) }
                keyedEntries.chunked(500).forEach { chunk ->
                    fileDao.insertAll(chunk)
                }
            }

            // Create initial safe original backup checkpoint record
            backupDao.insert(
                BackupEntity(
                    gameDbId = dbId,
                    label = "Original importado (${savedEntity.gameId})",
                    originalUri = savedEntity.safUri,
                    originalFileName = savedEntity.fileName,
                    originalSizeBytes = savedEntity.fileSizeBytes,
                    originalCrc32Hex = savedEntity.crc32Hex,
                    originalSha256Hex = savedEntity.sha256Hex,
                    restoredAt = null,
                    createdAt = now
                )
            )

            val severity = if (report.warnings.isEmpty()) "OK" else "WARN"
            logHistory(
                category = "IMPORT",
                severity = severity,
                title = "ISO importado: ${savedEntity.gameId}",
                details = "${savedEntity.displayName} • ${report.totalFiles} archivos FST • ${report.compatibleResourceCount} compatibles • ${report.warnings.size} aviso(s).",
                gameIdRef = savedEntity.gameId,
                durationMs = report.durationMs
            )

            Result.success(savedEntity to report)
        } catch (t: Throwable) {
            logError("IsoImporter", t.message ?: "Error al importar ISO", t, null)
            Result.failure(t)
        }
    }

    suspend fun recalculateHashes(
        game: GameEntity,
        bufferSizeKb: Int,
        onProgress: (String, Float) -> Unit
    ): Result<GameEntity> = withContext(Dispatchers.IO) {
        try {
            val start = System.currentTimeMillis()
            val (crc, sha) = parser.computeChecksums(Uri.parse(game.safUri), game.fileSizeBytes, bufferSizeKb) { p ->
                onProgress("Calculando CRC32 y SHA-256 reales…", p)
            }
            val updated = game.copy(crc32Hex = crc, sha256Hex = sha, lastAnalyzedAt = System.currentTimeMillis())
            gameDao.update(updated)
            logHistory(
                category = "ANALYSIS",
                severity = "OK",
                title = "Integridad verificada: ${game.gameId}",
                details = "CRC32: $crc • SHA-256: ${sha.take(16)}…",
                gameIdRef = game.gameId,
                durationMs = System.currentTimeMillis() - start
            )
            Result.success(updated)
        } catch (t: Throwable) {
            logError("HashEngine", t.message ?: "Error al calcular hash", t, game.gameId)
            Result.failure(t)
        }
    }

    suspend fun loadDolDetails(game: GameEntity): Result<DolHeaderInfo> = withContext(Dispatchers.IO) {
        try {
            if (!game.isValidGameCubeIso || game.dolOffset <= 0L) {
                throw IOException("Este archivo no contiene un offset válido para main.dol.")
            }
            val bytes = parser.readBytesAt(Uri.parse(game.safUri), game.dolOffset, 0x100)
            if (bytes.size < 0x100) throw IOException("No se pudo leer la cabecera completa de main.dol.")
            Result.success(parser.parseDolHeader(game.dolOffset, bytes))
        } catch (t: Throwable) {
            logError("DolInspector", t.message ?: "Error al leer main.dol", t, game.gameId)
            Result.failure(t)
        }
    }

    suspend fun readHexWindow(uriString: String, offset: Long, length: Int = 256): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            try {
                Result.success(parser.readBytesAt(Uri.parse(uriString), offset, length))
            } catch (t: Throwable) {
                logError("HexInspector", t.message ?: "Error de lectura hexadecimal", t, null)
                Result.failure(t)
            }
        }

    suspend fun extractFileFromIso(
        game: GameEntity,
        entryName: String,
        offset: Long,
        size: Long,
        destUri: Uri,
        onProgress: (Float) -> Unit
    ): Result<Long> = withContext(Dispatchers.IO) {
        try {
            val start = System.currentTimeMillis()
            val written = parser.extractRangeToUri(Uri.parse(game.safUri), destUri, offset, size, onProgress)
            logHistory(
                category = "EXTRACT",
                severity = "OK",
                title = "Recurso extraído: $entryName",
                details = "${BinaryUtils.formatBytes(written)} desde ${BinaryUtils.formatHex(offset)}.",
                gameIdRef = game.gameId,
                durationMs = System.currentTimeMillis() - start
            )
            Result.success(written)
        } catch (t: Throwable) {
            logError("FstExtractor", t.message ?: "Error al extraer $entryName", t, game.gameId)
            Result.failure(t)
        }
    }

    suspend fun exportFstReport(game: GameEntity, destUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val entries = fileDao.getAllForGame(game.id)
            val json = FstAnalyzerEngine.exportReportJson(game.gameId, game.fileName, game.fileSizeBytes, entries)
            contentResolver.openOutputStream(destUri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: throw IOException("No se pudo crear el informe JSON.")
            logHistory(
                category = "ANALYSIS",
                severity = "OK",
                title = "Informe FST exportado: ${game.gameId}",
                details = "${entries.size} entradas exportadas en JSON.",
                gameIdRef = game.gameId,
                durationMs = 0L
            )
            Result.success(entries.size)
        } catch (t: Throwable) {
            logError("FstExporter", t.message ?: "Error exportando informe FST", t, game.gameId)
            Result.failure(t)
        }
    }

    /**
     * Fase 11: Imports IPS, BPS, UPS, PPF, xdelta/VCDIFF, or JSON Studio patch package.
     */
    suspend fun importPatchFile(uri: Uri): Result<PatchPackageEntity> = withContext(Dispatchers.IO) {
        try {
            val (fileName, _) = parser.queryFileMeta(uri)
            val rawBytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IOException("No se pudo leer el archivo de parche.")
            val detected = patchEngine.detectFormat(fileName, rawBytes)

            val entity = when (detected) {
                PatchFormat.IPS -> {
                    val ops = patchEngine.parseIpsPatch(rawBytes)
                    PatchPackageEntity(
                        name = fileName.substringBeforeLast('.'),
                        description = "Parche IPS estándar (${ops.size} registro(s)).",
                        targetGameId = "*",
                        format = "IPS",
                        operationsJson = patchEngine.serializeOperations(ops),
                        operationCount = ops.size,
                        expectedInputSha256 = null,
                        expectedInputSize = null,
                        sourceUri = uri.toString(),
                        author = "Importado SAF",
                        createdAt = System.currentTimeMillis(),
                        lastAppliedAt = null
                    )
                }
                PatchFormat.PPF -> {
                    val ops = patchEngine.parsePpfPatch(rawBytes)
                    PatchPackageEntity(
                        name = fileName.substringBeforeLast('.'),
                        description = "Parche PPF binario (${ops.size} registro(s)).",
                        targetGameId = "*",
                        format = "PPF",
                        operationsJson = patchEngine.serializeOperations(ops),
                        operationCount = ops.size,
                        expectedInputSha256 = null,
                        expectedInputSize = null,
                        sourceUri = uri.toString(),
                        author = "Importado SAF",
                        createdAt = System.currentTimeMillis(),
                        lastAppliedAt = null
                    )
                }
                PatchFormat.BPS, PatchFormat.UPS -> {
                    val b64 = android.util.Base64.encodeToString(rawBytes, android.util.Base64.NO_WRAP)
                    PatchPackageEntity(
                        name = fileName.substringBeforeLast('.'),
                        description = "Parche ${detected.label} binario real (${BinaryUtils.formatBytes(rawBytes.size.toLong())}).",
                        targetGameId = "*",
                        format = detected.label,
                        operationsJson = b64,
                        operationCount = 1,
                        expectedInputSha256 = null,
                        expectedInputSize = null,
                        sourceUri = uri.toString(),
                        author = "Importado SAF",
                        createdAt = System.currentTimeMillis(),
                        lastAppliedAt = null
                    )
                }
                PatchFormat.XDELTA -> {
                    val info = patchEngine.inspectXdeltaHeader(rawBytes)
                    PatchPackageEntity(
                        name = fileName.substringBeforeLast('.'),
                        description = "$info. Registrado; requiere ejecutor xdelta3 nativo para reconstrucción de ISOs grandes.",
                        targetGameId = "*",
                        format = "XDELTA",
                        operationsJson = "[]",
                        operationCount = 0,
                        expectedInputSha256 = null,
                        expectedInputSize = null,
                        sourceUri = uri.toString(),
                        author = "Importado SAF",
                        createdAt = System.currentTimeMillis(),
                        lastAppliedAt = null
                    )
                }
                PatchFormat.JSON -> {
                    val (name, targetId, ops) = patchEngine.parseStudioPatchFile(String(rawBytes, Charsets.UTF_8))
                    PatchPackageEntity(
                        name = name,
                        description = "Parche JSON verificado (${ops.size} operación(es)).",
                        targetGameId = targetId,
                        format = "JSON",
                        operationsJson = patchEngine.serializeOperations(ops),
                        operationCount = ops.size,
                        expectedInputSha256 = null,
                        expectedInputSize = null,
                        sourceUri = uri.toString(),
                        author = "Importado SAF",
                        createdAt = System.currentTimeMillis(),
                        lastAppliedAt = null
                    )
                }
                else -> throw IOException("Formato de parche no reconocido ($fileName). Soportados: IPS, BPS, UPS, PPF, xdelta y JSON.")
            }

            val id = patchDao.insert(entity)
            logHistory("PATCH", "OK", "Parche registrado: ${entity.name}", "Formato ${entity.format} • ${entity.operationCount} ops.", entity.targetGameId.takeIf { it != "*" }, 0L)
            Result.success(entity.copy(id = id))
        } catch (t: Throwable) {
            logError("UniversalPatch", t.message ?: "Error importando parche", t, null)
            Result.failure(t)
        }
    }

    suspend fun createCustomPatch(
        name: String,
        description: String,
        targetGameId: String,
        format: String,
        ops: List<PatchByteOp>,
        author: String = "Usuario local"
    ): Result<PatchPackageEntity> = withContext(Dispatchers.IO) {
        try {
            val entity = PatchPackageEntity(
                name = name.trim(),
                description = description.trim().ifEmpty { "Parche binario local." },
                targetGameId = targetGameId.trim().uppercase().ifEmpty { "*" },
                format = format,
                operationsJson = patchEngine.serializeOperations(ops),
                operationCount = ops.size,
                expectedInputSha256 = null,
                expectedInputSize = null,
                sourceUri = null,
                author = author,
                createdAt = System.currentTimeMillis(),
                lastAppliedAt = null
            )
            val id = patchDao.insert(entity)
            logHistory("PATCH", "INFO", "Parche creado: ${entity.name}", "${entity.operationCount} ops • ${entity.format}.", entity.targetGameId.takeIf { it != "*" }, 0L)
            Result.success(entity.copy(id = id))
        } catch (t: Throwable) {
            logError("PatchCreator", t.message ?: "Error creando parche", t, targetGameId)
            Result.failure(t)
        }
    }

    suspend fun createBootTitlePatchForGame(game: GameEntity, newTitle: String): Result<PatchPackageEntity> =
        withContext(Dispatchers.IO) {
            try {
                val current = parser.readBytesAt(Uri.parse(game.safUri), 0x0020L, 64)
                val op = patchEngine.createTitlePatchOp(current, newTitle)
                createCustomPatch(
                    name = "Título: ${newTitle.trim().take(24)}",
                    description = "Modifica el título interno en cabecera Boot (0x0020) para ${game.gameId}.",
                    targetGameId = game.gameId,
                    format = "HEADER",
                    ops = listOf(op),
                    author = "Boot Header Editor"
                )
            } catch (t: Throwable) {
                logError("HeaderEditor", t.message ?: "Error creando parche de título", t, game.gameId)
                Result.failure(t)
            }
        }

    suspend fun applyPatch(
        game: GameEntity,
        patch: PatchPackageEntity,
        destUri: Uri,
        strictOriginalCheck: Boolean,
        bufferSizeKb: Int,
        onProgress: (String, Float) -> Unit
    ): Result<PatchApplySummary> = withContext(Dispatchers.IO) {
        try {
            val backupId = backupDao.insert(
                BackupEntity(
                    gameDbId = game.id,
                    label = "Pre-parche: ${patch.name}",
                    originalUri = game.safUri,
                    originalFileName = game.fileName,
                    originalSizeBytes = game.fileSizeBytes,
                    originalCrc32Hex = game.crc32Hex,
                    originalSha256Hex = game.sha256Hex,
                    restoredAt = null,
                    createdAt = System.currentTimeMillis()
                )
            )

            val summary = when (patch.format.uppercase()) {
                "BPS", "UPS" -> {
                    val startMs = System.currentTimeMillis()
                    if (game.fileSizeBytes > 64L * 1024L * 1024L) {
                        throw IOException("Los parches ${patch.format} requieren lectura directa completa en memoria y se limitan a archivos <= 64 MB en esta compilación JVM.")
                    }
                    onProgress("Aplicando parche binario ${patch.format}…", 0.35f)
                    val srcBytes = parser.readBytesAt(Uri.parse(game.safUri), 0L, game.fileSizeBytes.toInt())
                    val patchBytes = android.util.Base64.decode(patch.operationsJson, android.util.Base64.NO_WRAP)
                    val outBytes = if (patch.format.equals("BPS", true)) {
                        patchEngine.applyBpsPatchBytes(srcBytes, patchBytes)
                    } else {
                        patchEngine.applyUpsPatchBytes(srcBytes, patchBytes)
                    }
                    contentResolver.openOutputStream(destUri)?.use { it.write(outBytes); it.flush() }
                        ?: throw IOException("No se pudo escribir el archivo destino.")
                    val crc = java.util.zip.CRC32().apply { update(outBytes) }.value
                    val sha = java.security.MessageDigest.getInstance("SHA-256").digest(outBytes)
                    PatchApplySummary(
                        outputFileName = parser.queryFileMeta(destUri).first,
                        formatUsed = patch.format,
                        bytesWritten = outBytes.size.toLong(),
                        operationsApplied = 1,
                        outputCrc32Hex = java.lang.Long.toHexString(crc).padStart(8, '0').uppercase(),
                        outputSha256Hex = BinaryUtils.bytesToHex(sha, true, false),
                        durationMs = System.currentTimeMillis() - startMs
                    )
                }
                "XDELTA" -> throw IOException("El formato xdelta/VCDIFF fue validado en cabecera pero requiere binario nativo xdelta3 para reconstruir la salida.")
                else -> {
                    val ops = patchEngine.parseOperationsJson(patch.operationsJson)
                    patchEngine.applyPatchToNewCopy(
                        sourceUri = Uri.parse(game.safUri),
                        destUri = destUri,
                        formatLabel = patch.format,
                        operations = ops,
                        strictOriginalCheck = strictOriginalCheck,
                        expectedInputSha256 = patch.expectedInputSha256,
                        bufferSizeKb = bufferSizeKb,
                        onProgress = onProgress
                    )
                }
            }

            patchDao.update(patch.copy(lastAppliedAt = System.currentTimeMillis()))
            appliedModDao.insert(
                AppliedModEntity(
                    gameDbId = game.id,
                    modName = patch.name,
                    patchPackageId = patch.id,
                    modificationId = null,
                    backupId = backupId,
                    outputUri = destUri.toString(),
                    outputFileName = summary.outputFileName,
                    outputCrc32Hex = summary.outputCrc32Hex,
                    outputSha256Hex = summary.outputSha256Hex,
                    operationsApplied = summary.operationsApplied,
                    status = "APLICADO",
                    appliedAt = System.currentTimeMillis()
                )
            )
            logHistory("PATCH", "OK", "Parche aplicado: ${patch.name}", "${summary.outputFileName} • ${summary.formatUsed} • CRC32 ${summary.outputCrc32Hex}.", game.gameId, summary.durationMs)
            Result.success(summary)
        } catch (t: Throwable) {
            logError("UniversalPatch", t.message ?: "Error aplicando parche ${patch.name}", t, game.gameId)
            Result.failure(t)
        }
    }

    // Mod Manager CRUD (Fase 12)
    suspend fun createModManifest(manifest: ModManifest, profileName: String = "Default"): Result<ModificationEntity> =
        withContext(Dispatchers.IO) {
            try {
                val entity = ModManager.toEntity(manifest, profileName)
                val id = modificationDao.insert(entity)
                logHistory("MOD", "OK", "Paquete de mod creado: ${entity.name}", "${entity.category} • ${manifest.affectedFiles.size} archivo(s).", entity.targetGameId.takeIf { it != "*" }, 0L)
                Result.success(entity.copy(id = id))
            } catch (t: Throwable) {
                logError("ModManager", t.message ?: "Error guardando manifiesto", t, manifest.targetGameId)
                Result.failure(t)
            }
        }

    suspend fun importModManifestUri(uri: Uri): Result<ModificationEntity> = withContext(Dispatchers.IO) {
        try {
            val text = contentResolver.openInputStream(uri)?.use { String(it.readBytes(), Charsets.UTF_8) }
                ?: throw IOException("No se pudo leer el manifiesto JSON.")
            val manifest = ModManager.parseManifestJson(text)
            createModManifest(manifest)
        } catch (t: Throwable) {
            logError("ModManager", t.message ?: "Error importando manifiesto", t, null)
            Result.failure(t)
        }
    }

    suspend fun exportModManifestUri(mod: ModificationEntity, destUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            contentResolver.openOutputStream(destUri)?.use { out ->
                out.write(mod.manifestJson.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: throw IOException("No se pudo exportar el manifiesto.")
            Result.success(Unit)
        } catch (t: Throwable) {
            logError("ModManager", t.message ?: "Error exportando manifiesto", t, mod.targetGameId)
            Result.failure(t)
        }
    }

    suspend fun setModEnabled(id: Long, enabled: Boolean) =
        modificationDao.setEnabled(id, enabled, System.currentTimeMillis())

    suspend fun deleteMod(id: Long, name: String) {
        modificationDao.deleteById(id)
        logHistory("MOD", "INFO", "Mod eliminado", name, null, 0L)
    }

    suspend fun markBackupRestored(id: Long) {
        backupDao.markRestored(id, System.currentTimeMillis())
        logHistory("BACKUP", "OK", "Referencia de backup restaurada", "ID #$id", null, 0L)
    }

    // Texture Editor (Fase 13)
    suspend fun loadTextureFromUri(uri: Uri): Result<Pair<String, DecodedTexture>> = withContext(Dispatchers.IO) {
        try {
            val (name, _) = parser.queryFileMeta(uri)
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IOException("No se pudo leer la textura.")
            Result.success(name to TextureEngine.decode(name, bytes))
        } catch (t: Throwable) {
            logError("TextureEditor", t.message ?: "Error decodificando textura", t, null)
            Result.failure(t)
        }
    }

    suspend fun loadTextureFromIsoFile(game: GameEntity, file: GameFileEntity): Result<Pair<String, DecodedTexture>> =
        withContext(Dispatchers.IO) {
            try {
                if (file.fileSize > 16L * 1024L * 1024L) {
                    throw IOException("Archivo demasiado grande (${BinaryUtils.formatBytes(file.fileSize)}) para vista previa de textura.")
                }
                val bytes = parser.readBytesAt(Uri.parse(game.safUri), file.fileOffset, file.fileSize.toInt())
                Result.success(file.name to TextureEngine.decode(file.name, bytes))
            } catch (t: Throwable) {
                logError("TextureEditor", t.message ?: "Error leyendo textura desde ISO", t, game.gameId)
                Result.failure(t)
            }
        }

    suspend fun exportTexture(texture: DecodedTexture, format: String, destUri: Uri): Result<Int> =
        withContext(Dispatchers.IO) {
            try {
                val outBytes = when (format.uppercase()) {
                    "TPL" -> TextureEngine.encodeTpl(texture.width, texture.height, texture.argbPixels, texture.gcFormat ?: GcTextureFormat.RGBA8)
                    "BTI" -> TextureEngine.encodeBti(texture.width, texture.height, texture.argbPixels, texture.gcFormat ?: GcTextureFormat.RGB5A3)
                    "BMP" -> TextureEngine.encodeBmp(texture.width, texture.height, texture.argbPixels)
                    else -> TextureEngine.encodePng(texture)
                }
                contentResolver.openOutputStream(destUri)?.use { it.write(outBytes); it.flush() }
                    ?: throw IOException("No se pudo escribir la textura exportada.")
                logHistory("TEXTURE", "OK", "Textura exportada ($format)", "${texture.width}x${texture.height} • ${outBytes.size} B", null, 0L)
                Result.success(outBytes.size)
            } catch (t: Throwable) {
                logError("TextureEditor", t.message ?: "Error exportando textura", t, null)
                Result.failure(t)
            }
        }

    // 3D Model Editor (Fase 14)
    suspend fun loadModelFromUri(uri: Uri): Result<ModelMeshData> = withContext(Dispatchers.IO) {
        try {
            val (name, size) = parser.queryFileMeta(uri)
            if (size > 24L * 1024L * 1024L) throw IOException("Modelo 3D supera el límite seguro de 24 MB.")
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IOException("No se pudo leer el modelo 3D.")
            Result.success(Model3DEngine.parseModel(name, bytes))
        } catch (t: Throwable) {
            logError("ModelEditor", t.message ?: "Error analizando modelo 3D", t, null)
            Result.failure(t)
        }
    }

    suspend fun exportModelObj(mesh: ModelMeshData, destUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val text = Model3DEngine.exportObj(mesh).toByteArray(Charsets.UTF_8)
            contentResolver.openOutputStream(destUri)?.use { it.write(text); it.flush() }
                ?: throw IOException("No se pudo exportar el modelo OBJ.")
            logHistory("MODEL", "OK", "Modelo OBJ exportado", "${mesh.vertexCount} vértices • ${mesh.polygonCount} polígonos.", null, 0L)
            Result.success(text.size)
        } catch (t: Throwable) {
            logError("ModelEditor", t.message ?: "Error exportando OBJ", t, null)
            Result.failure(t)
        }
    }

    // Audio Editor (Fase 16)
    suspend fun loadAudioFromUri(uri: Uri): Result<Pair<String, DecodedAudio>> = withContext(Dispatchers.IO) {
        try {
            val (name, size) = parser.queryFileMeta(uri)
            if (size > 24L * 1024L * 1024L) throw IOException("Audio supera el límite seguro de 24 MB para edición en memoria.")
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IOException("No se pudo leer el archivo de audio.")
            Result.success(name to AudioEngine.decode(name, bytes))
        } catch (t: Throwable) {
            logError("AudioEditor", t.message ?: "Error decodificando audio", t, null)
            Result.failure(t)
        }
    }

    suspend fun exportAudio(audio: DecodedAudio, format: String, destUri: Uri): Result<Int> =
        withContext(Dispatchers.IO) {
            try {
                val outBytes = if (format.equals("AIFF", true)) AudioEngine.encodeAiff(audio) else AudioEngine.encodeWav(audio)
                contentResolver.openOutputStream(destUri)?.use { it.write(outBytes); it.flush() }
                    ?: throw IOException("No se pudo escribir el archivo de audio.")
                logHistory("AUDIO", "OK", "Audio exportado ($format)", "${audio.sampleRate} Hz • ${audio.durationMs} ms.", null, 0L)
                Result.success(outBytes.size)
            } catch (t: Throwable) {
                logError("AudioEditor", t.message ?: "Error exportando audio", t, null)
                Result.failure(t)
            }
        }

    // Fases 17 & 18: Real Wii Disc Header & Partition Table inspection
    suspend fun inspectWiiDiscUri(uri: Uri): Result<WiiDiscReport> = withContext(Dispatchers.IO) {
        try {
            val (fileName, fileSize) = parser.queryFileMeta(uri)
            val header = parser.readBytesAt(uri, 0L, 0x440)
            val platform = WiiDiscAnalyzer.detectPlatform(header)
            if (platform != DiscPlatform.WII) {
                throw IOException("El archivo '$fileName' no contiene firma Wii DVD Magic (0x5D1C9EA3). Detectado: ${platform.label}.")
            }
            val warnings = mutableListOf<String>()
            val partitions = mutableListOf<WiiPartitionInfo>()
            if (fileSize >= WiiDiscAnalyzer.OFFSET_PARTITION_TABLE + WiiDiscAnalyzer.PARTITION_TABLE_READ_SIZE) {
                val tbl = parser.readBytesAt(uri, WiiDiscAnalyzer.OFFSET_PARTITION_TABLE, WiiDiscAnalyzer.PARTITION_TABLE_READ_SIZE)
                val groups = WiiDiscAnalyzer.parsePartitionHeaderTable(tbl)
                groups.forEachIndexed { gIdx, (count, off) ->
                    val readLen = (count * 8).coerceAtMost(512)
                    if (off + readLen <= fileSize) {
                        val grpBytes = parser.readBytesAt(uri, off, readLen)
                        partitions.addAll(WiiDiscAnalyzer.parsePartitionEntries(gIdx, grpBytes, count, fileSize))
                    } else {
                        warnings.add("Grupo de partición Wii #$gIdx fuera de límites (${BinaryUtils.formatHex(off)}).")
                    }
                }
            }
            val report = WiiDiscAnalyzer.buildReport(header, partitions, warnings)
            logHistory("ANALYSIS", "INFO", "Disco Wii inspeccionado: ${report.gameId}", "${report.internalTitle} • ${partitions.size} partición(es).", report.gameId, 0L)
            Result.success(report)
        } catch (t: Throwable) {
            logError("WiiAnalyzer", t.message ?: "Error analizando ISO Wii", t, null)
            Result.failure(t)
        }
    }

    // Fase 20: Stage a verified replacement for an FST entry
    suspend fun stageFileReplacement(
        game: GameEntity,
        target: GameFileEntity,
        replacementUri: Uri
    ): Result<FileReplacementStage> = withContext(Dispatchers.IO) {
        try {
            val (replName, replSize) = parser.queryFileMeta(replacementUri)
            if (replSize > 32L * 1024L * 1024L) {
                throw IOException("El archivo de reemplazo supera el límite seguro de 32 MB en memoria.")
            }
            val replBytes = contentResolver.openInputStream(replacementUri)?.use { it.readBytes() }
                ?: throw IOException("No se pudo leer el archivo de reemplazo.")
            val origBytes = if (target.fileSize <= 4L * 1024L * 1024L && target.fileSize > 0L) {
                runCatching { parser.readBytesAt(Uri.parse(game.safUri), target.fileOffset, target.fileSize.toInt()) }.getOrNull()
            } else null
            val stage = InternalFileEditorEngine.createStage(target, origBytes, replName, replBytes)
            logHistory("MOD", "OK", "Reemplazo preparado: ${target.name}", "$replName (${replBytes.size} B -> slot ${target.fileSize} B)", game.gameId, 0L)
            Result.success(stage)
        } catch (t: Throwable) {
            logError("FileEditor", t.message ?: "Error preparando sustitución", t, game.gameId)
            Result.failure(t)
        }
    }

    // Fase 25: Read / Export structured config files
    suspend fun readConfigText(uri: Uri): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        try {
            val (name, size) = parser.queryFileMeta(uri)
            if (size > 2L * 1024L * 1024L) throw IOException("Archivo de configuración demasiado grande (>2 MB).")
            val text = contentResolver.openInputStream(uri)?.use { String(it.readBytes(), Charsets.UTF_8) }
                ?: throw IOException("No se pudo leer la configuración.")
            Result.success(name to text)
        } catch (t: Throwable) {
            logError("ParamEditor", t.message ?: "Error leyendo configuración", t, null)
            Result.failure(t)
        }
    }

    suspend fun exportConfigText(destUri: Uri, content: String): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val bytes = content.toByteArray(Charsets.UTF_8)
            contentResolver.openOutputStream(destUri)?.use { it.write(bytes); it.flush() }
                ?: throw IOException("No se pudo exportar el archivo JSON.")
            Result.success(bytes.size)
        } catch (t: Throwable) {
            logError("ParamEditor", t.message ?: "Error exportando configuración", t, null)
            Result.failure(t)
        }
    }

    suspend fun loadGameHeaderInfo(game: GameEntity): Result<com.example.core.GameHeaderInfo> = withContext(Dispatchers.IO) {
        try {
            val bytes = parser.readBytesAt(Uri.parse(game.safUri), 0L, com.example.core.GameCubeSpec.BOOT_HEADER_SIZE)
            Result.success(parser.parseBootHeader(bytes))
        } catch (t: Throwable) {
            logError("ParamEditor", t.message ?: "Error leyendo cabecera Boot", t, game.gameId)
            Result.failure(t)
        }
    }

    // Fase 28: ISO Builder Pro real rebuild
    suspend fun rebuildIsoToUri(
        game: GameEntity,
        destUri: Uri,
        replacements: List<FileReplacementStage>,
        headerOps: List<PatchByteOp>,
        bufferSizeKb: Int,
        onProgress: (String, Float) -> Unit
    ): Result<IsoBuildResult> = withContext(Dispatchers.IO) {
        try {
            val srcUri = Uri.parse(game.safUri)
            val headerBytes = parser.readBytesAt(srcUri, 0L, com.example.core.GameCubeSpec.BOOT_HEADER_SIZE)
            val fstBytes = parser.readBytesAt(srcUri, game.fstOffset, game.fstSizeBytes.toInt())
            val outName = parser.queryFileMeta(destUri).first
            val backupId = backupDao.insert(
                BackupEntity(
                    gameDbId = game.id,
                    label = "Pre-rebuild (${replacements.size} arch., ${headerOps.size} hdr)",
                    originalUri = game.safUri,
                    originalFileName = game.fileName,
                    originalSizeBytes = game.fileSizeBytes,
                    originalCrc32Hex = game.crc32Hex,
                    originalSha256Hex = game.sha256Hex,
                    restoredAt = null,
                    createdAt = System.currentTimeMillis()
                )
            )
            val outputStream = contentResolver.openOutputStream(destUri)
                ?: throw IOException("No se pudo crear el archivo ISO de salida.")
            val result = IsoBuilderEngine.rebuildGameCubeIso(
                sourceProvider = {
                    contentResolver.openInputStream(srcUri)
                        ?: throw IOException("No se pudo abrir el ISO origen.")
                },
                destStream = outputStream,
                outputFileName = outName,
                sourceSizeBytes = game.fileSizeBytes,
                headerBytes = headerBytes,
                fstBytes = fstBytes,
                fstOffset = game.fstOffset,
                replacements = replacements,
                headerOps = headerOps,
                bufferSizeKb = bufferSizeKb,
                onProgress = onProgress
            )
            appliedModDao.insert(
                AppliedModEntity(
                    gameDbId = game.id,
                    modName = "ISO Builder Pro (${result.replacedFilesCount} arch / ${result.headerOpsApplied} hdr)",
                    patchPackageId = null,
                    modificationId = null,
                    backupId = backupId,
                    outputUri = destUri.toString(),
                    outputFileName = result.outputFileName,
                    outputCrc32Hex = result.outputCrc32Hex,
                    outputSha256Hex = result.outputSha256Hex,
                    operationsApplied = result.replacedFilesCount + result.headerOpsApplied,
                    status = "RECONSTRUIDO",
                    appliedAt = System.currentTimeMillis()
                )
            )
            logHistory("BUILD", "OK", "ISO reconstruida: ${game.gameId}", "${result.outputFileName} • CRC32 ${result.outputCrc32Hex}", game.gameId, result.durationMs)
            Result.success(result)
        } catch (t: Throwable) {
            logError("IsoBuilderPro", t.message ?: "Error reconstruyendo ISO", t, game.gameId)
            Result.failure(t)
        }
    }

    // Fase 29: Nintendont USB folder exporter
    suspend fun exportToNintendontUsb(
        game: GameEntity,
        usbTreeUri: Uri,
        customFolderTitle: String?,
        bufferSizeKb: Int,
        onProgress: (String, Float) -> Unit
    ): Result<NintendontExportResult> = withContext(Dispatchers.IO) {
        try {
            val res = NintendontEngine.exportToUsbTree(contentResolver, game, usbTreeUri, customFolderTitle, bufferSizeKb, onProgress)
            logHistory("NINTENDONT", "OK", "Exportado a USB: ${game.gameId}", "${res.exportedPathLabel} • CRC32 ${res.outputCrc32Hex}", game.gameId, res.durationMs)
            Result.success(res)
        } catch (t: Throwable) {
            logError("Nintendont", t.message ?: "Error exportando a USB", t, game.gameId)
            Result.failure(t)
        }
    }

    // Misc & Tools
    suspend fun deleteGame(id: Long, label: String) {
        gameDao.deleteById(id)
        logHistory("IMPORT", "INFO", "ISO eliminado del catálogo", label, null, 0L)
    }

    suspend fun deletePatch(id: Long, name: String) {
        patchDao.deleteById(id)
        logHistory("PATCH", "INFO", "Parche eliminado", name, null, 0L)
    }

    suspend fun hashStandaloneFile(
        uri: Uri,
        bufferSizeKb: Int,
        onProgress: (Float) -> Unit
    ): Result<Triple<String, String, String>> = withContext(Dispatchers.IO) {
        try {
            val (name, size) = parser.queryFileMeta(uri)
            val (crc, sha) = parser.computeChecksums(uri, size, bufferSizeKb, onProgress)
            logHistory("ANALYSIS", "OK", "Checksum calculado: $name", "CRC32: $crc", null, 0L)
            Result.success(Triple(name, crc, sha))
        } catch (t: Throwable) {
            logError("ChecksumTool", t.message ?: "Error al calcular hash", t, null)
            Result.failure(t)
        }
    }

    suspend fun compareStandaloneFiles(
        leftUri: Uri,
        rightUri: Uri,
        bufferSizeKb: Int,
        onProgress: (Float) -> Unit
    ): Result<BinaryDiffSummary> = withContext(Dispatchers.IO) {
        try {
            val diff = patchEngine.compareFiles(leftUri, rightUri, bufferSizeKb, onProgress = onProgress)
            logHistory("ANALYSIS", "INFO", "Comparación binaria", "${diff.leftName} vs ${diff.rightName} • ${diff.diffSegments.size} diffs.", null, diff.durationMs)
            Result.success(diff)
        } catch (t: Throwable) {
            logError("BinaryDiff", t.message ?: "Error en comparación binaria", t, null)
            Result.failure(t)
        }
    }

    suspend fun exportErrorLogToUri(destUri: Uri, errors: List<ErrorLogEntity>): Result<Int> =
        withContext(Dispatchers.IO) {
            try {
                val sb = StringBuilder()
                sb.appendLine("=== GC MOD STUDIO - REGISTRO DE ERRORES LOCAL ===")
                errors.forEach { err ->
                    sb.appendLine("[${err.timestamp}] [${err.moduleTag}] ${if (err.resolved) "[RESUELTO]" else "[ACTIVO]"} ${err.message}")
                    if (err.stackSummary.isNotBlank()) sb.appendLine("  Detalle: ${err.stackSummary}")
                }
                contentResolver.openOutputStream(destUri)?.use { out ->
                    out.write(sb.toString().toByteArray(Charsets.UTF_8)); out.flush()
                } ?: throw IOException("No se pudo abrir archivo destino.")
                Result.success(errors.size)
            } catch (t: Throwable) {
                logError("LogExporter", t.message ?: "Error exportando log", t, null)
                Result.failure(t)
            }
        }

    suspend fun markErrorResolved(id: Long) = errorDao.markResolved(id)
    suspend fun clearResolvedErrors() = errorDao.clearResolved()
    suspend fun clearAllErrors() = errorDao.clearAll()
    suspend fun clearHistory() = historyDao.clearAll()
    suspend fun clearFstCache() = fileDao.clearAll()

    suspend fun logHistory(
        category: String,
        severity: String,
        title: String,
        details: String,
        gameIdRef: String?,
        durationMs: Long
    ) {
        historyDao.insert(
            ScanHistoryEntity(
                category = category,
                severity = severity,
                title = title,
                details = details,
                gameIdRef = gameIdRef,
                durationMs = durationMs,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun logError(moduleTag: String, message: String, throwable: Throwable?, gameIdRef: String?) {
        val stack = throwable?.stackTrace?.take(4)?.joinToString(" <- ") {
            "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}"
        }.orEmpty()
        errorDao.insert(
            ErrorLogEntity(
                moduleTag = moduleTag,
                message = message,
                stackSummary = stack,
                gameIdRef = gameIdRef,
                resolved = false,
                timestamp = System.currentTimeMillis()
            )
        )
        logHistory("ERROR", "ERROR", "Error en $moduleTag", message, gameIdRef, 0L)
    }
}
