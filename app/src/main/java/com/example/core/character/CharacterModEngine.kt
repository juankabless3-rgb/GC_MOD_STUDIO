package com.example.core.character

import com.example.data.local.GameFileEntity

data class CharacterAdapterProfile(
    val adapterId: String,
    val gameTitle: String,
    val catalogKey: String,
    val pathHints: List<String>,
    val description: String
)

data class CharacterAssetGroup(
    val groupKey: String,
    val adapterName: String,
    val files: List<GameFileEntity>,
    val totalSizeBytes: Long
)

/**
 * Fase 15: Character Modification Engine.
 * Priority profile: Def Jam: Fight for NY, plus extensible adapters for SSBM & NFS series.
 * Operates STRICTLY on real FST entries from the imported ISO — never invents character names.
 */
object CharacterModEngine {

    val adapters: List<CharacterAdapterProfile> = listOf(
        CharacterAdapterProfile(
            adapterId = "adapter_def_jam_ffny",
            gameTitle = "Def Jam: Fight for NY",
            catalogKey = "def_jam_ffny",
            pathHints = listOf("char", "fight", "model", "cloth", "face", "tex", "plyr"),
            description = "Adaptador prioritario AKI/EA Big: agrupa archivos reales detectados por carpeta/prefijo sin inventar nombres."
        ),
        CharacterAdapterProfile(
            adapterId = "adapter_ssbm",
            gameTitle = "Super Smash Bros. Melee",
            catalogKey = "ssbm",
            pathHints = listOf("pl", "ft"),
            description = "Adaptador HAL/HSD: agrupa archivos reales con prefijo de personaje (Pl*/Ft*) presentes en la tabla FST."
        ),
        CharacterAdapterProfile(
            adapterId = "adapter_nfs_mw",
            gameTitle = "Need for Speed: Most Wanted",
            catalogKey = "nfs_most_wanted",
            pathHints = listOf("car", "veh", "tracks"),
            description = "Adaptador EA Black Box: agrupa recursos reales de vehículos y texturas."
        ),
        CharacterAdapterProfile(
            adapterId = "adapter_nfs_ug1",
            gameTitle = "Need for Speed: Underground",
            catalogKey = "nfs_underground",
            pathHints = listOf("car", "veh", "track"),
            description = "Adaptador EA Black Box Underground v1."
        ),
        CharacterAdapterProfile(
            adapterId = "adapter_nfs_ug2",
            gameTitle = "Need for Speed: Underground 2",
            catalogKey = "nfs_underground_2",
            pathHints = listOf("car", "veh", "track"),
            description = "Adaptador EA Black Box Underground v2."
        )
    )

    fun groupRealCharacterAssets(
        catalogKey: String?,
        files: List<GameFileEntity>
    ): List<CharacterAssetGroup> {
        val adapter = adapters.firstOrNull { it.catalogKey == catalogKey }
            ?: return emptyList()

        val candidates = files.filter { file ->
            !file.isDirectory && adapter.pathHints.any { hint ->
                file.fullPath.contains(hint, ignoreCase = true)
            }
        }
        if (candidates.isEmpty()) return emptyList()

        return candidates
            .groupBy { file ->
                val parent = file.parentPath.trimEnd('/')
                if (parent.isEmpty() || parent == "/") {
                    file.name.substringBefore('.').take(6)
                } else {
                    parent
                }
            }
            .map { (key, groupFiles) ->
                CharacterAssetGroup(
                    groupKey = key,
                    adapterName = adapter.gameTitle,
                    files = groupFiles.sortedBy { it.name },
                    totalSizeBytes = groupFiles.sumOf { it.fileSize }
                )
            }
            .sortedByDescending { it.files.size }
            .take(50)
    }
}
