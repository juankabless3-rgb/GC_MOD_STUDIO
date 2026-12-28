package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.BinaryUtils
import com.example.core.PatchByteOp
import com.example.core.builder.IsoBuildResult
import com.example.core.editor.FileReplacementStage
import com.example.data.local.GameEntity
import com.example.ui.components.GlowStatusPill
import com.example.ui.components.KeyValueMonoRow
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.TechPanelCard
import com.example.ui.theme.GcBlue
import com.example.ui.theme.GcCyan
import com.example.ui.theme.GcError
import com.example.ui.theme.GcIndigo
import com.example.ui.theme.GcSuccess
import com.example.ui.theme.GcWarning

/**
 * Fase 28: ISO Builder Pro screen.
 * Displays staged FST replacements and Boot Header edits, runs pre-build validation,
 * and exports a verified copy without ever modifying the original ISO.
 */
@Composable
fun IsoBuilderScreen(
    selectedGame: GameEntity?,
    stagedReplacements: List<FileReplacementStage>,
    stagedHeaderOps: List<PatchByteOp>,
    lastBuildResult: IsoBuildResult?,
    isBusy: Boolean,
    onRemoveReplacement: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onStartRebuildClick: (GameEntity) -> Unit,
    onOpenExplorer: () -> Unit,
    onOpenParameters: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TechPanelCard(borderColor = GcBlue.copy(alpha = 0.5f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Build, contentDescription = null, tint = GcCyan)
                            Text("ISO Builder Pro", style = MaterialTheme.typography.titleMedium)
                        }
                        GlowStatusPill(text = "COPIA VERIFICADA", color = GcSuccess)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Reconstruye una nueva imagen ISO GameCube incorporando archivos sustituidos y parámetros de cabecera. Actualiza tamaños en FST, valida alineación y nunca modifica el original.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (selectedGame != null) {
                        Spacer(Modifier.height(8.dp))
                        KeyValueMonoRow("ISO base", "${selectedGame.gameId} • ${selectedGame.fileName}", GcCyan)
                        KeyValueMonoRow("Tamaño origen", BinaryUtils.formatBytes(selectedGame.fileSizeBytes))
                        KeyValueMonoRow("Reemplazos en cola", "${stagedReplacements.size}")
                        KeyValueMonoRow("Ediciones de cabecera", "${stagedHeaderOps.size}")
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { if (selectedGame != null) onStartRebuildClick(selectedGame) },
                        enabled = selectedGame != null && !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = GcSuccess),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("builder_start_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (selectedGame != null) "Reconstruir nueva ISO (${selectedGame.gameId})" else "Selecciona un ISO primero",
                            color = MaterialTheme.colorScheme.onTertiary
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenExplorer, modifier = Modifier.weight(1f).height(48.dp)) {
                            Text("Sustituir FST", color = GcCyan)
                        }
                        OutlinedButton(onClick = onOpenParameters, modifier = Modifier.weight(1f).height(48.dp)) {
                            Text("Editar Header", color = GcCyan)
                        }
                    }
                }
            }

            if (lastBuildResult != null) {
                item {
                    TechPanelCard(borderColor = GcSuccess.copy(alpha = 0.6f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = GcSuccess)
                            Text("Última reconstrucción verificada", style = MaterialTheme.typography.titleSmall)
                        }
                        Spacer(Modifier.height(6.dp))
                        KeyValueMonoRow("Archivo generado", lastBuildResult.outputFileName)
                        KeyValueMonoRow("Tamaño final", BinaryUtils.formatBytes(lastBuildResult.bytesWritten))
                        KeyValueMonoRow("Archivos sustituidos", "${lastBuildResult.replacedFilesCount}")
                        KeyValueMonoRow("Entradas FST actualizadas", "${lastBuildResult.updatedFstSizesCount}")
                        KeyValueMonoRow("Magic & FST post-build", if (lastBuildResult.verifiedBootMagic) "OK (${lastBuildResult.verifiedFstEntries} entradas)" else "REVISAR", GcSuccess)
                        KeyValueMonoRow("CRC32 salida", lastBuildResult.outputCrc32Hex, GcSuccess)
                        KeyValueMonoRow("SHA-256 salida", lastBuildResult.outputSha256Hex.take(24) + "…", GcCyan)
                        KeyValueMonoRow("Tiempo", BinaryUtils.formatDuration(lastBuildResult.durationMs))
                    }
                }
            }

            item {
                SectionHeaderRow(
                    title = "Cola de sustituciones FST",
                    badge = "${stagedReplacements.size}",
                    actionLabel = if (stagedReplacements.isNotEmpty() || stagedHeaderOps.isNotEmpty()) "Vaciar" else null,
                    onActionClick = onClearQueue
                )
            }

            if (stagedReplacements.isEmpty()) {
                item {
                    TechPanelCard {
                        Text(
                            "No hay archivos FST en cola. Abre File Explorer, inspecciona un archivo y elige 'Sustituir en copia' para prepararlo aquí.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(stagedReplacements, key = { it.fileEntry.indexInFst }) { stage ->
                    TechPanelCard(borderColor = if (stage.fitsInOriginalSlot) GcIndigo.copy(alpha = 0.45f) else GcError.copy(alpha = 0.6f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stage.fileEntry.fullPath, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Reemplazo: ${stage.replacementFileName} (${BinaryUtils.formatBytes(stage.replacementBytes.size.toLong())})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GcCyan
                                )
                            }
                            IconButton(onClick = { onRemoveReplacement(stage.fileEntry.indexInFst) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Quitar de la cola", tint = GcError)
                            }
                        }
                        KeyValueMonoRow("Original vs Nuevo", "${stage.fileEntry.fileSize} B → ${stage.replacementBytes.size} B")
                        if (!stage.fitsInOriginalSlot) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Warning, contentDescription = null, tint = GcError)
                                Text("Excede el espacio FST asignado.", style = MaterialTheme.typography.labelSmall, color = GcError)
                            }
                        }
                    }
                }
            }

            if (stagedHeaderOps.isNotEmpty()) {
                item { SectionHeaderRow(title = "Cambios en Boot Header", badge = "${stagedHeaderOps.size}") }
                items(stagedHeaderOps.indices.toList()) { idx ->
                    val op = stagedHeaderOps[idx]
                    TechPanelCard(borderColor = GcWarning.copy(alpha = 0.4f)) {
                        KeyValueMonoRow(BinaryUtils.formatHex(op.offset), op.note.ifBlank { "${op.replacementBytes.size} B" }, GcWarning)
                    }
                }
            }
        }
    }
}
