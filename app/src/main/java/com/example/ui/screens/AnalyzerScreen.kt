package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.BinaryUtils
import com.example.core.DolHeaderInfo
import com.example.core.HexDumpLine
import com.example.data.local.GameEntity
import com.example.ui.components.EmptyStateArtPanel
import com.example.ui.components.GlowStatusPill
import com.example.ui.components.HexDumpView
import com.example.ui.components.KeyValueMonoRow
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.TechPanelCard
import com.example.ui.theme.GcCyan
import com.example.ui.theme.GcError
import com.example.ui.theme.GcIndigo
import com.example.ui.theme.GcSuccess
import com.example.ui.theme.GcWarning
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun AnalyzerScreen(
    games: List<GameEntity>,
    selectedGame: GameEntity?,
    dolInfo: DolHeaderInfo?,
    hexOffset: Long,
    hexLines: List<HexDumpLine>,
    hexError: String?,
    uppercaseHex: Boolean,
    onSelectGame: (GameEntity) -> Unit,
    onImportClick: () -> Unit,
    onRecalculateHashes: (GameEntity) -> Unit,
    onJumpHexOffset: (GameEntity, Long) -> Unit,
    onExtractDol: (GameEntity) -> Unit,
    onOpenExplorer: () -> Unit
) {
    var customOffsetText by remember(hexOffset) {
        mutableStateOf(BinaryUtils.formatHex(hexOffset, minDigits = 4, uppercase = uppercaseHex))
    }

    LaunchedEffect(selectedGame?.id) {
        if (selectedGame != null && hexLines.isEmpty()) {
            onJumpHexOffset(selectedGame, 0L)
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (selectedGame == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 920.dp)
                    .padding(16.dp)
            ) {
                EmptyStateArtPanel(
                    drawableRes = R.drawable.img_iso_empty_disc,
                    contentDescription = stringResource(R.string.cd_empty_disc),
                    title = "Ningún ISO seleccionado",
                    message = "Importa un archivo ISO/GCM real para inspeccionar su cabecera Boot, Magic Word, secciones de main.dol, checksums y memoria hexadecimal.",
                    ctaLabel = "Importar ISO",
                    onCtaClick = onImportClick,
                    ctaTestTag = "analyzer_import_button"
                )
            }
            return@Box
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Game Switcher Strip
            if (games.size > 1) {
                item {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        games.forEach { game ->
                            FilterChip(
                                selected = game.id == selectedGame.id,
                                onClick = { onSelectGame(game) },
                                label = { Text("${game.gameId} • ${game.displayName.take(16)}") }
                            )
                        }
                    }
                }
            }

            // Recognition & Boot Header Card
            item {
                TechPanelCard(
                    borderColor = if (selectedGame.isValidGameCubeIso) GcCyan.copy(alpha = 0.55f) else GcWarning.copy(alpha = 0.65f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlowStatusPill(
                            text = if (selectedGame.isValidGameCubeIso) "ISO GAMECUBE VÁLIDO" else "FIRMA NO ESTÁNDAR",
                            color = if (selectedGame.isValidGameCubeIso) GcSuccess else GcWarning,
                            pulse = selectedGame.isValidGameCubeIso
                        )
                        GlowStatusPill(text = selectedGame.engineBackendUsed, color = GcIndigo)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = selectedGame.displayName,
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = selectedGame.recognizedProfile,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    KeyValueMonoRow("Game ID (0x0000)", selectedGame.gameId, GcCyan)
                    KeyValueMonoRow("Maker / Editor", "${selectedGame.makerCode} (${selectedGame.publisherName})")
                    KeyValueMonoRow("Región detectada", selectedGame.regionLabel)
                    KeyValueMonoRow("Disco / Revisión", "Disco ${selectedGame.discNumber} • Rev ${selectedGame.version}")
                    KeyValueMonoRow(
                        "DVD Magic (0x001C)",
                        selectedGame.magicWordHex,
                        if (selectedGame.isValidGameCubeIso) GcSuccess else GcError
                    )
                    KeyValueMonoRow("Audio Streaming", if (selectedGame.audioStreamingEnabled) "Activado" else "Desactivado")
                    KeyValueMonoRow("Tamaño físico", BinaryUtils.formatBytes(selectedGame.fileSizeBytes))
                    KeyValueMonoRow("Offset main.dol", BinaryUtils.formatHex(selectedGame.dolOffset, uppercase = uppercaseHex))
                    KeyValueMonoRow("Tamaño main.dol", BinaryUtils.formatBytes(selectedGame.dolSizeBytes))
                    KeyValueMonoRow("Offset FST", BinaryUtils.formatHex(selectedGame.fstOffset, uppercase = uppercaseHex))
                    KeyValueMonoRow("Tamaño FST", "${BinaryUtils.formatBytes(selectedGame.fstSizeBytes)} (max ${BinaryUtils.formatBytes(selectedGame.fstMaxSizeBytes)})")
                    KeyValueMonoRow("Nodos FST indexados", "${selectedGame.totalFolders} carpetas • ${selectedGame.totalFiles} archivos")

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenExplorer,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = GcCyan)
                            Spacer(Modifier.width(6.dp))
                            Text("Explorador", color = GcCyan)
                        }
                        if (selectedGame.isValidGameCubeIso && selectedGame.dolSizeBytes > 0L) {
                            Button(
                                onClick = { onExtractDol(selectedGame) },
                                colors = ButtonDefaults.buttonColors(containerColor = GcIndigo),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("extract_dol_button")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Extraer DOL")
                            }
                        }
                    }
                }
            }

            // Integrity Hashes Card
            item {
                TechPanelCard(borderColor = GcIndigo.copy(alpha = 0.45f)) {
                    SectionHeaderRow(title = "Integridad real (Checksums)")
                    Spacer(Modifier.height(8.dp))
                    KeyValueMonoRow(
                        "CRC32",
                        selectedGame.crc32Hex ?: "No calculado todavía",
                        if (selectedGame.crc32Hex != null) GcSuccess else GcWarning
                    )
                    KeyValueMonoRow(
                        "SHA-256",
                        selectedGame.sha256Hex?.chunked(16)?.joinToString(" ") ?: "No calculado todavía",
                        if (selectedGame.sha256Hex != null) GcCyan else GcWarning
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { onRecalculateHashes(selectedGame) },
                        colors = ButtonDefaults.buttonColors(containerColor = GcIndigo),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("recalculate_hash_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Calcular / Verificar CRC32 y SHA-256")
                    }
                }
            }

            // DOL Sections Map
            if (dolInfo != null) {
                item {
                    SectionHeaderRow(
                        title = "Mapa de ejecutable (main.dol)",
                        badge = "${dolInfo.sections.size} SEG"
                    )
                }
                item {
                    TechPanelCard {
                        KeyValueMonoRow("Entry Point", BinaryUtils.formatHex(dolInfo.entryPoint, uppercase = uppercaseHex), GcCyan)
                        KeyValueMonoRow("Dirección BSS", BinaryUtils.formatHex(dolInfo.bssAddress, uppercase = uppercaseHex))
                        KeyValueMonoRow("Tamaño BSS", BinaryUtils.formatBytes(dolInfo.bssSize))
                    }
                }
                items(dolInfo.sections) { sec ->
                    TechPanelCard(
                        borderColor = if (sec.isText) GcIndigo.copy(alpha = 0.4f) else GcCyan.copy(alpha = 0.35f),
                        onClick = {
                            onJumpHexOffset(selectedGame, dolInfo.baseOffset + sec.fileOffset)
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlowStatusPill(
                                text = sec.label,
                                color = if (sec.isText) GcIndigo else GcCyan
                            )
                            Text(
                                text = BinaryUtils.formatBytes(sec.size),
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelMedium,
                                color = GcSuccess
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        KeyValueMonoRow("Offset archivo", BinaryUtils.formatHex(dolInfo.baseOffset + sec.fileOffset, uppercase = uppercaseHex))
                        KeyValueMonoRow("Dirección carga RAM", BinaryUtils.formatHex(sec.loadAddress, uppercase = uppercaseHex))
                    }
                }
            }

            // Live Binary Hex Inspector
            item {
                TechPanelCard(borderColor = GcCyan.copy(alpha = 0.4f)) {
                    SectionHeaderRow(title = "Visor hexadecimal en vivo", badge = "256 B")
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = hexOffset == 0L,
                            onClick = { onJumpHexOffset(selectedGame, 0L) },
                            label = { Text("Boot (0x0)") }
                        )
                        FilterChip(
                            selected = hexOffset == 0x0400L,
                            onClick = { onJumpHexOffset(selectedGame, 0x0400L) },
                            label = { Text("Offsets (0x400)") }
                        )
                        if (selectedGame.dolOffset > 0L) {
                            FilterChip(
                                selected = hexOffset == selectedGame.dolOffset,
                                onClick = { onJumpHexOffset(selectedGame, selectedGame.dolOffset) },
                                label = { Text("main.dol") }
                            )
                        }
                        if (selectedGame.fstOffset > 0L) {
                            FilterChip(
                                selected = hexOffset == selectedGame.fstOffset,
                                onClick = { onJumpHexOffset(selectedGame, selectedGame.fstOffset) },
                                label = { Text("FST") }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = customOffsetText,
                            onValueChange = { customOffsetText = it },
                            label = { Text("Ir a offset hex") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hex_offset_input")
                        )
                        Button(
                            onClick = {
                                val parsed = customOffsetText.trim()
                                    .removePrefix("0x")
                                    .removePrefix("0X")
                                    .toLongOrNull(16)
                                if (parsed != null) onJumpHexOffset(selectedGame, parsed)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = GcCyan),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("hex_jump_button")
                        ) {
                            Text("Ir", color = MaterialTheme.colorScheme.onSecondary)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    if (hexError != null) {
                        Text(hexError, style = MaterialTheme.typography.bodySmall, color = GcError)
                    } else {
                        HexDumpView(lines = hexLines, uppercase = uppercaseHex)
                    }
                }
            }
        }
    }
}
