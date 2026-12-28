package com.example.core.mods

import com.example.data.local.ModificationEntity
import org.json.JSONArray
import org.json.JSONObject

object ModCategories {
    const val CHARACTERS = "PERSONAJES"
    const val TEXTURES = "TEXTURAS_Y_APARIENCIA"
    const val AUDIO = "MUSICA_Y_SONIDOS"
    const val FULL_MOD = "MODIFICACIONES_COMPLETAS"
    const val GRAPHICS_STAGES = "GRAFICOS_Y_ESCENARIOS"

    val all = listOf(CHARACTERS, TEXTURES, AUDIO, FULL_MOD, GRAPHICS_STAGES)
}

data class ModManifest(
    val packageId: String,
    val name: String,
    val version: String,
    val author: String,
    val category: String,
    val description: String,
    val targetGameId: String,
    val targetRegion: String,
    val targetRevision: String,
    val affectedFiles: List<String>,
    val fileHashes: Map<String, String>,
    val dependencies: List<String>,
    val requiredTools: String,
    val installInstructions: String
)

data class ModConflictReport(
    val overlappingFiles: List<Pair<String, List<String>>>,
    val missingDependencies: List<Pair<String, String>>
) {
    val hasIssues: Boolean get() = overlappingFiles.isNotEmpty() || missingDependencies.isNotEmpty()
}

/**
 * Fase 12: Mod Manager manifest serializer, validator, conflict & dependency analyzer.
 */
object ModManager {

    fun buildManifestJson(manifest: ModManifest): String {
        val obj = JSONObject()
        obj.put("packageId", manifest.packageId)
        obj.put("name", manifest.name)
        obj.put("version", manifest.version)
        obj.put("author", manifest.author)
        obj.put("category", manifest.category)
        obj.put("description", manifest.description)
        obj.put("targetGameId", manifest.targetGameId)
        obj.put("targetRegion", manifest.targetRegion)
        obj.put("targetRevision", manifest.targetRevision)
        obj.put("affectedFiles", JSONArray(manifest.affectedFiles))
        val hashesObj = JSONObject()
        manifest.fileHashes.forEach { (k, v) -> hashesObj.put(k, v) }
        obj.put("fileHashes", hashesObj)
        obj.put("dependencies", JSONArray(manifest.dependencies))
        obj.put("requiredTools", manifest.requiredTools)
        obj.put("installInstructions", manifest.installInstructions)
        return obj.toString(2)
    }

    fun parseManifestJson(rawJson: String): ModManifest {
        val obj = JSONObject(rawJson)
        val affected = mutableListOf<String>()
        val affectedArr = obj.optJSONArray("affectedFiles") ?: JSONArray()
        for (i in 0 until affectedArr.length()) affected.add(affectedArr.getString(i))

        val hashes = mutableMapOf<String, String>()
        val hashObj = obj.optJSONObject("fileHashes") ?: JSONObject()
        hashObj.keys().forEach { k -> hashes[k] = hashObj.optString(k, "") }

        val deps = mutableListOf<String>()
        val depsArr = obj.optJSONArray("dependencies") ?: JSONArray()
        for (i in 0 until depsArr.length()) deps.add(depsArr.getString(i))

        val name = obj.optString("name", "").trim()
        require(name.isNotEmpty()) { "El manifiesto requiere el campo 'name'." }

        return ModManifest(
            packageId = obj.optString("packageId", "mod_${System.currentTimeMillis()}").trim(),
            name = name,
            version = obj.optString("version", "1.0.0").trim(),
            author = obj.optString("author", "Local").trim(),
            category = obj.optString("category", ModCategories.FULL_MOD).trim(),
            description = obj.optString("description", "").trim(),
            targetGameId = obj.optString("targetGameId", "*").trim().uppercase(),
            targetRegion = obj.optString("targetRegion", "*").trim().uppercase(),
            targetRevision = obj.optString("targetRevision", "*").trim(),
            affectedFiles = affected,
            fileHashes = hashes,
            dependencies = deps,
            requiredTools = obj.optString("requiredTools", "Universal Patch Engine").trim(),
            installInstructions = obj.optString("installInstructions", "Aplicar sobre una copia nueva del ISO.").trim()
        )
    }

    fun toEntity(manifest: ModManifest, profileName: String = "Default"): ModificationEntity {
        val now = System.currentTimeMillis()
        val hashesObj = JSONObject()
        manifest.fileHashes.forEach { (k, v) -> hashesObj.put(k, v) }
        return ModificationEntity(
            packageId = manifest.packageId,
            name = manifest.name,
            version = manifest.version,
            author = manifest.author,
            category = manifest.category,
            description = manifest.description,
            targetGameId = manifest.targetGameId,
            targetRegion = manifest.targetRegion,
            targetRevision = manifest.targetRevision,
            affectedFilesJson = JSONArray(manifest.affectedFiles).toString(),
            fileHashesJson = hashesObj.toString(),
            dependenciesJson = JSONArray(manifest.dependencies).toString(),
            requiredTools = manifest.requiredTools,
            installInstructions = manifest.installInstructions,
            manifestJson = buildManifestJson(manifest),
            enabled = true,
            profileName = profileName,
            createdAt = now,
            updatedAt = now
        )
    }

    fun parseAffectedFiles(json: String): List<String> {
        return try {
            val arr = JSONArray(json)
            List(arr.length()) { arr.getString(it) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseDependencies(json: String): List<String> {
        return try {
            val arr = JSONArray(json)
            List(arr.length()) { arr.getString(it) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Detects real file conflicts and missing dependencies among active mods.
     */
    fun analyzeConflicts(mods: List<ModificationEntity>): ModConflictReport {
        val active = mods.filter { it.enabled }
        val activeIds = active.map { it.packageId }.toSet()
        val fileOwners = mutableMapOf<String, MutableList<String>>()
        val missingDeps = mutableListOf<Pair<String, String>>()

        for (mod in active) {
            for (file in parseAffectedFiles(mod.affectedFilesJson)) {
                val key = file.trim().lowercase()
                if (key.isNotEmpty()) {
                    fileOwners.getOrPut(key) { mutableListOf() }.add(mod.name)
                }
            }
            for (dep in parseDependencies(mod.dependenciesJson)) {
                if (dep.isNotBlank() && dep !in activeIds) {
                    missingDeps.add(mod.name to dep)
                }
            }
        }

        val overlaps = fileOwners
            .filter { it.value.size > 1 }
            .map { it.key to it.value.toList() }

        return ModConflictReport(
            overlappingFiles = overlaps,
            missingDependencies = missingDeps
        )
    }

    /**
     * Fase 27: Compares two semantic version strings (e.g., "1.2.0" vs "1.10.0").
     */
    fun compareVersions(v1: String, v2: String): Int {
        val p1 = v1.trim().split('.', '-', '_').map { it.toIntOrNull() ?: 0 }
        val p2 = v2.trim().split('.', '-', '_').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(p1.size, p2.size)
        for (i in 0 until maxLen) {
            val a = p1.getOrElse(i) { 0 }
            val b = p2.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }
        return 0
    }
}
