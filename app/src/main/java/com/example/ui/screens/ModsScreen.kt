package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.example.core.ModEngineDescriptor
import com.example.core.character.CharacterAssetGroup
import com.example.core.mods.ModCategories
import com.example.core.mods.ModConflictReport
import com.example.core.mods.ModManifest
import com.example.data.local.GameEntity
import com.example.data.local.ModificationEntity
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
 * Fase 12 & 15: Full Mod Manager with manifest CRUD, categories, conflict/dependency detection,
 * Boot Title patch generator, Character asset groups, and extensible engine registry.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModsScreen(
    engines: List<ModEngineDescriptor>,
    modifications: List<ModificationEntity>,
    conflictReport: ModConflictReport,
    characterGroups: List<CharacterAssetGroup>,
    selectedGame: GameEntity?,
    onCreateTitlePatch: (GameEntity, String) -> Unit,
    onCreateModManifest: (ModManifest) -> Unit,
    onImportManifest: () -> Unit,
    onExportManifest: (ModificationEntity) -> Unit,
    onToggleMod: (ModificationEntity) -> Unit,
    onDeleteMod: (ModificationEntity) -> Unit,
    onOpenPatches: () -> Unit,
    onImportPatch: () -> Unit
) {
    var newTitle by remember(selectedGame?.id) { mutableStateOf(selectedGame?.internalTitle.orEmpty()) }
    var showCreateModDialog by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Conflict & Dependency Report Banner
            if (conflictReport.hasIssues) {
                item {
                    TechPanelCard(borderColor = GcError.copy(alpha = 0.65f)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = GcError)
                            Text("Conflictos o dependencias detectadas", style = MaterialTheme.typography.titleSmall, color = GcError)
                        }
                        conflictReport.overlappingFiles.forEach { (file, owners) ->
                            Text("• Solapamiento en '$file': ${owners.joinToString(" y ")}", style = MaterialTheme.typography.bodySmall, color = GcWarning)
                        }
                        conflictReport.missingDependencies.forEach { (modName, dep) ->
                            Text("• '$modName' requiere dependencia '$dep'", style = MaterialTheme.typography.bodySmall, color = GcError)
                        }
                    }
                }
            }

            // Mod Manager Actions
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { showCreateModDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = GcIndigo),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("create_mod_manifest_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Crear mod")
                    }
                    OutlinedButton(
                        onClick = onImportManifest,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.FileOpen, contentDescription = null, tint = GcCyan)
                        Spacer(Modifier.width(6.dp))
                        Text("Manifiesto JSON", color = GcCyan)
                    }
                }
            }

            // Real Mod Packages List
            item {
                SectionHeaderRow(title = "Paquetes de modificaciones", badge = "${modifications.size}")
            }
            if (modifications.isEmpty()) {
                item {
                    TechPanelCard {
                        Text(
                            "No hay paquetes de modificación registrados aún. Crea un manifiesto JSON o importa un paquete real desde tu dispositivo.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(modifications, key = { it.id }) { mod ->
                    TechPanelCard(borderColor = if (mod.enabled) GcSuccess.copy(alpha = 0.45f) else GcIndigo.copy(alpha = 0.25f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                GlowStatusPill(text = mod.category.take(14), color = GcCyan)
                                GlowStatusPill(text = "v${mod.version}", color = GcIndigo)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(checked = mod.enabled, onCheckedChange = { onToggleMod(mod) })
                                IconButton(onClick = { onExportManifest(mod) }) {
                                    Icon(Icons.Rounded.Download, contentDescription = "Exportar manifiesto", tint = GcCyan)
                                }
                                IconButton(onClick = { onDeleteMod(mod) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Eliminar mod", tint = GcError)
                                }
                            }
                        }
                        Text(mod.name, style = MaterialTheme.typography.titleMedium)
                        if (mod.description.isNotBlank()) {
                            Text(mod.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(4.dp))
                        KeyValueMonoRow("Objetivo", "${mod.targetGameId} • ${mod.targetRegion} • ${mod.targetRevision}", GcCyan)
                        KeyValueMonoRow("Herramientas", mod.requiredTools)
                    }
                }
            }

            // Boot Header Modifier Generator
            if (selectedGame != null && selectedGame.isValidGameCubeIso) {
                item {
                    TechPanelCard(borderColor = GcIndigo.copy(alpha = 0.55f)) {
                        SectionHeaderRow(title = "Generador real: Título Boot", badge = selectedGame.gameId)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = newTitle,
                            onValueChange = { newTitle = it.take(60) },
                            label = { Text("Nuevo título interno (offset 0x0020)") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("mod_title_input")
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onCreateTitlePatch(selectedGame, newTitle) },
                                colors = ButtonDefaults.buttonColors(containerColor = GcIndigo),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) { Text("Guardar parche") }
                            OutlinedButton(
                                onClick = onImportPatch,
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) { Text("Importar parche", color = GcCyan) }
                        }
                    }
                }
            }

            // Character Asset Groups Summary (Fase 15)
            if (characterGroups.isNotEmpty()) {
                item {
                    SectionHeaderRow(title = "Recursos de personajes (FST real)", badge = "${characterGroups.size}")
                }
                items(characterGroups.take(5), key = { it.groupKey }) { group ->
                    TechPanelCard(borderColor = GcCyan.copy(alpha = 0.35f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Person, contentDescription = null, tint = GcCyan)
                                Text(group.groupKey, style = MaterialTheme.typography.titleSmall)
                            }
                            GlowStatusPill(text = "${group.files.size} archivos", color = GcIndigo)
                        }
                        Text(group.adapterName, style = MaterialTheme.typography.labelSmall, color = GcSuccess)
                    }
                }
            }

            item {
                SectionHeaderRow(title = "Motores registrados", badge = "${engines.size}")
            }
            items(engines, key = { it.id }) { engine ->
                val activeColor = if (engine.statusLabel == "ACTIVO" || engine.statusLabel == "CARGADO") GcSuccess else GcWarning
                TechPanelCard(borderColor = activeColor.copy(alpha = 0.35f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Extension, contentDescription = null, tint = GcCyan)
                            GlowStatusPill(text = engine.category, color = GcIndigo)
                        }
                        GlowStatusPill(text = engine.statusLabel, color = activeColor, pulse = activeColor == GcSuccess)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(engine.name, style = MaterialTheme.typography.titleMedium)
                    Text(engine.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        engine.capabilities.forEach { GlowStatusPill(text = it, color = GcCyan) }
                    }
                }
            }
        }
    }

    if (showCreateModDialog) {
        CreateModManifestDialog(
            defaultGameId = selectedGame?.gameId ?: "*",
            onDismiss = { showCreateModDialog = false },
            onSave = { manifest ->
                onCreateModManifest(manifest)
                showCreateModDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateModManifestDialog(
    defaultGameId: String,
    onDismiss: () -> Unit,
    onSave: (ModManifest) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var targetId by remember { mutableStateOf(defaultGameId) }
    var version by remember { mutableStateOf("1.0.0") }
    var category by remember { mutableStateOf(ModCategories.TEXTURES) }
    var affected by remember { mutableStateOf("") }
    var deps by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Crear manifiesto de mod") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre del paquete") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = targetId, onValueChange = { targetId = it.uppercase() }, label = { Text("Game ID compatible") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = version, onValueChange = { version = it }, label = { Text("Versión") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ModCategories.all.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.substringBefore('_')) }
                        )
                    }
                }
                OutlinedTextField(value = affected, onValueChange = { affected = it }, label = { Text("Archivos afectados (coma)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = deps, onValueChange = { deps = it }, label = { Text("Dependencias ID (coma)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Descripción") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(
                            ModManifest(
                                packageId = name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_') + "_${System.currentTimeMillis() % 10000}",
                                name = name.trim(),
                                version = version.ifBlank { "1.0.0" },
                                author = "Usuario local",
                                category = category,
                                description = desc.trim(),
                                targetGameId = targetId.ifBlank { "*" },
                                targetRegion = "*",
                                targetRevision = "*",
                                affectedFiles = affected.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                                fileHashes = emptyMap(),
                                dependencies = deps.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                                requiredTools = "Universal Patch Engine",
                                installInstructions = "Aplicar sobre copia verificada."
                            )
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = GcIndigo)
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
