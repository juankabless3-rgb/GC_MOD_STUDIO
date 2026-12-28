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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.BinaryUtils
import com.example.core.nintendont.NintendontEngine
import com.example.core.nintendont.NintendontExportResult
import com.example.data.local.GameEntity
import com.example.ui.components.GlowStatusPill
import com.example.ui.components.KeyValueMonoRow
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.TechPanelCard
import com.example.ui.theme.GcCyan
import com.example.ui.theme.GcError
import com.example.ui.theme.GcIndigo
import com.example.ui.theme.GcSuccess
import com.example.ui.theme.GcWarning

/**
 * Fase 29: Nintendont compatibility validator and USB folder exporter.
 * Organizes exported copies into games/<Title> [<GAMEID6>]/game.iso via SAF OpenDocumentTree.
 */
@Composable
fun NintendontScreen(
    selectedGame: GameEntity?,
    lastExport: NintendontExportResult?,
    isBusy: Boolean,
    onExportToUsbFolder: (GameEntity, String) -> Unit
) {
    val report = remember(selectedGame) {
        selectedGame?.let { NintendontEngine.validateForNintendont(it) }
    }
    var customTitle by remember(selectedGame?.id) {
        mutableStateOf(selectedGame?.displayName.orEmpty())
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TechPanelCard(borderColor = GcCyan.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Usb, contentDescription = null, tint = GcCyan)
                            Text("Nintendont USB Prep", style = MaterialTheme.typography.titleMedium)
                        }
                        if (report != null) {
                            GlowStatusPill(
                                text = if (report.isCompatible) "COMPATIBLE" else "REVISAR",
                                color = if (report.isCompatible) GcSuccess else GcError
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Valida imágenes GameCube y exporta una copia verificada con la estructura oficial games/<Nombre> [<ID>]/game.iso en tu unidad USB seleccionada. No altera configuraciones de Wii.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (selectedGame == null || report == null) {
                item {
                    TechPanelCard {
                        Text(
                            "Importa o selecciona un ISO de GameCube para verificar su compatibilidad y preparar la estructura USB de Nintendont.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                item {
                    TechPanelCard(borderColor = GcIndigo.copy(alpha = 0.45f)) {
                        SectionHeaderRow(title = "Organización de carpeta USB")
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = customTitle,
                            onValueChange = { customTitle = it.take(48) },
                            label = { Text("Nombre de carpeta (opcional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        val previewFolder = NintendontEngine.buildFolderName(customTitle, selectedGame.gameId)
                        KeyValueMonoRow("Ruta destino", "games/$previewFolder/${report.targetIsoFileName}", GcCyan)
                        KeyValueMonoRow("Game ID", report.gameId, GcSuccess)
                        KeyValueMonoRow("Tamaño ISO", BinaryUtils.formatBytes(selectedGame.fileSizeBytes))
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { onExportToUsbFolder(selectedGame, customTitle) },
                            enabled = report.isCompatible && !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = GcSuccess),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("nintendont_export_button")
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiary)
                            Spacer(Modifier.width(8.dp))
                            Text("Seleccionar USB y exportar", color = MaterialTheme.colorScheme.onTertiary)
                        }
                    }
                }

                item { SectionHeaderRow(title = "Informe de compatibilidad") }
                items(report.checks) { (label, passed) ->
                    TechPanelCard(borderColor = (if (passed) GcSuccess else GcError).copy(alpha = 0.4f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (passed) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = if (passed) GcSuccess else GcError
                            )
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                if (report.warnings.isNotEmpty()) {
                    item {
                        TechPanelCard(borderColor = GcWarning.copy(alpha = 0.5f)) {
                            report.warnings.forEach { w ->
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
                                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = GcWarning)
                                    Text(w, style = MaterialTheme.typography.bodySmall, color = GcWarning)
                                }
                            }
                        }
                    }
                }

                if (lastExport != null) {
                    item {
                        TechPanelCard(borderColor = GcSuccess.copy(alpha = 0.55f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = GcSuccess)
                                Text("Exportación USB completada", style = MaterialTheme.typography.titleSmall)
                            }
                            Spacer(Modifier.height(6.dp))
                            KeyValueMonoRow("Ruta", lastExport.exportedPathLabel, GcCyan)
                            KeyValueMonoRow("Bytes escritos", BinaryUtils.formatBytes(lastExport.bytesWritten))
                            KeyValueMonoRow("CRC32", lastExport.outputCrc32Hex, GcSuccess)
                            KeyValueMonoRow("SHA-256", lastExport.outputSha256Hex.take(24) + "…", GcCyan)
                            KeyValueMonoRow("Duración", BinaryUtils.formatDuration(lastExport.durationMs))
                        }
                    }
                }
            }
        }
    }
}
