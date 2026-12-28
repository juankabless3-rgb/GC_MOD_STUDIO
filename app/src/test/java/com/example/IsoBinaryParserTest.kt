package com.example

import com.example.core.BinaryUtils
import com.example.core.GameCubeSpec
import com.example.core.IsoBinaryParser
import com.example.core.PatchEngine
import com.example.core.PatchFormat
import com.example.core.fst.FstAnalyzerEngine
import com.example.core.recognition.GameRecognitionEngine
import com.example.core.resources.CompatibilityStatus
import com.example.core.resources.ResourceCategories
import com.example.core.resources.ResourceDetectionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32

@RunWith(RobolectricTestRunner::class)
class IsoBinaryParserTest {

    private fun buildValidBootHeader(gameId: String = "GALE01", rev: Int = 2, title: String = "Super Melee Test Header"): ByteArray {
        val header = ByteArray(GameCubeSpec.BOOT_HEADER_SIZE)
        val buf = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        buf.position(0x0000)
        buf.put(gameId.toByteArray(Charsets.US_ASCII))
        buf.put(0x00) // Disc 1
        buf.put(rev.toByte())
        buf.put(0x01) // Audio streaming enabled
        buf.put(0x00)
        buf.position(GameCubeSpec.OFFSET_DVD_MAGIC)
        buf.putInt(GameCubeSpec.DVD_MAGIC_WORD.toInt())
        buf.position(GameCubeSpec.OFFSET_GAME_NAME)
        buf.put(title.toByteArray(Charsets.US_ASCII))
        buf.position(GameCubeSpec.OFFSET_DOL_OFFSET)
        buf.putInt(0x00010000)
        buf.putInt(0x00020000)
        buf.putInt(0x00000100)
        buf.putInt(0x00000200)
        return header
    }

    @Test
    fun parseBootHeader_andRecognition_catalogGames() {
        val ctx = RuntimeEnvironment.getApplication()
        val parser = IsoBinaryParser(ctx.contentResolver)

        val ssbm = GameRecognitionEngine.recognize(parser.parseBootHeader(buildValidBootHeader("GALE01", 2)))
        assertTrue(ssbm.isKnownGame)
        assertEquals("Super Smash Bros. Melee", ssbm.recognizedTitle)
        assertEquals("Nintendo", ssbm.publisherName)
        assertEquals("E", ssbm.regionCode)
        assertTrue(ssbm.revisionLabel.contains("Rev 2"))

        val defJam = GameRecognitionEngine.recognize(parser.parseBootHeader(buildValidBootHeader("GNWE69", 0, "DEF JAM FFNY")))
        assertTrue(defJam.isKnownGame)
        assertEquals("Def Jam: Fight for NY", defJam.recognizedTitle)
        assertEquals("adapter_def_jam_ffny", defJam.characterAdapterId)

        val nfsMw = GameRecognitionEngine.recognize(parser.parseBootHeader(buildValidBootHeader("GOWE69", 0, "NFS MW")))
        assertTrue(nfsMw.isKnownGame)
        assertEquals("Need for Speed: Most Wanted", nfsMw.recognizedTitle)

        val nfsUg = GameRecognitionEngine.recognize(parser.parseBootHeader(buildValidBootHeader("GNDE69", 0, "NFS UG")))
        assertTrue(nfsUg.isKnownGame)
        assertEquals("Need for Speed: Underground", nfsUg.recognizedTitle)

        val nfsUg2 = GameRecognitionEngine.recognize(parser.parseBootHeader(buildValidBootHeader("GUGE69", 0, "NFS UG2")))
        assertTrue(nfsUg2.isKnownGame)
        assertEquals("Need for Speed: Underground 2", nfsUg2.recognizedTitle)

        val unknown = GameRecognitionEngine.recognize(parser.parseBootHeader(buildValidBootHeader("GZZZ99", 0, "Homebrew Disc")))
        assertFalse(unknown.isKnownGame)
        assertEquals("Homebrew Disc", unknown.recognizedTitle)
    }

    @Test
    fun parseBootHeader_rejectsInvalidMagicWord() {
        val ctx = RuntimeEnvironment.getApplication()
        val parser = IsoBinaryParser(ctx.contentResolver)
        val info = parser.parseBootHeader(ByteArray(GameCubeSpec.BOOT_HEADER_SIZE))
        val rec = GameRecognitionEngine.recognize(info)
        assertFalse(info.isValidMagic)
        assertFalse(rec.isKnownGame)
        assertEquals("invalid", rec.catalogKey)
    }

    @Test
    fun fstAnalyzer_parsesValidHierarchy_andExportsJson() {
        val names = "sys\u0000boot.bin\u0000".toByteArray(Charsets.US_ASCII)
        val fst = ByteArray(3 * 12 + names.size)
        val buf = ByteBuffer.wrap(fst).order(ByteOrder.BIG_ENDIAN)

        // Entry 0: root dir (total entries = 3)
        buf.put(1); buf.put(byteArrayOf(0, 0, 0)); buf.putInt(0); buf.putInt(3)
        // Entry 1: dir "sys"
        buf.put(1); buf.put(byteArrayOf(0, 0, 0)); buf.putInt(0); buf.putInt(3)
        // Entry 2: file "boot.bin"
        buf.put(0); buf.put(byteArrayOf(0, 0, 4)); buf.putInt(0x5000); buf.putInt(0x440)
        buf.put(names)

        val result = FstAnalyzerEngine.analyze(fst, 0x100000L)
        assertTrue(result.isStructurallyValid)
        assertEquals(3, result.entries.size)
        assertEquals(2, result.totalFolders)
        assertEquals(1, result.totalFiles)
        assertEquals("/", result.entries[0].fullPath)
        assertEquals("/sys", result.entries[1].fullPath)
        assertEquals("/sys/boot.bin", result.entries[2].fullPath)
        assertEquals(0x5000L, result.entries[2].fileOffset)
        assertEquals(0x440L, result.entries[2].fileSize)

        val json = FstAnalyzerEngine.exportReportJson("GALE01", "test.iso", 0x100000L, result.entries)
        val parsed = org.json.JSONObject(json)
        assertEquals("GALE01", parsed.getString("gameId"))
        assertEquals("/sys/boot.bin", parsed.getJSONArray("entries").getJSONObject(2).getString("path"))
    }

    @Test
    fun fstAnalyzer_detectsCorruptAndOutOfBoundsEntries() {
        val names = "bad.bin\u0000".toByteArray(Charsets.US_ASCII)
        val fst = ByteArray(2 * 12 + names.size)
        val buf = ByteBuffer.wrap(fst).order(ByteOrder.BIG_ENDIAN)
        buf.put(1); buf.put(byteArrayOf(0, 0, 0)); buf.putInt(0); buf.putInt(2)
        // Corrupt flag 0x07 + offset beyond ISO size
        buf.put(7); buf.put(byteArrayOf(0, 0, 0)); buf.putInt(0x200000); buf.putInt(0x1000)
        buf.put(names)

        val result = FstAnalyzerEngine.analyze(fst, 0x10000L)
        assertFalse(result.isStructurallyValid)
        assertTrue(result.corruptEntryCount > 0)
        assertTrue(result.outOfBoundsCount > 0)
        assertTrue(result.entries[1].isCorrupt)
        assertTrue(result.entries[1].isOutOfBounds)
    }

    @Test
    fun resourceDetection_classifiesRealBinarySignatures_andMarksDuplicates() {
        val tplHeader = ByteArray(16)
        ByteBuffer.wrap(tplHeader).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(0x0020AF30); putInt(2); putInt(12)
        }
        val tpl = ResourceDetectionEngine.inspectFile("banner.bin", 1024L, tplHeader)
        assertEquals(ResourceCategories.TEXTURES, tpl.category)
        assertEquals(CompatibilityStatus.COMPATIBLE, tpl.compatibilityStatus)

        val wavHeader = "RIFF\u0024\u0000\u0000\u0000WAVE".toByteArray(Charsets.US_ASCII)
        val wav = ResourceDetectionEngine.inspectFile("sfx.dat", 4096L, wavHeader)
        assertEquals(ResourceCategories.SFX, wav.category)
        assertEquals(CompatibilityStatus.COMPATIBLE, wav.compatibilityStatus)

        val glbHeader = "glTF\u0002\u0000\u0000\u0000\u0064\u0000\u0000\u0000".toByteArray(Charsets.US_ASCII)
        val glb = ResourceDetectionEngine.inspectFile("mesh.bin", 2048L, glbHeader)
        assertEquals(ResourceCategories.MODELS_3D, glb.category)

        val dolHeader = ByteArray(0xE8)
        ByteBuffer.wrap(dolHeader).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(0, 0x100)
            putInt(0xE0, 0x80003100.toInt())
        }
        val dol = ResourceDetectionEngine.inspectFile("main.dol", 65536L, dolHeader)
        assertEquals(ResourceCategories.EXECUTABLES, dol.category)

        val unknown = ResourceDetectionEngine.inspectFile("mystery.bin", 512L, byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8))
        assertEquals(ResourceCategories.UNKNOWN, unknown.category)
        assertEquals(CompatibilityStatus.UNKNOWN, unknown.compatibilityStatus)
    }

    @Test
    fun universalPatchEngine_ipsBpsUpsPpfAndXdelta() {
        val ctx = RuntimeEnvironment.getApplication()
        val parser = IsoBinaryParser(ctx.contentResolver)
        val engine = PatchEngine(ctx.contentResolver, parser)

        // IPS standard + RLE
        val ips = byteArrayOf(
            'P'.code.toByte(), 'A'.code.toByte(), 'T'.code.toByte(), 'C'.code.toByte(), 'H'.code.toByte(),
            0x00, 0x00, 0x20, 0x00, 0x02, 0x41, 0x42,
            0x00, 0x00, 0x30, 0x00, 0x00, 0x00, 0x04, 0x5A,
            'E'.code.toByte(), 'O'.code.toByte(), 'F'.code.toByte()
        )
        assertEquals(PatchFormat.IPS, engine.detectFormat("test.ips", ips))
        val ipsOps = engine.parseIpsPatch(ips)
        assertEquals(2, ipsOps.size)
        assertEquals("4142", BinaryUtils.bytesToHex(ipsOps[0].replacementBytes, spaced = false))
        assertEquals(4, ipsOps[1].replacementBytes.size)

        // BPS: transform "AAAA" -> "ABBA"
        val src = "AAAA".toByteArray(Charsets.US_ASCII)
        val dst = "ABBA".toByteArray(Charsets.US_ASCII)
        val bps = buildSimpleBps(src, dst)
        assertEquals(PatchFormat.BPS, engine.detectFormat("mod.bps", bps))
        val patchedBps = engine.applyBpsPatchBytes(src, bps)
        assertEquals("ABBA", String(patchedBps, Charsets.US_ASCII))

        // UPS: XOR byte 1 and 2
        val ups = buildSimpleUps(src, dst)
        assertEquals(PatchFormat.UPS, engine.detectFormat("mod.ups", ups))
        val patchedUps = engine.applyUpsPatchBytes(src, ups)
        assertEquals("ABBA", String(patchedUps, Charsets.US_ASCII))

        // PPF3 without block check
        val ppf = ByteArray(60 + 9 + 2)
        "PPF30".toByteArray(Charsets.US_ASCII).copyInto(ppf, 0)
        ppf[57] = 0
        ByteBuffer.wrap(ppf).order(ByteOrder.LITTLE_ENDIAN).apply {
            position(60)
            putLong(0x40L)
            put(2)
            put(0x11); put(0x22)
        }
        assertEquals(PatchFormat.PPF, engine.detectFormat("disc.ppf", ppf))
        val ppfOps = engine.parsePpfPatch(ppf)
        assertEquals(1, ppfOps.size)
        assertEquals(0x40L, ppfOps[0].offset)

        // VCDIFF / xdelta3 signature
        val xdelta = byteArrayOf(0xD6.toByte(), 0xC3.toByte(), 0xC4.toByte(), 0x00, 0x00, 0x01)
        assertEquals(PatchFormat.XDELTA, engine.detectFormat("patch.xdelta", xdelta))
        assertTrue(engine.inspectXdeltaHeader(xdelta).contains("VCDIFF"))
    }

    private fun buildSimpleBps(src: ByteArray, dst: ByteArray): ByteArray {
        val out = mutableListOf<Byte>()
        out.addAll("BPS1".toByteArray(Charsets.US_ASCII).toList())
        encodeBpsNum(src.size.toLong(), out)
        encodeBpsNum(dst.size.toLong(), out)
        encodeBpsNum(0L, out) // metadata len = 0
        // SourceRead 1 byte ('A')
        encodeBpsNum(((1L - 1L) shl 2) or 0L, out)
        // TargetRead 2 bytes ('B','B')
        encodeBpsNum(((2L - 1L) shl 2) or 1L, out)
        out.add('B'.code.toByte())
        out.add('B'.code.toByte())
        // SourceRead 1 byte ('A')
        encodeBpsNum(((1L - 1L) shl 2) or 0L, out)
        // Footer CRC32s
        writeU32LE(crc32(src), out)
        writeU32LE(crc32(dst), out)
        writeU32LE(0L, out)
        return out.toByteArray()
    }

    private fun buildSimpleUps(src: ByteArray, dst: ByteArray): ByteArray {
        val out = mutableListOf<Byte>()
        out.addAll("UPS1".toByteArray(Charsets.US_ASCII).toList())
        encodeBpsNum(src.size.toLong(), out)
        encodeBpsNum(dst.size.toLong(), out)
        encodeBpsNum(1L, out) // skip 1 byte
        out.add((src[1].toInt() xor dst[1].toInt()).toByte())
        out.add((src[2].toInt() xor dst[2].toInt()).toByte())
        out.add(0)
        writeU32LE(crc32(src), out)
        writeU32LE(crc32(dst), out)
        writeU32LE(0L, out)
        return out.toByteArray()
    }

    private fun encodeBpsNum(value: Long, out: MutableList<Byte>) {
        var v = value
        while (true) {
            val x = (v and 0x7FL).toInt()
            v = v ushr 7
            if (v == 0L) {
                out.add((0x80 or x).toByte())
                break
            }
            out.add(x.toByte())
            v -= 1L
        }
    }

    private fun writeU32LE(v: Long, out: MutableList<Byte>) {
        out.add((v and 0xFFL).toByte())
        out.add(((v ushr 8) and 0xFFL).toByte())
        out.add(((v ushr 16) and 0xFFL).toByte())
        out.add(((v ushr 24) and 0xFFL).toByte())
    }

    private fun crc32(bytes: ByteArray): Long = CRC32().apply { update(bytes) }.value
}
