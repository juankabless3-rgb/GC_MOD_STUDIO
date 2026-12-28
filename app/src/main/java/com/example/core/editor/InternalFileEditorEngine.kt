package com.example.core.editor

import com.example.data.local.GameFileEntity
import java.io.IOException
import java.security.MessageDigest

data class FileReplacementStage(
    val fileEntry: GameFileEntity,
    val replacementFileName: String,
    val replacementBytes: ByteArray,
    val originalHeaderSha256: String,
    val replacementSha256: String,
    val padRemainderWithZero: Boolean = true,
    val stagedAt: Long = System.currentTimeMillis()
) {
    val sizeDeltaBytes: Long get() = replacementBytes.size.toLong() - fileEntry.fileSize
    val fitsInOriginalSlot: Boolean get() = replacementBytes.size.toLong() <= fileEntry.fileSize
}

data class ReplacementValidationResult(
    val isValid: Boolean,
    val errors: List<String>,
    val warnings: List<String>,
    val sizeDeltaBytes: Long,
    val differingBytesCount: Int
)

/**
 * Fase 20: Internal File Editor validator and staging helper.
 * Never mutates the original ISO; stages verified replacements for ISO Builder Pro.
 */
object InternalFileEditorEngine {

    fun validateReplacement(
        target: GameFileEntity,
        originalBytes: ByteArray?,
        replacementName: String,
        replacementBytes: ByteArray,
        allowSizeShrink: Boolean = true
    ): ReplacementValidationResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (target.isDirectory) {
            errors.add("No se puede sustituir un directorio ('${target.fullPath}').")
        }
        if (target.isOutOfBounds || target.isCorrupt) {
            errors.add("La entrada FST objetivo está dañada o fuera de límites.")
        }
        if (replacementBytes.isEmpty()) {
            errors.add("El archivo de reemplazo está vacío (0 bytes).")
        }
        val delta = replacementBytes.size.toLong() - target.fileSize
        if (delta > 0L) {
            errors.add(
                "El reemplazo (${replacementBytes.size} B) supera el espacio asignado en FST (${target.fileSize} B) " +
                    "por +$delta B. Redimensiona/comprime el recurso para evitar corromper offsets vecinos."
            )
        } else if (delta < 0L) {
            if (!allowSizeShrink) {
                errors.add("El tamaño no coincide exactamente con el original (${target.fileSize} B).")
            } else {
                warnings.add("El reemplazo es ${-delta} B menor que el original; el espacio sobrante se rellenará con 0x00 y se actualizará el tamaño FST en la reconstrucción.")
            }
        }

        val targetExt = target.extension.lowercase()
        val replExt = replacementName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
        if (targetExt.isNotEmpty() && replExt.isNotEmpty() && targetExt != replExt) {
            warnings.add("Extensión diferente: original '.$targetExt' vs reemplazo '.$replExt'. Verifica compatibilidad interna del juego.")
        }

        var diffCount = 0
        if (originalBytes != null) {
            val minLen = minOf(originalBytes.size, replacementBytes.size)
            for (i in 0 until minLen) {
                if (originalBytes[i] != replacementBytes[i]) diffCount++
            }
            diffCount += kotlin.math.abs(originalBytes.size - replacementBytes.size)
            if (diffCount == 0) {
                warnings.add("El contenido binario es idéntico al archivo original (0 bytes distintos).")
            }
        }

        return ReplacementValidationResult(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings,
            sizeDeltaBytes = delta,
            differingBytesCount = diffCount
        )
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return buildString(digest.size * 2) {
            for (b in digest) {
                append(((b.toInt() and 0xFF) ushr 4).toString(16))
                append((b.toInt() and 0x0F).toString(16))
            }
        }.uppercase()
    }

    fun createStage(
        target: GameFileEntity,
        originalBytes: ByteArray?,
        replacementName: String,
        replacementBytes: ByteArray
    ): FileReplacementStage {
        val validation = validateReplacement(target, originalBytes, replacementName, replacementBytes)
        if (!validation.isValid) {
            throw IOException(validation.errors.joinToString(" "))
        }
        return FileReplacementStage(
            fileEntry = target,
            replacementFileName = replacementName,
            replacementBytes = replacementBytes,
            originalHeaderSha256 = originalBytes?.let(::sha256Hex).orEmpty(),
            replacementSha256 = sha256Hex(replacementBytes)
        )
    }
}
