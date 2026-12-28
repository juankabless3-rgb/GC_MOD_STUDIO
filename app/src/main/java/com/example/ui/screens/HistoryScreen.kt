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
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.BinaryUtils
import com.example.data.local.AppliedModEntity
import com.example.data.local.BackupEntity
import com.example.data.local.ErrorLogEntity
import com.example.data.local.ScanHistoryEntity
import com.example.ui.components.GlowStatusPill
import com.example.ui.components.KeyValueMonoRow
import com.example.ui.components.TechPanelCard
import com.example.ui.components.severityColor
import com.example.ui.theme.GcCyan
import com.example.ui.theme.GcError
import com.example.ui.theme.GcIndigo
import com.example.ui.theme.GcSuccess
import com.example.ui.theme.GcTextMuted
import com.example.ui.theme.JetBrainsMonoFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    historyLogs: List<ScanHistoryEntity>,
    backups: List<BackupEntity>,
    appliedMods: List<AppliedModEntity>,
    errorLogs: List<ErrorLogEntity>,
    onMarkErrorResolved: (Long) -> Unit,
    onClearResolvedErrors: () -> Unit,
    onClearHistory: () -> Unit,
    onMarkBackupRestored: (BackupEntity) -> Unit,
    onExportErrors: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var categoryFilter by remember { mutableStateOf("ALL") }
    val dateFmt = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()) }

    val filteredHistory = remember(historyLogs, categoryFilter) {
        if (categoryFilter == "ALL") historyLogs
        else historyLogs.filter { it.category.equals(categoryFilter, ignoreCase = true) }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 920.dp)) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Ops (${historyLogs.size})") },
                    icon = { Icon(Icons.Rounded.History, contentDescription = null) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Backups (${backups.size})") },
                    icon = { Icon(Icons.Rounded.Backup, contentDescription = null) }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Errores (${errorLogs.count { !it.resolved }})") },
                    icon = { Icon(Icons.Rounded.ErrorOutline, contentDescription = null) }
                )
            }

            when (selectedTab) {
                0 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("ALL" to "Todos", "IMPORT" to "Importar", "ANALYSIS" to "Análisis", "PATCH" to "Parches", "MOD" to "Mods", "TEXTURE" to "Texturas", "AUDIO" to "Audio", "MODEL" to "3D", "ERROR" to "Errores").forEach { (key, label) ->
                                    FilterChip(selected = categoryFilter == key, onClick = { categoryFilter = key }, label = { Text(label) })
                                }
                            }
                        }
                        if (historyLogs.isNotEmpty()) {
                            item {
                                OutlinedButton(onClick = onClearHistory, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = GcError)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Limpiar historial", color = GcError)
                                }
                            }
                        }
                        if (filteredHistory.isEmpty()) {
                            item {
                                TechPanelCard { Text("Sin eventos registrados.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        } else {
                            items(filteredHistory, key = { it.id }) { log ->
                                val color = severityColor(log.severity)
                                TechPanelCard(borderColor = color.copy(alpha = 0.35f)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            GlowStatusPill(text = log.category, color = color)
                                            if (!log.gameIdRef.isNullOrBlank()) GlowStatusPill(text = log.gameIdRef, color = GcIndigo)
                                        }
                                        Text(dateFmt.format(Date(log.timestamp)), style = MaterialTheme.typography.labelSmall, color = GcTextMuted)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(log.title, style = MaterialTheme.typography.titleSmall)
                                    Text(log.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (log.durationMs > 0L) {
                                        Text("Duración: ${BinaryUtils.formatDuration(log.durationMs)}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = GcCyan)
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (appliedMods.isNotEmpty()) {
                            item { Text("Parches y mods aplicados (${appliedMods.size})", style = MaterialTheme.typography.titleSmall, color = GcCyan) }
                            items(appliedMods, key = { "am_${it.id}" }) { app ->
                                TechPanelCard(borderColor = GcSuccess.copy(alpha = 0.4f)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(app.modName, style = MaterialTheme.typography.titleSmall)
                                        GlowStatusPill(text = app.status, color = GcSuccess)
                                    }
                                    KeyValueMonoRow("Salida", app.outputFileName)
                                    KeyValueMonoRow("CRC32", app.outputCrc32Hex, GcSuccess)
                                    KeyValueMonoRow("SHA-256", app.outputSha256Hex.take(20) + "…", GcCyan)
                                }
                            }
                        }
                        item { Text("Checkpoints de backup original (${backups.size})", style = MaterialTheme.typography.titleSmall, color = GcIndigo) }
                        if (backups.isEmpty()) {
                            item { TechPanelCard { Text("Sin checkpoints todavía. Se crean automáticamente al importar o parchear un ISO.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                        } else {
                            items(backups, key = { "bk_${it.id}" }) { bk ->
                                TechPanelCard(borderColor = GcIndigo.copy(alpha = 0.4f)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(bk.label, style = MaterialTheme.typography.titleSmall)
                                        if (bk.restoredAt != null) {
                                            GlowStatusPill(text = "RESTAURADO", color = GcSuccess)
                                        } else {
                                            IconButton(onClick = { onMarkBackupRestored(bk) }) {
                                                Icon(Icons.Rounded.Restore, contentDescription = "Marcar restaurado", tint = GcCyan)
                                            }
                                        }
                                    }
                                    KeyValueMonoRow("Original", bk.originalFileName)
                                    KeyValueMonoRow("Tamaño", BinaryUtils.formatBytes(bk.originalSizeBytes))
                                    KeyValueMonoRow("CRC32", bk.originalCrc32Hex ?: "N/A", GcCyan)
                                }
                            }
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onExportErrors, enabled = errorLogs.isNotEmpty(), modifier = Modifier.weight(1f).height(48.dp).testTag("export_errors_button")) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, tint = GcCyan)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Exportar", color = GcCyan)
                                }
                                OutlinedButton(onClick = onClearResolvedErrors, enabled = errorLogs.any { it.resolved }, modifier = Modifier.weight(1f).height(48.dp)) {
                                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = GcSuccess)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Limpiar resueltos", color = GcSuccess)
                                }
                            }
                        }
                        if (errorLogs.isEmpty()) {
                            item {
                                TechPanelCard(borderColor = GcSuccess.copy(alpha = 0.4f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = GcSuccess)
                                        Text("Sin errores registrados.", style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        } else {
                            items(errorLogs, key = { it.id }) { err ->
                                val accent = if (err.resolved) GcSuccess else GcError
                                TechPanelCard(borderColor = accent.copy(alpha = 0.45f)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            GlowStatusPill(text = err.moduleTag, color = accent)
                                            GlowStatusPill(text = if (err.resolved) "RESUELTO" else "ACTIVO", color = accent)
                                        }
                                        if (!err.resolved) {
                                            IconButton(onClick = { onMarkErrorResolved(err.id) }) {
                                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Marcar resuelto", tint = GcSuccess)
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(err.message, style = MaterialTheme.typography.titleSmall)
                                    if (err.stackSummary.isNotBlank()) {
                                        Text(err.stackSummary, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = GcTextMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
