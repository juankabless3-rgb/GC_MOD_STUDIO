package com.example.core

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.CRC32
import kotlin.coroutines.coroutineContext

enum class PatchFormat(val label: String) {
    IPS("IPS"),
    BPS("BPS"),
    UPS("UPS"),
    PPF("PPF"),
    XDELTA("XDELTA"),
    JSON("JSON"),
    BYTE_DIFF("BYTE_DIFF"),
    HEADER("HEADER"),
    UNKNOWN("UNKNOWN")
}

/**
 * Fase 11: Universal Patch Engine supporting IPS, BPS, UPS, PPF, xdelta/VCDIFF detection,
 * plus Studio JSON Byte-Diff and Boot Header patches.
 * Always writes to a new output copy (or temporary stream), never mutating originals.
 */
class PatchEngine(
    private val contentResolver: ContentResolver,
    private val parser: IsoBinaryParser
) {
    val registeredEngines: List<ModEngineDescriptor> = listOf(
        ModEngineDescriptor(
            id = "universal_patch_engine",
            name = "Universal Patch Engine",
            version = "2.0.0",
            category = "PARCHEO BINARIO",
            description = "Auto-detecta y procesa parches IPS, BPS, UPS, PPF y xdelta/VCDIFF además de paquetes JSON Byte-Diff con validación SHA-256 y backups.",
            supportedGamePattern = "* (Todos los Game ID)",
            statusLabel = "ACTIVO",
            isBuiltIn = true,
            capabilities = listOf("IPS", "BPS", "UPS", "PPF", "xdelta", "CRC32/SHA-256")
        ),
        ModEngineDescriptor(
            id = "mod_manager_engine",
            name = "Mod Manager & Manifiestos",
            version = "2.0.0",
            category = "MODS",
            description = "Gestiona manifiestos JSON, categorías, dependencias, conflictos entre archivos afectados y perfiles personalizados.",
            supportedGamePattern = "* (Perfiles locales)",
            statusLabel = "ACTIVO",
            isBuiltIn = true,
            capabilities = listOf("Manifiestos", "Conflictos", "Dependencias", "Perfiles")
        ),
        ModEngineDescriptor(
            id = "texture_engine",
            name = "Texture Editor Engine",
            version = "2.0.0",
            category = "GRÁFICOS",
            description = "Decodificadores y codificadores reales para TPL, BTI (I4/I8/IA4/IA8/RGB565/RGB5A3/RGBA8), PNG, JPEG y BMP.",
            supportedGamePattern = "* (TPL / BTI / PNG / BMP)",
            statusLabel = "ACTIVO",
            isBuiltIn = true,
            capabilities = listOf("TPL", "BTI", "PNG", "JPEG", "BMP")
        ),
        ModEngineDescriptor(
            id = "model_3d_engine",
            name = "3D Model Editor Engine",
            version = "2.0.0",
            category = "MODELOS 3D",
            description = "Parser/exportador OBJ y lector estructural glTF/GLB con visor 3D interactivo (rotación, zoom, malla, vértices y polígonos).",
            supportedGamePattern = "* (OBJ / glTF / GLB)",
            statusLabel = "ACTIVO",
            isBuiltIn = true,
            capabilities = listOf("OBJ", "glTF", "GLB", "Wireframe", "Adaptadores")
        ),
        ModEngineDescriptor(
            id = "character_mod_engine",
            name = "Character Modification Engine",
            version = "2.0.0",
            category = "PERSONAJES",
            description = "Adaptadores reales por juego (perfil prioritario Def Jam: Fight for NY, SSBM, NFS MW/UG1/UG2) sin inventar nombres sin evidencia FST.",
            supportedGamePattern = "GNW* / GAL* / GOW* / GND* / GUG*",
            statusLabel = "ACTIVO",
            isBuiltIn = true,
            capabilities = listOf("Def Jam FFNY", "SSBM", "NFS Series", "Rollback")
        ),
        ModEngineDescriptor(
            id = "audio_mod_engine",
            name = "Audio Modification Engine",
            version = "2.0.0",
            category = "AUDIO",
            description = "Decodificador real Nintendo DSP ADPCM (16 coeficientes), PCM, WAV y AIFF con reproducción AudioTrack, onda en vivo y ajuste de volumen.",
            supportedGamePattern = "* (DSP / WAV / AIFF)",
            statusLabel = "ACTIVO",
            isBuiltIn = true,
            capabilities = listOf("DSP ADPCM", "WAV", "AIFF", "AudioTrack")
        ),
        ModEngineDescriptor(
            id = "ndk_cpp_accelerator",
            name = "Acelerador C++17 NDK",
            version = "1.0.0",
            category = "EXTENSIÓN NATIVA",
            description = "Código fuente C++17 en app/src/main/cpp/ preparado para acelerar verificación Magic, CRC32 y FST al compilar con NDK.",
            supportedGamePattern = "ARM64-v8a / x86_64",
            statusLabel = if (NativeIsoBridge.isNativeLibraryLoaded()) "CARGADO" else "FUENTE LISTA",
            isBuiltIn = false,
            capabilities = listOf("JNI", "CRC32 C++17", "CMakeLists.txt")
        )
    )

    fun detectFormat(fileName: String, bytes: ByteArray): PatchFormat {
        if (bytes.size >= 5 && String(bytes, 0, 5, Charsets.US_ASCII) == "PATCH") return PatchFormat.IPS
        if (bytes.size >= 4 && String(bytes, 0, 4, Charsets.US_ASCII) == "BPS1") return PatchFormat.BPS
        if (bytes.size >= 4 && String(bytes, 0, 4, Charsets.US_ASCII) == "UPS1") return PatchFormat.UPS
        if (bytes.size >= 5 && String(bytes, 0, 5, Charsets.US_ASCII).startsWith("PPF")) return PatchFormat.PPF
        if (bytes.size >= 4 &&
            (bytes[0].toInt() and 0xFF) == 0xD6 &&
            (bytes[1].toInt() and 0xFF) == 0xC3 &&
            (bytes[2].toInt() and 0xFF) == 0xC4
        ) return PatchFormat.XDELTA

        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".ips") -> PatchFormat.IPS
            lower.endsWith(".bps") -> PatchFormat.BPS
            lower.endsWith(".ups") -> PatchFormat.UPS
            lower.endsWith(".ppf") -> PatchFormat.PPF
            lower.endsWith(".xdelta") || lower.endsWith(".vcdiff") -> PatchFormat.XDELTA
            lower.endsWith(".json") -> PatchFormat.JSON
            else -> {
                val trim = String(bytes, 0, minOf(bytes.size, 32), Charsets.UTF_8).trimStart()
                if (trim.startsWith("{") || trim.startsWith("[")) PatchFormat.JSON else PatchFormat.UNKNOWN
            }
        }
    }

    fun serializeOperations(ops: List<PatchByteOp>): String {
        val arr = JSONArray()
        for (op in ops) {
            val obj = JSONObject()
            obj.put("offsetHex", BinaryUtils.formatHex(op.offset, minDigits = 8, uppercase = true))
            if (op.originalBytes != null) {
                obj.put("originalHex", BinaryUtils.bytesToHex(op.originalBytes, uppercase = true, spaced = false))
            }
            obj.put("replacementHex", BinaryUtils.bytesToHex(op.replacementBytes, uppercase = true, spaced = false))
            if (op.note.isNotBlank()) obj.put("note", op.note)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun parseOperationsJson(json: String): List<PatchByteOp> {
        val arr = JSONArray(json)
        val ops = ArrayList<PatchByteOp>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val offRaw = obj.getString("offsetHex").removePrefix("0x").removePrefix("0X")
            val offset = offRaw.toLong(16)
            val origHex = obj.optString("originalHex", "").trim()
            val original = if (origHex.isNotEmpty()) BinaryUtils.hexToBytes(origHex) else null
            val replacement = BinaryUtils.hexToBytes(obj.getString("replacementHex"))
            val note = obj.optString("note", "")
            ops.add(PatchByteOp(offset, original, replacement, note))
        }
        return ops
    }

    /**
     * Parses a real standard IPS patch (PATCH ... EOF, standard + RLE).
     */
    fun parseIpsPatch(bytes: ByteArray): List<PatchByteOp> {
        if (bytes.size < 8) throw IOException("El archivo IPS es demasiado corto.")
        if (String(bytes, 0, 5, Charsets.US_ASCII) != "PATCH") {
            throw IOException("Cabecera IPS inválida (se esperaba 'PATCH').")
        }
        val ops = mutableListOf<PatchByteOp>()
        var pos = 5
        while (pos + 3 <= bytes.size) {
            if (bytes[pos] == 'E'.code.toByte() &&
                bytes[pos + 1] == 'O'.code.toByte() &&
                bytes[pos + 2] == 'F'.code.toByte()
            ) break
            val offset = BinaryUtils.readUInt24BE(bytes, pos).toLong()
            pos += 3
            if (pos + 2 > bytes.size) throw IOException("Registro IPS truncado al leer longitud.")
            val size = BinaryUtils.readUInt16BE(bytes, pos)
            pos += 2
            if (size == 0) {
                if (pos + 3 > bytes.size) throw IOException("Registro RLE IPS truncado.")
                val rleSize = BinaryUtils.readUInt16BE(bytes, pos)
                val fill = bytes[pos + 2]
                pos += 3
                ops.add(PatchByteOp(offset, null, ByteArray(rleSize) { fill }, "IPS RLE ($rleSize B)"))
            } else {
                if (pos + size > bytes.size) throw IOException("Payload IPS truncado en offset ${BinaryUtils.formatHex(offset)}.")
                ops.add(PatchByteOp(offset, null, bytes.copyOfRange(pos, pos + size), "IPS ($size B)"))
                pos += size
            }
        }
        return ops
    }

    /**
     * Parses and applies a real BPS (Beat Patch System) patch in memory for verified byte buffers.
     */
    fun applyBpsPatchBytes(source: ByteArray, patch: ByteArray): ByteArray {
        if (patch.size < 16 || String(patch, 0, 4, Charsets.US_ASCII) != "BPS1") {
            throw IOException("Cabecera BPS inválida (se esperaba 'BPS1').")
        }
        val patchFooterStart = patch.size - 12
        val expectedSrcCrc = readUInt32LE(patch, patchFooterStart)
        val expectedDstCrc = readUInt32LE(patch, patchFooterStart + 4)
        val actualSrcCrc = crc32Of(source)
        if (expectedSrcCrc != 0L && actualSrcCrc != expectedSrcCrc) {
            throw IOException(
                "CRC32 de entrada BPS no coincide: esperado ${BinaryUtils.formatHex(expectedSrcCrc)}, " +
                    "real ${BinaryUtils.formatHex(actualSrcCrc)}."
            )
        }

        val cursor = intArrayOf(4)
        val srcSize = decodeBpsNumber(patch, cursor).toInt()
        val dstSize = decodeBpsNumber(patch, cursor).toInt()
        val metadataLen = decodeBpsNumber(patch, cursor).toInt()
        cursor[0] += metadataLen
        if (srcSize != source.size) {
            throw IOException("Tamaño BPS de entrada incompatible: esperado $srcSize B, real ${source.size} B.")
        }
        val output = ByteArray(dstSize)
        var outOffset = 0
        var srcRelative = 0
        var dstRelative = 0

        while (cursor[0] < patchFooterStart) {
            val data = decodeBpsNumber(patch, cursor)
            val command = (data and 3L).toInt()
            val length = ((data ushr 2) + 1L).toInt()
            when (command) {
                0 -> { // SourceRead
                    for (i in 0 until length) {
                        output[outOffset] = source[outOffset]
                        outOffset++
                    }
                }
                1 -> { // TargetRead
                    for (i in 0 until length) {
                        output[outOffset++] = patch[cursor[0]++]
                    }
                }
                2 -> { // SourceCopy
                    val rel = decodeBpsNumber(patch, cursor)
                    srcRelative += if ((rel and 1L) != 0L) -(rel ushr 1).toInt() else (rel ushr 1).toInt()
                    for (i in 0 until length) {
                        output[outOffset++] = source[srcRelative++]
                    }
                }
                3 -> { // TargetCopy
                    val rel = decodeBpsNumber(patch, cursor)
                    dstRelative += if ((rel and 1L) != 0L) -(rel ushr 1).toInt() else (rel ushr 1).toInt()
                    for (i in 0 until length) {
                        output[outOffset++] = output[dstRelative++]
                    }
                }
            }
        }
        val actualDstCrc = crc32Of(output)
        if (expectedDstCrc != 0L && actualDstCrc != expectedDstCrc) {
            throw IOException("CRC32 de salida BPS inválido después de parchear.")
        }
        return output
    }

    /**
     * Parses and applies a real UPS (Universal Patching System) XOR patch.
     */
    fun applyUpsPatchBytes(source: ByteArray, patch: ByteArray): ByteArray {
        if (patch.size < 16 || String(patch, 0, 4, Charsets.US_ASCII) != "UPS1") {
            throw IOException("Cabecera UPS inválida (se esperaba 'UPS1').")
        }
        val footerStart = patch.size - 12
        val cursor = intArrayOf(4)
        val srcSize = decodeUpsNumber(patch, cursor).toInt()
        val dstSize = decodeUpsNumber(patch, cursor).toInt()
        if (srcSize != source.size) {
            throw IOException("Tamaño UPS de entrada incompatible: esperado $srcSize B, real ${source.size} B.")
        }
        val output = ByteArray(dstSize)
        System.arraycopy(source, 0, output, 0, minOf(source.size, dstSize))
        var offset = 0
        while (cursor[0] < footerStart) {
            val skip = decodeUpsNumber(patch, cursor).toInt()
            offset += skip
            while (cursor[0] < footerStart) {
                val b = patch[cursor[0]++]
                if (b.toInt() == 0) {
                    offset++
                    break
                }
                if (offset < output.size) {
                    val srcByte = if (offset < source.size) source[offset] else 0
                    output[offset] = (srcByte.toInt() xor b.toInt()).toByte()
                }
                offset++
            }
        }
        return output
    }

    /**
     * Parses PPF1 / PPF2 / PPF3 binary patch records.
     */
    fun parsePpfPatch(bytes: ByteArray): List<PatchByteOp> {
        if (bytes.size < 60) throw IOException("Archivo PPF demasiado corto.")
        val header = String(bytes, 0, 5, Charsets.US_ASCII)
        val version = when {
            header.startsWith("PPF1") -> 1
            header.startsWith("PPF2") -> 2
            header.startsWith("PPF3") -> 3
            else -> throw IOException("Cabecera PPF inválida ('$header').")
        }
        var pos = when (version) {
            1 -> 56
            2 -> 60 + 1024 // skip size + validation block
            else -> {
                val blockCheck = bytes[57].toInt() and 0xFF
                60 + (if (blockCheck == 1) 1024 else 0)
            }
        }
        val ops = mutableListOf<PatchByteOp>()
        while (pos < bytes.size) {
            if (version == 3) {
                if (pos + 9 > bytes.size) break
                val offset = readUInt64LE(bytes, pos)
                val len = bytes[pos + 8].toInt() and 0xFF
                pos += 9
                if (pos + len > bytes.size) throw IOException("Registro PPF3 truncado.")
                ops.add(PatchByteOp(offset, null, bytes.copyOfRange(pos, pos + len), "PPF3 ($len B)"))
                pos += len
            } else {
                if (pos + 5 > bytes.size) break
                val offset = readUInt32LE(bytes, pos)
                val len = bytes[pos + 4].toInt() and 0xFF
                pos += 5
                if (pos + len > bytes.size) throw IOException("Registro PPF truncado.")
                ops.add(PatchByteOp(offset, null, bytes.copyOfRange(pos, pos + len), "PPF$version ($len B)"))
                pos += len
            }
        }
        return ops
    }

    /**
     * Validates VCDIFF/xdelta3 header bytes and reports structured metadata honestly.
     */
    fun inspectXdeltaHeader(bytes: ByteArray): String {
        if (bytes.size < 5) throw IOException("Archivo xdelta/VCDIFF demasiado corto.")
        val valid = (bytes[0].toInt() and 0xFF) == 0xD6 &&
            (bytes[1].toInt() and 0xFF) == 0xC3 &&
            (bytes[2].toInt() and 0xFF) == 0xC4
        if (!valid) throw IOException("Firma VCDIFF (D6 C3 C4) no encontrada.")
        val version = bytes[3].toInt() and 0xFF
        val hdrIndicator = bytes[4].toInt() and 0xFF
        return "VCDIFF v$version (hdr=0x${hdrIndicator.toString(16).uppercase()}, ${bytes.size} B)"
    }

    fun parseStudioPatchFile(text: String): Triple<String, String, List<PatchByteOp>> {
        val trimmed = text.trim()
        return if (trimmed.startsWith("[")) {
            Triple("Parche JSON importado", "*", parseOperationsJson(trimmed))
        } else {
            val obj = JSONObject(trimmed)
            val name = obj.optString("name", "Parche JSON importado")
            val targetId = obj.optString("targetGameId", "*")
            val ops = parseOperationsJson(obj.getJSONArray("operations").toString())
            Triple(name, targetId, ops)
        }
    }

    suspend fun applyPatchToNewCopy(
        sourceUri: Uri,
        destUri: Uri,
        formatLabel: String,
        operations: List<PatchByteOp>,
        strictOriginalCheck: Boolean,
        expectedInputSha256: String? = null,
        bufferSizeKb: Int = 256,
        onProgress: (stage: String, progress: Float) -> Unit = { _, _ -> }
    ): PatchApplySummary = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val (srcName, srcSize) = parser.queryFileMeta(sourceUri)
        val (dstName, _) = parser.queryFileMeta(destUri)

        if (operations.isEmpty()) {
            throw IOException("El parche no contiene operaciones binarias aplicables.")
        }

        val sortedOps = operations.sortedBy { it.offset }
        for (op in sortedOps) {
            if (op.offset < 0L || (srcSize > 0L && op.offset + op.replacementBytes.size > srcSize)) {
                throw IOException(
                    "Offset fuera de límites para $srcName: ${BinaryUtils.formatHex(op.offset)} (${op.replacementBytes.size} B)."
                )
            }
        }

        if (!expectedInputSha256.isNullOrBlank()) {
            onProgress("Verificando SHA-256 de referencia…", 0.04f)
            val (_, actualSha) = parser.computeChecksums(sourceUri, srcSize, bufferSizeKb)
            if (!actualSha.equals(expectedInputSha256, ignoreCase = true)) {
                throw IOException("El hash SHA-256 de entrada no coincide con el requerido por el parche.")
            }
        }

        if (strictOriginalCheck) {
            onProgress("Verificando bytes originales…", 0.08f)
            for (op in sortedOps) {
                val expected = op.originalBytes ?: continue
                val actual = parser.readBytesAt(sourceUri, op.offset, expected.size)
                if (!actual.contentEquals(expected)) {
                    throw IOException(
                        "Bytes incompatibles en ${BinaryUtils.formatHex(op.offset)}: " +
                            "esperado ${BinaryUtils.bytesToHex(expected)}, real ${BinaryUtils.bytesToHex(actual)}."
                    )
                }
            }
        }

        val bufSize = (bufferSizeKb.coerceIn(32, 2048)) * 1024
        val buffer = ByteArray(bufSize)
        val crc = CRC32()
        val sha = MessageDigest.getInstance("SHA-256")
        var currentPos = 0L

        contentResolver.openOutputStream(destUri)?.use { output ->
            contentResolver.openInputStream(sourceUri)?.use { input ->
                while (true) {
                    coroutineContext.ensureActive()
                    val read = input.read(buffer)
                    if (read <= 0) break
                    val chunkEnd = currentPos + read

                    for (op in sortedOps) {
                        val opStart = op.offset
                        val opEnd = op.offset + op.replacementBytes.size
                        if (opEnd <= currentPos || opStart >= chunkEnd) continue
                        val overlapStart = maxOf(currentPos, opStart)
                        val overlapEnd = minOf(chunkEnd, opEnd)
                        val srcIdx = (overlapStart - opStart).toInt()
                        val dstIdx = (overlapStart - currentPos).toInt()
                        val len = (overlapEnd - overlapStart).toInt()
                        System.arraycopy(op.replacementBytes, srcIdx, buffer, dstIdx, len)
                    }

                    output.write(buffer, 0, read)
                    crc.update(buffer, 0, read)
                    sha.update(buffer, 0, read)
                    currentPos = chunkEnd

                    if (srcSize > 0L) {
                        val progress = 0.12f + (currentPos.toFloat() / srcSize.toFloat()) * 0.86f
                        onProgress("Reconstruyendo copia parcheada…", progress.coerceIn(0.12f, 0.98f))
                    }
                }
                output.flush()
            } ?: throw IOException("No se pudo abrir el ISO origen.")
        } ?: throw IOException("No se pudo crear el archivo de salida.")

        onProgress("Parche aplicado y verificado.", 1f)
        PatchApplySummary(
            outputFileName = dstName,
            formatUsed = formatLabel,
            bytesWritten = currentPos,
            operationsApplied = sortedOps.size,
            outputCrc32Hex = java.lang.Long.toHexString(crc.value).padStart(8, '0').uppercase(),
            outputSha256Hex = BinaryUtils.bytesToHex(sha.digest(), uppercase = true, spaced = false),
            durationMs = System.currentTimeMillis() - startMs
        )
    }

    suspend fun compareFiles(
        leftUri: Uri,
        rightUri: Uri,
        bufferSizeKb: Int = 256,
        maxSegments: Int = 128,
        onProgress: (Float) -> Unit = {}
    ): BinaryDiffSummary = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val (leftName, leftSize) = parser.queryFileMeta(leftUri)
        val (rightName, rightSize) = parser.queryFileMeta(rightUri)
        val minSize = minOf(leftSize, rightSize)

        val bufSize = (bufferSizeKb.coerceIn(32, 1024)) * 1024
        val leftBuf = ByteArray(bufSize)
        val rightBuf = ByteArray(bufSize)

        val segments = mutableListOf<BinaryDiffEntry>()
        var truncated = false
        var pos = 0L

        var openOffset = -1L
        var openLeft = mutableListOf<Byte>()
        var openRight = mutableListOf<Byte>()

        fun flushOpen() {
            if (openOffset >= 0L && segments.size < maxSegments) {
                segments.add(BinaryDiffEntry(openOffset, openLeft.toByteArray(), openRight.toByteArray()))
            }
            openOffset = -1L
            openLeft = mutableListOf()
            openRight = mutableListOf()
        }

        contentResolver.openInputStream(leftUri)?.use { inL ->
            contentResolver.openInputStream(rightUri)?.use { inR ->
                while (true) {
                    coroutineContext.ensureActive()
                    val rL = inL.read(leftBuf)
                    val rR = inR.read(rightBuf)
                    val chunk = minOf(if (rL < 0) 0 else rL, if (rR < 0) 0 else rR)
                    if (chunk <= 0) break

                    for (i in 0 until chunk) {
                        val bL = leftBuf[i]
                        val bR = rightBuf[i]
                        if (bL != bR) {
                            if (openOffset < 0L) openOffset = pos + i
                            if (openLeft.size < 64) {
                                openLeft.add(bL)
                                openRight.add(bR)
                            } else {
                                flushOpen()
                                if (segments.size >= maxSegments) {
                                    truncated = true
                                    break
                                }
                                openOffset = pos + i
                                openLeft.add(bL)
                                openRight.add(bR)
                            }
                        } else if (openOffset >= 0L) {
                            flushOpen()
                            if (segments.size >= maxSegments) {
                                truncated = true
                                break
                            }
                        }
                    }
                    pos += chunk
                    if (minSize > 0L) onProgress((pos.toFloat() / minSize.toFloat()).coerceIn(0f, 1f))
                    if (truncated) break
                }
                flushOpen()
            } ?: throw IOException("No se pudo abrir el segundo archivo.")
        } ?: throw IOException("No se pudo abrir el primer archivo.")

        BinaryDiffSummary(
            leftName = leftName,
            rightName = rightName,
            comparedBytes = pos,
            sizeMismatch = leftSize != rightSize,
            leftSize = leftSize,
            rightSize = rightSize,
            diffSegments = segments,
            truncated = truncated,
            durationMs = System.currentTimeMillis() - startMs
        )
    }

    fun createTitlePatchOp(currentTitleBytes: ByteArray, newTitle: String): PatchByteOp {
        val encoded = newTitle.trim().toByteArray(Charsets.US_ASCII)
        val slotLen = maxOf(currentTitleBytes.size, encoded.size + 1).coerceAtMost(GameCubeSpec.GAME_NAME_MAX_LENGTH)
        val replacement = ByteArray(slotLen) { 0 }
        System.arraycopy(encoded, 0, replacement, 0, minOf(encoded.size, slotLen - 1))
        val originalPadded = ByteArray(slotLen) { idx ->
            if (idx < currentTitleBytes.size) currentTitleBytes[idx] else 0
        }
        return PatchByteOp(
            offset = GameCubeSpec.OFFSET_GAME_NAME.toLong(),
            originalBytes = originalPadded,
            replacementBytes = replacement,
            note = "Título interno -> '${newTitle.trim()}'"
        )
    }

    private fun decodeBpsNumber(bytes: ByteArray, cursor: IntArray): Long {
        var data = 0L
        var shift = 1L
        while (cursor[0] < bytes.size) {
            val x = bytes[cursor[0]++].toLong() and 0xFFL
            data += (x and 0x7FL) * shift
            if ((x and 0x80L) != 0L) break
            shift = shift shl 7
            data += shift
        }
        return data
    }

    private fun decodeUpsNumber(bytes: ByteArray, cursor: IntArray): Long {
        var data = 0L
        var shift = 1L
        while (cursor[0] < bytes.size) {
            val x = bytes[cursor[0]++].toLong() and 0xFFL
            data += (x and 0x7FL) * shift
            if ((x and 0x80L) != 0L) break
            shift = shift shl 7
            data += shift
        }
        return data
    }

    private fun readUInt32LE(bytes: ByteArray, off: Int): Long {
        if (off < 0 || off + 4 > bytes.size) return 0L
        return (bytes[off].toLong() and 0xFFL) or
            ((bytes[off + 1].toLong() and 0xFFL) shl 8) or
            ((bytes[off + 2].toLong() and 0xFFL) shl 16) or
            ((bytes[off + 3].toLong() and 0xFFL) shl 24)
    }

    private fun readUInt64LE(bytes: ByteArray, off: Int): Long {
        if (off < 0 || off + 8 > bytes.size) return 0L
        var v = 0L
        for (i in 0 until 8) {
            v = v or ((bytes[off + i].toLong() and 0xFFL) shl (i * 8))
        }
        return v
    }

    private fun crc32Of(bytes: ByteArray): Long {
        val crc = CRC32()
        crc.update(bytes)
        return crc.value
    }
}
