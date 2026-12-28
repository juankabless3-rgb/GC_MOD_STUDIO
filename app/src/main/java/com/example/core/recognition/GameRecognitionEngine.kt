package com.example.core.recognition

import com.example.core.GameHeaderInfo

data class GameCatalogProfile(
    val catalogKey: String,
    val canonicalTitle: String,
    val gameCodePrefixes: Set<String>,
    val expectedMakerCodes: Set<String>,
    val knownRevisions: Map<Int, String>,
    val architectureNotes: String,
    val characterAdapterId: String?,
    val compatibleEngineIds: List<String>
)

data class GameRecognitionResult(
    val catalogKey: String,
    val recognizedTitle: String,
    val isKnownGame: Boolean,
    val regionCode: String,
    val regionLabel: String,
    val publisherName: String,
    val revisionLabel: String,
    val profileSummary: String,
    val characterAdapterId: String?,
    val compatibleEngineIds: List<String>
)

/**
 * Fase 7: Extensible local GameCube Game Recognition Engine.
 * Identifies titles strictly from verified Disc Header bytes (never filename alone).
 * Never invents revision strings when the revision byte is not cataloged.
 */
object GameRecognitionEngine {

    private val regionMap = mapOf(
        "E" to "NTSC-U (América)",
        "J" to "NTSC-J (Japón)",
        "P" to "PAL (Europa / Australia)",
        "D" to "PAL (Alemania)",
        "F" to "PAL (Francia)",
        "I" to "PAL (Italia)",
        "S" to "PAL (España)",
        "U" to "PAL (Reino Unido)",
        "X" to "PAL (Multi-idioma)",
        "Y" to "PAL (Multi-idioma)",
        "Z" to "PAL (Especial)"
    )

    private val makerMap = mapOf(
        "01" to "Nintendo",
        "08" to "Capcom",
        "13" to "Electronic Arts Japan",
        "41" to "Ubisoft",
        "4F" to "Eidos Interactive",
        "51" to "Acclaim Entertainment",
        "52" to "Activision",
        "5D" to "Midway Games",
        "60" to "Titus",
        "64" to "LucasArts",
        "69" to "Electronic Arts",
        "6S" to "TDK Mediactive",
        "70" to "Atari / Infogrames",
        "78" to "THQ",
        "7D" to "Vivendi Universal",
        "8P" to "Sega",
        "99" to "Marvelous",
        "A4" to "Konami",
        "AF" to "Namco",
        "B2" to "Bandai",
        "DA" to "Tomy",
        "E9" to "Natsume",
        "GD" to "Square Enix",
        "GQ" to "Hudson Soft"
    )

    private val builtInCatalog: MutableList<GameCatalogProfile> = mutableListOf(
        GameCatalogProfile(
            catalogKey = "def_jam_ffny",
            canonicalTitle = "Def Jam: Fight for NY",
            gameCodePrefixes = setOf("GNWE", "GNWP", "GNWJ"),
            expectedMakerCodes = setOf("69"),
            knownRevisions = mapOf(0 to "Rev 0 (Original)"),
            architectureNotes = "Motor AKI / EA Big. Perfil prioritario con adaptador de recursos de luchadores y audio/texturas por directorio.",
            characterAdapterId = "adapter_def_jam_ffny",
            compatibleEngineIds = listOf("universal_patch", "mod_manager", "texture_editor", "model_editor", "character_engine", "audio_engine")
        ),
        GameCatalogProfile(
            catalogKey = "ssbm",
            canonicalTitle = "Super Smash Bros. Melee",
            gameCodePrefixes = setOf("GALE", "GALP", "GALJ"),
            expectedMakerCodes = setOf("01"),
            knownRevisions = mapOf(
                0 to "Rev 0 (v1.00)",
                1 to "Rev 1 (v1.01)",
                2 to "Rev 2 (v1.02)"
            ),
            architectureNotes = "Arquitectura HAL Laboratory / DAT-HSD con archivos de personajes, escenarios y menús en FST.",
            characterAdapterId = "adapter_ssbm",
            compatibleEngineIds = listOf("universal_patch", "mod_manager", "texture_editor", "model_editor", "character_engine", "audio_engine")
        ),
        GameCatalogProfile(
            catalogKey = "nfs_most_wanted",
            canonicalTitle = "Need for Speed: Most Wanted",
            gameCodePrefixes = setOf("GOWE", "GOWP", "GOWJ"),
            expectedMakerCodes = setOf("69"),
            knownRevisions = mapOf(0 to "Rev 0 (Original)"),
            architectureNotes = "Motor EA Black Box con paquetes de vehículos, texturas y pistas streaming.",
            characterAdapterId = "adapter_nfs_mw",
            compatibleEngineIds = listOf("universal_patch", "mod_manager", "texture_editor", "model_editor", "audio_engine")
        ),
        GameCatalogProfile(
            catalogKey = "nfs_underground",
            canonicalTitle = "Need for Speed: Underground",
            gameCodePrefixes = setOf("GNDE", "GNDP", "GNDJ"),
            expectedMakerCodes = setOf("69"),
            knownRevisions = mapOf(0 to "Rev 0 (Original)"),
            architectureNotes = "Motor EA Black Box Underground v1 con bancos de audio y contenedores geométricos.",
            characterAdapterId = "adapter_nfs_ug1",
            compatibleEngineIds = listOf("universal_patch", "mod_manager", "texture_editor", "model_editor", "audio_engine")
        ),
        GameCatalogProfile(
            catalogKey = "nfs_underground_2",
            canonicalTitle = "Need for Speed: Underground 2",
            gameCodePrefixes = setOf("GUGE", "GUGP", "GUGJ"),
            expectedMakerCodes = setOf("69"),
            knownRevisions = mapOf(0 to "Rev 0 (Original)"),
            architectureNotes = "Motor EA Black Box Underground v2 con activos de ciudad, coches y bandas sonoras.",
            characterAdapterId = "adapter_nfs_ug2",
            compatibleEngineIds = listOf("universal_patch", "mod_manager", "texture_editor", "model_editor", "audio_engine")
        )
    )

    val catalogProfiles: List<GameCatalogProfile>
        get() = builtInCatalog.toList()

    /**
     * Allows extending recognition catalog dynamically without altering core logic.
     */
    fun registerProfile(profile: GameCatalogProfile) {
        builtInCatalog.removeAll { it.catalogKey == profile.catalogKey }
        builtInCatalog.add(profile)
    }

    fun recognize(header: GameHeaderInfo): GameRecognitionResult {
        if (!header.isValidMagic) {
            return GameRecognitionResult(
                catalogKey = "invalid",
                recognizedTitle = "No verificado (Magic inválido)",
                isKnownGame = false,
                regionCode = "?",
                regionLabel = "No verificado",
                publisherName = "Desconocido",
                revisionLabel = "Desconocida",
                profileSummary = "Sin firma DVD Magic (0xC2339F3D). No corresponde a un disco estándar de GameCube.",
                characterAdapterId = null,
                compatibleEngineIds = emptyList()
            )
        }

        val code = header.gameCode.uppercase()
        val maker = header.makerCode.uppercase()
        val regionCode = code.getOrNull(3)?.toString() ?: "?"
        val regionLabel = regionMap[regionCode] ?: "Región personalizada ($regionCode)"
        val publisher = makerMap[maker] ?: "Maker $maker"

        // Strict check: match both 4-char Game Code AND Maker Code to avoid false identifications
        val matched = builtInCatalog.firstOrNull { profile ->
            code in profile.gameCodePrefixes && maker in profile.expectedMakerCodes
        }

        val baseEngines = mutableListOf("universal_patch", "mod_manager", "fst_analyzer", "resource_detector")
        if (header.dolOffset > 0L) baseEngines.add("dol_inspector")

        if (matched != null) {
            val revLabel = matched.knownRevisions[header.version] ?: "Rev ${header.version} (sin nota catalogada)"
            return GameRecognitionResult(
                catalogKey = matched.catalogKey,
                recognizedTitle = matched.canonicalTitle,
                isKnownGame = true,
                regionCode = regionCode,
                regionLabel = regionLabel,
                publisherName = publisher,
                revisionLabel = revLabel,
                profileSummary = "${matched.canonicalTitle} ($regionLabel • $revLabel). ${matched.architectureNotes}",
                characterAdapterId = matched.characterAdapterId,
                compatibleEngineIds = matched.compatibleEngineIds
            )
        }

        return GameRecognitionResult(
            catalogKey = "unknown_${code}_${maker}",
            recognizedTitle = header.internalTitle.ifBlank { "Juego desconocido ($code$maker)" },
            isKnownGame = false,
            regionCode = regionCode,
            regionLabel = regionLabel,
            publisherName = publisher,
            revisionLabel = "Rev ${header.version} (dato cabecera 0x0007)",
            profileSummary = "Game ID no catalogado (${header.gameId}, $publisher). Compatible con análisis FST/DOL, detector de recursos y parches binarios universales.",
            characterAdapterId = null,
            compatibleEngineIds = baseEngines
        )
    }
}
