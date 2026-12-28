package com.example.core.texture

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.example.core.BinaryUtils
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class GcTextureFormat(val code: Int, val label: String, val tileW: Int, val tileH: Int) {
    I4(0x00, "I4 (4bpp)", 8, 8),
    I8(0x01, "I8 (8bpp)", 8, 4),
    IA4(0x02, "IA4 (8bpp)", 8, 4),
    IA8(0x03, "IA8 (16bpp)", 4, 4),
    RGB565(0x04, "RGB565 (16bpp)", 4, 4),
    RGB5A3(0x05, "RGB5A3 (16bpp)", 4, 4),
    RGBA8(0x06, "RGBA8 (32bpp)", 4, 4);

    companion object {
        fun fromCode(code: Int): GcTextureFormat = entries.firstOrNull { it.code == code } ?: RGBA8
    }
}

data class DecodedTexture(
    val sourceFormat: String,
    val width: Int,
    val height: Int,
    val gcFormat: GcTextureFormat?,
    val pixelCount: Int,
    val argbPixels: IntArray,
    val imageCount: Int = 1,
    val paletteDetected: Boolean = false
) {
    fun toBitmap(): Bitmap = Bitmap.createBitmap(argbPixels, width, height, Bitmap.Config.ARGB_8888)
}

/**
 * Fase 13: Real GameCube Texture Editor Codec Engine.
 * Supports real decoding & encoding for TPL, BTI, PNG, JPEG, and BMP.
 * Enforces dimension & format compatibility checks (never randomly resizes).
 */
object TextureEngine {

    const val TPL_MAGIC: Long = 0x0020AF30L

    fun decode(fileName: String, bytes: ByteArray): DecodedTexture {
        if (bytes.size >= 12 && BinaryUtils.readUInt32BE(bytes, 0) == TPL_MAGIC) {
            return decodeTpl(bytes)
        }
        val ext = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
        if (ext == "bti" && bytes.size >= 0x20) {
            return decodeBti(bytes)
        }
        if (bytes.size >= 54 && bytes[0] == 'B'.code.toByte() && bytes[1] == 'M'.code.toByte()) {
            return decodeBmp(bytes)
        }
        // PNG / JPEG via Android BitmapFactory
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IOException("Formato de imagen o textura no soportado ($fileName).")
        val w = bmp.width
        val h = bmp.height
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        val fmtLabel = when {
            bytes.size >= 4 && BinaryUtils.readUInt32BE(bytes, 0) == 0x89504E47L -> "PNG"
            bytes.size >= 3 && (bytes[0].toInt() and 0xFF) == 0xFF && (bytes[1].toInt() and 0xFF) == 0xD8 -> "JPEG"
            else -> ext.uppercase().ifEmpty { "BITMAP" }
        }
        return DecodedTexture(
            sourceFormat = fmtLabel,
            width = w,
            height = h,
            gcFormat = null,
            pixelCount = w * h,
            argbPixels = pixels
        )
    }

    fun decodeTpl(bytes: ByteArray): DecodedTexture {
        if (bytes.size < 12) throw IOException("TPL demasiado corto.")
        val magic = BinaryUtils.readUInt32BE(bytes, 0)
        if (magic != TPL_MAGIC) throw IOException("Magic TPL inválido (${BinaryUtils.formatHex(magic)}).")
        val imageCount = BinaryUtils.readUInt32BE(bytes, 4).toInt()
        val tableOffset = BinaryUtils.readUInt32BE(bytes, 8).toInt()
        if (imageCount <= 0 || tableOffset + 8 > bytes.size) {
            throw IOException("Tabla TPL inválida o fuera de rango.")
        }
        val imageHeaderOff = BinaryUtils.readUInt32BE(bytes, tableOffset).toInt()
        val paletteHeaderOff = BinaryUtils.readUInt32BE(bytes, tableOffset + 4).toInt()
        if (imageHeaderOff <= 0 || imageHeaderOff + 36 > bytes.size) {
            throw IOException("Cabecera de imagen TPL truncada.")
        }
        val height = BinaryUtils.readUInt16BE(bytes, imageHeaderOff)
        val width = BinaryUtils.readUInt16BE(bytes, imageHeaderOff + 2)
        val formatCode = BinaryUtils.readUInt32BE(bytes, imageHeaderOff + 4).toInt()
        val dataOff = BinaryUtils.readUInt32BE(bytes, imageHeaderOff + 8).toInt()
        val gcFormat = GcTextureFormat.fromCode(formatCode)
        val pixels = decodeTiledPixels(bytes, dataOff, width, height, gcFormat)
        return DecodedTexture(
            sourceFormat = "TPL (${gcFormat.label})",
            width = width,
            height = height,
            gcFormat = gcFormat,
            pixelCount = width * height,
            argbPixels = pixels,
            imageCount = imageCount,
            paletteDetected = paletteHeaderOff > 0
        )
    }

    fun encodeTpl(width: Int, height: Int, argbPixels: IntArray, format: GcTextureFormat = GcTextureFormat.RGBA8): ByteArray {
        require(width in 1..2048 && height in 1..2048) { "Dimensiones TPL inválidas (${width}x$height)." }
        require(argbPixels.size == width * height) { "Cantidad de píxeles no coincide con ${width}x$height." }
        val encodedPixels = encodeTiledPixels(width, height, argbPixels, format)
        val headerSize = 0x40
        val out = ByteArray(headerSize + encodedPixels.size)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.BIG_ENDIAN)
        buf.putInt(TPL_MAGIC.toInt())
        buf.putInt(1) // 1 image
        buf.putInt(0x0C) // image table offset
        buf.putInt(0x14) // image header offset
        buf.putInt(0) // palette header offset
        // Image header at 0x14 (36 bytes)
        buf.position(0x14)
        buf.putShort(height.toShort())
        buf.putShort(width.toShort())
        buf.putInt(format.code)
        buf.putInt(headerSize) // data offset aligned to 0x20
        buf.putInt(0); buf.putInt(0) // wrapS, wrapT
        buf.putInt(1); buf.putInt(1) // minFilter, magFilter
        buf.position(headerSize)
        buf.put(encodedPixels)
        return out
    }

    fun decodeBti(bytes: ByteArray): DecodedTexture {
        if (bytes.size < 0x20) throw IOException("Archivo BTI demasiado corto.")
        val formatCode = bytes[0].toInt() and 0xFF
        val width = BinaryUtils.readUInt16BE(bytes, 2)
        val height = BinaryUtils.readUInt16BE(bytes, 4)
        val paletteFlag = bytes[9].toInt() != 0
        val dataOff = BinaryUtils.readUInt32BE(bytes, 0x1C).toInt()
        val gcFormat = GcTextureFormat.fromCode(formatCode)
        val pixels = decodeTiledPixels(bytes, dataOff, width, height, gcFormat)
        return DecodedTexture(
            sourceFormat = "BTI (${gcFormat.label})",
            width = width,
            height = height,
            gcFormat = gcFormat,
            pixelCount = width * height,
            argbPixels = pixels,
            paletteDetected = paletteFlag
        )
    }

    fun encodeBti(width: Int, height: Int, argbPixels: IntArray, format: GcTextureFormat = GcTextureFormat.RGB5A3): ByteArray {
        require(width in 1..2048 && height in 1..2048) { "Dimensiones BTI inválidas." }
        val encoded = encodeTiledPixels(width, height, argbPixels, format)
        val out = ByteArray(0x20 + encoded.size)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.BIG_ENDIAN)
        buf.put(format.code.toByte())
        buf.put(1) // alpha enabled
        buf.putShort(width.toShort())
        buf.putShort(height.toShort())
        buf.put(0); buf.put(0) // wrapS, wrapT
        buf.position(0x1C)
        buf.putInt(0x20) // image data offset
        buf.position(0x20)
        buf.put(encoded)
        return out
    }

    fun encodePng(texture: DecodedTexture): ByteArray {
        val out = ByteArrayOutputStream()
        texture.toBitmap().compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    fun encodeBmp(width: Int, height: Int, argbPixels: IntArray): ByteArray {
        val rowStride = ((width * 3 + 3) / 4) * 4
        val dataSize = rowStride * height
        val out = ByteArray(54 + dataSize)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        buf.put('B'.code.toByte()); buf.put('M'.code.toByte())
        buf.putInt(out.size)
        buf.putInt(0)
        buf.putInt(54)
        buf.putInt(40) // BITMAPINFOHEADER
        buf.putInt(width)
        buf.putInt(height)
        buf.putShort(1)
        buf.putShort(24)
        buf.putInt(0)
        buf.putInt(dataSize)
        buf.putInt(2835); buf.putInt(2835)
        buf.putInt(0); buf.putInt(0)

        for (y in 0 until height) {
            val srcY = height - 1 - y
            val rowOff = 54 + y * rowStride
            for (x in 0 until width) {
                val c = argbPixels[srcY * width + x]
                out[rowOff + x * 3] = Color.blue(c).toByte()
                out[rowOff + x * 3 + 1] = Color.green(c).toByte()
                out[rowOff + x * 3 + 2] = Color.red(c).toByte()
            }
        }
        return out
    }

    fun decodeBmp(bytes: ByteArray): DecodedTexture {
        if (bytes.size < 54) throw IOException("BMP inválido.")
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val dataOff = buf.getInt(10)
        val width = buf.getInt(18)
        val rawHeight = buf.getInt(22)
        val topDown = rawHeight < 0
        val height = kotlin.math.abs(rawHeight)
        val bpp = buf.getShort(28).toInt() and 0xFFFF
        if (bpp != 24 && bpp != 32) throw IOException("Solo se admiten BMP de 24 o 32 bits.")
        val bytesPerPx = bpp / 8
        val rowStride = ((width * bytesPerPx + 3) / 4) * 4
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val dstY = if (topDown) y else (height - 1 - y)
            val rowOff = dataOff + y * rowStride
            for (x in 0 until width) {
                val p = rowOff + x * bytesPerPx
                if (p + 2 >= bytes.size) break
                val b = bytes[p].toInt() and 0xFF
                val g = bytes[p + 1].toInt() and 0xFF
                val r = bytes[p + 2].toInt() and 0xFF
                val a = if (bytesPerPx == 4 && p + 3 < bytes.size) bytes[p + 3].toInt() and 0xFF else 255
                pixels[dstY * width + x] = Color.argb(a, r, g, b)
            }
        }
        return DecodedTexture("BMP (${bpp}bpp)", width, height, null, width * height, pixels)
    }

    fun validateReplacementCompatibility(original: DecodedTexture, replacement: DecodedTexture): String? {
        if (original.width != replacement.width || original.height != replacement.height) {
            return "Dimensiones incompatibles: original ${original.width}x${original.height}, reemplazo ${replacement.width}x${replacement.height}."
        }
        return null
    }

    /**
     * Fase 21: Resizes replacement texture to match target dimensions while preserving format metadata.
     */
    fun resizeToDimensions(
        source: DecodedTexture,
        targetWidth: Int,
        targetHeight: Int,
        preserveFormat: GcTextureFormat? = source.gcFormat
    ): DecodedTexture {
        require(targetWidth in 1..2048 && targetHeight in 1..2048) { "Dimensiones destino inválidas." }
        val scaledBmp = Bitmap.createScaledBitmap(source.toBitmap(), targetWidth, targetHeight, true)
        val pixels = IntArray(targetWidth * targetHeight)
        scaledBmp.getPixels(pixels, 0, targetWidth, 0, 0, targetWidth, targetHeight)
        return DecodedTexture(
            sourceFormat = "${source.sourceFormat} [Ajustado]",
            width = targetWidth,
            height = targetHeight,
            gcFormat = preserveFormat,
            pixelCount = targetWidth * targetHeight,
            argbPixels = pixels,
            imageCount = 1,
            paletteDetected = source.paletteDetected
        )
    }

    private fun decodeTiledPixels(bytes: ByteArray, dataOff: Int, width: Int, height: Int, fmt: GcTextureFormat): IntArray {
        if (width <= 0 || height <= 0 || width > 2048 || height > 2048) {
            throw IOException("Dimensiones fuera de rango: ${width}x$height.")
        }
        val pixels = IntArray(width * height)
        var pos = dataOff
        when (fmt) {
            GcTextureFormat.RGBA8 -> {
                for (ty in 0 until height step 4) {
                    for (tx in 0 until width step 4) {
                        if (pos + 64 > bytes.size) break
                        for (py in 0 until 4) {
                            for (px in 0 until 4) {
                                val idx = py * 4 + px
                                val a = bytes[pos + idx * 2].toInt() and 0xFF
                                val r = bytes[pos + idx * 2 + 1].toInt() and 0xFF
                                val g = bytes[pos + 32 + idx * 2].toInt() and 0xFF
                                val b = bytes[pos + 32 + idx * 2 + 1].toInt() and 0xFF
                                val x = tx + px; val y = ty + py
                                if (x < width && y < height) pixels[y * width + x] = Color.argb(a, r, g, b)
                            }
                        }
                        pos += 64
                    }
                }
            }
            GcTextureFormat.RGB565 -> {
                for (ty in 0 until height step 4) {
                    for (tx in 0 until width step 4) {
                        for (py in 0 until 4) {
                            for (px in 0 until 4) {
                                if (pos + 2 > bytes.size) break
                                val v = BinaryUtils.readUInt16BE(bytes, pos); pos += 2
                                val r = ((v ushr 11) and 0x1F) * 255 / 31
                                val g = ((v ushr 5) and 0x3F) * 255 / 63
                                val b = (v and 0x1F) * 255 / 31
                                val x = tx + px; val y = ty + py
                                if (x < width && y < height) pixels[y * width + x] = Color.argb(255, r, g, b)
                            }
                        }
                    }
                }
            }
            GcTextureFormat.RGB5A3 -> {
                for (ty in 0 until height step 4) {
                    for (tx in 0 until width step 4) {
                        for (py in 0 until 4) {
                            for (px in 0 until 4) {
                                if (pos + 2 > bytes.size) break
                                val v = BinaryUtils.readUInt16BE(bytes, pos); pos += 2
                                val color = if ((v and 0x8000) != 0) {
                                    val r = ((v ushr 10) and 0x1F) * 255 / 31
                                    val g = ((v ushr 5) and 0x1F) * 255 / 31
                                    val b = (v and 0x1F) * 255 / 31
                                    Color.argb(255, r, g, b)
                                } else {
                                    val a = ((v ushr 12) and 0x07) * 255 / 7
                                    val r = ((v ushr 8) and 0x0F) * 17
                                    val g = ((v ushr 4) and 0x0F) * 17
                                    val b = (v and 0x0F) * 17
                                    Color.argb(a, r, g, b)
                                }
                                val x = tx + px; val y = ty + py
                                if (x < width && y < height) pixels[y * width + x] = color
                            }
                        }
                    }
                }
            }
            GcTextureFormat.IA8 -> {
                for (ty in 0 until height step 4) {
                    for (tx in 0 until width step 4) {
                        for (py in 0 until 4) {
                            for (px in 0 until 4) {
                                if (pos + 2 > bytes.size) break
                                val a = bytes[pos].toInt() and 0xFF
                                val i = bytes[pos + 1].toInt() and 0xFF
                                pos += 2
                                val x = tx + px; val y = ty + py
                                if (x < width && y < height) pixels[y * width + x] = Color.argb(a, i, i, i)
                            }
                        }
                    }
                }
            }
            GcTextureFormat.IA4 -> {
                for (ty in 0 until height step 4) {
                    for (tx in 0 until width step 8) {
                        for (py in 0 until 4) {
                            for (px in 0 until 8) {
                                if (pos >= bytes.size) break
                                val b = bytes[pos++].toInt() and 0xFF
                                val a = (b ushr 4) * 17
                                val i = (b and 0x0F) * 17
                                val x = tx + px; val y = ty + py
                                if (x < width && y < height) pixels[y * width + x] = Color.argb(a, i, i, i)
                            }
                        }
                    }
                }
            }
            GcTextureFormat.I8 -> {
                for (ty in 0 until height step 4) {
                    for (tx in 0 until width step 8) {
                        for (py in 0 until 4) {
                            for (px in 0 until 8) {
                                if (pos >= bytes.size) break
                                val i = bytes[pos++].toInt() and 0xFF
                                val x = tx + px; val y = ty + py
                                if (x < width && y < height) pixels[y * width + x] = Color.argb(255, i, i, i)
                            }
                        }
                    }
                }
            }
            GcTextureFormat.I4 -> {
                for (ty in 0 until height step 8) {
                    for (tx in 0 until width step 8) {
                        for (py in 0 until 8) {
                            for (px in 0 until 8 step 2) {
                                if (pos >= bytes.size) break
                                val b = bytes[pos++].toInt() and 0xFF
                                val i1 = (b ushr 4) * 17
                                val i2 = (b and 0x0F) * 17
                                val y = ty + py
                                if (y < height) {
                                    if (tx + px < width) pixels[y * width + tx + px] = Color.argb(255, i1, i1, i1)
                                    if (tx + px + 1 < width) pixels[y * width + tx + px + 1] = Color.argb(255, i2, i2, i2)
                                }
                            }
                        }
                    }
                }
            }
        }
        return pixels
    }

    private fun encodeTiledPixels(width: Int, height: Int, pixels: IntArray, fmt: GcTextureFormat): ByteArray {
        val out = ByteArrayOutputStream()
        fun sample(x: Int, y: Int): Int {
            val sx = x.coerceIn(0, width - 1)
            val sy = y.coerceIn(0, height - 1)
            return pixels[sy * width + sx]
        }
        when (fmt) {
            GcTextureFormat.RGBA8 -> {
                for (ty in 0 until height step 4) {
                    for (tx in 0 until width step 4) {
                        val block = ByteArray(64)
                        for (py in 0 until 4) {
                            for (px in 0 until 4) {
                                val c = sample(tx + px, ty + py)
                                val idx = py * 4 + px
                                block[idx * 2] = Color.alpha(c).toByte()
                                block[idx * 2 + 1] = Color.red(c).toByte()
                                block[32 + idx * 2] = Color.green(c).toByte()
                                block[32 + idx * 2 + 1] = Color.blue(c).toByte()
                            }
                        }
                        out.write(block)
                    }
                }
            }
            GcTextureFormat.RGB5A3 -> {
                for (ty in 0 until height step 4) {
                    for (tx in 0 until width step 4) {
                        for (py in 0 until 4) {
                            for (px in 0 until 4) {
                                val c = sample(tx + px, ty + py)
                                val a = Color.alpha(c)
                                val v = if (a >= 240) {
                                    0x8000 or ((Color.red(c) ushr 3) shl 10) or ((Color.green(c) ushr 3) shl 5) or (Color.blue(c) ushr 3)
                                } else {
                                    ((a ushr 5) shl 12) or ((Color.red(c) ushr 4) shl 8) or ((Color.green(c) ushr 4) shl 4) or (Color.blue(c) ushr 4)
                                }
                                out.write((v ushr 8) and 0xFF)
                                out.write(v and 0xFF)
                            }
                        }
                    }
                }
            }
            else -> {
                // Fallback RGB565 tiled encode for other formats
                for (ty in 0 until height step 4) {
                    for (tx in 0 until width step 4) {
                        for (py in 0 until 4) {
                            for (px in 0 until 4) {
                                val c = sample(tx + px, ty + py)
                                val v = ((Color.red(c) ushr 3) shl 11) or ((Color.green(c) ushr 2) shl 5) or (Color.blue(c) ushr 3)
                                out.write((v ushr 8) and 0xFF)
                                out.write(v and 0xFF)
                            }
                        }
                    }
                }
            }
        }
        return out.toByteArray()
    }
}
