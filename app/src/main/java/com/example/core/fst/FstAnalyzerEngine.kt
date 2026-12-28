package com.example.core.fst

import com.example.core.BinaryUtils
import com.example.core.GameCubeSpec
import com.example.core.NativeIsoBridge
import com.example.data.local.GameFileEntity
import org.json.JSONArray
import org.json.JSONObject

data class FstAnalysisResult(
    val entries: List<GameFileEntity>,
    val totalFolders: Int,
    val totalFiles: Int,
    val corruptEntryCount: Int,
    val outOfBoundsCount: Int,
    val totalIndexedBytes: Long,
    val isStructurallyValid: Boolean,
    val warnings: List<String>
)

/**
 * Fase 8: Complete big-endian Nintendo GameCube FST (File System Table) Analyzer.
 * Strict bounds validation against FST buffer length and ISO physical file size.
 * Never loads the entire disc into RAM; operates exclusively on the FST segment.
 */
object FstAnalyzerEngine {

    fun analyze(
        fstBytes: ByteArray,
        isoFileSize: Long
    ): FstAnalysisResult {
        val warnings = mutableListOf<String>()
        if (fstBytes.isEmpty()) {
            warnings.add("La tabla FST está vacía (0 bytes).")
            return FstAnalysisResult(emptyList(), 0, 0, 0, 0, 0L, false, warnings)
        }
        if (fstBytes.size < GameCubeSpec.FST_ENTRY_SIZE) {
            warnings.add("La tabla FST está truncada (${fstBytes.size} bytes < 12 bytes mínimos).")
            return FstAnalysisResult(emptyList(), 0, 0, 1, 0, 0L, false, warnings)
        }

        val totalEntries = NativeIsoBridge.readFstEntryCount(fstBytes)
        val maxPossibleEntries = fstBytes.size / GameCubeSpec.FST_ENTRY_SIZE
        if (totalEntries <= 0) {
            warnings.add("Número de entradas FST inválido: $totalEntries.")
            return FstAnalysisResult(emptyList(), 0, 0, 1, 0, 0L, false, warnings)
        }
        if (totalEntries > maxPossibleEntries) {
            warnings.add(
                "FST corrupto: la raíz declara $totalEntries entradas pero solo caben $maxPossibleEntries en ${fstBytes.size} bytes."
            )
            return FstAnalysisResult(emptyList(), 0, 0, 1, 0, 0L, false, warnings)
        }

        val stringTableStart = totalEntries * GameCubeSpec.FST_ENTRY_SIZE
        val result = ArrayList<GameFileEntity>(totalEntries)
        val dirStack = ArrayDeque<Pair<String, Int>>()
        dirStack.addLast("/" to totalEntries)

        result.add(
            GameFileEntity(
                gameDbId = 0L,
                indexInFst = 0,
                name = "root",
                extension = "",
                fullPath = "/",
                parentPath = "",
                isDirectory = true,
                fileOffset = 0L,
                fileSize = 0L,
                detectedFormat = "DIRECTORIO_RAIZ",
                resourceCategory = "CONFIGURACION",
                compatibilityStatus = "COMPATIBLE"
            )
        )

        var corruptCount = 0
        var outOfBoundsCount = 0
        var totalFolders = 1
        var totalFiles = 0
        var totalIndexedBytes = 0L

        for (i in 1 until totalEntries) {
            while (dirStack.size > 1 && i >= dirStack.last().second) {
                dirStack.removeLast()
            }

            val entryPos = i * GameCubeSpec.FST_ENTRY_SIZE
            val flags = fstBytes[entryPos].toInt() and 0xFF
            val isDir = flags == 1
            val isCorruptFlag = flags != 0 && flags != 1
            if (isCorruptFlag) {
                corruptCount++
            }

            val nameOffset = BinaryUtils.readUInt24BE(fstBytes, entryPos + 1)
            val field1 = BinaryUtils.readUInt32BE(fstBytes, entryPos + 4)
            val field2 = BinaryUtils.readUInt32BE(fstBytes, entryPos + 8)

            var entryCorrupt = isCorruptFlag
            val rawName = if (stringTableStart + nameOffset < fstBytes.size) {
                BinaryUtils.readNullTerminatedAscii(fstBytes, stringTableStart + nameOffset, 256)
            } else {
                entryCorrupt = true
                corruptCount++
                ""
            }

            val safeName = rawName.ifEmpty { "corrupt_entry_$i" }
            val parentPath = dirStack.last().first
            val fullPath = if (parentPath == "/") "/$safeName" else "$parentPath/$safeName"

            if (isDir) {
                val endIndexRaw = field2.toInt()
                val validEnd = endIndexRaw in (i + 1)..totalEntries
                if (!validEnd) {
                    entryCorrupt = true
                    corruptCount++
                }
                val safeEnd = if (validEnd) endIndexRaw else totalEntries
                result.add(
                    GameFileEntity(
                        gameDbId = 0L,
                        indexInFst = i,
                        name = safeName,
                        extension = "",
                        fullPath = fullPath,
                        parentPath = parentPath,
                        isDirectory = true,
                        fileOffset = 0L,
                        fileSize = 0L,
                        isCorrupt = entryCorrupt,
                        detectedFormat = "DIRECTORIO",
                        resourceCategory = "CONFIGURACION",
                        compatibilityStatus = if (entryCorrupt) "NO_COMPATIBLE" else "COMPATIBLE"
                    )
                )
                totalFolders++
                dirStack.addLast(fullPath to safeEnd)
            } else {
                val outOfBounds = isoFileSize > 0L && (field1 < 0L || field2 < 0L || field1 > isoFileSize || field2 > isoFileSize - field1)
                if (outOfBounds) outOfBoundsCount++
                val ext = safeName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
                totalFiles++
                if (!outOfBounds) totalIndexedBytes += field2

                result.add(
                    GameFileEntity(
                        gameDbId = 0L,
                        indexInFst = i,
                        name = safeName,
                        extension = ext,
                        fullPath = fullPath,
                        parentPath = parentPath,
                        isDirectory = false,
                        fileOffset = field1,
                        fileSize = field2,
                        isOutOfBounds = outOfBounds,
                        isCorrupt = entryCorrupt
                    )
                )
            }
        }

        if (corruptCount > 0) {
            warnings.add("Se detectaron $corruptCount entrada(s) FST con banderas, nombres o referencias corruptas.")
        }
        if (outOfBoundsCount > 0) {
            warnings.add("$outOfBoundsCount archivo(s) en FST tienen offsets o tamaños fuera de los límites físicos del ISO.")
        }

        val structurallyValid = corruptCount == 0 && outOfBoundsCount == 0
        return FstAnalysisResult(
            entries = result,
            totalFolders = totalFolders,
            totalFiles = totalFiles,
            corruptEntryCount = corruptCount,
            outOfBoundsCount = outOfBoundsCount,
            totalIndexedBytes = totalIndexedBytes,
            isStructurallyValid = structurallyValid,
            warnings = warnings
        )
    }

    /**
     * Generates a real structured JSON analysis report for export via SAF.
     */
    fun exportReportJson(
        gameId: String,
        fileName: String,
        fileSizeBytes: Long,
        entries: List<GameFileEntity>
    ): String {
        val root = JSONObject()
        root.put("gameId", gameId)
        root.put("fileName", fileName)
        root.put("fileSizeBytes", fileSizeBytes)
        root.put("totalEntries", entries.size)
        root.put("totalFolders", entries.count { it.isDirectory })
        root.put("totalFiles", entries.count { !it.isDirectory })
        root.put("corruptEntries", entries.count { it.isCorrupt })
        root.put("outOfBoundsEntries", entries.count { it.isOutOfBounds })
        root.put("duplicateEntries", entries.count { it.isDuplicate })

        val arr = JSONArray()
        for (e in entries.take(5000)) {
            val o = JSONObject()
            o.put("index", e.indexInFst)
            o.put("path", e.fullPath)
            o.put("isDir", e.isDirectory)
            o.put("offsetHex", BinaryUtils.formatHex(e.fileOffset))
            o.put("size", e.fileSize)
            o.put("format", e.detectedFormat)
            o.put("category", e.resourceCategory)
            o.put("status", e.compatibilityStatus)
            if (e.isCorrupt) o.put("corrupt", true)
            if (e.isOutOfBounds) o.put("outOfBounds", true)
            arr.put(o)
        }
        root.put("entries", arr)
        return root.toString(2)
    }
}
