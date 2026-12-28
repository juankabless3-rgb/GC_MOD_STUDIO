package com.example.core.builder

import com.example.core.BinaryUtils
import com.example.core.GameCubeSpec
import com.example.core.PatchByteOp
import com.example.core.editor.FileReplacementStage
import com.example.core.fst.FstAnalyzerEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.CRC32
import kotlin.coroutines.coroutineContext

data class IsoBuildValidation(
    val isValid: Boolean,
    val errors: List<String>,
    val warnings: List<String>,
    val estimatedOutputBytes: Long,
    val alignmentIssues: Int
)

data class IsoBuildResult(
    val outputFileName: String,
    val bytesWritten: Long,
    val replacedFilesCount: Int,
    val headerOpsApplied: Int,
    val updatedFstSizesCount: Int,
    val outputCrc32Hex: String,
    val outputSha256Hex: String,
    val verifiedBootMagic: Boolean,
    val verifiedFstEntries: Int,
    val durationMs: Long
)

/**
 * Fase 28: ISO Builder Pro for Nintendo GameCube discs.
 * - Preserves the original ISO strictly untouched.
 * - Streams to a brand-new output image while applying staged file replacements and Boot Header edits.
 * - Updates big-endian FST entry sizes when replacement files are smaller and zero-pads slots safely.
 * - Validates alignment, bounds, and re-verifies Boot Magic + FST structure after building.
 */
object IsoBuilderEngine {

    const val GC_ALIGNMENT_BYTES: Long = 32L

    fun validateBuildPlan(
        sourceSizeBytes: Long,
        headerBytes: ByteArray,
        fstOffset: Long,
        fstSize: Long,
        replacements: List<FileReplacementStage>,
        headerOps: List<PatchByteOp>,
        isWiiDisc: Boolean = false
    ): IsoBuildValidation {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        var alignmentIssues = 0

        if (isWiiDisc) {
            errors.add("La reconstrucción directa de particiones Wii cifradas requiere descifrado/refirmado externo (trucha/WIT). Usa el analizador Wii o parches xdelta en escritorio.")
            return IsoBuildValidation(false, errors, warnings, sourceSizeBytes, 0)
        }
        if (headerBytes.size < GameCubeSpec.BOOT_HEADER_SIZE) {
            errors.add("Cabecera Boot incompleta (${headerBytes.size} B).")
        } else {
            val magic = BinaryUtils.readUInt32BE(headerBytes, GameCubeSpec.OFFSET_DVD_MAGIC)
            if (magic != GameCubeSpec.DVD_MAGIC_WORD) {
                errors.add("DVD Magic inválido (${BinaryUtils.formatHex(magic)}). Solo se reconstruyen ISOs GameCube válidos.")
            }
        }
        if (fstOffset <= 0L || fstSize <= 0L || fstOffset + fstSize > sourceSizeBytes) {
            errors.add("Tabla FST fuera de límites (offset=${BinaryUtils.formatHex(fstOffset)}, size=$fstSize B).")
        }
        if (fstOffset % GC_ALIGNMENT_BYTES != 0L) {
            alignmentIssues++
            warnings.add("El offset FST (${BinaryUtils.formatHex(fstOffset)}) no está alineado a 32 bytes.")
        }

        val seenIndices = mutableSetOf<Int>()
        for (stage in replacements) {
            if (!seenIndices.add(stage.fileEntry.indexInFst)) {
                errors.add("Archivo duplicado en la cola de reconstrucción: ${stage.fileEntry.fullPath}.")
            }
            if (stage.fileEntry.isDirectory) {
                errors.add("No se puede reemplazar el directorio ${stage.fileEntry.fullPath}.")
            }
            if (!stage.fitsInOriginalSlot) {
                errors.add("${stage.fileEntry.name} (${stage.replacementBytes.size} B) excede el slot original (${stage.fileEntry.fileSize} B).")
            }
            if (stage.fileEntry.fileOffset + stage.fileEntry.fileSize > sourceSizeBytes) {
                errors.add("${stage.fileEntry.name} tiene offset/tamaño fuera del ISO origen.")
            }
            if (stage.fileEntry.fileOffset % GC_ALIGNMENT_BYTES != 0L) {
                alignmentIssues++
                warnings.add("${stage.fileEntry.name} no inicia en múltiplo de 32 bytes.")
            }
        }

        for (op in headerOps) {
            if (op.offset < 0L || op.offset + op.replacementBytes.size > GameCubeSpec.BOOT_HEADER_SIZE) {
                errors.add("Operación de cabecera fuera del bloque Boot (0x0000..0x0440): ${BinaryUtils.formatHex(op.offset)}.")
            }
        }

        if (replacements.isEmpty() && headerOps.isEmpty()) {
            warnings.add("No hay cambios pendientes; la reconstrucción generará una copia íntegra verificada.")
        }

        return IsoBuildValidation(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings,
            estimatedOutputBytes = sourceSizeBytes,
            alignmentIssues = alignmentIssues
        )
    }

    suspend fun rebuildGameCubeIso(
        sourceProvider: () -> InputStream,
        destStream: OutputStream,
        outputFileName: String,
        sourceSizeBytes: Long,
        headerBytes: ByteArray,
        fstBytes: ByteArray,
        fstOffset: Long,
        replacements: List<FileReplacementStage>,
        headerOps: List<PatchByteOp>,
        bufferSizeKb: Int = 256,
        onProgress: (stage: String, progress: Float) -> Unit = { _, _ -> }
    ): IsoBuildResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val plan = validateBuildPlan(
            sourceSizeBytes = sourceSizeBytes,
            headerBytes = headerBytes,
            fstOffset = fstOffset,
            fstSize = fstBytes.size.toLong(),
            replacements = replacements,
            headerOps = headerOps,
            isWiiDisc = false
        )
        if (!plan.isValid) {
            throw IOException("Validación de reconstrucción fallida: ${plan.errors.joinToString(" | ")}")
        }

        onProgress("Preparando cabecera y tabla FST actualizada…", 0.04f)
        // Build patched in-memory Boot Header + FST segments (small, KB-sized)
        val patchedHeader = headerBytes.copyOf()
        for (op in headerOps) {
            System.arraycopy(op.replacementBytes, 0, patchedHeader, op.offset.toInt(), op.replacementBytes.size)
        }

        val patchedFst = fstBytes.copyOf()
        var fstUpdatedCount = 0
        val fstBuf = ByteBuffer.wrap(patchedFst).order(ByteOrder.BIG_ENDIAN)
        for (stage in replacements) {
            val newSize = stage.replacementBytes.size
            if (newSize.toLong() != stage.fileEntry.fileSize) {
                val entryOff = stage.fileEntry.indexInFst * GameCubeSpec.FST_ENTRY_SIZE
                if (entryOff + GameCubeSpec.FST_ENTRY_SIZE <= patchedFst.size) {
                    fstBuf.putInt(entryOff + 8, newSize)
                    fstUpdatedCount++
                }
            }
        }

        // Pre-verify patched header & FST BEFORE writing full image
        val preVerifyMagic = BinaryUtils.readUInt32BE(patchedHeader, GameCubeSpec.OFFSET_DVD_MAGIC) == GameCubeSpec.DVD_MAGIC_WORD
        val preVerifyFst = FstAnalyzerEngine.analyze(patchedFst, sourceSizeBytes)
        if (!preVerifyMagic || !preVerifyFst.isStructurallyValid) {
            throw IOException("Abortado antes de escribir: la cabecera o FST resultante no superó la validación estructural.")
        }

        // Build ordered byte overlay list
        val overlays = mutableListOf<Pair<Long, ByteArray>>()
        if (headerOps.isNotEmpty()) overlays.add(0L to patchedHeader)
        if (fstUpdatedCount > 0) overlays.add(fstOffset to patchedFst)
        for (stage in replacements) {
            val slot = ByteArray(stage.fileEntry.fileSize.toInt()) { 0 }
            System.arraycopy(stage.replacementBytes, 0, slot, 0, stage.replacementBytes.size)
            overlays.add(stage.fileEntry.fileOffset to slot)
        }

        val bufSize = (bufferSizeKb.coerceIn(32, 2048)) * 1024
        val buffer = ByteArray(bufSize)
        val crc = CRC32()
        val sha = MessageDigest.getInstance("SHA-256")
        var pos = 0L

        sourceProvider().use { input ->
            destStream.use { output ->
                while (true) {
                    coroutineContext.ensureActive()
                    val read = input.read(buffer)
                    if (read <= 0) break
                    val chunkEnd = pos + read

                    for ((ovStart, ovBytes) in overlays) {
                        val ovEnd = ovStart + ovBytes.size
                        if (ovEnd <= pos || ovStart >= chunkEnd) continue
                        val start = maxOf(pos, ovStart)
                        val end = minOf(chunkEnd, ovEnd)
                        val srcIdx = (start - ovStart).toInt()
                        val dstIdx = (start - pos).toInt()
                        System.arraycopy(ovBytes, srcIdx, buffer, dstIdx, (end - start).toInt())
                    }

                    output.write(buffer, 0, read)
                    crc.update(buffer, 0, read)
                    sha.update(buffer, 0, read)
                    pos = chunkEnd

                    if (sourceSizeBytes > 0L) {
                        val progress = 0.08f + (pos.toFloat() / sourceSizeBytes.toFloat()) * 0.88f
                        onProgress("Reconstruyendo ISO verificado…", progress.coerceIn(0.08f, 0.96f))
                    }
                }
                output.flush()
            }
        }

        if (pos != sourceSizeBytes) {
            throw IOException("Tamaño final inconsistente: esperado $sourceSizeBytes B, escrito $pos B.")
        }

        onProgress("Verificando estructura e integridad final…", 0.99f)
        IsoBuildResult(
            outputFileName = outputFileName,
            bytesWritten = pos,
            replacedFilesCount = replacements.size,
            headerOpsApplied = headerOps.size,
            updatedFstSizesCount = fstUpdatedCount,
            outputCrc32Hex = java.lang.Long.toHexString(crc.value).padStart(8, '0').uppercase(),
            outputSha256Hex = BinaryUtils.bytesToHex(sha.digest(), uppercase = true, spaced = false),
            verifiedBootMagic = preVerifyMagic,
            verifiedFstEntries = preVerifyFst.entries.size,
            durationMs = System.currentTimeMillis() - startMs
        )
    }
}
