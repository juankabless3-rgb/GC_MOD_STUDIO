package com.example

import android.graphics.Color
import androidx.room.Room
import com.example.core.audio.AudioEngine
import com.example.core.audio.DecodedAudio
import com.example.core.character.CharacterModEngine
import com.example.core.model3d.Model3DEngine
import com.example.core.mods.ModCategories
import com.example.core.mods.ModManager
import com.example.core.mods.ModManifest
import com.example.core.resources.ResourceDetectionEngine
import com.example.core.texture.GcTextureFormat
import com.example.core.texture.TextureEngine
import com.example.data.local.AppDatabase
import com.example.data.local.AppliedModEntity
import com.example.data.local.BackupEntity
import com.example.data.local.GameEntity
import com.example.data.local.GameFileEntity
import com.example.data.local.GameMetadataEntity
import com.example.data.local.PatchPackageEntity
import com.example.data.local.ScanHistoryEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
class EnginesAndRoomTest {

    private lateinit var db: AppDatabase

    @Before
    fun setup() {
        val ctx = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun modManager_manifestRoundtrip_conflictsAndDependencies() {
        val m1 = ModManifest(
            packageId = "hd_ui",
            name = "HD UI Pack",
            version = "1.0.0",
            author = "Local",
            category = ModCategories.TEXTURES,
            description = "UI textures",
            targetGameId = "GNWE69",
            targetRegion = "E",
            targetRevision = "0",
            affectedFiles = listOf("/ui/menu.tpl"),
            fileHashes = mapOf("/ui/menu.tpl" to "ABCD"),
            dependencies = listOf("missing_core"),
            requiredTools = "Texture Editor",
            installInstructions = "Copy"
        )
        val json = ModManager.buildManifestJson(m1)
        val parsed = ModManager.parseManifestJson(json)
        assertEquals(m1.packageId, parsed.packageId)
        assertEquals(m1.affectedFiles, parsed.affectedFiles)
        assertEquals(m1.dependencies, parsed.dependencies)

        val e1 = ModManager.toEntity(m1)
        val e2 = ModManager.toEntity(m1.copy(packageId = "alt_ui", name = "Alt UI", dependencies = emptyList()))
        val report = ModManager.analyzeConflicts(listOf(e1, e2))
        assertTrue(report.hasIssues)
        assertEquals(1, report.overlappingFiles.size)
        assertEquals("/ui/menu.tpl", report.overlappingFiles[0].first)
        assertEquals(1, report.missingDependencies.size)
        assertEquals("missing_core", report.missingDependencies[0].second)
    }

    @Test
    fun textureEngine_tplBtiBmpRoundtrip_andValidation() {
        val pixels = IntArray(4 * 4) { i ->
            if (i % 2 == 0) Color.argb(255, 255, 0, 128) else Color.argb(255, 0, 229, 255)
        }
        val tplBytes = TextureEngine.encodeTpl(4, 4, pixels, GcTextureFormat.RGBA8)
        val decodedTpl = TextureEngine.decodeTpl(tplBytes)
        assertEquals(4, decodedTpl.width)
        assertEquals(4, decodedTpl.height)
        assertEquals(pixels[0], decodedTpl.argbPixels[0])
        assertEquals(pixels[1], decodedTpl.argbPixels[1])

        val btiBytes = TextureEngine.encodeBti(4, 4, pixels, GcTextureFormat.RGB5A3)
        val decodedBti = TextureEngine.decodeBti(btiBytes)
        assertEquals(4, decodedBti.width)
        assertEquals(4, decodedBti.height)

        val bmpBytes = TextureEngine.encodeBmp(4, 4, pixels)
        val decodedBmp = TextureEngine.decodeBmp(bmpBytes)
        assertEquals(4, decodedBmp.width)
        assertEquals(pixels[0], decodedBmp.argbPixels[0])

        assertNull(TextureEngine.validateReplacementCompatibility(decodedTpl, decodedBti))
        val wrongSize = decodedTpl.copy(width = 8, height = 8, pixelCount = 64)
        assertNotNull(TextureEngine.validateReplacementCompatibility(decodedTpl, wrongSize))
    }

    @Test
    fun model3DEngine_objParseExportAndCompare() {
        val obj = """
            v 0 0 0
            v 1 0 0
            v 0 1 0
            vn 0 0 1
            vt 0 0
            usemtl skin
            f 1/1/1 2/1/1 3/1/1
        """.trimIndent()
        val mesh = Model3DEngine.parseObj("tri.obj", obj)
        assertEquals(3, mesh.vertexCount)
        assertEquals(1, mesh.polygonCount)
        assertTrue(mesh.hasNormals)
        assertTrue(mesh.hasUvs)
        assertEquals(listOf("skin"), mesh.materials)

        val exported = Model3DEngine.exportObj(mesh)
        assertTrue(exported.contains("f 1 2 3"))
        val reparsed = Model3DEngine.parseObj("tri_out.obj", exported)
        assertEquals(3, reparsed.vertexCount)
        assertTrue(Model3DEngine.compareModels(mesh, reparsed).contains("+0"))
    }

    @Test
    fun audioEngine_wavAiffDspDecode_andVolumeScale() {
        val pcm = ShortArray(100) { i -> (i * 100 - 5000).toShort() }
        val base = DecodedAudio("PCM", 32000, 1, 16, pcm)

        val wav = AudioEngine.encodeWav(base)
        val decodedWav = AudioEngine.decodeWav(wav)
        assertEquals(32000, decodedWav.sampleRate)
        assertEquals(100, decodedWav.pcmSamples.size)
        assertEquals(pcm[50], decodedWav.pcmSamples[50])

        val aiff = AudioEngine.encodeAiff(base)
        val decodedAiff = AudioEngine.decodeAiff(aiff)
        assertEquals(32000, decodedAiff.sampleRate)
        assertEquals(pcm[25], decodedAiff.pcmSamples[25])

        val scaled = AudioEngine.applyVolumeScale(base, 0.5f)
        assertEquals((pcm[0] * 0.5f).toInt().toShort(), scaled.pcmSamples[0])

        // Minimal valid 96-byte DSP ADPCM header + 1 frame (8 bytes, 14 samples)
        val dsp = ByteArray(0x60 + 8)
        ByteBuffer.wrap(dsp).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(0, 14) // numSamples
            putInt(8, 32000) // sampleRate
            putShort(0x1C, 0) // coeff 0
            putShort(0x1E, 0)
        }
        dsp[0x60] = 0x02 // pred=0, scale=1<<2=4
        dsp[0x61] = 0x12 // nibbles +1, +2
        val decodedDsp = AudioEngine.decodeDspAdpcm(dsp)
        assertEquals(14, decodedDsp.pcmSamples.size)
        assertEquals(4, decodedDsp.pcmSamples[0].toInt())
        assertEquals(8, decodedDsp.pcmSamples[1].toInt())
    }

    @Test
    fun characterEngine_andDuplicateDetection_useRealFstOnly() {
        val files = listOf(
            GameFileEntity(
                gameDbId = 1, indexInFst = 1, name = "fighter01.bin", extension = "bin",
                fullPath = "/fighters/fighter01/fighter01.bin", parentPath = "/fighters/fighter01",
                isDirectory = false, fileOffset = 0x1000, fileSize = 4096, signatureHex = "AABBCCDD"
            ),
            GameFileEntity(
                gameDbId = 1, indexInFst = 2, name = "fighter01_tex.bin", extension = "bin",
                fullPath = "/fighters/fighter01/fighter01_tex.bin", parentPath = "/fighters/fighter01",
                isDirectory = false, fileOffset = 0x2000, fileSize = 4096, signatureHex = "AABBCCDD"
            )
        )
        val dupAnnotated = ResourceDetectionEngine.annotateDuplicates(files)
        assertTrue(dupAnnotated.all { it.isDuplicate })

        val groups = CharacterModEngine.groupRealCharacterAssets("def_jam_ffny", files)
        assertEquals(1, groups.size)
        assertTrue(groups[0].adapterName.contains("Def Jam"))
        assertEquals(2, groups[0].files.size)
    }

    @Test
    fun roomV2_persistsAllEntitiesWithRelations() = runBlocking {
        val now = System.currentTimeMillis()
        val gameId = db.gameDao().insert(
            GameEntity(
                displayName = "Def Jam: Fight for NY", internalTitle = "DEF JAM FFNY",
                gameId = "GNWE69", makerCode = "69", publisherName = "Electronic Arts",
                regionCode = "E", regionLabel = "NTSC-U", discNumber = 1, version = 0,
                fileName = "defjam.iso", safUri = "content://test/defjam.iso",
                fileSizeBytes = 102400L, magicWordHex = "0xC2339F3D", isValidGameCubeIso = true,
                dolOffset = 0x1000, dolSizeBytes = 0x2000, dolEntryPointHex = "0x80003100",
                fstOffset = 0x3000, fstSizeBytes = 0x400, fstMaxSizeBytes = 0x400,
                totalFolders = 1, totalFiles = 2, crc32Hex = "DEADBEEF", sha256Hex = "1234",
                audioStreamingEnabled = false, recognizedProfile = "def_jam_ffny",
                engineBackendUsed = "JVM", importedAt = now, lastAnalyzedAt = now
            )
        )
        db.gameMetadataDao().upsert(
            GameMetadataEntity(
                gameDbId = gameId, catalogKey = "def_jam_ffny", recognizedTitle = "Def Jam: Fight for NY",
                isKnownGame = true, revisionLabel = "Rev 0", formatExtension = "iso",
                isStandardSize = false, hasValidFst = true, hasValidDol = true,
                corruptEntryCount = 0, outOfBoundsCount = 0, duplicateResourceCount = 0,
                compatibleResourceCount = 1, characterAdapterId = "adapter_def_jam_ffny",
                warningsSummary = "", updatedAt = now
            )
        )
        db.gameFileDao().insertAll(
            listOf(
                GameFileEntity(
                    gameDbId = gameId, indexInFst = 1, name = "a.tpl", extension = "tpl",
                    fullPath = "/a.tpl", parentPath = "/", isDirectory = false,
                    fileOffset = 0x4000, fileSize = 512, detectedFormat = "TPL (1 tex)"
                )
            )
        )
        val patchId = db.patchPackageDao().insert(
            PatchPackageEntity(
                name = "Test Patch", description = "Desc", targetGameId = "GNWE69",
                format = "BYTE_DIFF", operationsJson = "[]", operationCount = 0,
                expectedInputSha256 = null, expectedInputSize = null, sourceUri = null,
                author = "Local", createdAt = now, lastAppliedAt = null
            )
        )
        val backupId = db.backupDao().insert(
            BackupEntity(
                gameDbId = gameId, label = "Initial", originalUri = "content://test/defjam.iso",
                originalFileName = "defjam.iso", originalSizeBytes = 102400L,
                originalCrc32Hex = "DEADBEEF", originalSha256Hex = "1234",
                restoredAt = null, createdAt = now
            )
        )
        db.appliedModDao().insert(
            AppliedModEntity(
                gameDbId = gameId, modName = "Test Patch", patchPackageId = patchId,
                modificationId = null, backupId = backupId, outputUri = null,
                outputFileName = "out.iso", outputCrc32Hex = "CAFEBABE", outputSha256Hex = "5678",
                operationsApplied = 1, status = "APPLIED", appliedAt = now
            )
        )
        db.scanHistoryDao().insert(
            ScanHistoryEntity(
                category = "IMPORT", severity = "OK", title = "Imported",
                details = "OK", gameIdRef = "GNWE69", durationMs = 10, timestamp = now
            )
        )

        assertEquals(1, db.gameDao().observeAll().first().size)
        assertNotNull(db.gameMetadataDao().observeForGame(gameId).first())
        assertEquals(1, db.gameFileDao().observeChildren(gameId, "/").first().size)
        assertEquals(1, db.patchPackageDao().observeAll().first().size)
        assertEquals(1, db.backupDao().observeAll().first().size)
        assertEquals(1, db.appliedModDao().observeAll().first().size)
        assertEquals(1, db.scanHistoryDao().observeAll().first().size)
    }
}
