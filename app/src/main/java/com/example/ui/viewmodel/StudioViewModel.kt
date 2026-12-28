package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.BinaryDiffSummary
import com.example.core.BinaryUtils
import com.example.core.DolHeaderInfo
import com.example.core.HexDumpLine
import com.example.core.IsoAnalysisReport
import com.example.core.ModEngineDescriptor
import com.example.core.PatchApplySummary
import com.example.core.PatchByteOp
import com.example.core.audio.AudioEngine
import com.example.core.audio.DecodedAudio
import com.example.core.builder.IsoBuildResult
import com.example.core.character.CharacterAssetGroup
import com.example.core.editor.FileReplacementStage
import com.example.core.model3d.ModelMeshData
import com.example.core.mods.ModConflictReport
import com.example.core.mods.ModManifest
import com.example.core.nintendont.NintendontExportResult
import com.example.core.params.EditableParameter
import com.example.core.params.ParameterChangeRecord
import com.example.core.params.ParameterEditorEngine
import com.example.core.texture.DecodedTexture
import com.example.core.texture.TextureEngine
import com.example.core.wii.WiiDiscReport
import com.example.data.local.AppliedModEntity
import com.example.data.local.BackupEntity
import com.example.data.local.ErrorLogEntity
import com.example.data.local.GameEntity
import com.example.data.local.GameFileEntity
import com.example.data.local.GameMetadataEntity
import com.example.data.local.ModificationEntity
import com.example.data.local.PatchPackageEntity
import com.example.data.local.ScanHistoryEntity
import com.example.data.local.StudioSettings
import com.example.data.repository.StudioRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ActiveOperationState(
    val isRunning: Boolean = false,
    val label: String = "",
    val progress: Float = 0f,
    val canCancel: Boolean = false,
    val elapsedMs: Long = 0L
)

data class PendingExtractRequest(
    val game: GameEntity,
    val entryName: String,
    val offset: Long,
    val size: Long
)

data class PendingPatchApplyRequest(
    val game: GameEntity,
    val patch: PatchPackageEntity
)

@OptIn(ExperimentalCoroutinesApi::class)
class StudioViewModel(private val repository: StudioRepository) : ViewModel() {

    val games: StateFlow<List<GameEntity>> = repository.games
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val modifications: StateFlow<List<ModificationEntity>> = repository.modifications
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val patches: StateFlow<List<PatchPackageEntity>> = repository.patches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val appliedMods: StateFlow<List<AppliedModEntity>> = repository.appliedMods
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val backups: StateFlow<List<BackupEntity>> = repository.backups
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val historyLogs: StateFlow<List<ScanHistoryEntity>> = repository.historyLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val errorLogs: StateFlow<List<ErrorLogEntity>> = repository.errorLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unresolvedErrorCount: StateFlow<Int> = repository.unresolvedErrorCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val totalFilesCount: StateFlow<Int> = repository.totalFilesCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val settings: StateFlow<StudioSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StudioSettings())

    val modEngines: List<ModEngineDescriptor> = repository.modEngines

    private val _selectedGameId = MutableStateFlow<Long?>(null)
    val selectedGameId: StateFlow<Long?> = _selectedGameId.asStateFlow()

    val selectedGameMetadata: StateFlow<GameMetadataEntity?> = _selectedGameId
        .flatMapLatest { id -> if (id == null) flowOf(null) else repository.observeMetadata(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val availableExtensions: StateFlow<List<String>> = _selectedGameId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeExtensions(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val modConflictReport: StateFlow<ModConflictReport> = modifications
        .combine(selectedGameId) { mods, _ -> repository.analyzeModConflicts(mods) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ModConflictReport(emptyList(), emptyList()))

    private var activeJob: Job? = null

    private val _operation = MutableStateFlow(ActiveOperationState())
    val operation: StateFlow<ActiveOperationState> = _operation.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _lastReport = MutableStateFlow<IsoAnalysisReport?>(null)
    val lastReport: StateFlow<IsoAnalysisReport?> = _lastReport.asStateFlow()

    private val _activeDolInfo = MutableStateFlow<DolHeaderInfo?>(null)
    val activeDolInfo: StateFlow<DolHeaderInfo?> = _activeDolInfo.asStateFlow()

    private val _hexOffset = MutableStateFlow(0L)
    val hexOffset: StateFlow<Long> = _hexOffset.asStateFlow()

    private val _hexLines = MutableStateFlow<List<HexDumpLine>>(emptyList())
    val hexLines: StateFlow<List<HexDumpLine>> = _hexLines.asStateFlow()

    private val _hexError = MutableStateFlow<String?>(null)
    val hexError: StateFlow<String?> = _hexError.asStateFlow()

    // FST Explorer State
    private val _currentFstPath = MutableStateFlow("/")
    val currentFstPath: StateFlow<String> = _currentFstPath.asStateFlow()

    private val _fstSearchQuery = MutableStateFlow("")
    val fstSearchQuery: StateFlow<String> = _fstSearchQuery.asStateFlow()

    private val _fstExtensionFilter = MutableStateFlow("")
    val fstExtensionFilter: StateFlow<String> = _fstExtensionFilter.asStateFlow()

    private val _fstSearchResults = MutableStateFlow<List<GameFileEntity>?>(null)
    val fstSearchResults: StateFlow<List<GameFileEntity>?> = _fstSearchResults.asStateFlow()

    val currentFstChildren: StateFlow<List<GameFileEntity>> = _selectedGameId
        .flatMapLatest { gameId ->
            if (gameId == null) flowOf(emptyList())
            else _currentFstPath.flatMapLatest { path ->
                repository.observeChildren(gameId, path)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _previewEntry = MutableStateFlow<GameFileEntity?>(null)
    val previewEntry: StateFlow<GameFileEntity?> = _previewEntry.asStateFlow()

    private val _previewHexLines = MutableStateFlow<List<HexDumpLine>>(emptyList())
    val previewHexLines: StateFlow<List<HexDumpLine>> = _previewHexLines.asStateFlow()

    // Character Engine (Fase 15)
    private val _characterGroups = MutableStateFlow<List<CharacterAssetGroup>>(emptyList())
    val characterGroups: StateFlow<List<CharacterAssetGroup>> = _characterGroups.asStateFlow()

    // Texture Editor (Fase 13)
    private val _loadedTextureName = MutableStateFlow<String?>(null)
    val loadedTextureName: StateFlow<String?> = _loadedTextureName.asStateFlow()

    private val _originalTexture = MutableStateFlow<DecodedTexture?>(null)
    val originalTexture: StateFlow<DecodedTexture?> = _originalTexture.asStateFlow()

    private val _replacementTexture = MutableStateFlow<DecodedTexture?>(null)
    val replacementTexture: StateFlow<DecodedTexture?> = _replacementTexture.asStateFlow()

    private val _textureError = MutableStateFlow<String?>(null)
    val textureError: StateFlow<String?> = _textureError.asStateFlow()

    // 3D Model Editor (Fase 14)
    private val _originalModel = MutableStateFlow<ModelMeshData?>(null)
    val originalModel: StateFlow<ModelMeshData?> = _originalModel.asStateFlow()

    private val _replacementModel = MutableStateFlow<ModelMeshData?>(null)
    val replacementModel: StateFlow<ModelMeshData?> = _replacementModel.asStateFlow()

    // Audio Editor (Fase 16)
    private val _loadedAudioName = MutableStateFlow<String?>(null)
    val loadedAudioName: StateFlow<String?> = _loadedAudioName.asStateFlow()

    private val _originalAudio = MutableStateFlow<DecodedAudio?>(null)
    val originalAudio: StateFlow<DecodedAudio?> = _originalAudio.asStateFlow()

    private val _modifiedAudio = MutableStateFlow<DecodedAudio?>(null)
    val modifiedAudio: StateFlow<DecodedAudio?> = _modifiedAudio.asStateFlow()

    private val _isPlayingAudio = MutableStateFlow(false)
    val isPlayingAudio: StateFlow<Boolean> = _isPlayingAudio.asStateFlow()

    // Patch & Tool Results
    private val _lastPatchSummary = MutableStateFlow<PatchApplySummary?>(null)
    val lastPatchSummary: StateFlow<PatchApplySummary?> = _lastPatchSummary.asStateFlow()

    private val _toolHashResult = MutableStateFlow<Triple<String, String, String>?>(null)
    val toolHashResult: StateFlow<Triple<String, String, String>?> = _toolHashResult.asStateFlow()

    private val _toolDiffResult = MutableStateFlow<BinaryDiffSummary?>(null)
    val toolDiffResult: StateFlow<BinaryDiffSummary?> = _toolDiffResult.asStateFlow()

    private val _pendingExtract = MutableStateFlow<PendingExtractRequest?>(null)
    val pendingExtract: StateFlow<PendingExtractRequest?> = _pendingExtract.asStateFlow()

    private val _pendingPatchApply = MutableStateFlow<PendingPatchApplyRequest?>(null)
    val pendingPatchApply: StateFlow<PendingPatchApplyRequest?> = _pendingPatchApply.asStateFlow()

    // Fase 17–18: Wii Disc inspection result
    private val _lastWiiReport = MutableStateFlow<WiiDiscReport?>(null)
    val lastWiiReport: StateFlow<WiiDiscReport?> = _lastWiiReport.asStateFlow()

    // Fase 25: Parameter Editor
    private val _parameterSourceLabel = MutableStateFlow("Ninguna")
    val parameterSourceLabel: StateFlow<String> = _parameterSourceLabel.asStateFlow()

    private val _parameters = MutableStateFlow<List<EditableParameter>>(emptyList())
    val parameters: StateFlow<List<EditableParameter>> = _parameters.asStateFlow()

    private val _parameterHistory = MutableStateFlow<List<ParameterChangeRecord>>(emptyList())
    val parameterHistory: StateFlow<List<ParameterChangeRecord>> = _parameterHistory.asStateFlow()

    // Fase 20 & 28: ISO Builder Pro staging queue
    private val _stagedReplacements = MutableStateFlow<List<FileReplacementStage>>(emptyList())
    val stagedReplacements: StateFlow<List<FileReplacementStage>> = _stagedReplacements.asStateFlow()

    private val _stagedHeaderOps = MutableStateFlow<List<PatchByteOp>>(emptyList())
    val stagedHeaderOps: StateFlow<List<PatchByteOp>> = _stagedHeaderOps.asStateFlow()

    private val _lastBuildResult = MutableStateFlow<IsoBuildResult?>(null)
    val lastBuildResult: StateFlow<IsoBuildResult?> = _lastBuildResult.asStateFlow()

    // Fase 29: Nintendont USB Export result
    private val _lastNintendontExport = MutableStateFlow<NintendontExportResult?>(null)
    val lastNintendontExport: StateFlow<NintendontExportResult?> = _lastNintendontExport.asStateFlow()

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun cancelActiveOperation() {
        activeJob?.cancel()
        activeJob = null
        _operation.value = ActiveOperationState()
        _snackbarMessage.value = "Operación cancelada de forma segura."
    }

    fun selectGame(game: GameEntity) {
        _selectedGameId.value = game.id
        _currentFstPath.value = "/"
        _fstSearchQuery.value = ""
        _fstExtensionFilter.value = ""
        _fstSearchResults.value = null
        loadDolForGame(game)
        loadHexWindow(game, 0L)
        refreshCharacterGroups(game.id)
    }

    private fun refreshCharacterGroups(gameDbId: Long) {
        viewModelScope.launch {
            _characterGroups.value = repository.analyzeCharacterGroups(gameDbId)
        }
    }

    fun importIso(uri: Uri, computeChecksums: Boolean, onImported: (GameEntity) -> Unit = {}) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            val prefs = settings.value
            val opStart = System.currentTimeMillis()
            _operation.value = ActiveOperationState(true, "Iniciando ISO_ENGINE…", 0.02f, canCancel = true, elapsedMs = 0L)
            try {
                val result = repository.importAndAnalyzeIso(
                    uri = uri,
                    computeChecksums = computeChecksums,
                    cacheFst = prefs.cacheFstInDatabase,
                    bufferSizeKb = prefs.bufferSizeKb
                ) { stage, progress ->
                    _operation.value = ActiveOperationState(true, stage, progress, canCancel = true, elapsedMs = System.currentTimeMillis() - opStart)
                }
                _operation.value = ActiveOperationState()

                result.onSuccess { (entity, report) ->
                    _lastReport.value = report
                    _selectedGameId.value = entity.id
                    _currentFstPath.value = "/"
                    _activeDolInfo.value = report.dolInfo
                    loadHexWindow(entity, 0L)
                    refreshCharacterGroups(entity.id)
                    _snackbarMessage.value = "ISO válido importado: ${entity.displayName} (${entity.totalFiles} archivos FST)"
                    onImported(entity)
                }.onFailure { err ->
                    _snackbarMessage.value = err.message ?: "Archivo rechazado."
                }
            } catch (_: CancellationException) {
                _operation.value = ActiveOperationState()
            }
        }
    }

    fun recalculateHashes(game: GameEntity) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _operation.value = ActiveOperationState(true, "Calculando CRC32 y SHA-256…", 0.05f, canCancel = true)
            val result = repository.recalculateHashes(game, settings.value.bufferSizeKb) { stage, progress ->
                _operation.value = ActiveOperationState(true, stage, progress, canCancel = true)
            }
            _operation.value = ActiveOperationState()
            result.onSuccess { updated ->
                _snackbarMessage.value = "Integridad verificada • CRC32 ${updated.crc32Hex}"
            }.onFailure {
                _snackbarMessage.value = "Error de hash: ${it.message}"
            }
        }
    }

    fun loadDolForGame(game: GameEntity) {
        if (!game.isValidGameCubeIso || game.dolOffset <= 0L) {
            _activeDolInfo.value = null
            return
        }
        viewModelScope.launch {
            repository.loadDolDetails(game)
                .onSuccess { _activeDolInfo.value = it }
                .onFailure { _activeDolInfo.value = null }
        }
    }

    fun loadHexWindow(game: GameEntity, offset: Long) {
        val safeOffset = offset.coerceAtLeast(0L)
        _hexOffset.value = safeOffset
        viewModelScope.launch {
            repository.readHexWindow(game.safUri, safeOffset, 256)
                .onSuccess { bytes ->
                    _hexError.value = null
                    _hexLines.value = BinaryUtils.buildHexDump(safeOffset, bytes, settings.value.uppercaseHex)
                }
                .onFailure { err ->
                    _hexLines.value = emptyList()
                    _hexError.value = err.message ?: "No se pudo leer el rango seleccionado."
                }
        }
    }

    fun navigateFstTo(path: String) {
        _fstSearchQuery.value = ""
        _fstExtensionFilter.value = ""
        _fstSearchResults.value = null
        _currentFstPath.value = path
    }

    fun navigateFstUp() {
        val current = _currentFstPath.value
        if (current == "/") return
        _currentFstPath.value = current.substringBeforeLast('/', "/").ifEmpty { "/" }
    }

    fun updateFstSearch(query: String, extFilter: String = _fstExtensionFilter.value) {
        _fstSearchQuery.value = query
        _fstExtensionFilter.value = extFilter
        val gameId = _selectedGameId.value ?: games.value.firstOrNull()?.id ?: return
        if (query.isBlank() && extFilter.isBlank()) {
            _fstSearchResults.value = null
            return
        }
        viewModelScope.launch {
            _fstSearchResults.value = repository.searchFiles(gameId, query.trim(), extFilter.trim())
        }
    }

    fun previewFstEntry(game: GameEntity, entry: GameFileEntity) {
        _previewEntry.value = entry
        _previewHexLines.value = emptyList()
        viewModelScope.launch {
            repository.readHexWindow(game.safUri, entry.fileOffset, minOf(entry.fileSize, 512L).toInt().coerceAtLeast(16))
                .onSuccess { bytes ->
                    _previewHexLines.value = BinaryUtils.buildHexDump(entry.fileOffset, bytes, settings.value.uppercaseHex)
                }
        }
    }

    fun dismissFstPreview() {
        _previewEntry.value = null
        _previewHexLines.value = emptyList()
    }

    fun exportFstReport(game: GameEntity, destUri: Uri) {
        viewModelScope.launch {
            repository.exportFstReport(game, destUri)
                .onSuccess { count -> _snackbarMessage.value = "Informe FST exportado ($count entradas)" }
                .onFailure { _snackbarMessage.value = "Error exportando informe: ${it.message}" }
        }
    }

    fun queueExtract(request: PendingExtractRequest) { _pendingExtract.value = request }
    fun clearPendingExtract() { _pendingExtract.value = null }

    fun executePendingExtract(destUri: Uri) {
        val req = _pendingExtract.value ?: return
        _pendingExtract.value = null
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _operation.value = ActiveOperationState(true, "Extrayendo ${req.entryName}…", 0.05f, canCancel = true)
            val result = repository.extractFileFromIso(req.game, req.entryName, req.offset, req.size, destUri) { p ->
                _operation.value = ActiveOperationState(true, "Extrayendo ${req.entryName}…", p, canCancel = true)
            }
            _operation.value = ActiveOperationState()
            result.onSuccess { bytes ->
                _snackbarMessage.value = "Extraído ${req.entryName} (${BinaryUtils.formatBytes(bytes)})"
            }.onFailure {
                _snackbarMessage.value = "Error al extraer: ${it.message}"
            }
        }
    }

    // Patches (Fase 11)
    fun importPatchFile(uri: Uri) {
        viewModelScope.launch {
            repository.importPatchFile(uri)
                .onSuccess { patch -> _snackbarMessage.value = "Parche ${patch.format} '${patch.name}' registrado" }
                .onFailure { _snackbarMessage.value = "Error de parche: ${it.message}" }
        }
    }

    fun createBytePatch(
        name: String, description: String, targetGameId: String,
        offsetHex: String, originalHex: String, replacementHex: String, note: String
    ): String? {
        return try {
            val offset = offsetHex.trim().removePrefix("0x").removePrefix("0X").toLong(16)
            require(offset >= 0L) { "El offset debe ser >= 0." }
            val orig = if (originalHex.isBlank()) null else BinaryUtils.hexToBytes(originalHex)
            val repl = BinaryUtils.hexToBytes(replacementHex)
            val op = PatchByteOp(offset, orig, repl, note.trim())
            viewModelScope.launch {
                repository.createCustomPatch(name, description, targetGameId, "BYTE_DIFF", listOf(op))
                    .onSuccess { _snackbarMessage.value = "Parche '${it.name}' guardado" }
                    .onFailure { _snackbarMessage.value = "Error: ${it.message}" }
            }
            null
        } catch (e: Exception) {
            e.message ?: "Hexadecimal inválido."
        }
    }

    fun createTitlePatch(game: GameEntity, newTitle: String) {
        if (newTitle.isBlank()) return
        viewModelScope.launch {
            repository.createBootTitlePatchForGame(game, newTitle)
                .onSuccess { _snackbarMessage.value = "Parche de título creado para ${game.gameId}" }
                .onFailure { _snackbarMessage.value = "Error: ${it.message}" }
        }
    }

    fun queuePatchApply(game: GameEntity, patch: PatchPackageEntity) {
        _pendingPatchApply.value = PendingPatchApplyRequest(game, patch)
    }

    fun clearPendingPatchApply() { _pendingPatchApply.value = null }

    fun executePendingPatchApply(destUri: Uri) {
        val req = _pendingPatchApply.value ?: return
        _pendingPatchApply.value = null
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            val prefs = settings.value
            _operation.value = ActiveOperationState(true, "Preparando parche ${req.patch.format}…", 0.03f, canCancel = true)
            val result = repository.applyPatch(req.game, req.patch, destUri, prefs.strictOriginalByteCheck, prefs.bufferSizeKb) { stage, progress ->
                _operation.value = ActiveOperationState(true, stage, progress, canCancel = true)
            }
            _operation.value = ActiveOperationState()
            result.onSuccess { summary ->
                _lastPatchSummary.value = summary
                _snackbarMessage.value = "Copia reconstruida • CRC32 ${summary.outputCrc32Hex}"
            }.onFailure {
                _snackbarMessage.value = "Fallo al aplicar parche: ${it.message}"
            }
        }
    }

    // Mod Manager (Fase 12)
    fun createModPackage(manifest: ModManifest, profileName: String = "Default") {
        viewModelScope.launch {
            repository.createModManifest(manifest, profileName)
                .onSuccess { _snackbarMessage.value = "Mod '${it.name}' registrado en catálogo" }
                .onFailure { _snackbarMessage.value = "Error: ${it.message}" }
        }
    }

    fun importModManifest(uri: Uri) {
        viewModelScope.launch {
            repository.importModManifestUri(uri)
                .onSuccess { _snackbarMessage.value = "Manifiesto '${it.name}' importado" }
                .onFailure { _snackbarMessage.value = "Manifiesto inválido: ${it.message}" }
        }
    }

    fun exportModManifest(mod: ModificationEntity, destUri: Uri) {
        viewModelScope.launch {
            repository.exportModManifestUri(mod, destUri)
                .onSuccess { _snackbarMessage.value = "Manifiesto exportado" }
                .onFailure { _snackbarMessage.value = "Error exportando: ${it.message}" }
        }
    }

    fun toggleModEnabled(mod: ModificationEntity) {
        viewModelScope.launch { repository.setModEnabled(mod.id, !mod.enabled) }
    }

    fun deleteMod(mod: ModificationEntity) {
        viewModelScope.launch { repository.deleteMod(mod.id, mod.name) }
    }

    fun markBackupRestored(backup: BackupEntity) {
        viewModelScope.launch {
            repository.markBackupRestored(backup.id)
            _snackbarMessage.value = "Checkpoint '${backup.label}' marcado como restaurado"
        }
    }

    // Texture Editor (Fase 13)
    fun loadTextureUri(uri: Uri, asReplacement: Boolean = false) {
        viewModelScope.launch {
            repository.loadTextureFromUri(uri)
                .onSuccess { (name, tex) ->
                    if (asReplacement) {
                        val orig = _originalTexture.value
                        val mismatch = orig?.let { TextureEngine.validateReplacementCompatibility(it, tex) }
                        if (mismatch != null) {
                            _textureError.value = mismatch
                            _snackbarMessage.value = mismatch
                        } else {
                            _textureError.value = null
                            _replacementTexture.value = tex
                            _snackbarMessage.value = "Textura de reemplazo validada (${tex.width}x${tex.height})"
                        }
                    } else {
                        _loadedTextureName.value = name
                        _originalTexture.value = tex
                        _replacementTexture.value = null
                        _textureError.value = null
                        _snackbarMessage.value = "Textura decodificada: ${tex.sourceFormat} (${tex.width}x${tex.height})"
                    }
                }
                .onFailure { err ->
                    _textureError.value = err.message
                    _snackbarMessage.value = "Error de textura: ${err.message}"
                }
        }
    }

    fun loadTextureFromIso(game: GameEntity, file: GameFileEntity) {
        viewModelScope.launch {
            repository.loadTextureFromIsoFile(game, file)
                .onSuccess { (name, tex) ->
                    _loadedTextureName.value = name
                    _originalTexture.value = tex
                    _replacementTexture.value = null
                    _textureError.value = null
                }
                .onFailure { _snackbarMessage.value = "No se pudo abrir textura: ${it.message}" }
        }
    }

    fun exportActiveTexture(format: String, destUri: Uri) {
        val tex = _replacementTexture.value ?: _originalTexture.value ?: return
        viewModelScope.launch {
            repository.exportTexture(tex, format, destUri)
                .onSuccess { bytes -> _snackbarMessage.value = "Textura $format exportada (${BinaryUtils.formatBytes(bytes.toLong())})" }
                .onFailure { _snackbarMessage.value = "Error exportando textura: ${it.message}" }
        }
    }

    // 3D Model Editor (Fase 14)
    fun loadModelUri(uri: Uri, asReplacement: Boolean = false) {
        viewModelScope.launch {
            repository.loadModelFromUri(uri)
                .onSuccess { mesh ->
                    if (asReplacement) {
                        _replacementModel.value = mesh
                        _snackbarMessage.value = "Modelo reemplazo cargado (${mesh.vertexCount} v)"
                    } else {
                        _originalModel.value = mesh
                        _replacementModel.value = null
                        _snackbarMessage.value = "Modelo analizado: ${mesh.sourceFormat} (${mesh.vertexCount} v / ${mesh.polygonCount} tris)"
                    }
                }
                .onFailure { _snackbarMessage.value = "Error 3D: ${it.message}" }
        }
    }

    fun exportModelObj(destUri: Uri) {
        val mesh = _replacementModel.value ?: _originalModel.value ?: return
        viewModelScope.launch {
            repository.exportModelObj(mesh, destUri)
                .onSuccess { _snackbarMessage.value = "Modelo OBJ exportado" }
                .onFailure { _snackbarMessage.value = "Error exportando OBJ: ${it.message}" }
        }
    }

    // Audio Editor (Fase 16)
    fun loadAudioUri(uri: Uri) {
        viewModelScope.launch {
            repository.loadAudioFromUri(uri)
                .onSuccess { (name, audio) ->
                    _loadedAudioName.value = name
                    _originalAudio.value = audio
                    _modifiedAudio.value = audio
                    _snackbarMessage.value = "Audio decodificado: ${audio.sourceFormat} (${audio.sampleRate} Hz)"
                }
                .onFailure { _snackbarMessage.value = "Error de audio: ${it.message}" }
        }
    }

    fun applyAudioGain(gain: Float) {
        val orig = _originalAudio.value ?: return
        _modifiedAudio.value = AudioEngine.applyVolumeScale(orig, gain)
    }

    fun toggleAudioPlayback() {
        val audio = _modifiedAudio.value ?: _originalAudio.value ?: return
        if (_isPlayingAudio.value) {
            AudioEngine.stopPlayback()
            _isPlayingAudio.value = false
        } else {
            AudioEngine.playPcm(audio)
            _isPlayingAudio.value = true
        }
    }

    fun stopAudio() {
        AudioEngine.stopPlayback()
        _isPlayingAudio.value = false
    }

    fun exportActiveAudio(format: String, destUri: Uri) {
        val audio = _modifiedAudio.value ?: _originalAudio.value ?: return
        viewModelScope.launch {
            repository.exportAudio(audio, format, destUri)
                .onSuccess { _snackbarMessage.value = "Audio $format exportado" }
                .onFailure { _snackbarMessage.value = "Error exportando audio: ${it.message}" }
        }
    }

    fun resampleAudio(targetSampleRate: Int) {
        val base = _modifiedAudio.value ?: _originalAudio.value ?: return
        _modifiedAudio.value = AudioEngine.resampleToRate(base, targetSampleRate)
        _snackbarMessage.value = "Audio remuestreado a $targetSampleRate Hz"
    }

    fun resizeReplacementTextureToOriginal() {
        val orig = _originalTexture.value ?: return
        val repl = _replacementTexture.value ?: return
        _replacementTexture.value = TextureEngine.resizeToDimensions(repl, orig.width, orig.height, orig.gcFormat)
        _textureError.value = null
        _snackbarMessage.value = "Textura ajustada a ${orig.width}×${orig.height} px"
    }

    // Fases 17–18: Inspect Wii ISO
    fun inspectWiiDisc(uri: Uri) {
        viewModelScope.launch {
            repository.inspectWiiDiscUri(uri)
                .onSuccess { rep ->
                    _lastWiiReport.value = rep
                    _snackbarMessage.value = "Wii detectada: ${rep.internalTitle} (${rep.partitions.size} partición(es))"
                }
                .onFailure { _snackbarMessage.value = "Error Wii: ${it.message}" }
        }
    }

    // Fase 20: Stage file replacement
    fun stageFileReplacement(game: GameEntity, target: GameFileEntity, replacementUri: Uri) {
        viewModelScope.launch {
            repository.stageFileReplacement(game, target, replacementUri)
                .onSuccess { stage ->
                    _stagedReplacements.value = _stagedReplacements.value
                        .filterNot { it.fileEntry.indexInFst == stage.fileEntry.indexInFst } + stage
                    _snackbarMessage.value = "Listo en ISO Builder Pro: ${target.name}"
                }
                .onFailure { _snackbarMessage.value = "Reemplazo rechazado: ${it.message}" }
        }
    }

    fun removeStagedReplacement(fstIndex: Int) {
        _stagedReplacements.value = _stagedReplacements.value.filterNot { it.fileEntry.indexInFst == fstIndex }
    }

    fun clearBuilderQueue() {
        _stagedReplacements.value = emptyList()
        _stagedHeaderOps.value = emptyList()
    }

    // Fase 25: Parameter Editor actions
    fun loadGameHeaderParams(game: GameEntity) {
        viewModelScope.launch {
            repository.loadGameHeaderInfo(game)
                .onSuccess { hdr ->
                    _parameterSourceLabel.value = "Boot Header"
                    _parameters.value = ParameterEditorEngine.fromGameCubeHeader(hdr)
                    _snackbarMessage.value = "Parámetros Boot Header cargados (${hdr.gameId})"
                }
                .onFailure { _snackbarMessage.value = "Error cargando header: ${it.message}" }
        }
    }

    fun importConfigFile(uri: Uri) {
        viewModelScope.launch {
            repository.readConfigText(uri)
                .onSuccess { (name, text) ->
                    val parsed = ParameterEditorEngine.parseStructuredConfig(name, text)
                    _parameterSourceLabel.value = name
                    _parameters.value = parsed
                    _snackbarMessage.value = "${parsed.size} parámetros leídos de $name"
                }
                .onFailure { _snackbarMessage.value = "Error de config: ${it.message}" }
        }
    }

    fun updateParameter(key: String, newValue: String) {
        val currentList = _parameters.value
        val target = currentList.firstOrNull { it.key == key } ?: return
        val oldVal = target.currentValue
        if (oldVal == newValue) return
        _parameters.value = currentList.map { if (it.key == key) it.copy(currentValue = newValue) else it }
        _parameterHistory.value = listOf(ParameterChangeRecord(key, oldVal, newValue)) + _parameterHistory.value.take(49)
    }

    fun restoreAllParameters() {
        _parameters.value = _parameters.value.map { it.copy(currentValue = it.originalValue) }
        _snackbarMessage.value = "Todos los parámetros restaurados al valor original."
    }

    fun stageHeaderParamsToBuilder() {
        try {
            val ops = ParameterEditorEngine.buildBootHeaderPatchOps(_parameters.value)
            _stagedHeaderOps.value = ops
            _snackbarMessage.value = "${ops.size} edición(es) de cabecera enviadas a ISO Builder Pro"
        } catch (e: Exception) {
            _snackbarMessage.value = e.message ?: "Corrige los parámetros inválidos."
        }
    }

    fun exportParametersJson(destUri: Uri) {
        viewModelScope.launch {
            val json = ParameterEditorEngine.exportConfigJson(_parameters.value)
            repository.exportConfigText(destUri, json)
                .onSuccess { _snackbarMessage.value = "Configuración JSON exportada" }
                .onFailure { _snackbarMessage.value = "Error exportando JSON: ${it.message}" }
        }
    }

    // Fase 28: ISO Builder Pro rebuild
    fun rebuildIso(game: GameEntity, destUri: Uri) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            val start = System.currentTimeMillis()
            _operation.value = ActiveOperationState(true, "Preparando ISO Builder Pro…", 0.02f, canCancel = true, elapsedMs = 0L)
            val result = repository.rebuildIsoToUri(
                game = game,
                destUri = destUri,
                replacements = _stagedReplacements.value,
                headerOps = _stagedHeaderOps.value,
                bufferSizeKb = settings.value.bufferSizeKb
            ) { stage, progress ->
                _operation.value = ActiveOperationState(true, stage, progress, canCancel = true, elapsedMs = System.currentTimeMillis() - start)
            }
            _operation.value = ActiveOperationState()
            result.onSuccess { res ->
                _lastBuildResult.value = res
                _snackbarMessage.value = "ISO reconstruida y verificada • CRC32 ${res.outputCrc32Hex}"
            }.onFailure {
                _snackbarMessage.value = "Reconstrucción fallida: ${it.message}"
            }
        }
    }

    // Fase 29: Nintendont USB export
    fun exportGameToNintendontUsb(game: GameEntity, usbTreeUri: Uri, customFolderTitle: String?) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            val start = System.currentTimeMillis()
            _operation.value = ActiveOperationState(true, "Preparando exportación USB Nintendont…", 0.02f, canCancel = true, elapsedMs = 0L)
            val result = repository.exportToNintendontUsb(
                game = game,
                usbTreeUri = usbTreeUri,
                customFolderTitle = customFolderTitle,
                bufferSizeKb = settings.value.bufferSizeKb
            ) { stage, progress ->
                _operation.value = ActiveOperationState(true, stage, progress, canCancel = true, elapsedMs = System.currentTimeMillis() - start)
            }
            _operation.value = ActiveOperationState()
            result.onSuccess { res ->
                _lastNintendontExport.value = res
                _snackbarMessage.value = "Exportado para Nintendont: ${res.exportedPathLabel}"
            }.onFailure {
                _snackbarMessage.value = "Error USB Nintendont: ${it.message}"
            }
        }
    }

    // Library / Tools / History / Settings
    fun deleteGame(game: GameEntity) {
        viewModelScope.launch {
            repository.deleteGame(game.id, "${game.gameId} (${game.fileName})")
            if (_selectedGameId.value == game.id) {
                _selectedGameId.value = null
                _activeDolInfo.value = null
                _hexLines.value = emptyList()
                _characterGroups.value = emptyList()
            }
            _snackbarMessage.value = "ISO eliminado del catálogo"
        }
    }

    fun deletePatch(patch: PatchPackageEntity) {
        viewModelScope.launch { repository.deletePatch(patch.id, patch.name) }
    }

    fun runStandaloneChecksum(uri: Uri) {
        viewModelScope.launch {
            _operation.value = ActiveOperationState(true, "Calculando checksum…", 0.05f, canCancel = false)
            val result = repository.hashStandaloneFile(uri, settings.value.bufferSizeKb) { p ->
                _operation.value = ActiveOperationState(true, "Calculando checksum…", p, canCancel = false)
            }
            _operation.value = ActiveOperationState()
            result.onSuccess { _toolHashResult.value = it }
                .onFailure { _snackbarMessage.value = "Error: ${it.message}" }
        }
    }

    fun runBinaryDiff(leftUri: Uri, rightUri: Uri) {
        viewModelScope.launch {
            _operation.value = ActiveOperationState(true, "Comparando archivos…", 0.05f, canCancel = false)
            val result = repository.compareStandaloneFiles(leftUri, rightUri, settings.value.bufferSizeKb) { p ->
                _operation.value = ActiveOperationState(true, "Comparando archivos…", p, canCancel = false)
            }
            _operation.value = ActiveOperationState()
            result.onSuccess { _toolDiffResult.value = it }
                .onFailure { _snackbarMessage.value = "Error: ${it.message}" }
        }
    }

    fun saveDiffAsPatch(diff: BinaryDiffSummary, name: String, targetGameId: String) {
        if (diff.diffSegments.isEmpty()) return
        val ops = diff.diffSegments.map {
            PatchByteOp(it.offset, it.leftBytes, it.rightBytes, "Diff ${diff.leftName} -> ${diff.rightName}")
        }
        viewModelScope.launch {
            repository.createCustomPatch(name.ifBlank { "Diff" }, "Generado por Binary Diff (${ops.size} ops)", targetGameId, "BYTE_DIFF", ops, "Binary Diff Tool")
                .onSuccess { _snackbarMessage.value = "Parche '${it.name}' guardado" }
        }
    }

    fun markErrorResolved(id: Long) { viewModelScope.launch { repository.markErrorResolved(id) } }
    fun clearResolvedErrors() { viewModelScope.launch { repository.clearResolvedErrors() } }
    fun clearAllErrors() { viewModelScope.launch { repository.clearAllErrors() } }
    fun clearHistory() { viewModelScope.launch { repository.clearHistory() } }
    fun clearFstCache() { viewModelScope.launch { repository.clearFstCache() } }

    fun exportErrorLog(destUri: Uri) {
        viewModelScope.launch {
            repository.exportErrorLogToUri(destUri, errorLogs.value)
                .onSuccess { _snackbarMessage.value = "Log exportado ($it entradas)" }
        }
    }

    fun setAutoHash(enabled: Boolean) { viewModelScope.launch { repository.preferences.setAutoHash(enabled) } }
    fun setStrictCheck(enabled: Boolean) { viewModelScope.launch { repository.preferences.setStrictOriginalByteCheck(enabled) } }
    fun setUppercaseHex(enabled: Boolean) { viewModelScope.launch { repository.preferences.setUppercaseHex(enabled) } }
    fun setBufferSizeKb(kb: Int) { viewModelScope.launch { repository.preferences.setBufferSizeKb(kb) } }
    fun setCacheFst(enabled: Boolean) { viewModelScope.launch { repository.preferences.setCacheFst(enabled) } }

    override fun onCleared() {
        super.onCleared()
        AudioEngine.stopPlayback()
    }

    class Factory(private val repository: StudioRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = StudioViewModel(repository) as T
    }
}
