package com.example.core.params

import com.example.core.GameCubeSpec
import com.example.core.GameHeaderInfo
import com.example.core.PatchByteOp
import org.json.JSONObject
import java.io.IOException

enum class ParamValueType { TEXT, INTEGER, BOOLEAN }

data class EditableParameter(
    val key: String,
    val label: String,
    val group: String,
    val type: ParamValueType,
    val originalValue: String,
    val currentValue: String,
    val minValue: Long? = null,
    val maxValue: Long? = null,
    val maxLength: Int? = null,
    val description: String = ""
) {
    val isModified: Boolean get() = currentValue != originalValue
}

data class ParameterChangeRecord(
    val key: String,
    val oldValue: String,
    val newValue: String,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Fase 25: Safe structured Parameter Editor.
 * Only edits known, documented structures (GameCube Boot Header fields, JSON, INI/CFG/Properties).
 * Never modifies arbitrary unknown binary offsets.
 */
object ParameterEditorEngine {

    fun fromGameCubeHeader(header: GameHeaderInfo): List<EditableParameter> {
        return listOf(
            EditableParameter(
                key = "internal_title",
                label = "Título interno (0x0020)",
                group = "Boot Header",
                type = ParamValueType.TEXT,
                originalValue = header.internalTitle,
                currentValue = header.internalTitle,
                maxLength = 60,
                description = "Nombre ASCII mostrado en utilidades y cargadores GameCube."
            ),
            EditableParameter(
                key = "game_code",
                label = "Game Code (0x0000)",
                group = "Boot Header",
                type = ParamValueType.TEXT,
                originalValue = header.gameCode,
                currentValue = header.gameCode,
                maxLength = 4,
                description = "Código de 4 caracteres ASCII (el 4º indica región)."
            ),
            EditableParameter(
                key = "maker_code",
                label = "Maker Code (0x0004)",
                group = "Boot Header",
                type = ParamValueType.TEXT,
                originalValue = header.makerCode,
                currentValue = header.makerCode,
                maxLength = 2,
                description = "Identificador de editor de 2 caracteres (ej. 01=Nintendo, 69=EA)."
            ),
            EditableParameter(
                key = "disc_number",
                label = "Número de disco (0x0006)",
                group = "Boot Header",
                type = ParamValueType.INTEGER,
                originalValue = header.discNumber.toString(),
                currentValue = header.discNumber.toString(),
                minValue = 1L,
                maxValue = 2L,
                description = "1 = Disco 1 (0x00), 2 = Disco 2 (0x01)."
            ),
            EditableParameter(
                key = "revision",
                label = "Revisión / Versión (0x0007)",
                group = "Boot Header",
                type = ParamValueType.INTEGER,
                originalValue = header.version.toString(),
                currentValue = header.version.toString(),
                minValue = 0L,
                maxValue = 255L,
                description = "Byte de revisión oficial del disco."
            ),
            EditableParameter(
                key = "audio_streaming",
                label = "Audio Streaming (0x0008)",
                group = "Boot Header",
                type = ParamValueType.BOOLEAN,
                originalValue = header.audioStreaming.toString(),
                currentValue = header.audioStreaming.toString(),
                description = "Habilita bandera de streaming ADPCM de disco."
            ),
            EditableParameter(
                key = "stream_buffer_size",
                label = "Stream Buffer Size (0x0009)",
                group = "Boot Header",
                type = ParamValueType.INTEGER,
                originalValue = header.streamBufferSize.toString(),
                currentValue = header.streamBufferSize.toString(),
                minValue = 0L,
                maxValue = 255L,
                description = "Tamaño de búfer para audio streaming."
            )
        )
    }

    fun parseStructuredConfig(fileName: String, content: String): List<EditableParameter> {
        val ext = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
        return if (ext == "json" || content.trimStart().startsWith("{")) {
            parseJsonConfig(content)
        } else {
            parseIniConfig(content)
        }
    }

    private fun parseJsonConfig(raw: String): List<EditableParameter> {
        val obj = JSONObject(raw)
        val params = mutableListOf<EditableParameter>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.opt(k)
            when (v) {
                is Boolean -> params.add(EditableParameter(k, k, "JSON", ParamValueType.BOOLEAN, v.toString(), v.toString()))
                is Number -> params.add(EditableParameter(k, k, "JSON", ParamValueType.INTEGER, v.toString(), v.toString()))
                is String -> params.add(EditableParameter(k, k, "JSON", ParamValueType.TEXT, v, v, maxLength = 256))
            }
        }
        return params
    }

    private fun parseIniConfig(raw: String): List<EditableParameter> {
        val params = mutableListOf<EditableParameter>()
        var currentSection = "General"
        for (line in raw.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";")) continue
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                currentSection = trimmed.removePrefix("[").removeSuffix("]").trim()
                continue
            }
            val eq = trimmed.indexOf('=')
            if (eq <= 0) continue
            val key = trimmed.substring(0, eq).trim()
            val value = trimmed.substring(eq + 1).trim()
            val type = when {
                value.equals("true", true) || value.equals("false", true) -> ParamValueType.BOOLEAN
                value.toLongOrNull() != null -> ParamValueType.INTEGER
                else -> ParamValueType.TEXT
            }
            params.add(
                EditableParameter(
                    key = "$currentSection.$key",
                    label = key,
                    group = currentSection,
                    type = type,
                    originalValue = value,
                    currentValue = value,
                    maxLength = if (type == ParamValueType.TEXT) 256 else null
                )
            )
        }
        return params
    }

    fun validateParameterValue(param: EditableParameter, candidate: String): String? {
        return when (param.type) {
            ParamValueType.INTEGER -> {
                val n = candidate.trim().toLongOrNull()
                    ?: return "Debe ser un número entero válido."
                if (param.minValue != null && n < param.minValue) {
                    return "El valor mínimo permitido es ${param.minValue}."
                }
                if (param.maxValue != null && n > param.maxValue) {
                    return "El valor máximo permitido es ${param.maxValue}."
                }
                null
            }
            ParamValueType.BOOLEAN -> {
                if (candidate.equals("true", true) || candidate.equals("false", true)) null
                else "Debe ser 'true' o 'false'."
            }
            ParamValueType.TEXT -> {
                if (param.maxLength != null && candidate.length > param.maxLength) {
                    "Longitud máxima: ${param.maxLength} caracteres."
                } else null
            }
        }
    }

    fun exportConfigJson(params: List<EditableParameter>): String {
        val obj = JSONObject()
        for (p in params) {
            when (p.type) {
                ParamValueType.INTEGER -> obj.put(p.key, p.currentValue.toLongOrNull() ?: 0L)
                ParamValueType.BOOLEAN -> obj.put(p.key, p.currentValue.toBoolean())
                ParamValueType.TEXT -> obj.put(p.key, p.currentValue)
            }
        }
        return obj.toString(2)
    }

    fun buildBootHeaderPatchOps(params: List<EditableParameter>): List<PatchByteOp> {
        val ops = mutableListOf<PatchByteOp>()
        for (p in params) {
            if (!p.isModified) continue
            val err = validateParameterValue(p, p.currentValue)
            if (err != null) throw IOException("Parámetro '${p.label}' inválido: $err")
            when (p.key) {
                "internal_title" -> {
                    val slot = ByteArray(64) { 0 }
                    val enc = p.currentValue.toByteArray(Charsets.US_ASCII)
                    System.arraycopy(enc, 0, slot, 0, minOf(enc.size, 63))
                    ops.add(PatchByteOp(GameCubeSpec.OFFSET_GAME_NAME.toLong(), null, slot, "Título -> ${p.currentValue}"))
                }
                "game_code" -> {
                    val enc = p.currentValue.uppercase().padEnd(4, '0').take(4).toByteArray(Charsets.US_ASCII)
                    ops.add(PatchByteOp(GameCubeSpec.OFFSET_GAME_CODE.toLong(), null, enc, "Game Code -> ${p.currentValue.uppercase()}"))
                }
                "maker_code" -> {
                    val enc = p.currentValue.uppercase().padEnd(2, '0').take(2).toByteArray(Charsets.US_ASCII)
                    ops.add(PatchByteOp(GameCubeSpec.OFFSET_MAKER_CODE.toLong(), null, enc, "Maker -> ${p.currentValue.uppercase()}"))
                }
                "disc_number" -> {
                    val discByte = ((p.currentValue.toInt() - 1).coerceIn(0, 1)).toByte()
                    ops.add(PatchByteOp(GameCubeSpec.OFFSET_DISC_ID.toLong(), null, byteArrayOf(discByte), "Disco -> ${p.currentValue}"))
                }
                "revision" -> {
                    val revByte = p.currentValue.toInt().coerceIn(0, 255).toByte()
                    ops.add(PatchByteOp(GameCubeSpec.OFFSET_VERSION.toLong(), null, byteArrayOf(revByte), "Revisión -> ${p.currentValue}"))
                }
                "audio_streaming" -> {
                    val flag = if (p.currentValue.toBoolean()) 1.toByte() else 0.toByte()
                    ops.add(PatchByteOp(GameCubeSpec.OFFSET_AUDIO_STREAMING.toLong(), null, byteArrayOf(flag), "Audio Streaming -> ${p.currentValue}"))
                }
                "stream_buffer_size" -> {
                    val sz = p.currentValue.toInt().coerceIn(0, 255).toByte()
                    ops.add(PatchByteOp(GameCubeSpec.OFFSET_STREAM_BUFFER_SIZE.toLong(), null, byteArrayOf(sz), "Stream Buffer -> ${p.currentValue}"))
                }
            }
        }
        return ops
    }
}
