package com.example.core

import java.util.Locale

object BinaryUtils {
    fun readUInt32BE(bytes: ByteArray, offset: Int): Long {
        if (offset < 0 || offset + 4 > bytes.size) return 0L
        return ((bytes[offset].toLong() and 0xFFL) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 8) or
            (bytes[offset + 3].toLong() and 0xFFL)
    }

    fun readUInt24BE(bytes: ByteArray, offset: Int): Int {
        if (offset < 0 || offset + 3 > bytes.size) return 0
        return ((bytes[offset].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            (bytes[offset + 2].toInt() and 0xFF)
    }

    fun readUInt16BE(bytes: ByteArray, offset: Int): Int {
        if (offset < 0 || offset + 2 > bytes.size) return 0
        return ((bytes[offset].toInt() and 0xFF) shl 8) or
            (bytes[offset + 1].toInt() and 0xFF)
    }

    fun readNullTerminatedAscii(bytes: ByteArray, offset: Int, maxLen: Int): String {
        if (offset < 0 || offset >= bytes.size) return ""
        val end = minOf(bytes.size, offset + maxLen)
        val sb = StringBuilder()
        for (i in offset until end) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) break
            sb.append(if (b in 32..126) b.toChar() else '.')
        }
        return sb.toString().trim()
    }

    fun formatHex(value: Long, minDigits: Int = 8, uppercase: Boolean = true): String {
        val raw = java.lang.Long.toHexString(value).padStart(minDigits, '0')
        return "0x" + if (uppercase) raw.uppercase(Locale.US) else raw.lowercase(Locale.US)
    }

    fun bytesToHex(bytes: ByteArray, uppercase: Boolean = true, spaced: Boolean = true): String {
        if (bytes.isEmpty()) return ""
        val chars = if (uppercase) "0123456789ABCDEF" else "0123456789abcdef"
        val sb = StringBuilder(bytes.size * (if (spaced) 3 else 2))
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            sb.append(chars[v ushr 4])
            sb.append(chars[v and 0x0F])
            if (spaced && i < bytes.lastIndex) sb.append(' ')
        }
        return sb.toString()
    }

    fun hexToBytes(hexInput: String): ByteArray {
        val cleaned = hexInput
            .replace("0x", "", ignoreCase = true)
            .replace(Regex("[^0-9a-fA-F]"), "")
        require(cleaned.isNotEmpty() && cleaned.length % 2 == 0) {
            "La cadena hexadecimal debe contener un número par de dígitos válidos."
        }
        return ByteArray(cleaned.length / 2) { idx ->
            cleaned.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
    }

    fun formatBytes(size: Long): String {
        if (size < 0) return "0 B"
        return when {
            size < 1024L -> "$size B"
            size < 1024L * 1024L -> String.format(Locale.US, "%.2f KB", size / 1024.0)
            size < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f MB", size / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", size / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun formatDuration(ms: Long): String {
        return when {
            ms < 1000L -> "${ms} ms"
            ms < 60_000L -> String.format(Locale.US, "%.2f s", ms / 1000.0)
            else -> String.format(Locale.US, "%d m %d s", ms / 60_000L, (ms % 60_000L) / 1000L)
        }
    }

    fun buildHexDump(startOffset: Long, bytes: ByteArray, uppercase: Boolean = true): List<HexDumpLine> {
        val lines = ArrayList<HexDumpLine>((bytes.size + 15) / 16)
        var i = 0
        while (i < bytes.size) {
            val end = minOf(bytes.size, i + 16)
            val slice = bytes.copyOfRange(i, end)
            val hexParts = StringBuilder()
            val ascii = StringBuilder()
            for (j in 0 until 16) {
                if (j < slice.size) {
                    val v = slice[j].toInt() and 0xFF
                    val h = v.toString(16).padStart(2, '0')
                    hexParts.append(if (uppercase) h.uppercase(Locale.US) else h)
                    ascii.append(if (v in 32..126) v.toChar() else '.')
                } else {
                    hexParts.append("  ")
                    ascii.append(' ')
                }
                if (j == 7) hexParts.append("  ") else if (j < 15) hexParts.append(' ')
            }
            lines.add(
                HexDumpLine(
                    offset = startOffset + i,
                    hexBytes = hexParts.toString(),
                    asciiText = ascii.toString()
                )
            )
            i += 16
        }
        return lines
    }
}
