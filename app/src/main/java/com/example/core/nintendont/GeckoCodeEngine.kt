package com.example.core.nintendont

import java.io.ByteArrayOutputStream

/**
 * Builds standard GameCube GCT cheat files for Nintendont.
 * Input code words are eight hexadecimal characters each.
 */
object GeckoCodeEngine {
    private val gctHeader = byteArrayOf(
        0x00, 0xD0.toByte(), 0xC0.toByte(), 0xDE.toByte(),
        0x00, 0xD0.toByte(), 0xC0.toByte(), 0xDE.toByte()
    )
    private val terminator = byteArrayOf(
        0xF0.toByte(), 0, 0, 0, 0, 0, 0, 0
    )

    data class Code(
        val name: String,
        val gameId: String,
        val region: String,
        val lines: List<String>,
        val source: String
    )

    val defJamUsaInfiniteCash = Code(
        name = "Dinero máximo / infinito",
        gameId = "GNWE69",
        region = "USA NTSC-U",
        lines = listOf("044477E0 05F5E0FF", "040476F4 80AD0000"),
        source = "GameHacking.org • Def Jam - Fight for NY (USA)"
    )

    fun buildGct(gameId: String, codes: List<Code>): ByteArray {
        require(gameId.matches(Regex("[A-Z0-9]{6}"))) { "Game ID inválido." }
        require(codes.isNotEmpty()) { "Selecciona al menos un código." }
        codes.forEach { code ->
            require(code.gameId == gameId) { "El código ${code.name} no corresponde a $gameId." }
            require(code.lines.isNotEmpty()) { "El código ${code.name} no contiene instrucciones." }
            code.lines.forEach { line ->
                val parts = line.trim().split(Regex("\\s+"))
                require(parts.size == 2 && parts.all { it.matches(Regex("[0-9A-Fa-f]{8}")) }) {
                    "Línea Gecko inválida: $line"
                }
            }
        }
        val out = ByteArrayOutputStream()
        out.write(gctHeader)
        codes.forEach { code ->
            code.lines.forEach { line ->
                line.trim().split(Regex("\\s+")).forEach { word ->
                    val value = word.toLong(16)
                    out.write(((value ushr 24) and 0xFF).toInt())
                    out.write(((value ushr 16) and 0xFF).toInt())
                    out.write(((value ushr 8) and 0xFF).toInt())
                    out.write((value and 0xFF).toInt())
                }
            }
        }
        out.write(terminator)
        return out.toByteArray()
    }
}
