package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.BinaryUtils
import com.example.core.character.CharacterAssetGroup
import com.example.core.model3d.Model3DEngine
import com.example.core.model3d.ModelMeshData
import com.example.core.model3d.Vec3
import com.example.ui.components.GlowStatusPill
import com.example.ui.components.KeyValueMonoRow
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.TechPanelCard
import com.example.ui.theme.GcBlue
import com.example.ui.theme.GcCyan
import com.example.ui.theme.GcIndigo
import com.example.ui.theme.GcOutlineSubtle
import com.example.ui.theme.GcSuccess
import com.example.ui.theme.GcWarning
import kotlin.math.cos
import kotlin.math.sin

/**
 * Fase 14 & 15: Real 3D Model Editor with interactive touch-rotated 3D wireframe/polygon/vertex viewport
 * plus real FST-backed Character Asset Groups.
 */
@Composable
fun ModelManagerScreen(
    originalModel: ModelMeshData?,
    replacementModel: ModelMeshData?,
    characterGroups: List<CharacterAssetGroup>,
    onImportModelClick: () -> Unit,
    onImportReplacementClick: () -> Unit,
    onExportObjClick: () -> Unit
) {
    var yaw by remember { mutableFloatStateOf(0.6f) }
    var pitch by remember { mutableFloatStateOf(0.35f) }
    var zoom by remember { mutableFloatStateOf(1.1f) }
    var showWireframe by remember { mutableStateOf(true) }
    var showFaces by remember { mutableStateOf(true) }
    var showVertices by remember { mutableStateOf(true) }

    val activeMesh = replacementModel ?: originalModel

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                TechPanelCard(borderColor = GcIndigo.copy(alpha = 0.5f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.ViewInAr, contentDescription = null, tint = GcCyan)
                            Text("Visor 3D interactivo", style = MaterialTheme.typography.titleMedium)
                        }
                        GlowStatusPill(text = "OBJ / glTF / GLB", color = GcIndigo)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onImportModelClick,
                            colors = ButtonDefaults.buttonColors(containerColor = GcIndigo),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("model_open_button")
                        ) {
                            Icon(Icons.Rounded.FileOpen, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Abrir modelo")
                        }
                        OutlinedButton(
                            onClick = onImportReplacementClick,
                            enabled = originalModel != null,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = GcCyan)
                            Spacer(Modifier.width(6.dp))
                            Text("Comparar", color = GcCyan)
                        }
                    }
                }
            }

            if (activeMesh != null && activeMesh.vertices.isNotEmpty()) {
                item {
                    TechPanelCard(borderColor = GcCyan.copy(alpha = 0.45f)) {
                        SectionHeaderRow(
                            title = activeMesh.name,
                            badge = activeMesh.sourceFormat
                        )
                        Spacer(Modifier.height(8.dp))
                        // Hardware-accelerated interactive 3D viewport
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF060910))
                                .border(1.dp, GcOutlineSubtle, RoundedCornerShape(14.dp))
                                .pointerInput(Unit) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        yaw += dragAmount.x * 0.012f
                                        pitch = (pitch + dragAmount.y * 0.012f).coerceIn(-1.4f, 1.4f)
                                    }
                                }
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val scale = minOf(size.width, size.height) * 0.32f * zoom
                                val cosY = cos(yaw); val sinY = sin(yaw)
                                val cosX = cos(pitch); val sinX = sin(pitch)

                                fun project(v: Vec3): Pair<Offset, Float> {
                                    val x1 = v.x * cosY - v.z * sinY
                                    val z1 = v.x * sinY + v.z * cosY
                                    val y2 = v.y * cosX - z1 * sinX
                                    val z2 = v.y * sinX + z1 * cosX
                                    val persp = 3.5f / (3.5f + z2).coerceAtLeast(0.5f)
                                    return Offset(cx + x1 * scale * persp, cy - y2 * scale * persp) to z2
                                }

                                val projected = activeMesh.vertices.map(::project)

                                if (showFaces && activeMesh.triangles.isNotEmpty()) {
                                    activeMesh.triangles.take(1500)
                                        .sortedByDescending { (a, b, c) ->
                                            (projected[a].second + projected[b].second + projected[c].second) / 3f
                                        }
                                        .forEach { (a, b, c) ->
                                            val pA = projected[a].first
                                            val pB = projected[b].first
                                            val pC = projected[c].first
                                            val path = Path().apply {
                                                moveTo(pA.x, pA.y)
                                                lineTo(pB.x, pB.y)
                                                lineTo(pC.x, pC.y)
                                                close()
                                            }
                                            drawPath(path, color = GcBlue.copy(alpha = 0.24f))
                                            if (showWireframe) {
                                                drawPath(path, color = GcCyan.copy(alpha = 0.65f), style = Stroke(width = 1.1f))
                                            }
                                        }
                                } else if (showWireframe) {
                                    activeMesh.triangles.take(2000).forEach { (a, b, c) ->
                                        val pA = projected[a].first; val pB = projected[b].first; val pC = projected[c].first
                                        drawLine(GcCyan.copy(alpha = 0.6f), pA, pB, strokeWidth = 1f)
                                        drawLine(GcCyan.copy(alpha = 0.6f), pB, pC, strokeWidth = 1f)
                                        drawLine(GcCyan.copy(alpha = 0.6f), pC, pA, strokeWidth = 1f)
                                    }
                                }

                                if (showVertices) {
                                    projected.take(1500).forEach { (pt, _) ->
                                        drawCircle(GcIndigo, radius = 2.4f, center = pt)
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text("Arrastra para rotar • Zoom (${String.format("%.1fx", zoom)})", style = MaterialTheme.typography.labelSmall, color = GcCyan)
                        Slider(value = zoom, onValueChange = { zoom = it }, valueRange = 0.4f..2.6f)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = showWireframe, onClick = { showWireframe = !showWireframe }, label = { Text("Malla") })
                            FilterChip(selected = showFaces, onClick = { showFaces = !showFaces }, label = { Text("Polígonos") })
                            FilterChip(selected = showVertices, onClick = { showVertices = !showVertices }, label = { Text("Vértices") })
                        }
                    }
                }
            }

            if (activeMesh != null) {
                item {
                    TechPanelCard {
                        SectionHeaderRow(title = "Geometría y materiales")
                        Spacer(Modifier.height(6.dp))
                        KeyValueMonoRow("Formato", activeMesh.sourceFormat, GcCyan)
                        KeyValueMonoRow("Vértices", "${activeMesh.vertexCount}")
                        KeyValueMonoRow("Polígonos (triángulos)", "${activeMesh.polygonCount}")
                        KeyValueMonoRow("Normales / UVs", "${if (activeMesh.hasNormals) "Sí" else "No"} / ${if (activeMesh.hasUvs) "Sí" else "No"}")
                        KeyValueMonoRow("Pesos / Skinning", if (activeMesh.hasSkinningWeights) "Detectado" else "No")
                        if (activeMesh.materials.isNotEmpty()) {
                            KeyValueMonoRow("Materiales", activeMesh.materials.joinToString(", "), GcIndigo)
                        }
                        if (originalModel != null && replacementModel != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                Model3DEngine.compareModels(originalModel, replacementModel),
                                style = MaterialTheme.typography.bodySmall,
                                color = GcSuccess
                            )
                        }
                        activeMesh.validationWarnings.forEach { warn ->
                            Spacer(Modifier.height(4.dp))
                            Text("• $warn", style = MaterialTheme.typography.bodySmall, color = GcWarning)
                        }
                        if (activeMesh.vertices.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = onExportObjClick,
                                colors = ButtonDefaults.buttonColors(containerColor = GcSuccess),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiary)
                                Spacer(Modifier.width(8.dp))
                                Text("Exportar malla a OBJ", color = MaterialTheme.colorScheme.onTertiary)
                            }
                        }
                    }
                }
            } else {
                item {
                    TechPanelCard {
                        Text(
                            "No hay ningún modelo 3D cargado. Abre un archivo .obj, .gltf o .glb real para inspeccionar su geometría, materiales y vista 3D interactiva.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Real FST-backed Character Asset Groups (Fase 15)
            item {
                SectionHeaderRow(
                    title = "Grupos de personajes detectados",
                    badge = "${characterGroups.size}"
                )
            }
            if (characterGroups.isEmpty()) {
                item {
                    TechPanelCard {
                        Text(
                            "Sin agrupaciones de personajes aún. Importa un ISO compatible (ej. Def Jam: Fight for NY, SSBM o NFS) para agrupar recursos reales desde su FST sin inventar nombres.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(characterGroups, key = { it.groupKey }) { group ->
                    TechPanelCard(borderColor = GcIndigo.copy(alpha = 0.4f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Person, contentDescription = null, tint = GcIndigo)
                                Text(group.groupKey, style = MaterialTheme.typography.titleSmall)
                            }
                            GlowStatusPill(text = "${group.files.size} arch.", color = GcCyan)
                        }
                        Spacer(Modifier.height(4.dp))
                        KeyValueMonoRow("Adaptador", group.adapterName, GcCyan)
                        KeyValueMonoRow("Tamaño total", BinaryUtils.formatBytes(group.totalSizeBytes))
                    }
                }
            }
        }
    }
}
