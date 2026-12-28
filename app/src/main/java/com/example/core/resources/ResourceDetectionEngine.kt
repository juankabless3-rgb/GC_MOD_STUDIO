package com.example.core.resources

import com.example.core.BinaryUtils
import com.example.core.GameCubeSpec
import com.example.data.local.GameFileEntity

object ResourceCategories {
    const val MODELS_3D = "MODELOS_3D"
    const val TEXTURES = "TEXTURAS"
    const val MUSIC = "MUSICA"
    const val SFX = "EFECTOS_SONIDO"
    const val VOICES = "VOCES"
    const val ANIMATIONS = "ANIMACIONES"
    const val CHARACTERS = "PERSONAJES"
    const val VEHICLES = "VEHICULOS"
    const val STAGES = "ESCENARIOS"
    const val CONFIG = "CONFIGURACIONES"
    const val EXECUTABLES = "EJECUTABLES"
    const val UNKNOWN = "DESCONOCIDOS"
}

object CompatibilityStatus {
    const val COMPATIBLE = "COMPATIBLE"
    const val REQUIRES_TOOL = "REQUIERE_HERRAMIENTA"
    const val NOT_COMPATIBLE = "NO_COMPATIBLE"
    const val UNKNOWN = "DESCONOCIDO"
}

data class ResourceMatch(
    val detectedFormat: String,
    val category: String,
    val compatibilityStatus: String,
    val compatibleTool: String,
    val signatureHex: String
)

/**
 * Plugin interface for adding future binary format detectors without modifying engine core.
 */
interface ResourceDetectorPlugin {
    val pluginId: String
    fun detect(fileName: String, extension: String, fileSize: Long, headerBytes: ByteArray): ResourceMatch?
}

/**
 * Fase 10: Real binary-signature & structural Resource Detection Engine.
 * Never classifies a file as texture/model/audio from extension alone.
 */
object ResourceDetectionEngine {

    private val plugins: MutableList<ResourceDetectorPlugin> = mutableListOf(
        TplTextureDetector(),
        DolExecutableDetector(),
        BannerDetector(),
        Yaz0RarcDetector(),
        ThpVideoDetector(),
        WavAudioDetector(),
        AiffAudioDetector(),
        DspAdpcmDetector(),
        GlbModelDetector(),
        GltfJsonModelDetector(),
        ObjModelDetector(),
        BtiTextureDetector(),
        PngJpegBmpDetector(),
        MeleeHsdDatDetector()
    )

    fun registerPlugin(plugin: ResourceDetectorPlugin) {
        plugins.removeAll { it.pluginId == plugin.pluginId }
        plugins.add(0, plugin)
    }

    fun inspectFile(fileName: String, fileSize: Long, headerBytes: ByteArray): ResourceMatch {
        val ext = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
        val sigHex = BinaryUtils.bytesToHex(headerBytes.copyOf(minOf(8, headerBytes.size)), spaced = false)

        for (plugin in plugins) {
            val match = plugin.detect(fileName, ext, fileSize, headerBytes)
            if (match != null) return match
        }

        // Honest fallback: unknown binary structure
        return ResourceMatch(
            detectedFormat = if (ext.isNotEmpty()) "BINARIO (.$ext sin firma reconocida)" else "BINARIO_DESCONOCIDO",
            category = ResourceCategories.UNKNOWN,
            compatibilityStatus = CompatibilityStatus.UNKNOWN,
            compatibleTool = "Hex Viewer / Extractor SAF",
            signatureHex = sigHex
        )
    }

    /**
     * Marks duplicate candidate files using real (fileSize + first-header signature hash).
     */
    fun annotateDuplicates(files: List<GameFileEntity>): List<GameFileEntity> {
        val signatureCounts = files
            .filter { !it.isDirectory && it.fileSize > 0L && it.signatureHex.isNotBlank() }
            .groupingBy { "${it.fileSize}:${it.signatureHex}" }
            .eachCount()

        return files.map { file ->
            if (file.isDirectory || file.fileSize == 0L || file.signatureHex.isBlank()) {
                file
            } else {
                val key = "${file.fileSize}:${file.signatureHex}"
                file.copy(isDuplicate = (signatureCounts[key] ?: 0) > 1)
            }
        }
    }

    private class TplTextureDetector : ResourceDetectorPlugin {
        override val pluginId = "tpl_detector"
        override fun detect(fileName: String, extension: String, fileSize: Long, headerBytes: ByteArray): ResourceMatch? {
            if (headerBytes.size < 12) return null
            val magic = BinaryUtils.readUInt32BE(headerBytes, 0)
            val imageCount = BinaryUtils.readUInt32BE(headerBytes, 4)
            val tableOffset = BinaryUtils.readUInt32BE(headerBytes, 8)
            if (magic == 0x0020AF30L && imageCount in 1..4096 && tableOffset >= 12 && tableOffset < fileSize) {
                return ResourceMatch(
                    detectedFormat = "TPL ($imageCount tex)",
                    category = ResourceCategories.TEXTURES,
                    compatibilityStatus = CompatibilityStatus.COMPATIBLE,
                    compatibleTool = "Texture Editor",
                    signatureHex = "0020AF30"
                )
            }
            return null
        }
    }

    private class BtiTextureDetector : ResourceDetectorPlugin {
        override val pluginId = "bti_detector"
        override fun detect(fileName: String, extension: String, fileSize: Long, headerBytes: ByteArray): ResourceMatch? {
            if (headerBytes.size < 0x20 || extension != "bti") return null
            val format = headerBytes[0].toInt() and 0xFF
            val width = BinaryUtils.readUInt16BE(headerBytes, 2)
            val height = BinaryUtils.readUInt16BE(headerBytes, 4)
            val imageDataOffset = BinaryUtils.readUInt32BE(headerBytes, 0x1C)
            val validFmt = format in setOf(0, 1, 2, 3, 4, 5, 6, 8, 9, 10, 14)
            if (validFmt && width in 1..2048 && height in 1..2048 && imageDataOffset >= 0x20 && imageDataOffset < fileSize) {
                return ResourceMatch(
                    detectedFormat = "BTI (${width}x${height} fmt=$format)",
                    category = ResourceCategories.TEXTURES,
                    compatibilityStatus = CompatibilityStatus.COMPATIBLE,
                    compatibleTool = "Texture Editor",
                    signatureHex = BinaryUtils.bytesToHex(headerBytes.copyOf(6), spaced = false)
                )
            }
            return null
        }
    }

    private class DolExecutableDetector : ResourceDetectorPlugin {
        override val pluginId = "dol_detector"
        override fun detect(fileName: String, extension: String, fileSize: Long, headerBytes: ByteArray): ResourceMatch? {
            if (headerBytes.size < 0xE4) return null
            val firstTextOff = BinaryUtils.readUInt32BE(headerBytes, 0)
            val entryPoint = BinaryUtils.readUInt32BE(headerBytes, 0xE0)
            if (firstTextOff == 0x100L && entryPoint in 0x80000000L..0x817FFFFFL) {
                return ResourceMatch(
                    detectedFormat = "DOL Ejecutable",
                    category = ResourceCategories.EXECUTABLES,
                    compatibilityStatus = CompatibilityStatus.COMPATIBLE,
                    compatibleTool = "ISO Analyzer / DOL Inspector",
                    signatureHex = BinaryUtils.formatHex(firstTextOff, 8)
                )
            }
            if (extension == "rel" && headerBytes.size >= 0x20 && BinaryUtils.readUInt32BE(headerBytes, 0) in 1..9999) {
                return ResourceMatch(
                    detectedFormat = "REL Módulo Relocalizable",
                    category = ResourceCategories.EXECUTABLES,
                    compatibilityStatus = CompatibilityStatus.REQUIRES_TOOL,
                    compatibleTool = "Hex Viewer / Patch Engine",
                    signatureHex = BinaryUtils.bytesToHex(headerBytes.copyOf(8), spaced = false)
                )
            }
            return null
        }
    }

    private class BannerDetector : ResourceDetectorPlugin {
        override val pluginId = "bnr_detector"
        override fun detect(fileName: String, extension: String, fileSize: Long, headerBytes: ByteArray): ResourceMatch? {
            if (headerBytes.size < 4) return null
            val magic = String(headerBytes, 0, 4, Charsets.US_ASCII)
            if ((magic == "BNR1" || magic == "BNR2") && fileSize >= 0x1960L) {
                return ResourceMatch(
                    detectedFormat = "GameCube Banner ($magic)",
                    category = ResourceCategories.TEXTURES,
                    compatibilityStatus = CompatibilityStatus.REQUIRES_TOOL,
                    compatibleTool = "ISO Analyzer / Extractor",
                    signatureHex = BinaryUtils.bytesToHex(headerBytes.copyOf(4), spaced = false)
                )
            }
            return null
        }
    }

    private class Yaz0RarcDetector : ResourceDetectorPlugin {
        override val pluginId = "archive_detector"
        override fun detect(fileName: String, extension: String, fileSize: Long, headerBytes: ByteArray): ResourceMatch? {
            if (headerBytes.size < 8) return null
            val magic = String(headerBytes, 0, 4, Charsets.US_ASCII)
            if (magic == "Yaz0") {
                val decodedSize = BinaryUtils.readUInt32BE(headerBytes, 4)
                return ResourceMatch(
                    detectedFormat = "Yaz0 Comprimido ($decodedSize B)",
                    category = ResourceCategories.CONFIG,
                    compatibilityStatus = CompatibilityStatus.REQUIRES_TOOL,
                    compatibleTool = "Extractor / Descompresor Yaz0",
                    signatureHex = "59617A30"
                )
            }
            if (magic == "RARC") {
                return ResourceMatch(
                    detectedFormat = "RARC Archivo Nintendo",
                    category = ResourceCategories.STAGES,
                    compatibilityStatus = CompatibilityStatus.REQUIRES_TOOL,
                    compatibleTool = "Extractor RARC",
                    signatureHex = "52415243"
                )
            }
            if (magic == "U\u00AA8-" || BinaryUtils.readUInt32BE(headerBytes, 0) == 0x55AA382DL) {
                return ResourceMatch(
                    detectedFormat = "U8 Archivo Nintendo",
                    category = ResourceCategories.CONFIG,
                    compatibilityStatus = CompatibilityStatus.REQUIRES_TOOL,
                    compatibleTool = "Extractor U8",
                    signatureHex = "55AA382D"
                )
            }
            return null
        }
    }

    private class ThpVideoDetector : ResourceDetectorPlugin {
        override val pluginId = "thp_detector"
        override fun detect(fileName: String, extension: String, fileSize: Long, headerBytes: ByteArray): ResourceMatch? {
            if (headerBytes.size < 8) return null
            if (headerBytes[0] == 'T'.code.toByte() &&
                headerBytes[1] == 'H'.code.toByte() &&
                headerBytes[2] == 'P'.code.toByte() &&
                headerBytes[3] == 0.toByte()
            ) {
                return ResourceMatch(
                    detectedFormat = "THP Vídeo GameCube",
                    category = ResourceCategories.ANIMATIONS,
                    compatibilityStatus = CompatibilityStatus.NOT_COMPATIBLE,
                    compatibleTool = "Extractor SAF",
                    signatureHex = "54485000"
                )
            }
            return null
        }
    }

    private class WavAudioDetector : ResourceDetectorPlugin {
        override val pluginId = "wav_detector"
        override fun detect(fileName: String, extension: String, fileSize: Long, headerBytes: ByteArray): ResourceMatch? {
            if (headerBytes.size < 12) return null
            val riff = String(headerBytes, 0, 4, Charsets.US_ASCII)
            val wave = String(headerBytes, 8, 4, Charsets.US_ASCII)
            if (riff == "RIFF" && wave == "WAVE") {
                val category = if (fileName.contains("vo", ignoreCase = true) || fileName.contains("voice", ignoreCase = true)) {
                    ResourceCategories.VOICES
                } else if (fileSize > 512 * 1024L) {
                    ResourceCategories.MUSIC
                } else {
                    ResourceCategories.SFX
                }
                return ResourceMatch(
                    detectedFormat = "WAV PCM",
                    category = category,
                    compatibilityStatus = CompatibilityStatus.COMPATIBLE,
                    compatibleTool = "Audio Editor",
                    signatureHex = "52494646"
                )
            }
            return null
        }
    }

    private class AiffAudioDetector : ResourceDetectorPlugin {
        override val pluginId = "aiff_detector"
        override fun detect(fileName: String, extension: String, fileSize: Long, headerBytes: ByteArray): ResourceMatch? {
            if (headerBytes.size < 12) return null
            val form = String(headerBytes, 0, 4, Charsets.US_ASCII)
            val aiff = String(headerBytes, 8, 4, Charsets.US_ASCII)
            if (form == "FORM" && (aiff == "AIFF" || aiff == "AIFC")) {
                return ResourceMatch(
                    detectedFormat = "AIFF Audio",
                    category = if (fileSize > 512 * 1024L) ResourceCategories.MUSIC else ResourceCategories.SFX,
                    compatibilityStatus = CompatibilityStatus.COMPATIBLE,
                    compatibleTool = "Audio Editor",
                    signatureHex = "464F524D"
                )
            }
            return null
        }
    }

    private class DspAdpcmDetector : ResourceDetectorPlugin {
        override val pluginId = "dsp_detector"
        override fun detect(fileName: String, extension: String, fileSize: Long, headerBytes: ByteArray): ResourceMatch? {
            if (headerBytes.size < 0x60 || extension != "dsp") return null
            val numSamples = BinaryUtils.readUInt32BE(headerBytes, 0)
            val numNibbles = BinaryUtils.readUInt32BE(headerBytes, 4)
            val sampleRate = BinaryUtils.readUInt32BE(headerBytes, 8)
            val format = BinaryUtils.readUInt16BE(headerBytes, 14)
            if (sampleRate in 4000..96000 && format == 0 && numSamples > 0 && numNibbles >= numSamples) {
                return ResourceMatch(
                    detectedFormat = "DSP ADPCM (${sampleRate} Hz)",
                    category = if (fileSize > 256 * 1024L) ResourceCategories.MUSIC else ResourceCategories.SFX,
                    compatibilityStatus = CompatibilityStatus.COMPATIBLE,
                    compatibleTool = "Audio Editor",
                    signatureHex = BinaryUtils.bytesToHex(headerBytes.copyOf(8), spaced = false)
                )
            }
            return null
        }
    }

    private class GlbModelDetector : ResourceDetectorPlugin {
        override val pluginId = "glb_detector"
        override fun detect(fileName: String, extension: String, fileSize: Long, headerBytes: ByteArray): ResourceMatch? {
            if (headerBytes.size < 12) return null
            val magic = String(headerBytes, 0, 4, Charsets.US_ASCII)
            if (magic == "glTF") {
                return ResourceMatch(
                    detectedFormat = "GLB 3D (glTF Binario)",
                    category = ResourceCategories.MODELS_3D,
                    compatibilityStatus = CompatibilityStatus.COMPATIBLE,
                    compatibleTool = "Model Manager 3D",
                    signatureHex = "676C5446"
                )
            }
            return null
        }
    }

    private class GltfJsonModelDetector : ResourceDetectorPlugin {
        override val pluginId = "gltf_detector"
        override fun detect(fileName: String, extension: String, fileSize: Long, headerBytes: ByteArray): ResourceMatch? {
            if (headerBytes.size < 20) return null
            val preview = String(headerBytes, 0, minOf(headerBytes.size, 256), Charsets.UTF_8).trimStart()
            if (preview.startsWith("{") && preview.contains("\"asset\"") && (preview.contains("\"meshes\"") || preview.contains("\"version\""))) {
                return ResourceMatch(
                    detectedFormat = "glTF JSON 3D",
                    category = ResourceCategories.MODELS_3D,
                    compatibilityStatus = CompatibilityStatus.COMPATIBLE,
                    compatibleTool = "Model Manager 3D",
                    signatureHex = "7B226173"
                )
            }
            return null
        }
    }

    private class ObjModelDetector : ResourceDetectorPlugin {
        override val pluginId = "obj_detector"
        override fun detect(fileName: String, extension: String, fileSize: Long, headerBytes: ByteArray): ResourceMatch? {
            if (headerBytes.size < 8) return null
            val preview = String(headerBytes, 0, minOf(headerBytes.size, 256), Charsets.US_ASCII)
            if ((preview.contains("\nv ") || preview.startsWith("v ")) && (preview.contains("\nf ") || preview.contains("vt ") || preview.contains("vn "))) {
                return ResourceMatch(
                    detectedFormat = "OBJ Malla 3D",
                    category = ResourceCategories.MODELS_3D,
                    compatibilityStatus = CompatibilityStatus.COMPATIBLE,
                    compatibleTool = "Model Manager 3D",
                    signatureHex = BinaryUtils.bytesToHex(headerBytes.copyOf(4), spaced = false)
                )
            }
            return null
        }
    }

    private class PngJpegBmpDetector : ResourceDetectorPlugin {
        override val pluginId = "std_image_detector"
        override fun detect(fileName: String, extension: String, fileSize: Long, headerBytes: ByteArray): ResourceMatch? {
            if (headerBytes.size < 4) return null
            val sig = BinaryUtils.readUInt32BE(headerBytes, 0)
            if (sig == 0x89504E47L) {
                return ResourceMatch("PNG Imagen", ResourceCategories.TEXTURES, CompatibilityStatus.COMPATIBLE, "Texture Editor", "89504E47")
            }
            if ((sig and 0xFFFFFF00L) == 0xFFD8FF00L) {
                return ResourceMatch("JPEG Imagen", ResourceCategories.TEXTURES, CompatibilityStatus.COMPATIBLE, "Texture Editor", "FFD8FF")
            }
            if (headerBytes[0] == 'B'.code.toByte() && headerBytes[1] == 'M'.code.toByte() && fileSize > 54) {
                return ResourceMatch("BMP Imagen", ResourceCategories.TEXTURES, CompatibilityStatus.COMPATIBLE, "Texture Editor", "424D")
            }
            return null
        }
    }

    private class MeleeHsdDatDetector : ResourceDetectorPlugin {
        override val pluginId = "hsd_dat_detector"
        override fun detect(fileName: String, extension: String, fileSize: Long, headerBytes: ByteArray): ResourceMatch? {
            if (headerBytes.size < 0x20 || extension != "dat") return null
            val declaredSize = BinaryUtils.readUInt32BE(headerBytes, 0)
            val dataSize = BinaryUtils.readUInt32BE(headerBytes, 4)
            if (declaredSize > 0 && declaredSize <= fileSize && dataSize in 1 until declaredSize) {
                val category = when {
                    fileName.startsWith("Pl", ignoreCase = true) -> ResourceCategories.CHARACTERS
                    fileName.startsWith("Gr", ignoreCase = true) -> ResourceCategories.STAGES
                    else -> ResourceCategories.MODELS_3D
                }
                return ResourceMatch(
                    detectedFormat = "HSD/DAT Estructura",
                    category = category,
                    compatibilityStatus = CompatibilityStatus.REQUIRES_TOOL,
                    compatibleTool = "Adaptador HSD / Character Engine",
                    signatureHex = BinaryUtils.bytesToHex(headerBytes.copyOf(8), spaced = false)
                )
            }
            return null
        }
    }
}
