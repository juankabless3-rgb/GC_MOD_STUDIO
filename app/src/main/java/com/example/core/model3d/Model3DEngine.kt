package com.example.core.model3d

import com.example.core.BinaryUtils
import org.json.JSONObject
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

data class Vec3(val x: Float, val y: Float, val z: Float)

data class ModelMeshData(
    val name: String,
    val sourceFormat: String,
    val vertices: List<Vec3>,
    val triangles: List<Triple<Int, Int, Int>>,
    val materials: List<String>,
    val hasNormals: Boolean,
    val hasUvs: Boolean,
    val hasSkinningWeights: Boolean,
    val validationWarnings: List<String>
) {
    val vertexCount: Int get() = vertices.size
    val polygonCount: Int get() = triangles.size
}

/**
 * Plugin adapter contract for game-specific proprietary 3D formats.
 */
interface GameModelAdapter {
    val adapterId: String
    val gameName: String
    fun supports(fileName: String, headerBytes: ByteArray): Boolean
}

/**
 * Fase 14: Real 3D Model Editor Engine supporting OBJ import/export and glTF/GLB inspection.
 * Never assumes every game uses one universal 3D format.
 */
object Model3DEngine {

    fun parseModel(fileName: String, bytes: ByteArray): ModelMeshData {
        val ext = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
        return when {
            bytes.size >= 12 && String(bytes, 0, 4, Charsets.US_ASCII) == "glTF" -> parseGlbMetadata(fileName, bytes)
            ext == "gltf" || String(bytes, 0, minOf(bytes.size, 64), Charsets.UTF_8).trimStart().startsWith("{") -> {
                parseGltfMetadata(fileName, String(bytes, Charsets.UTF_8))
            }
            else -> parseObj(fileName, String(bytes, Charsets.UTF_8))
        }
    }

    fun parseObj(fileName: String, objText: String): ModelMeshData {
        val vertices = mutableListOf<Vec3>()
        val triangles = mutableListOf<Triple<Int, Int, Int>>()
        val materials = linkedSetOf<String>()
        var hasNormals = false
        var hasUvs = false
        val warnings = mutableListOf<String>()

        var minX = Float.POSITIVE_INFINITY; var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY; var maxZ = Float.NEGATIVE_INFINITY

        for (rawLine in objText.lineSequence()) {
            val line = rawLine.trim()
            when {
                line.startsWith("v ") -> {
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 4) {
                        val x = parts[1].toFloatOrNull() ?: continue
                        val y = parts[2].toFloatOrNull() ?: continue
                        val z = parts[3].toFloatOrNull() ?: continue
                        vertices.add(Vec3(x, y, z))
                        minX = min(minX, x); maxX = max(maxX, x)
                        minY = min(minY, y); maxY = max(maxY, y)
                        minZ = min(minZ, z); maxZ = max(maxZ, z)
                    }
                }
                line.startsWith("vn ") -> hasNormals = true
                line.startsWith("vt ") -> hasUvs = true
                line.startsWith("usemtl ") -> materials.add(line.removePrefix("usemtl ").trim())
                line.startsWith("f ") -> {
                    val refs = line.split(Regex("\\s+")).drop(1).mapNotNull { token ->
                        val idx = token.substringBefore('/').toIntOrNull() ?: return@mapNotNull null
                        if (idx > 0) idx - 1 else vertices.size + idx
                    }
                    if (refs.size >= 3) {
                        for (i in 1 until refs.size - 1) {
                            val a = refs[0]; val b = refs[i]; val c = refs[i + 1]
                            if (a in vertices.indices && b in vertices.indices && c in vertices.indices) {
                                triangles.add(Triple(a, b, c))
                            } else {
                                if (warnings.isEmpty()) warnings.add("Algunas caras referencian índices fuera de rango.")
                            }
                        }
                    }
                }
            }
        }

        if (vertices.isEmpty()) {
            throw IOException("El archivo OBJ no contiene vértices válidos ('v x y z').")
        }

        // Normalize for centered 3D viewport rendering while preserving geometry topology
        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f
        val cz = (minZ + maxZ) * 0.5f
        val span = max(max(maxX - minX, maxY - minY), max(maxZ - minZ, 0.0001f))
        val normVerts = vertices.map {
            Vec3((it.x - cx) / span * 2f, (it.y - cy) / span * 2f, (it.z - cz) / span * 2f)
        }

        return ModelMeshData(
            name = fileName,
            sourceFormat = "OBJ",
            vertices = normVerts,
            triangles = triangles,
            materials = materials.toList(),
            hasNormals = hasNormals,
            hasUvs = hasUvs,
            hasSkinningWeights = false,
            validationWarnings = warnings
        )
    }

    fun exportObj(mesh: ModelMeshData): String {
        val sb = StringBuilder()
        sb.appendLine("# Exported by GC Mod Studio")
        sb.appendLine("o ${mesh.name.substringBeforeLast('.')}")
        for (v in mesh.vertices) {
            sb.appendLine("v ${v.x} ${v.y} ${v.z}")
        }
        for ((a, b, c) in mesh.triangles) {
            sb.appendLine("f ${a + 1} ${b + 1} ${c + 1}")
        }
        return sb.toString()
    }

    private fun parseGlbMetadata(fileName: String, bytes: ByteArray): ModelMeshData {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val version = buf.getInt(4)
        val chunkLen = if (bytes.size >= 20) buf.getInt(12) else 0
        val chunkType = if (bytes.size >= 20) buf.getInt(16) else 0
        if (chunkType != 0x4E4F534A || 20 + chunkLen > bytes.size) { // "JSON"
            throw IOException("Contenedor GLB v$version sin bloque JSON válido.")
        }
        val jsonText = String(bytes, 20, chunkLen, Charsets.UTF_8)
        return parseGltfMetadata(fileName, jsonText).copy(sourceFormat = "GLB v$version")
    }

    private fun parseGltfMetadata(fileName: String, jsonText: String): ModelMeshData {
        val root = JSONObject(jsonText)
        val meshesArr = root.optJSONArray("meshes")
        val materialsArr = root.optJSONArray("materials")
        val skinsArr = root.optJSONArray("skins")
        val accessorsArr = root.optJSONArray("accessors")

        val materialNames = mutableListOf<String>()
        if (materialsArr != null) {
            for (i in 0 until materialsArr.length()) {
                materialNames.add(materialsArr.getJSONObject(i).optString("name", "Material_$i"))
            }
        }

        val warnings = mutableListOf<String>()
        var estVertices = 0
        var estTris = 0
        if (meshesArr != null && accessorsArr != null) {
            for (m in 0 until meshesArr.length()) {
                val prims = meshesArr.getJSONObject(m).optJSONArray("primitives") ?: continue
                for (p in 0 until prims.length()) {
                    val prim = prims.getJSONObject(p)
                    val attrs = prim.optJSONObject("attributes")
                    val posIdx = attrs?.optInt("POSITION", -1) ?: -1
                    if (posIdx in 0 until accessorsArr.length()) {
                        estVertices += accessorsArr.getJSONObject(posIdx).optInt("count", 0)
                    }
                    val idxAccessor = prim.optInt("indices", -1)
                    if (idxAccessor in 0 until accessorsArr.length()) {
                        estTris += accessorsArr.getJSONObject(idxAccessor).optInt("count", 0) / 3
                    }
                }
            }
        }
        warnings.add("glTF/GLB analizado estructuralmente: $estVertices vértices, $estTris triángulos declarados. Exporta a OBJ para malla directa.")
        return ModelMeshData(
            name = fileName,
            sourceFormat = "glTF",
            vertices = emptyList(),
            triangles = emptyList(),
            materials = materialNames,
            hasNormals = true,
            hasUvs = true,
            hasSkinningWeights = (skinsArr?.length() ?: 0) > 0,
            validationWarnings = warnings
        )
    }

    fun compareModels(original: ModelMeshData, modified: ModelMeshData): String {
        val dVerts = modified.vertexCount - original.vertexCount
        val dTris = modified.polygonCount - original.polygonCount
        return "Vértices: ${original.vertexCount} -> ${modified.vertexCount} (${if (dVerts >= 0) "+$dVerts" else "$dVerts"}) • " +
            "Polígonos: ${original.polygonCount} -> ${modified.polygonCount} (${if (dTris >= 0) "+$dTris" else "$dTris"})"
    }

    private val registeredAdapters = mutableListOf<GameModelAdapter>()

    fun registerAdapter(adapter: GameModelAdapter) {
        registeredAdapters.removeAll { it.adapterId == adapter.adapterId }
        registeredAdapters.add(adapter)
    }

    fun findAdapter(fileName: String, headerBytes: ByteArray): GameModelAdapter? =
        registeredAdapters.firstOrNull { it.supports(fileName, headerBytes) }

    /**
     * Fase 22: Validates vertex finiteness, index bounds, and degenerate triangles.
     */
    fun validateMesh(mesh: ModelMeshData): List<String> {
        val issues = mutableListOf<String>()
        var nonFinite = 0
        for (v in mesh.vertices) {
            if (!v.x.isFinite() || !v.y.isFinite() || !v.z.isFinite()) nonFinite++
        }
        if (nonFinite > 0) issues.add("$nonFinite vértice(s) contienen valores NaN/Infinito.")
        var outOfRange = 0
        var degenerate = 0
        for ((a, b, c) in mesh.triangles) {
            if (a !in mesh.vertices.indices || b !in mesh.vertices.indices || c !in mesh.vertices.indices) {
                outOfRange++
            } else if (a == b || b == c || a == c) {
                degenerate++
            }
        }
        if (outOfRange > 0) issues.add("$outOfRange triángulo(s) referencian índices fuera de rango.")
        if (degenerate > 0) issues.add("$degenerate triángulo(s) degenerados (vértices repetidos).")
        return issues
    }
}
