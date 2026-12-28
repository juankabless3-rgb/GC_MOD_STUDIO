package com.example.core.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.core.BinaryUtils
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

data class DecodedAudio(
    val sourceFormat: String,
    val sampleRate: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val pcmSamples: ShortArray,
    val loopEnabled: Boolean = false
) {
    val durationMs: Long
        get() {
            if (sampleRate <= 0 || channels <= 0) return 0L
            val frames = pcmSamples.size / channels
            return (frames * 1000L) / sampleRate
        }
}

/**
 * Fase 16: Real Audio Modification Engine supporting:
 * - GameCube DSP ADPCM (96-byte header, 16 official coefficients, 4-bit nibbles -> 16-bit PCM)
 * - WAV (RIFF PCM 8/16-bit reader & writer)
 * - AIFF (FORM/COMM/SSND big-endian PCM reader & writer)
 * - Real volume scaling & Android AudioTrack playback.
 */
object AudioEngine {

    private var activeTrack: AudioTrack? = null

    fun decode(fileName: String, bytes: ByteArray): DecodedAudio {
        if (bytes.size >= 12) {
            val magic = String(bytes, 0, 4, Charsets.US_ASCII)
            if (magic == "RIFF" && String(bytes, 8, 4, Charsets.US_ASCII) == "WAVE") {
                return decodeWav(bytes)
            }
            if (magic == "FORM" && (String(bytes, 8, 4, Charsets.US_ASCII) == "AIFF")) {
                return decodeAiff(bytes)
            }
        }
        val ext = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
        if (ext == "dsp" && bytes.size >= 0x60) {
            return decodeDspAdpcm(bytes)
        }
        throw IOException("Formato de audio no compatible ($fileName). Soportados: DSP ADPCM, WAV y AIFF.")
    }

    fun decodeWav(bytes: ByteArray): DecodedAudio {
        if (bytes.size < 44) throw IOException("Archivo WAV demasiado corto.")
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        var channels = 1
        var sampleRate = 44100
        var bitsPerSample = 16
        var audioFormat = 1
        var dataStart = -1
        var dataSize = 0

        while (pos + 8 <= bytes.size) {
            val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = buf.getInt(pos + 4)
            pos += 8
            if (chunkId == "fmt " && pos + 16 <= bytes.size) {
                audioFormat = buf.getShort(pos).toInt() and 0xFFFF
                channels = buf.getShort(pos + 2).toInt() and 0xFFFF
                sampleRate = buf.getInt(pos + 4)
                bitsPerSample = buf.getShort(pos + 14).toInt() and 0xFFFF
            } else if (chunkId == "data") {
                dataStart = pos
                dataSize = minOf(chunkSize, bytes.size - pos)
                break
            }
            pos += chunkSize + (chunkSize and 1)
        }
        if (dataStart < 0 || audioFormat != 1) {
            throw IOException("Solo se admiten archivos WAV PCM sin comprimir.")
        }
        val samples = when (bitsPerSample) {
            16 -> {
                val count = dataSize / 2
                ShortArray(count) { i -> buf.getShort(dataStart + i * 2) }
            }
            8 -> ShortArray(dataSize) { i -> (((bytes[dataStart + i].toInt() and 0xFF) - 128) shl 8).toShort() }
            else -> throw IOException("Profundidad WAV no soportada ($bitsPerSample bits).")
        }
        return DecodedAudio("WAV PCM ($bitsPerSample-bit)", sampleRate, channels, bitsPerSample, samples)
    }

    fun encodeWav(audio: DecodedAudio): ByteArray {
        val dataBytes = audio.pcmSamples.size * 2
        val out = ByteArray(44 + dataBytes)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt(36 + dataBytes)
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(16)
        buf.putShort(1) // PCM
        buf.putShort(audio.channels.toShort())
        buf.putInt(audio.sampleRate)
        buf.putInt(audio.sampleRate * audio.channels * 2)
        buf.putShort((audio.channels * 2).toShort())
        buf.putShort(16)
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(dataBytes)
        for (s in audio.pcmSamples) buf.putShort(s)
        return out
    }

    fun decodeAiff(bytes: ByteArray): DecodedAudio {
        if (bytes.size < 54) throw IOException("Archivo AIFF demasiado corto.")
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        var pos = 12
        var channels = 1
        var bitsPerSample = 16
        var sampleRate = 44100
        var dataStart = -1
        var dataSize = 0

        while (pos + 8 <= bytes.size) {
            val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = buf.getInt(pos + 4)
            pos += 8
            if (chunkId == "COMM" && pos + 18 <= bytes.size) {
                channels = buf.getShort(pos).toInt() and 0xFFFF
                bitsPerSample = buf.getShort(pos + 6).toInt() and 0xFFFF
                sampleRate = readIeee80SampleRate(bytes, pos + 8)
            } else if (chunkId == "SSND" && pos + 8 <= bytes.size) {
                val offset = buf.getInt(pos)
                dataStart = pos + 8 + offset
                dataSize = minOf(chunkSize - 8 - offset, bytes.size - dataStart)
                break
            }
            pos += chunkSize + (chunkSize and 1)
        }
        if (dataStart < 0 || dataSize <= 0) throw IOException("Bloque SSND inválido en AIFF.")
        val count = dataSize / 2
        val samples = ShortArray(count) { i -> buf.getShort(dataStart + i * 2) }
        return DecodedAudio("AIFF PCM ($bitsPerSample-bit)", sampleRate, channels, bitsPerSample, samples)
    }

    fun encodeAiff(audio: DecodedAudio): ByteArray {
        val sampleDataLen = audio.pcmSamples.size * 2
        val totalSize = 12 + 26 + 16 + sampleDataLen
        val out = ByteArray(totalSize)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.BIG_ENDIAN)
        buf.put("FORM".toByteArray(Charsets.US_ASCII))
        buf.putInt(totalSize - 8)
        buf.put("AIFF".toByteArray(Charsets.US_ASCII))
        // COMM chunk
        buf.put("COMM".toByteArray(Charsets.US_ASCII))
        buf.putInt(18)
        buf.putShort(audio.channels.toShort())
        buf.putInt(audio.pcmSamples.size / maxOf(1, audio.channels))
        buf.putShort(16)
        writeIeee80SampleRate(buf, audio.sampleRate)
        // SSND chunk
        buf.put("SSND".toByteArray(Charsets.US_ASCII))
        buf.putInt(sampleDataLen + 8)
        buf.putInt(0); buf.putInt(0)
        for (s in audio.pcmSamples) buf.putShort(s)
        return out
    }

    /**
     * Real Nintendo GameCube 4-bit DSP ADPCM decoder (96-byte header + 8-byte frames / 14 samples).
     */
    fun decodeDspAdpcm(bytes: ByteArray): DecodedAudio {
        if (bytes.size < 0x60) throw IOException("Cabecera DSP ADPCM incompleta.")
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        val numSamples = BinaryUtils.readUInt32BE(bytes, 0).toInt()
        val sampleRate = BinaryUtils.readUInt32BE(bytes, 8).toInt().coerceIn(4000, 96000)
        val loopFlag = BinaryUtils.readUInt16BE(bytes, 12) != 0
        val coeffs = IntArray(16) { i -> buf.getShort(0x1C + i * 2).toInt() }
        var hist1 = buf.getShort(0x3E).toInt()
        var hist2 = buf.getShort(0x40).toInt()

        val outSamples = ShortArray(numSamples.coerceIn(0, (bytes.size - 0x60) * 2))
        var outIdx = 0
        var pos = 0x60

        while (outIdx < outSamples.size && pos < bytes.size) {
            val predScale = bytes[pos++].toInt() and 0xFF
            val scale = 1 shl (predScale and 0x0F)
            val coefIdx = ((predScale ushr 4) and 0x07).coerceIn(0, 7)
            val c1 = coeffs[coefIdx * 2]
            val c2 = coeffs[coefIdx * 2 + 1]

            for (i in 0 until 14) {
                if (outIdx >= outSamples.size) break
                val byteIdx = pos + (i / 2)
                if (byteIdx >= bytes.size) break
                val rawByte = bytes[byteIdx].toInt() and 0xFF
                var nibble = if (i % 2 == 0) (rawByte ushr 4) else (rawByte and 0x0F)
                if (nibble >= 8) nibble -= 16
                val sample = (((nibble * scale) shl 11) + 1024 + (c1 * hist1 + c2 * hist2)) shr 11
                val clamped = sample.coerceIn(-32768, 32767)
                hist2 = hist1
                hist1 = clamped
                outSamples[outIdx++] = clamped.toShort()
            }
            pos += 7
        }
        return DecodedAudio("DSP ADPCM", sampleRate, 1, 16, outSamples, loopFlag)
    }

    fun applyVolumeScale(audio: DecodedAudio, gain: Float): DecodedAudio {
        val safeGain = gain.coerceIn(0f, 2.5f)
        val scaled = ShortArray(audio.pcmSamples.size) { i ->
            (audio.pcmSamples[i] * safeGain).toInt().coerceIn(-32768, 32767).toShort()
        }
        return audio.copy(pcmSamples = scaled)
    }

    /**
     * Fase 24: Real linear-interpolation PCM sample-rate resampler preserving channel layout.
     */
    fun resampleToRate(audio: DecodedAudio, targetSampleRate: Int): DecodedAudio {
        val safeTarget = targetSampleRate.coerceIn(8000, 96000)
        if (audio.pcmSamples.isEmpty() || audio.sampleRate == safeTarget) return audio.copy(sampleRate = safeTarget)
        val ch = audio.channels.coerceAtLeast(1)
        val srcFrames = audio.pcmSamples.size / ch
        if (srcFrames < 2) return audio.copy(sampleRate = safeTarget)
        val ratio = audio.sampleRate.toDouble() / safeTarget.toDouble()
        val dstFrames = maxOf(1, (srcFrames / ratio).toInt())
        val out = ShortArray(dstFrames * ch)
        for (f in 0 until dstFrames) {
            val srcPos = f * ratio
            val i0 = srcPos.toInt().coerceIn(0, srcFrames - 1)
            val i1 = (i0 + 1).coerceIn(0, srcFrames - 1)
            val frac = srcPos - i0
            for (c in 0 until ch) {
                val s0 = audio.pcmSamples[i0 * ch + c].toDouble()
                val s1 = audio.pcmSamples[i1 * ch + c].toDouble()
                out[f * ch + c] = (s0 + (s1 - s0) * frac).toInt().coerceIn(-32768, 32767).toShort()
            }
        }
        return audio.copy(sampleRate = safeTarget, pcmSamples = out)
    }

    fun buildWaveformBars(samples: ShortArray, barCount: Int = 64): List<Float> {
        if (samples.isEmpty() || barCount <= 0) return emptyList()
        val step = maxOf(1, samples.size / barCount)
        return List(barCount) { b ->
            val start = b * step
            val end = minOf(samples.size, start + step)
            var peak = 0
            for (i in start until end) {
                val a = abs(samples[i].toInt())
                if (a > peak) peak = a
            }
            (peak / 32768f).coerceIn(0.04f, 1f)
        }
    }

    fun playPcm(audio: DecodedAudio) {
        stopPlayback()
        if (audio.pcmSamples.isEmpty()) return
        val channelMask = if (audio.channels >= 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
        val byteLen = audio.pcmSamples.size * 2
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(audio.sampleRate.coerceIn(8000, 96000))
                    .setChannelMask(channelMask)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(maxOf(byteLen, 4096))
            .build()
        track.write(audio.pcmSamples, 0, audio.pcmSamples.size)
        track.play()
        activeTrack = track
    }

    fun stopPlayback() {
        try {
            activeTrack?.stop()
            activeTrack?.release()
        } catch (_: Exception) {
        } finally {
            activeTrack = null
        }
    }

    private fun readIeee80SampleRate(bytes: ByteArray, off: Int): Int {
        val exp = (((bytes[off].toInt() and 0x7F) shl 8) or (bytes[off + 1].toInt() and 0xFF)) - 16383
        val mantissa = BinaryUtils.readUInt32BE(bytes, off + 2)
        val rate = if (exp >= 0) (mantissa.toDouble() / (1L shl (31 - exp))) else 44100.0
        return rate.toInt().coerceIn(8000, 96000)
    }

    private fun writeIeee80SampleRate(buf: ByteBuffer, sampleRate: Int) {
        // Common 80-bit IEEE754 encoding for integer sample rates
        var exp = 16383 + 31
        var mant = sampleRate.toLong()
        while (mant > 0 && (mant and 0x80000000L) == 0L) {
            mant = mant shl 1
            exp--
        }
        buf.putShort(exp.toShort())
        buf.putInt(mant.toInt())
        buf.putInt(0)
    }
}
