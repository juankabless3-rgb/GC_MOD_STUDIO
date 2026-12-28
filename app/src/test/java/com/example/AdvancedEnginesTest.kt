package com.example

import com.example.core.BinaryUtils
import com.example.core.GameCubeSpec
import com.example.core.GameHeaderInfo
import com.example.core.audio.AudioEngine
import com.example.core.audio.DecodedAudio
import com.example.core.builder.IsoBuilderEngine
import com.example.core.editor.InternalFileEditorEngine
import com.example.core.fst.FstAnalyzerEngine
import com.example.core.model3d.Model3DEngine
import com.example.core.model3d.ModelMeshData
import com.example.core.model3d.Vec3
import com.example.core.mods.ModManager
import com.example.core.nintendont.NintendontEngine
import com.example.core.params.ParamValueType
import com.example.core.params.ParameterEditorEngine
import com.example.core.texture.DecodedTexture
import com.example.core.texture.GcTextureFormat
import com.example.core.texture.TextureEngine
import com.example.core.wii.DiscPlatform
import com.example.core.wii.WiiDiscAnalyzer
import com.example.data.local.GameEntity
import com.example.data.local.GameFileEntity
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
class AdvancedEnginesTest {

    // ---------------------------------------------------------
    // Fases 17–18: WiiDiscAnalyzer
    // ---------------------------------------------------------
    @Test
    fun wiiDiscAnalyzer_detectsMagicCatalogAndPartitions() {
        val header = ByteArray(0x440)
        "RMCE01".toByteArray(Charsets.US_ASCII).copyInto(header, 0)
        header[0x0006] = 0 // Disc 1
        header[0x0007] = 2 // Revision 2
        val hb = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        hb.putInt(WiiDiscAnalyzer.OFFSET_WII_MAGIC, WiiDiscAnalyzer.WII_MAGIC_WORD.toInt())
        "Internal MKWii".toByteArray(Charsets.US_ASCII).copyInto(header, GameCubeSpec.OFFSET_GAME_NAME)

        assertEquals(DiscPlatform.WII, WiiDiscAnalyzer.detectPlatform(header))
        assertEquals("Mario Kart Wii", WiiDiscAnalyzer.lookupWiiTitle("RMCE")?.first)
        assertEquals("Super Smash Bros. Brawl", WiiDiscAnalyzer.lookupWiiTitle("RSBE")?.first)

        // Build partition header table (0x40000): 1 group with 2 partitions pointing to 0x40020
        val tableBytes = ByteArray(WiiDiscAnalyzer.PARTITION_TABLE_READ_SIZE)
        val tb = ByteBuffer.wrap(tableBytes).order(ByteOrder.BIG_ENDIAN)
        tb.putInt(0, 2)
        tb.putInt(4, (0x40020L shr 2).toInt())
        val groups = WiiDiscAnalyzer.parsePartitionHeaderTable(tableBytes)
        assertEquals(1, groups.size)
        assertEquals(2, groups[0].first)
        assertEquals(0x40020L, groups[0].second)

        // Partition entries: DATA (in bounds), UPDATE (out of bounds)
        val entryBytes = ByteArray(16)
        val eb = ByteBuffer.wrap(entryBytes).order(ByteOrder.BIG_ENDIAN)
        eb.putInt(0, (0x50000L shr 2).toInt())
        eb.putInt(4, 0) // DATA
        eb.putInt(8, (0x200000L shr 2).toInt())
        eb.putInt(12, 1) // UPDATE (OOB against 0x100000)

        val partitions = WiiDiscAnalyzer.parsePartitionEntries(0, entryBytes, 2, isoFileSize = 0x100000L)
        assertEquals(2, partitions.size)
        assertEquals("DATA (Juego)", partitions[0].partitionTypeLabel)
        assertFalse(partitions[0].isOutOfBounds)
        assertEquals("UPDATE (Actualización)", partitions[1].partitionTypeLabel)
        assertTrue(partitions[1].isOutOfBounds)

        val report = WiiDiscAnalyzer.buildReport(header, partitions, mutableListOf())
        assertTrue(report.isValidWiiMagic)
        assertEquals("RMCE01", report.gameId)
        assertEquals("Mario Kart Wii", report.internalTitle)
        assertEquals(1, report.discNumber)
        assertEquals(2, report.version)

        val json = WiiDiscAnalyzer.exportWiiReportJson(report, "mkwii.iso", 0x100000L)
        val parsed = JSONObject(json)
        assertEquals("RMCE01", parsed.getString("gameId"))
        assertTrue(parsed.getBoolean("validWiiMagic"))
        assertEquals(2, parsed.getJSONArray("partitions").length())
    }

    // ---------------------------------------------------------
    // Fase 20: InternalFileEditorEngine
    // ---------------------------------------------------------
    @Test
    fun internalFileEditor_validatesShrinkRejectsOversizeAndDir() {
        val fileEntry = GameFileEntity(
            gameDbId = 1,
            indexInFst = 1,
            name = "stage.bin",
            extension = "bin",
            fullPath = "/stage.bin",
            parentPath = "/",
            isDirectory = false,
            fileOffset = 0x800L,
            fileSize = 16L
        )
        val orig = ByteArray(16) { 0x11 }
        val shrunk = ByteArray(10) { i -> if (i < 4) 0x22 else 0x11 }

        val okRes = InternalFileEditorEngine.validateReplacement(fileEntry, orig, "stage_new.bin", shrunk)
        assertTrue(okRes.isValid)
        assertEquals(-6L, okRes.sizeDeltaBytes)
        assertEquals(10, okRes.differingBytesCount) // 4 changed bytes + 6 size delta
        assertTrue(okRes.warnings.isNotEmpty())

        val stage = InternalFileEditorEngine.createStage(fileEntry, orig, "stage_new.bin", shrunk)
        assertTrue(stage.fitsInOriginalSlot)
        assertEquals(64, stage.replacementSha256.length)
        assertEquals(InternalFileEditorEngine.sha256Hex(shrunk), stage.replacementSha256)

        val oversized = ByteArray(20) { 0x33 }
        val overRes = InternalFileEditorEngine.validateReplacement(fileEntry, orig, "big.bin", oversized)
        assertFalse(overRes.isValid)
        assertTrue(overRes.errors.isNotEmpty())

        val dirEntry = fileEntry.copy(isDirectory = true, name = "data", fullPath = "/data")
        val dirRes = InternalFileEditorEngine.validateReplacement(dirEntry, null, "x.bin", shrunk)
        assertFalse(dirRes.isValid)
    }

    // ---------------------------------------------------------
    // Fase 25: ParameterEditorEngine
    // ---------------------------------------------------------
    @Test
    fun parameterEditor_parsesConfigsValidatesAndBuildsHeaderOps() {
        val header = GameHeaderInfo(
            gameCode = "GALE",
            makerCode = "01",
            gameId = "GALE01",
            discNumber = 1,
            version = 2,
            audioStreaming = true,
            streamBufferSize = 10,
            magicWord = GameCubeSpec.DVD_MAGIC_WORD,
            isValidMagic = true,
            internalTitle = "Super Smash Bros Melee",
            dolOffset = 0x500L,
            fstOffset = 0x600L,
            fstSize = 32L,
            fstMaxSize = 32L,
            debugMonitorOffset = 0L,
            userPosition = 0L,
            userLength = 0L
        )
        val params = ParameterEditorEngine.fromGameCubeHeader(header).toMutableList()
        assertEquals(7, params.size)

        // Bounds validation
        val discParam = params.first { it.key == "disc_number" }
        assertNotNull(ParameterEditorEngine.validateParameterValue(discParam, "3"))
        assertNotNull(ParameterEditorEngine.validateParameterValue(discParam, "abc"))

        val titleParam = params.first { it.key == "internal_title" }
        assertNotNull(ParameterEditorEngine.validateParameterValue(titleParam, "A".repeat(70)))

        val streamParam = params.first { it.key == "audio_streaming" }
        assertNotNull(ParameterEditorEngine.validateParameterValue(streamParam, "maybe"))

        // Modify title and revision -> verify patch ops
        val modified = params.map {
            when (it.key) {
                "internal_title" -> it.copy(currentValue = "Melee Mod")
                "revision" -> it.copy(currentValue = "5")
                else -> it
            }
        }
        val ops = ParameterEditorEngine.buildBootHeaderPatchOps(modified)
        assertEquals(2, ops.size)
        assertEquals(GameCubeSpec.OFFSET_GAME_NAME.toLong(), ops[0].offset)
        assertEquals(64, ops[0].replacementBytes.size)
        assertEquals("Melee Mod", BinaryUtils.readNullTerminatedAscii(ops[0].replacementBytes, 0, 64))
        assertEquals(GameCubeSpec.OFFSET_VERSION.toLong(), ops[1].offset)
        assertEquals(5.toByte(), ops[1].replacementBytes[0])

        // JSON config round-trip
        val jsonParams = ParameterEditorEngine.parseStructuredConfig(
            "config.json",
            """{"fps": 60, "widescreen": true, "mode": "pro"}"""
        )
        assertEquals(3, jsonParams.size)
        val exported = JSONObject(ParameterEditorEngine.exportConfigJson(jsonParams))
        assertEquals(60L, exported.getLong("fps"))
        assertTrue(exported.getBoolean("widescreen"))
        assertEquals("pro", exported.getString("mode"))

        // INI config parsing
        val iniParams = ParameterEditorEngine.parseStructuredConfig(
            "settings.ini",
            """
            # comment
            [Video]
            width=640
            vsync=false
            profile=arcade
            """.trimIndent()
        )
        assertEquals(3, iniParams.size)
        assertEquals(ParamValueType.INTEGER, iniParams.first { it.key == "Video.width" }.type)
        assertEquals(ParamValueType.BOOLEAN, iniParams.first { it.key == "Video.vsync" }.type)
        assertEquals(ParamValueType.TEXT, iniParams.first { it.key == "Video.profile" }.type)
    }

    // ---------------------------------------------------------
    // Fase 28: IsoBuilderEngine
    // ---------------------------------------------------------
    @Test
    fun isoBuilder_rebuildsRealGameCubeIsoWithHeaderAndFstUpdate() = runBlocking {
        // Construct minimal valid GC ISO in memory (0x1000 = 4096 bytes)
        val isoSize = 0x1000
        val iso = ByteArray(isoSize)
        val bb = ByteBuffer.wrap(iso).order(ByteOrder.BIG_ENDIAN)
        "GALE01".toByteArray(Charsets.US_ASCII).copyInto(iso, 0x0000)
        "Original Title".toByteArray(Charsets.US_ASCII).copyInto(iso, GameCubeSpec.OFFSET_GAME_NAME)
        bb.putInt(GameCubeSpec.OFFSET_DVD_MAGIC, GameCubeSpec.DVD_MAGIC_WORD.toInt())

        val fstOffset = 0x0500L
        val fileOffset = 0x0800L
        val origFileSize = 32
        val origFileData = ByteArray(origFileSize) { 0x5A }
        origFileData.copyInto(iso, fileOffset.toInt())

        // FST: 2 entries (root + "data.bin")
        val stringTable = "data.bin\u0000".toByteArray(Charsets.US_ASCII)
        val fstSize = 2 * GameCubeSpec.FST_ENTRY_SIZE + stringTable.size
        val fstBytes = ByteArray(fstSize)
        val fb = ByteBuffer.wrap(fstBytes).order(ByteOrder.BIG_ENDIAN)
        // Root entry (dir=1, nameOff=0, parent=0, next=2)
        fb.putInt(0, 0x01000000)
        fb.putInt(4, 0)
        fb.putInt(8, 2)
        // File entry (dir=0, nameOff=0, fileOffset=0x800, fileSize=32)
        fb.putInt(12, 0x00000000)
        fb.putInt(16, fileOffset.toInt())
        fb.putInt(20, origFileSize)
        stringTable.copyInto(fstBytes, 24)
        fstBytes.copyInto(iso, fstOffset.toInt())

        bb.putInt(GameCubeSpec.OFFSET_FST_OFFSET, fstOffset.toInt())
        bb.putInt(GameCubeSpec.OFFSET_FST_SIZE, fstSize)

        val headerBytes = iso.copyOfRange(0, GameCubeSpec.BOOT_HEADER_SIZE)
        val entry = GameFileEntity(
            gameDbId = 1,
            indexInFst = 1,
            name = "data.bin",
            extension = "bin",
            fullPath = "/data.bin",
            parentPath = "/",
            isDirectory = false,
            fileOffset = fileOffset,
            fileSize = origFileSize.toLong()
        )

        // Reject Wii disc explicitly
        val wiiCheck = IsoBuilderEngine.validateBuildPlan(
            sourceSizeBytes = isoSize.toLong(),
            headerBytes = headerBytes,
            fstOffset = fstOffset,
            fstSize = fstSize.toLong(),
            replacements = emptyList(),
            headerOps = emptyList(),
            isWiiDisc = true
        )
        assertFalse(wiiCheck.isValid)

        // Reject invalid magic
        val badHeader = headerBytes.copyOf()
        badHeader[GameCubeSpec.OFFSET_DVD_MAGIC] = 0
        val badMagicCheck = IsoBuilderEngine.validateBuildPlan(
            sourceSizeBytes = isoSize.toLong(),
            headerBytes = badHeader,
            fstOffset = fstOffset,
            fstSize = fstSize.toLong(),
            replacements = emptyList(),
            headerOps = emptyList()
        )
        assertFalse(badMagicCheck.isValid)

        // Reject oversized file replacement
        val oversizedStage = com.example.core.editor.FileReplacementStage(
            fileEntry = entry,
            replacementFileName = "huge.bin",
            replacementBytes = ByteArray(64) { 1 },
            originalHeaderSha256 = "",
            replacementSha256 = ""
        )
        val overCheck = IsoBuilderEngine.validateBuildPlan(
            sourceSizeBytes = isoSize.toLong(),
            headerBytes = headerBytes,
            fstOffset = fstOffset,
            fstSize = fstSize.toLong(),
            replacements = listOf(oversizedStage),
            headerOps = emptyList()
        )
        assertFalse(overCheck.isValid)

        // Valid shrunk replacement (12 bytes inside 32-byte slot) + title change
        val newData = "NEW_GC_DATA!".toByteArray(Charsets.US_ASCII)
        assertEquals(12, newData.size)
        val stage = InternalFileEditorEngine.createStage(entry, origFileData, "data_mod.bin", newData)
        val hdrParams = ParameterEditorEngine.fromGameCubeHeader(
            GameHeaderInfo(
                gameCode = "GALE", makerCode = "01", gameId = "GALE01",
                discNumber = 1, version = 0, audioStreaming = false, streamBufferSize = 0,
                magicWord = GameCubeSpec.DVD_MAGIC_WORD, isValidMagic = true,
                internalTitle = "Original Title", dolOffset = 0L, fstOffset = fstOffset,
                fstSize = fstSize.toLong(), fstMaxSize = fstSize.toLong(),
                debugMonitorOffset = 0L, userPosition = 0L, userLength = 0L
            )
        ).map { if (it.key == "internal_title") it.copy(currentValue = "Rebuilt GC") else it }
        val headerOps = ParameterEditorEngine.buildBootHeaderPatchOps(hdrParams)

        val outStream = ByteArrayOutputStream()
        val result = IsoBuilderEngine.rebuildGameCubeIso(
            sourceProvider = { ByteArrayInputStream(iso) },
            destStream = outStream,
            outputFileName = "rebuilt.iso",
            sourceSizeBytes = isoSize.toLong(),
            headerBytes = headerBytes,
            fstBytes = fstBytes,
            fstOffset = fstOffset,
            replacements = listOf(stage),
            headerOps = headerOps,
            bufferSizeKb = 32
        )

        val rebuilt = outStream.toByteArray()
        assertEquals(isoSize.toLong(), result.bytesWritten)
        assertEquals(1, result.replacedFilesCount)
        assertEquals(1, result.headerOpsApplied)
        assertEquals(1, result.updatedFstSizesCount)
        assertTrue(result.verifiedBootMagic)
        assertEquals(8, result.outputCrc32Hex.length)
        assertEquals(64, result.outputSha256Hex.length)

        // Check Boot Header title & magic preserved
        assertEquals("Rebuilt GC", BinaryUtils.readNullTerminatedAscii(rebuilt, GameCubeSpec.OFFSET_GAME_NAME, 64))
        assertEquals(GameCubeSpec.DVD_MAGIC_WORD, BinaryUtils.readUInt32BE(rebuilt, GameCubeSpec.OFFSET_DVD_MAGIC))

        // Check FST big-endian size updated to 12 bytes
        val rebuiltFst = rebuilt.copyOfRange(fstOffset.toInt(), fstOffset.toInt() + fstSize)
        val analyzed = FstAnalyzerEngine.analyze(rebuiltFst, rebuilt.size.toLong())
        assertTrue(analyzed.isStructurallyValid)
        assertEquals(12L, analyzed.entries.first { !it.isDirectory }.fileSize)

        // Check replacement payload written & remainder zero-padded
        assertArrayEquals(newData, rebuilt.copyOfRange(fileOffset.toInt(), fileOffset.toInt() + 12))
        assertArrayEquals(ByteArray(20) { 0 }, rebuilt.copyOfRange(fileOffset.toInt() + 12, fileOffset.toInt() + 32))

        // Confirm original buffer was never mutated
        assertEquals("Original Title", BinaryUtils.readNullTerminatedAscii(iso, GameCubeSpec.OFFSET_GAME_NAME, 64))
        assertEquals(0x5A.toByte(), iso[fileOffset.toInt()])
    }

    // ---------------------------------------------------------
    // Fase 29: NintendontEngine
    // ---------------------------------------------------------
    @Test
    fun nintendontEngine_sanitizesPathsAndValidatesDisc() {
        assertEquals("Super Smash Bros Melee", NintendontEngine.sanitizeFolderTitle("Super:Smash/Bros*Melee?", "GALE01"))
        assertEquals("GALE01", NintendontEngine.sanitizeFolderTitle("   ///   ", "GALE01"))
        assertEquals("game.iso", NintendontEngine.buildTargetIsoFileName(1))
        assertEquals("disc2.iso", NintendontEngine.buildTargetIsoFileName(2))
        assertEquals("Melee [GALE01]", NintendontEngine.buildFolderName("Melee", "gale01"))

        val validGame = GameEntity(
            id = 1,
            displayName = "Super Smash Bros: Melee",
            internalTitle = "SSBM",
            gameId = "GALE01",
            makerCode = "01",
            publisherName = "Nintendo",
            regionCode = "E",
            regionLabel = "NTSC-U",
            discNumber = 1,
            version = 0,
            fileName = "melee.iso",
            safUri = "content://test/melee.iso",
            fileSizeBytes = GameCubeSpec.STANDARD_GCM_SIZE,
            magicWordHex = "0xC2339F3D",
            isValidGameCubeIso = true,
            dolOffset = 0x10000L,
            dolSizeBytes = 0x20000L,
            dolEntryPointHex = "0x80003100",
            fstOffset = 0x40000L,
            fstSizeBytes = 0x2000L,
            fstMaxSizeBytes = 0x2000L,
            totalFolders = 2,
            totalFiles = 15,
            crc32Hex = "12345678",
            sha256Hex = "AB".repeat(32),
            audioStreamingEnabled = false,
            recognizedProfile = "SSBM",
            engineBackendUsed = "JVM",
            importedAt = 0L,
            lastAnalyzedAt = 0L
        )
        val okReport = NintendontEngine.validateForNintendont(validGame)
        assertTrue(okReport.isCompatible)
        assertEquals("game.iso", okReport.targetIsoFileName)
        assertEquals("games/Super Smash Bros Melee [GALE01]/game.iso", okReport.targetRelativePath)

        val disc2Report = NintendontEngine.validateForNintendont(validGame.copy(discNumber = 2))
        assertEquals("disc2.iso", disc2Report.targetIsoFileName)

        val invalidReport = NintendontEngine.validateForNintendont(
            validGame.copy(isValidGameCubeIso = false, magicWordHex = "0x00000000", totalFiles = 0)
        )
        assertFalse(invalidReport.isCompatible)
        assertTrue(invalidReport.warnings.isNotEmpty())
    }

    // ---------------------------------------------------------
    // Enhancements: Texture, Audio, Model3D, ModManager
    // ---------------------------------------------------------
    @Test
    fun enhancedEngines_resizeResampleValidateMeshAndCompareVersions() {
        // Texture resize preserving GC format
        val srcTex = DecodedTexture(
            sourceFormat = "PNG",
            width = 16,
            height = 16,
            gcFormat = GcTextureFormat.RGB5A3,
            pixelCount = 256,
            argbPixels = IntArray(256) { 0xFF00E5FF.toInt() }
        )
        val resized = TextureEngine.resizeToDimensions(srcTex, 8, 8, GcTextureFormat.RGB5A3)
        assertEquals(8, resized.width)
        assertEquals(8, resized.height)
        assertEquals(64, resized.argbPixels.size)
        assertEquals(GcTextureFormat.RGB5A3, resized.gcFormat)

        // Audio linear resampler (32000 Hz -> 48000 Hz)
        val samples = ShortArray(320) { i -> (i * 100).toShort() }
        val srcAudio = DecodedAudio("WAV", sampleRate = 32000, channels = 1, bitsPerSample = 16, pcmSamples = samples)
        val resampled = AudioEngine.resampleToRate(srcAudio, 48000)
        assertEquals(48000, resampled.sampleRate)
        assertEquals(480, resampled.pcmSamples.size)

        // Model3D mesh validation (NaN, out-of-range, degenerate)
        val badMesh = ModelMeshData(
            name = "broken.obj",
            sourceFormat = "OBJ",
            vertices = listOf(Vec3(0f, 0f, 0f), Vec3(Float.NaN, 1f, 0f), Vec3(1f, 0f, 0f)),
            triangles = listOf(Triple(0, 0, 2), Triple(0, 1, 99)),
            materials = emptyList(),
            hasNormals = false,
            hasUvs = false,
            hasSkinningWeights = false,
            validationWarnings = emptyList()
        )
        val issues = Model3DEngine.validateMesh(badMesh)
        assertEquals(3, issues.size) // non-finite + outOfRange + degenerate

        // ModManager semantic version comparator
        assertTrue(ModManager.compareVersions("2.0.0", "1.9.9") > 0)
        assertTrue(ModManager.compareVersions("1.2", "1.2.0") == 0)
        assertTrue(ModManager.compareVersions("1.0.1", "1.1.0") < 0)
    }
}
