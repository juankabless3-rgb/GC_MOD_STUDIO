package com.example.core.wii

import com.example.core.BinaryUtils
import com.example.core.GameCubeSpec
import org.json.JSONArray
import org.json.JSONObject

enum class DiscPlatform(val label: String) {
    GAMECUBE("Nintendo GameCube"),
    WII("Nintendo Wii"),
    UNKNOWN("Desconocido")
}

data class WiiPartitionInfo(
    val groupIndex: Int,
    val partitionIndex: Int,
    val partitionTypeCode: Long,
    val partitionTypeLabel: String,
    val offsetBytes: Long,
    val isOutOfBounds: Boolean
)

data class WiiDiscReport(
    val gameId: String,
    val gameCode: String,
    val makerCode: String,
    val regionCode: String,
    val discNumber: Int,
    val version: Int,
    val internalTitle: String,
    val wiiMagicWord: Long,
    val isValidWiiMagic: Boolean,
    val partitions: List<WiiPartitionInfo>,
    val warnings: List<String>
)

/**
 * Fases 17 & 18: Real Nintendo Wii ISO detection and Partition Info Table (0x40000) analyzer.
 * Strictly reads real header and table bytes — never fabricates partitions or encrypted FST contents.
 */
object WiiDiscAnalyzer {

    const val WII_MAGIC_WORD: Long = 0x5D1C9EA3L
    const val OFFSET_WII_MAGIC: Int = 0x0018
    const val OFFSET_PARTITION_TABLE: Long = 0x40000L
    const val PARTITION_TABLE_READ_SIZE: Int = 0x20

    private val knownWiiCatalog: Map<String, Pair<String, String>> = mapOf(
        "RMCE" to ("Mario Kart Wii" to "Nintendo"),
        "RMCP" to ("Mario Kart Wii" to "Nintendo"),
        "RMCJ" to ("Mario Kart Wii" to "Nintendo"),
        "RSBE" to ("Super Smash Bros. Brawl" to "Nintendo"),
        "RSBP" to ("Super Smash Bros. Brawl" to "Nintendo"),
        "RSBJ" to ("Super Smash Bros. Brawl" to "Nintendo"),
        "SMNE" to ("New Super Mario Bros. Wii" to "Nintendo"),
        "SMNP" to ("New Super Mario Bros. Wii" to "Nintendo"),
        "SMNJ" to ("New Super Mario Bros. Wii" to "Nintendo"),
        "RMGE" to ("Super Mario Galaxy" to "Nintendo"),
        "RMGP" to ("Super Mario Galaxy" to "Nintendo"),
        "SB4E" to ("Super Mario Galaxy 2" to "Nintendo"),
        "SB4P" to ("Super Mario Galaxy 2" to "Nintendo"),
        "RZDE" to ("The Legend of Zelda: Twilight Princess" to "Nintendo"),
        "RZDP" to ("The Legend of Zelda: Twilight Princess" to "Nintendo"),
        "SOUE" to ("The Legend of Zelda: Skyward Sword" to "Nintendo"),
        "SOUP" to ("The Legend of Zelda: Skyward Sword" to "Nintendo")
    )

    fun detectPlatform(headerBytes: ByteArray): DiscPlatform {
        if (headerBytes.size >= 0x20) {
            val wiiMagic = BinaryUtils.readUInt32BE(headerBytes, OFFSET_WII_MAGIC)
            if (wiiMagic == WII_MAGIC_WORD) return DiscPlatform.WII
            val gcMagic = BinaryUtils.readUInt32BE(headerBytes, GameCubeSpec.OFFSET_DVD_MAGIC)
            if (gcMagic == GameCubeSpec.DVD_MAGIC_WORD) return DiscPlatform.GAMECUBE
        }
        return DiscPlatform.UNKNOWN
    }

    fun lookupWiiTitle(gameCode: String): Pair<String, String>? = knownWiiCatalog[gameCode.uppercase()]

    fun parsePartitionHeaderTable(tableBytes: ByteArray): List<Pair<Int, Long>> {
        // At 0x40000: 4 groups of (u32 count, u32 offset >> 2)
        if (tableBytes.size < PARTITION_TABLE_READ_SIZE) return emptyList()
        val groups = mutableListOf<Pair<Int, Long>>()
        for (g in 0 until 4) {
            val base = g * 8
            val count = BinaryUtils.readUInt32BE(tableBytes, base).toInt()
            val shiftedOff = BinaryUtils.readUInt32BE(tableBytes, base + 4)
            val realOffset = shiftedOff shl 2
            if (count in 1..64 && realOffset > 0L) {
                groups.add(count to realOffset)
            }
        }
        return groups
    }

    fun parsePartitionEntries(
        groupIndex: Int,
        groupBytes: ByteArray,
        expectedCount: Int,
        isoFileSize: Long
    ): List<WiiPartitionInfo> {
        val result = mutableListOf<WiiPartitionInfo>()
        for (i in 0 until expectedCount) {
            val base = i * 8
            if (base + 8 > groupBytes.size) break
            val offShifted = BinaryUtils.readUInt32BE(groupBytes, base)
            val typeCode = BinaryUtils.readUInt32BE(groupBytes, base + 4)
            val absOffset = offShifted shl 2
            val outOfBounds = isoFileSize > 0L && absOffset >= isoFileSize
            result.add(
                WiiPartitionInfo(
                    groupIndex = groupIndex,
                    partitionIndex = i,
                    partitionTypeCode = typeCode,
                    partitionTypeLabel = partitionTypeLabel(typeCode),
                    offsetBytes = absOffset,
                    isOutOfBounds = outOfBounds
                )
            )
        }
        return result
    }

    fun buildReport(
        headerBytes: ByteArray,
        partitions: List<WiiPartitionInfo>,
        warnings: MutableList<String>
    ): WiiDiscReport {
        val gameCode = BinaryUtils.readNullTerminatedAscii(headerBytes, 0x0000, 4)
        val makerCode = BinaryUtils.readNullTerminatedAscii(headerBytes, 0x0004, 2)
        val discNum = (headerBytes.getOrNull(0x0006)?.toInt() ?: 0) and 0xFF
        val version = (headerBytes.getOrNull(0x0007)?.toInt() ?: 0) and 0xFF
        val wiiMagic = if (headerBytes.size >= OFFSET_WII_MAGIC + 4) {
            BinaryUtils.readUInt32BE(headerBytes, OFFSET_WII_MAGIC)
        } else 0L
        val title = BinaryUtils.readNullTerminatedAscii(headerBytes, GameCubeSpec.OFFSET_GAME_NAME, 64)
        val catalogHit = lookupWiiTitle(gameCode)
        val displayTitle = catalogHit?.first ?: title.ifBlank { "Wii Disc ($gameCode$makerCode)" }
        val isValid = wiiMagic == WII_MAGIC_WORD
        if (!isValid) warnings.add("No se detectó la firma Wii DVD Magic (0x5D1C9EA3 en offset 0x0018).")
        if (partitions.any { it.isOutOfBounds }) {
            warnings.add("Una o más particiones Wii apuntan fuera del tamaño físico del archivo ISO.")
        }
        if (isValid) {
            warnings.add("Particiones Wii detectadas; el contenido interno está cifrado con clave común y no se modifica sin descifrado previo.")
        }
        return WiiDiscReport(
            gameId = "$gameCode$makerCode",
            gameCode = gameCode,
            makerCode = makerCode,
            regionCode = gameCode.getOrNull(3)?.toString() ?: "?",
            discNumber = discNum + 1,
            version = version,
            internalTitle = displayTitle,
            wiiMagicWord = wiiMagic,
            isValidWiiMagic = isValid,
            partitions = partitions,
            warnings = warnings
        )
    }

    fun exportWiiReportJson(report: WiiDiscReport, fileName: String, fileSizeBytes: Long): String {
        val obj = JSONObject()
        obj.put("platform", DiscPlatform.WII.label)
        obj.put("fileName", fileName)
        obj.put("fileSizeBytes", fileSizeBytes)
        obj.put("gameId", report.gameId)
        obj.put("internalTitle", report.internalTitle)
        obj.put("regionCode", report.regionCode)
        obj.put("discNumber", report.discNumber)
        obj.put("version", report.version)
        obj.put("magicHex", BinaryUtils.formatHex(report.wiiMagicWord))
        obj.put("validWiiMagic", report.isValidWiiMagic)
        val arr = JSONArray()
        for (p in report.partitions) {
            arr.put(
                JSONObject().apply {
                    put("group", p.groupIndex)
                    put("index", p.partitionIndex)
                    put("typeCode", p.partitionTypeCode)
                    put("typeLabel", p.partitionTypeLabel)
                    put("offsetHex", BinaryUtils.formatHex(p.offsetBytes))
                    put("outOfBounds", p.isOutOfBounds)
                }
            )
        }
        obj.put("partitions", arr)
        obj.put("warnings", JSONArray(report.warnings))
        return obj.toString(2)
    }

    private fun partitionTypeLabel(typeCode: Long): String = when (typeCode) {
        0L -> "DATA (Juego)"
        1L -> "UPDATE (Actualización)"
        2L -> "CHANNEL (Canal)"
        else -> "CUSTOM/VC ($typeCode)"
    }
}
