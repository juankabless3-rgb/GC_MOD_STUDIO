package com.example.core

import com.example.core.recognition.GameRecognitionResult
import com.example.data.local.GameFileEntity

enum class EngineBackend(val displayName: String, val badge: String) {
    NATIVE_NDK("C++ NDK Nativo (ARM/x86)", "NDK"),
    KOTLIN_JVM("ISO_ENGINE JVM (Byte-Exact)", "JVM")
}

data class DolSection(
    val label: String,
    val isText: Boolean,
    val fileOffset: Long,
    val loadAddress: Long,
    val size: Long
)

data class DolHeaderInfo(
    val baseOffset: Long,
    val sections: List<DolSection>,
    val bssAddress: Long,
    val bssSize: Long,
    val entryPoint: Long,
    val computedTotalSize: Long
)

data class GameHeaderInfo(
    val gameCode: String,
    val makerCode: String,
    val gameId: String,
    val discNumber: Int,
    val version: Int,
    val audioStreaming: Boolean,
    val streamBufferSize: Int,
    val magicWord: Long,
    val isValidMagic: Boolean,
    val internalTitle: String,
    val dolOffset: Long,
    val fstOffset: Long,
    val fstSize: Long,
    val fstMaxSize: Long,
    val debugMonitorOffset: Long,
    val userPosition: Long,
    val userLength: Long
)

data class IsoAnalysisReport(
    val fileName: String,
    val fileExtension: String,
    val fileSizeBytes: Long,
    val header: GameHeaderInfo,
    val recognition: GameRecognitionResult,
    val dolInfo: DolHeaderInfo?,
    val fstEntries: List<GameFileEntity>,
    val totalFolders: Int,
    val totalFiles: Int,
    val corruptEntryCount: Int,
    val outOfBoundsCount: Int,
    val duplicateResourceCount: Int,
    val compatibleResourceCount: Int,
    val crc32Hex: String?,
    val sha256Hex: String?,
    val backendUsed: EngineBackend,
    val warnings: List<String>,
    val durationMs: Long
)

data class PatchByteOp(
    val offset: Long,
    val originalBytes: ByteArray?,
    val replacementBytes: ByteArray,
    val note: String = ""
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PatchByteOp) return false
        return offset == other.offset &&
            originalBytes.contentEquals(other.originalBytes) &&
            replacementBytes.contentEquals(other.replacementBytes) &&
            note == other.note
    }

    override fun hashCode(): Int {
        var result = offset.hashCode()
        result = 31 * result + (originalBytes?.contentHashCode() ?: 0)
        result = 31 * result + replacementBytes.contentHashCode()
        result = 31 * result + note.hashCode()
        return result
    }
}

data class PatchApplySummary(
    val outputFileName: String,
    val formatUsed: String,
    val bytesWritten: Long,
    val operationsApplied: Int,
    val outputCrc32Hex: String,
    val outputSha256Hex: String,
    val durationMs: Long
)

data class BinaryDiffEntry(
    val offset: Long,
    val leftBytes: ByteArray,
    val rightBytes: ByteArray
)

data class BinaryDiffSummary(
    val leftName: String,
    val rightName: String,
    val comparedBytes: Long,
    val sizeMismatch: Boolean,
    val leftSize: Long,
    val rightSize: Long,
    val diffSegments: List<BinaryDiffEntry>,
    val truncated: Boolean,
    val durationMs: Long
)

data class ModEngineDescriptor(
    val id: String,
    val name: String,
    val version: String,
    val category: String,
    val description: String,
    val supportedGamePattern: String,
    val statusLabel: String,
    val isBuiltIn: Boolean,
    val capabilities: List<String>
)

data class HexDumpLine(
    val offset: Long,
    val hexBytes: String,
    val asciiText: String
)
