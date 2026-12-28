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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.BinaryUtils
import com.example.core.PatchApplySummary
import com.example.data.local.GameEntity
import com.example.data.local.PatchPackageEntity
import com.example.ui.components.GlowStatusPill
import com.example.ui.components.KeyValueMonoRow
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.TechPanelCard
import com.example.ui.theme.GcCyan
import com.example.ui.theme.GcError
import com.example.ui.theme.GcIndigo
import com.example.ui.theme.GcSuccess
import com.example.ui.theme.GcTextMuted
import com.example.ui.theme.GcWarning

@Composable
fun PatchesScreen(
    games: List<GameEntity>,
    selectedGame: GameEntity?,
    patches: List<PatchPackageEntity>,
    lastPatchSummary: PatchApplySummary?,
    onSelectGame: (GameEntity) -> Unit,
    onImportPatchClick: () -> Unit,
    onCreateBytePatch: (
        name: String, description: String, targetGameId: String,
        offsetHex: String, originalHex: String, replacementHex: String, note: String
    ) -> String?,
    onApplyPatch: (GameEntity, PatchPackageEntity) -> Unit,
    onDeletePatch: (PatchPackageEntity) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TechPanelCard(borderColor = GcCyan.copy(alpha = 0.35f)) {
                    Text("Universal Patch Engine", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Formatos detectados automáticamente: IPS, BPS, UPS, PPF, xdelta/VCDIFF y JSON Byte-Diff. Genera backup automático y reconstruye sobre una copia nueva.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showCreateDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = GcIndigo),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("create_patch_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Nuevo")
                        }
                        OutlinedButton(
                            onClick = onImportPatchClick,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("import_patch_button")
                        ) {
                            Icon(Icons.Rounded.FileOpen, contentDescription = null, tint = GcCyan)
                            Spacer(Modifier.width(6.dp))
                            Text("Importar parche", color = GcCyan)
                        }
                    }
                }
            }

            if (games.isNotEmpty()) {
                item {
                    TechPanelCard(borderColor = GcIndigo.copy(alpha = 0.35f)) {
                        Text("ISO destino (siempre en copia nueva)", style = MaterialTheme.typography.labelLarge, color = GcCyan)
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            games.forEach { game ->
                                FilterChip(
                                    selected = game.id == selectedGame?.id,
                                    onClick = { onSelectGame(game) },
                                    label = { Text("${game.gameId} • ${game.displayName.take(14)}") }
                                )
                            }
                        }
                    }
                }
            }

            if (lastPatchSummary != null) {
                item {
                    TechPanelCard(borderColor = GcSuccess.copy(alpha = 0.55f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = GcSuccess)
                            Text("Última reconstrucción (${lastPatchSummary.formatUsed})", style = MaterialTheme.typography.titleSmall)
                        }
                        Spacer(Modifier.height(6.dp))
                        KeyValueMonoRow("Salida", lastPatchSummary.outputFileName)
                        KeyValueMonoRow("Bytes escritos", BinaryUtils.formatBytes(lastPatchSummary.bytesWritten))
                        KeyValueMonoRow("Operaciones", "${lastPatchSummary.operationsApplied}")
                        KeyValueMonoRow("CRC32 salida", lastPatchSummary.outputCrc32Hex, GcSuccess)
                        KeyValueMonoRow("SHA-256 salida", lastPatchSummary.outputSha256Hex.take(24) + "…", GcCyan)
                        KeyValueMonoRow("Duración", BinaryUtils.formatDuration(lastPatchSummary.durationMs))
                    }
                }
            }

            item { SectionHeaderRow(title = "Parches registrados", badge = "${patches.size}") }

            if (patches.isEmpty()) {
                item {
                    TechPanelCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.Healing, contentDescription = null, tint = GcIndigo)
                            Text(
                                "No hay parches registrados. Importa un archivo real .ips, .bps, .ups, .ppf, .xdelta o .json, o crea un parche byte-diff.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(patches, key = { it.id }) { patch ->
                    val compatible = selectedGame != null &&
                        (patch.targetGameId == "*" || patch.targetGameId.equals(selectedGame.gameId, ignoreCase = true))
                    TechPanelCard(borderColor = if (compatible) GcSuccess.copy(alpha = 0.45f) else GcIndigo.copy(alpha = 0.35f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                GlowStatusPill(text = patch.format, color = GcCyan)
                                GlowStatusPill(
                                    text = if (patch.targetGameId == "*") "UNIVERSAL" else patch.targetGameId,
                                    color = if (compatible) GcSuccess else GcWarning
                                )
                            }
                            IconButton(
                                onClick = { onDeletePatch(patch) },
                                modifier = Modifier.testTag("delete_patch_${patch.id}")
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Eliminar parche", tint = GcError)
                            }
                        }
                        Text(patch.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(patch.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        KeyValueMonoRow("Operaciones binarias", "${patch.operationCount}")
                        KeyValueMonoRow("Origen", patch.author, GcTextMuted)
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { if (selectedGame != null) onApplyPatch(selectedGame, patch) },
                            enabled = selectedGame != null,
                            colors = ButtonDefaults.buttonColors(containerColor = GcSuccess),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("apply_patch_${patch.id}")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiary)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (selectedGame != null) "Aplicar a copia de ${selectedGame.gameId}" else "Importa un ISO primero",
                                color = MaterialTheme.colorScheme.onTertiary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateBytePatchDialog(
            defaultGameId = selectedGame?.gameId ?: "*",
            onDismiss = { showCreateDialog = false },
            onSave = { name, desc, target, offsetHex, origHex, replHex, note ->
                val err = onCreateBytePatch(name, desc, target, offsetHex, origHex, replHex, note)
                if (err == null) showCreateDialog = false
                err
            }
        )
    }
}

@Composable
private fun CreateBytePatchDialog(
    defaultGameId: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, String) -> String?
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var targetId by remember { mutableStateOf(defaultGameId) }
    var offsetHex by remember { mutableStateOf("0x0020") }
    var originalHex by remember { mutableStateOf("") }
    var replacementHex by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Crear parche byte-diff") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre del parche") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = targetId, onValueChange = { targetId = it.uppercase() }, label = { Text("Game ID objetivo (* = todos)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = offsetHex, onValueChange = { offsetHex = it }, label = { Text("Offset hex (ej. 0x0020)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = originalHex, onValueChange = { originalHex = it }, label = { Text("Bytes originales hex (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = replacementHex, onValueChange = { replacementHex = it }, label = { Text("Bytes nuevos hex (ej. 47 43 4D)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Descripción") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (errorMsg != null) Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = GcError)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    errorMsg = if (name.isBlank()) "Introduce un nombre."
                    else onSave(name, description, targetId, offsetHex, originalHex, replacementHex, "")
                },
                colors = ButtonDefaults.buttonColors(containerColor = GcIndigo)
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
