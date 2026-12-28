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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.BinaryUtils
import com.example.core.IsoAnalysisReport
import com.example.data.local.StudioSettings
import com.example.ui.components.EmptyStateArtPanel
import com.example.ui.components.GlowStatusPill
import com.example.ui.components.KeyValueMonoRow
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.TechPanelCard
import com.example.ui.theme.GcCyan
import com.example.ui.theme.GcIndigo
import com.example.ui.theme.GcSuccess
import com.example.ui.theme.GcWarning

@Composable
fun ImportIsoScreen(
    settings: StudioSettings,
    lastReport: IsoAnalysisReport?,
    isBusy: Boolean,
    onLaunchFilePicker: (computeChecksums: Boolean) -> Unit,
    onOpenAnalyzer: () -> Unit,
    onOpenExplorer: () -> Unit
) {
    var computeChecksums by remember(settings.autoHashOnImport) {
        mutableStateOf(settings.autoHashOnImport)
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                EmptyStateArtPanel(
                    drawableRes = R.drawable.img_iso_empty_disc,
                    contentDescription = stringResource(R.string.cd_empty_disc),
                    title = "Importador ISO / GCM (SAF)",
                    message = "Selecciona un archivo real .iso o .gcm desde tu dispositivo. El motor lee la cabecera oficial, verifica el Magic Word 0xC2339F3D, indexa main.dol y la tabla FST sin pedir permisos amplios de almacenamiento.",
                    ctaLabel = if (isBusy) "Analizando archivo…" else "Seleccionar archivo ISO",
                    onCtaClick = { if (!isBusy) onLaunchFilePicker(computeChecksums) },
                    ctaTestTag = "import_select_iso_button"
                )
            }

            item {
                TechPanelCard {
                    SectionHeaderRow(title = "Opciones de análisis en importación")
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Calcular CRC32 y SHA-256 reales", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Recomendado para verificación forense. Puede tardar varios segundos en ISOs completos de 1.36 GB.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = computeChecksums,
                            onCheckedChange = { computeChecksums = it },
                            modifier = Modifier.testTag("import_checksum_switch")
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    KeyValueMonoRow("Búfer de lectura", "${settings.bufferSizeKb} KB")
                    KeyValueMonoRow(
                        "Caché FST local (Room)",
                        if (settings.cacheFstInDatabase) "Activado" else "Solo cabecera"
                    )
                }
            }

            item {
                TechPanelCard(borderColor = GcCyan.copy(alpha = 0.35f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = GcCyan)
                        Column {
                            Text("Compatibilidad verificada", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "Formatos nativos soportados: .iso y .gcm sin comprimir. " +
                                    "Si seleccionas un archivo RVZ/NKIT/ZIP o cualquier otro binario, el analizador informará exactamente el Magic Word real encontrado sin simular resultados.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (lastReport != null) {
                item {
                    TechPanelCard(
                        borderColor = if (lastReport.header.isValidMagic) GcSuccess.copy(alpha = 0.5f) else GcWarning.copy(alpha = 0.6f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (lastReport.header.isValidMagic) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = if (lastReport.header.isValidMagic) GcSuccess else GcWarning
                                )
                                Text("Último escaneo real", style = MaterialTheme.typography.titleMedium)
                            }
                            GlowStatusPill(
                                text = BinaryUtils.formatDuration(lastReport.durationMs),
                                color = GcCyan
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        KeyValueMonoRow("Archivo", lastReport.fileName)
                        KeyValueMonoRow("Tamaño", BinaryUtils.formatBytes(lastReport.fileSizeBytes))
                        KeyValueMonoRow("Game ID", lastReport.header.gameId, GcCyan)
                        KeyValueMonoRow("Título interno", lastReport.header.internalTitle)
                        KeyValueMonoRow(
                            "DVD Magic (0x001C)",
                            BinaryUtils.formatHex(lastReport.header.magicWord),
                            if (lastReport.header.isValidMagic) GcSuccess else GcWarning
                        )
                        KeyValueMonoRow("Carpetas / Archivos FST", "${lastReport.totalFolders} / ${lastReport.totalFiles}")
                        KeyValueMonoRow("Motor usado", lastReport.backendUsed.displayName)
                        if (lastReport.crc32Hex != null) {
                            KeyValueMonoRow("CRC32 real", lastReport.crc32Hex, GcSuccess)
                        }

                        if (lastReport.warnings.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            lastReport.warnings.forEach { warning ->
                                Text(
                                    text = "• $warning",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = GcWarning
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onOpenAnalyzer,
                                colors = ButtonDefaults.buttonColors(containerColor = GcIndigo),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Memory, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Ver análisis")
                            }
                            OutlinedButton(
                                onClick = onOpenExplorer,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Explorar FST", color = GcCyan)
                            }
                        }
                    }
                }
            }
        }
    }
}
