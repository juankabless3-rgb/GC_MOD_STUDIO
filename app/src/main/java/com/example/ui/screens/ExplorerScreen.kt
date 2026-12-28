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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.BinaryUtils
import com.example.core.HexDumpLine
import com.example.core.resources.CompatibilityStatus
import com.example.core.resources.ResourceCategories
import com.example.data.local.GameEntity
import com.example.data.local.GameFileEntity
import com.example.ui.components.EmptyStateArtPanel
import com.example.ui.components.GlowStatusPill
import com.example.ui.components.HexDumpView
import com.example.ui.components.KeyValueMonoRow
import com.example.ui.components.TechPanelCard
import com.example.ui.theme.GcCyan
import com.example.ui.theme.GcError
import com.example.ui.theme.GcIndigo
import com.example.ui.theme.GcOutlineSubtle
import com.example.ui.theme.GcSuccess
import com.example.ui.theme.GcTextMuted
import com.example.ui.theme.GcWarning
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun ExplorerScreen(
    games: List<GameEntity>,
    selectedGame: GameEntity?,
    currentPath: String,
    searchQuery: String,
    extensionFilter: String,
    availableExtensions: List<String>,
    entries: List<GameFileEntity>,
    previewEntry: GameFileEntity?,
    previewHexLines: List<HexDumpLine>,
    uppercaseHex: Boolean,
    onSelectGame: (GameEntity) -> Unit,
    onImportClick: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onNavigateUp: () -> Unit,
    onSearchChange: (String, String) -> Unit,
    onInspectFile: (GameEntity, GameFileEntity) -> Unit,
    onDismissPreview: () -> Unit,
    onExtractFile: (GameEntity, GameFileEntity) -> Unit,
    onOpenInTextureEditor: (GameEntity, GameFileEntity) -> Unit,
    onStageReplacement: (GameEntity, GameFileEntity) -> Unit = { _, _ -> },
    onExportFstReport: (GameEntity) -> Unit
) {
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
                    title = "File Explorer sin ISO activo",
                    message = "Importa un ISO/GCM real para navegar su árbol FST, inspeccionar formatos detectados por firma binaria, ver hexadecimal y extraer recursos.",
                    ctaLabel = "Importar ISO",
                    onCtaClick = onImportClick,
                    ctaTestTag = "explorer_import_button"
                )
            }
            return@Box
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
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
                                label = { Text("${game.gameId} (${game.totalFiles})") }
                            )
                        }
                    }
                }
            }

            item {
                TechPanelCard(borderColor = GcCyan.copy(alpha = 0.4f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            if (currentPath != "/" && searchQuery.isBlank() && extensionFilter.isBlank()) {
                                IconButton(
                                    onClick = onNavigateUp,
                                    modifier = Modifier.testTag("fst_up_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Subir directorio", tint = GcCyan)
                                }
                            }
                            Column {
                                Text(
                                    text = if (searchQuery.isBlank() && extensionFilter.isBlank()) currentPath else "Filtro activo (${entries.size})",
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = GcCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${selectedGame.gameId} • ${selectedGame.totalFiles} archivos indexados",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GcTextMuted
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { onExportFstReport(selectedGame) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("export_fst_report_button")
                        ) {
                            Text("JSON", color = GcSuccess)
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { onSearchChange(it, extensionFilter) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        label = { Text("Buscar por nombre, ruta o categoría") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("fst_search_input")
                    )

                    if (availableExtensions.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = extensionFilter.isBlank(),
                                onClick = { onSearchChange(searchQuery, "") },
                                label = { Text("Todas") }
                            )
                            availableExtensions.take(16).forEach { ext ->
                                FilterChip(
                                    selected = extensionFilter.equals(ext, ignoreCase = true),
                                    onClick = {
                                        val next = if (extensionFilter.equals(ext, true)) "" else ext
                                        onSearchChange(searchQuery, next)
                                    },
                                    label = { Text(".$ext") }
                                )
                            }
                        }
                    }
                }
            }

            if (entries.isEmpty()) {
                item {
                    TechPanelCard {
                        Text(
                            text = "No se encontraron archivos para esta ruta o filtro.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(entries, key = { "${it.gameDbId}_${it.indexInFst}" }) { entry ->
                    val statusColor = when (entry.compatibilityStatus) {
                        CompatibilityStatus.COMPATIBLE -> GcSuccess
                        CompatibilityStatus.REQUIRES_TOOL -> GcWarning
                        CompatibilityStatus.NOT_COMPATIBLE -> GcError
                        else -> GcTextMuted
                    }
                    val icon = when {
                        entry.isDirectory -> Icons.Rounded.Folder
                        entry.resourceCategory == ResourceCategories.TEXTURES -> Icons.Rounded.Image
                        entry.resourceCategory == ResourceCategories.MODELS_3D || entry.resourceCategory == ResourceCategories.CHARACTERS -> Icons.Rounded.ViewInAr
                        entry.resourceCategory == ResourceCategories.MUSIC || entry.resourceCategory == ResourceCategories.SFX || entry.resourceCategory == ResourceCategories.VOICES -> Icons.Rounded.GraphicEq
                        entry.resourceCategory == ResourceCategories.EXECUTABLES -> Icons.Rounded.Code
                        else -> Icons.Rounded.Description
                    }

                    TechPanelCard(
                        borderColor = if (entry.isCorrupt || entry.isOutOfBounds) GcError.copy(alpha = 0.6f)
                        else if (entry.isDirectory) GcIndigo.copy(alpha = 0.45f)
                        else GcOutlineSubtle,
                        onClick = {
                            if (entry.isDirectory) onOpenFolder(entry.fullPath)
                            else onInspectFile(selectedGame, entry)
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = if (entry.isDirectory) "Carpeta" else entry.resourceCategory,
                                tint = if (entry.isDirectory) GcIndigo else statusColor,
                                modifier = Modifier.size(26.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (entry.isDirectory) {
                                    Text(entry.fullPath, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = GcTextMuted)
                                } else {
                                    Text(
                                        text = "${BinaryUtils.formatBytes(entry.fileSize)} • ${BinaryUtils.formatHex(entry.fileOffset, uppercase = uppercaseHex)}",
                                        fontFamily = JetBrainsMonoFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GcTextMuted
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        GlowStatusPill(text = entry.detectedFormat.take(20), color = statusColor)
                                        if (entry.isDuplicate) GlowStatusPill(text = "DUP", color = GcWarning)
                                        if (entry.isOutOfBounds) GlowStatusPill(text = "OOB", color = GcError)
                                    }
                                }
                            }
                            if (!entry.isDirectory) {
                                IconButton(
                                    onClick = { onExtractFile(selectedGame, entry) },
                                    modifier = Modifier.testTag("extract_fst_${entry.indexInFst}")
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = "Extraer ${entry.name}", tint = GcSuccess)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (previewEntry != null && selectedGame != null) {
        AlertDialog(
            onDismissRequest = onDismissPreview,
            title = { Text(previewEntry.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    KeyValueMonoRow("Ruta FST", previewEntry.fullPath)
                    KeyValueMonoRow("Formato detectado", previewEntry.detectedFormat, GcCyan)
                    KeyValueMonoRow("Categoría", previewEntry.resourceCategory, GcIndigo)
                    KeyValueMonoRow("Estado", previewEntry.compatibilityStatus, if (previewEntry.compatibilityStatus == CompatibilityStatus.COMPATIBLE) GcSuccess else GcWarning)
                    KeyValueMonoRow("Herramienta", previewEntry.compatibleTool.ifBlank { "Extractor SAF" })
                    KeyValueMonoRow("Offset / Tamaño", "${BinaryUtils.formatHex(previewEntry.fileOffset, uppercase = uppercaseHex)} • ${BinaryUtils.formatBytes(previewEntry.fileSize)}")
                    if (previewEntry.signatureHex.isNotBlank()) {
                        KeyValueMonoRow("Firma binaria", previewEntry.signatureHex, GcCyan)
                    }
                    Text("Vista hexadecimal (512 B)", style = MaterialTheme.typography.labelLarge, color = GcWarning)
                    HexDumpView(lines = previewHexLines, uppercase = uppercaseHex)
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (previewEntry.resourceCategory == ResourceCategories.TEXTURES &&
                        previewEntry.compatibilityStatus == CompatibilityStatus.COMPATIBLE
                    ) {
                        TextButton(
                            onClick = {
                                onOpenInTextureEditor(selectedGame, previewEntry)
                                onDismissPreview()
                            }
                        ) {
                            Text("Editar", color = GcCyan)
                        }
                    }
                    Button(
                        onClick = {
                            onExtractFile(selectedGame, previewEntry)
                            onDismissPreview()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GcIndigo)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Extraer")
                    }
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onDismissPreview) { Text("Cerrar") }
                    if (!previewEntry.isDirectory && !previewEntry.isCorrupt && !previewEntry.isOutOfBounds) {
                        TextButton(
                            onClick = {
                                onStageReplacement(selectedGame, previewEntry)
                                onDismissPreview()
                            }
                        ) {
                            Text("Sustituir", color = GcWarning)
                        }
                    }
                }
            }
        )
    }
}
