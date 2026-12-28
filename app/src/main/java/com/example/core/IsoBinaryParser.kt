package com.example.core

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.example.core.fst.FstAnalyzerEngine
import com.example.core.recognition.GameRecognitionEngine
import com.example.core.resources.CompatibilityStatus
import com.example.core.resources.ResourceDetectionEngine
import com.example.data.local.GameFileEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.CRC32
import kotlin.coroutines.coroutineContext

/**
 * Fase 6: ISO_ENGINE — Independent Nintendo GameCube ISO/GCM Reader.
 * - Pure Storage Access Framework (SAF) URI streaming + random-access FileChannel
 * - Strict .iso / .gcm extension validation
 * - Cooperative coroutine cancellation and real progress telemetry
 * - Integrates GameRecognitionEngine (Fase 7), FstAnalyzerEngine (Fase 8),
 *   and ResourceDetectionEngine (Fase 10)
 * - Never loads the entire disc into RAM; never mutates original files.
 */
class IsoBinaryParser(private val contentResolver: ContentResolver) {

    companion object {
        val SUPPORTED_EXTENSIONS = setOf("iso", "gcm")
        const val MAX_SAFE_FST_BYTES = 32L * 1024L * 1024L
        const val MAX_DEEP_SIGNATURE_FILES = 150
    }

    fun queryFileMeta(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "archivo.iso"
        var size = -1L
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0 && !cursor.isNull(nameIdx)) name = cursor.getString(nameIdx)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
            }
        }
        if (size < 0L) {
            try {
                contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    if (pfd.statSize >= 0L) size = pfd.statSize
                }
            } catch (_: Exception) {
                // Keep size as 0 if provider does not expose fd statSize
            }
        }
        return name to maxOf(size, 0L)
    }

    fun isSupportedExtension(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
        return ext in SUPPORTED_EXTENSIONS
    }

    suspend fun analyzeIso(
        uri: Uri,
        computeChecksums: Boolean,
        bufferSizeKb: Int = 256,
        requireStrictExtension: Boolean = true,
        onProgress: (stage: String, progress: Float) -> Unit = { _, _ -> }
    ): IsoAnalysisReport = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val warnings = mutableListOf<String>()
        val (fileName, queriedSize) = queryFileMeta(uri)
        val ext = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase()

        if (requireStrictExtension && ext !in SUPPORTED_EXTENSIONS) {
            throw IOException(
                "Extensión no compatible ('.${ext.ifEmpty { "sin extensión" }}'). " +
                    "El importador solo acepta imágenes reales .iso o .gcm de Nintendo GameCube."
            )
        }

        val actualFileSize = if (queriedSize > 0L) queriedSize else determineStreamSize(uri)
        if (actualFileSize < GameCubeSpec.BOOT_HEADER_SIZE) {
            throw IOException(
                "Archivo inválido o demasiado pequeño (${BinaryUtils.formatBytes(actualFileSize)}). " +
                    "Se requieren al menos ${GameCubeSpec.BOOT_HEADER_SIZE} bytes para leer la cabecera GameCube."
            )
        }

        onProgress("ISO_ENGINE: leyendo cabecera Boot (0x0000 - 0x0440)…", 0.05f)
        val headerBytes = readBytesAt(uri, 0L, GameCubeSpec.BOOT_HEADER_SIZE)
        val header = parseBootHeader(headerBytes)
        val recognition = GameRecognitionEngine.recognize(header)

        var dolInfo: DolHeaderInfo? = null
        var fstEntries: List<GameFileEntity> = emptyList()
        var totalFolders = 0
        var totalFiles = 0
        var corruptCount = 0
        var outOfBoundsCount = 0
        var duplicateCount = 0
        var compatibleCount = 0

        if (!header.isValidMagic) {
            warnings.add(
                "Firma DVD Magic inválida: se leyó ${BinaryUtils.formatHex(header.magicWord)} " +
                    "en lugar de ${BinaryUtils.formatHex(GameCubeSpec.DVD_MAGIC_WORD)}."
            )
        } else {
            // DOL Header
            if (header.dolOffset > 0L && header.dolOffset + GameCubeSpec.DOL_HEADER_SIZE <= actualFileSize) {
                onProgress("ISO_ENGINE: analizando ejecutable main.dol…", 0.14f)
                val dolHeaderBytes = readBytesAt(uri, header.dolOffset, GameCubeSpec.DOL_HEADER_SIZE)
                dolInfo = parseDolHeader(header.dolOffset, dolHeaderBytes)
                if (header.dolOffset + dolInfo.computedTotalSize > actualFileSize) {
                    warnings.add("El tamaño declarado de main.dol excede la longitud física del ISO.")
                }
            } else {
                warnings.add("Offset de main.dol inválido o fuera de rango (${BinaryUtils.formatHex(header.dolOffset)}).")
            }

            // FST Analyzer Engine (Fase 8)
            if (header.fstOffset > 0L &&
                header.fstSize >= GameCubeSpec.FST_ENTRY_SIZE &&
                header.fstOffset <= actualFileSize - header.fstSize
            ) {
                if (header.fstSize <= MAX_SAFE_FST_BYTES) {
                    onProgress("FST_ANALYZER: interpretando tabla big-endian…", 0.24f)
                    val fstBytes = readBytesAt(uri, header.fstOffset, header.fstSize.toInt())
                    val fstResult = FstAnalyzerEngine.analyze(fstBytes, actualFileSize)
                    warnings.addAll(fstResult.warnings)
                    totalFolders = fstResult.totalFolders
                    totalFiles = fstResult.totalFiles
                    corruptCount = fstResult.corruptEntryCount
                    outOfBoundsCount = fstResult.outOfBoundsCount

                    // Resource Detection Engine (Fase 10) — inspect real binary signatures of files
                    onProgress("RESOURCE_DETECTOR: analizando firmas binarias…", 0.34f)
                    var inspectedCount = 0
                    val enriched = fstResult.entries.map { entry ->
                        coroutineContext.ensureActive()
                        if (entry.isDirectory || entry.isOutOfBounds || entry.fileSize <= 0L) {
                            entry
                        } else if (inspectedCount < MAX_DEEP_SIGNATURE_FILES) {
                            inspectedCount++
                            val sampleLen = minOf(entry.fileSize, 256L).toInt()
                            val sampleBytes = try {
                                readBytesAt(uri, entry.fileOffset, sampleLen)
                            } catch (_: Exception) {
                                ByteArray(0)
                            }
                            val match = ResourceDetectionEngine.inspectFile(entry.name, entry.fileSize, sampleBytes)
                            entry.copy(
                                detectedFormat = match.detectedFormat,
                                resourceCategory = match.category,
                                compatibilityStatus = match.compatibilityStatus,
                                compatibleTool = match.compatibleTool,
                                signatureHex = match.signatureHex
                            )
                        } else {
                            entry
                        }
                    }

                    fstEntries = ResourceDetectionEngine.annotateDuplicates(enriched)
                    duplicateCount = fstEntries.count { it.isDuplicate }
                    compatibleCount = fstEntries.count { !it.isDirectory && it.compatibilityStatus == CompatibilityStatus.COMPATIBLE }
                } else {
                    warnings.add("La tabla FST excede el límite seguro (${BinaryUtils.formatBytes(header.fstSize)}).")
                }
            } else {
                warnings.add("Tabla FST ausente o fuera de límites físicos del archivo.")
            }

            if (actualFileSize != GameCubeSpec.STANDARD_GCM_SIZE) {
                warnings.add(
                    "Tamaño no estándar (${BinaryUtils.formatBytes(actualFileSize)}). " +
                        "Un ISO completo sin recortar mide ${BinaryUtils.formatBytes(GameCubeSpec.STANDARD_GCM_SIZE)}."
                )
            }
        }

        var crc32Hex: String? = null
        var sha256Hex: String? = null
        if (computeChecksums) {
            val (crc, sha) = computeChecksums(uri, actualFileSize, bufferSizeKb) { p ->
                onProgress("Calculando CRC32 y SHA-256 por streams…", 0.42f + p * 0.56f)
            }
            crc32Hex = crc
            sha256Hex = sha
        }

        onProgress("Análisis finalizado.", 1f)
        IsoAnalysisReport(
            fileName = fileName,
            fileExtension = ext,
            fileSizeBytes = actualFileSize,
            header = header,
            recognition = recognition,
            dolInfo = dolInfo,
            fstEntries = fstEntries,
            totalFolders = totalFolders,
            totalFiles = totalFiles,
            corruptEntryCount = corruptCount,
            outOfBoundsCount = outOfBoundsCount,
            duplicateResourceCount = duplicateCount,
            compatibleResourceCount = compatibleCount,
            crc32Hex = crc32Hex,
            sha256Hex = sha256Hex,
            backendUsed = NativeIsoBridge.activeBackend,
            warnings = warnings,
            durationMs = System.currentTimeMillis() - startMs
        )
    }

    fun parseBootHeader(bytes: ByteArray): GameHeaderInfo {
        val gameCode = BinaryUtils.readNullTerminatedAscii(bytes, GameCubeSpec.OFFSET_GAME_CODE, 4).ifEmpty { "????" }
        val makerCode = BinaryUtils.readNullTerminatedAscii(bytes, GameCubeSpec.OFFSET_MAKER_CODE, 2).ifEmpty { "??" }
        val discNumber = if (bytes.size > GameCubeSpec.OFFSET_DISC_ID) (bytes[GameCubeSpec.OFFSET_DISC_ID].toInt() and 0xFF) + 1 else 1
        val version = if (bytes.size > GameCubeSpec.OFFSET_VERSION) bytes[GameCubeSpec.OFFSET_VERSION].toInt() and 0xFF else 0
        val audioStreaming = bytes.size > GameCubeSpec.OFFSET_AUDIO_STREAMING && bytes[GameCubeSpec.OFFSET_AUDIO_STREAMING].toInt() == 1
        val streamBufSize = if (bytes.size > GameCubeSpec.OFFSET_STREAM_BUFFER_SIZE) bytes[GameCubeSpec.OFFSET_STREAM_BUFFER_SIZE].toInt() and 0xFF else 0
        val magic = BinaryUtils.readUInt32BE(bytes, GameCubeSpec.OFFSET_DVD_MAGIC)
        val validMagic = NativeIsoBridge.verifyMagic(bytes)
        val title = BinaryUtils.readNullTerminatedAscii(bytes, GameCubeSpec.OFFSET_GAME_NAME, GameCubeSpec.GAME_NAME_MAX_LENGTH)
            .ifEmpty { "Sin título interno" }

        return GameHeaderInfo(
            gameCode = gameCode,
            makerCode = makerCode,
            gameId = "$gameCode$makerCode",
            discNumber = discNumber,
            version = version,
            audioStreaming = audioStreaming,
            streamBufferSize = streamBufSize,
            magicWord = magic,
            isValidMagic = validMagic,
            internalTitle = title,
            dolOffset = BinaryUtils.readUInt32BE(bytes, GameCubeSpec.OFFSET_DOL_OFFSET),
            fstOffset = BinaryUtils.readUInt32BE(bytes, GameCubeSpec.OFFSET_FST_OFFSET),
            fstSize = BinaryUtils.readUInt32BE(bytes, GameCubeSpec.OFFSET_FST_SIZE),
            fstMaxSize = BinaryUtils.readUInt32BE(bytes, GameCubeSpec.OFFSET_FST_MAX_SIZE),
            debugMonitorOffset = BinaryUtils.readUInt32BE(bytes, GameCubeSpec.OFFSET_DEBUG_MONITOR),
            userPosition = BinaryUtils.readUInt32BE(bytes, GameCubeSpec.OFFSET_USER_POSITION),
            userLength = BinaryUtils.readUInt32BE(bytes, GameCubeSpec.OFFSET_USER_LENGTH)
        )
    }

    fun parseDolHeader(baseOffset: Long, bytes: ByteArray): DolHeaderInfo {
        val sections = mutableListOf<DolSection>()
        var maxEnd = GameCubeSpec.DOL_HEADER_SIZE.toLong()

        for (i in 0 until 7) {
            val fileOff = BinaryUtils.readUInt32BE(bytes, i * 4)
            val loadAddr = BinaryUtils.readUInt32BE(bytes, 0x48 + i * 4)
            val size = BinaryUtils.readUInt32BE(bytes, 0x90 + i * 4)
            if (size > 0L) {
                sections.add(DolSection("Text $i", true, fileOff, loadAddr, size))
                maxEnd = maxOf(maxEnd, fileOff + size)
            }
        }
        for (i in 0 until 11) {
            val fileOff = BinaryUtils.readUInt32BE(bytes, 0x1C + i * 4)
            val loadAddr = BinaryUtils.readUInt32BE(bytes, 0x64 + i * 4)
            val size = BinaryUtils.readUInt32BE(bytes, 0xAC + i * 4)
            if (size > 0L) {
                sections.add(DolSection("Data $i", false, fileOff, loadAddr, size))
                maxEnd = maxOf(maxEnd, fileOff + size)
            }
        }

        val bssAddr = BinaryUtils.readUInt32BE(bytes, 0xD8)
        val bssSize = BinaryUtils.readUInt32BE(bytes, 0xDC)
        val entryPoint = BinaryUtils.readUInt32BE(bytes, 0xE0)
        return DolHeaderInfo(
            baseOffset = baseOffset,
            sections = sections,
            bssAddress = bssAddr,
            bssSize = bssSize,
            entryPoint = entryPoint,
            computedTotalSize = maxEnd
        )
    }

    suspend fun computeChecksums(
        uri: Uri,
        knownSize: Long,
        bufferSizeKb: Int = 256,
        onProgress: (Float) -> Unit = {}
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val crc = CRC32()
        val sha = MessageDigest.getInstance("SHA-256")
        val bufSize = (bufferSizeKb.coerceIn(32, 2048)) * 1024
        val buffer = ByteArray(bufSize)
        var readTotal = 0L

        contentResolver.openInputStream(uri)?.use { input ->
            while (true) {
                coroutineContext.ensureActive()
                val read = input.read(buffer)
                if (read <= 0) break
                crc.update(buffer, 0, read)
                sha.update(buffer, 0, read)
                readTotal += read
                if (knownSize > 0L) {
                    onProgress((readTotal.toFloat() / knownSize.toFloat()).coerceIn(0f, 1f))
                }
            }
        } ?: throw IOException("No se pudo abrir el flujo de lectura del archivo ISO.")

        val crcHex = java.lang.Long.toHexString(crc.value).padStart(8, '0').uppercase()
        val shaHex = BinaryUtils.bytesToHex(sha.digest(), uppercase = true, spaced = false)
        crcHex to shaHex
    }

    suspend fun readBytesAt(uri: Uri, offset: Long, length: Int): ByteArray = withContext(Dispatchers.IO) {
        if (offset < 0L || length <= 0) return@withContext ByteArray(0)
        // Prefer fast random-access FileChannel whenever the SAF provider exposes a seekable FD
        try {
            contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { fis ->
                    val channel = fis.channel
                    val fileSize = channel.size()
                    if (offset >= fileSize) return@withContext ByteArray(0)
                    val toRead = minOf(length.toLong(), fileSize - offset).toInt()
                    val buf = ByteBuffer.allocate(toRead)
                    var pos = offset
                    while (buf.hasRemaining()) {
                        val read = channel.read(buf, pos)
                        if (read <= 0) break
                        pos += read
                    }
                    return@withContext buf.array().copyOf(buf.position())
                }
            }
        } catch (_: Exception) {
            // Fall through to sequential stream skip for virtual providers
        }

        contentResolver.openInputStream(uri)?.use { input ->
            var remainingSkip = offset
            val skipBuf = ByteArray(16 * 1024)
            while (remainingSkip > 0L) {
                coroutineContext.ensureActive()
                val skipped = input.skip(remainingSkip)
                if (skipped > 0L) {
                    remainingSkip -= skipped
                } else {
                    val toRead = minOf(skipBuf.size.toLong(), remainingSkip).toInt()
                    val read = input.read(skipBuf, 0, toRead)
                    if (read <= 0) return@withContext ByteArray(0)
                    remainingSkip -= read
                }
            }
            val out = ByteArray(length)
            var total = 0
            while (total < length) {
                val read = input.read(out, total, length - total)
                if (read <= 0) break
                total += read
            }
            return@withContext out.copyOf(total)
        } ?: throw IOException("No se pudo abrir el archivo ISO para lectura binaria.")
    }

    suspend fun extractRangeToUri(
        sourceUri: Uri,
        destUri: Uri,
        offset: Long,
        size: Long,
        onProgress: (Float) -> Unit = {}
    ): Long = withContext(Dispatchers.IO) {
        if (offset < 0L || size < 0L) throw IOException("Rango de extracción inválido.")
        val buf = ByteArray(256 * 1024)
        var written = 0L

        contentResolver.openOutputStream(destUri)?.use { output ->
            contentResolver.openInputStream(sourceUri)?.use { input ->
                var remainingSkip = offset
                while (remainingSkip > 0L) {
                    coroutineContext.ensureActive()
                    val skipped = input.skip(remainingSkip)
                    if (skipped > 0L) {
                        remainingSkip -= skipped
                    } else {
                        val toRead = minOf(buf.size.toLong(), remainingSkip).toInt()
                        val r = input.read(buf, 0, toRead)
                        if (r <= 0) throw IOException("Offset fuera de rango (${BinaryUtils.formatHex(offset)}).")
                        remainingSkip -= r
                    }
                }
                var remaining = size
                while (remaining > 0L) {
                    coroutineContext.ensureActive()
                    val toRead = minOf(buf.size.toLong(), remaining).toInt()
                    val r = input.read(buf, 0, toRead)
                    if (r <= 0) break
                    output.write(buf, 0, r)
                    written += r
                    remaining -= r
                    if (size > 0L) {
                        onProgress((written.toFloat() / size.toFloat()).coerceIn(0f, 1f))
                    }
                }
                output.flush()
            } ?: throw IOException("No se pudo abrir el ISO origen.")
        } ?: throw IOException("No se pudo crear el archivo destino.")

        written
    }

    private fun determineStreamSize(uri: Uri): Long {
        return try {
            contentResolver.openInputStream(uri)?.use { input ->
                val buf = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val r = input.read(buf)
                    if (r <= 0) break
                    total += r
                }
                total
            } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }
}
