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
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.NativeIsoBridge
import com.example.data.local.StudioSettings
import com.example.ui.components.GlowStatusPill
import com.example.ui.components.KeyValueMonoRow
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.TechPanelCard
import com.example.ui.theme.GcCyan
import com.example.ui.theme.GcError
import com.example.ui.theme.GcIndigo
import com.example.ui.theme.GcSuccess
import com.example.ui.theme.GcWarning

@Composable
fun SettingsScreen(
    settings: StudioSettings,
    gamesCount: Int,
    fstCount: Int,
    patchCount: Int,
    historyCount: Int,
    onSetAutoHash: (Boolean) -> Unit,
    onSetStrictCheck: (Boolean) -> Unit,
    onSetUppercaseHex: (Boolean) -> Unit,
    onSetBufferSizeKb: (Int) -> Unit,
    onSetCacheFst: (Boolean) -> Unit,
    onClearFstCache: () -> Unit,
    onClearAllErrors: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                TechPanelCard(borderColor = GcCyan.copy(alpha = 0.45f)) {
                    SectionHeaderRow(title = "Motor de análisis e integridad")
                    Spacer(Modifier.height(8.dp))
                    SettingsToggleRow(
                        title = "Calcular SHA-256 al importar",
                        description = "Activa el hash completo por defecto al seleccionar un ISO.",
                        checked = settings.autoHashOnImport,
                        onCheckedChange = onSetAutoHash,
                        testTag = "settings_autohash_switch"
                    )
                    SettingsToggleRow(
                        title = "Validación estricta de bytes originales",
                        description = "Impide aplicar un parche si los bytes del ISO no coinciden con los esperados.",
                        checked = settings.strictOriginalByteCheck,
                        onCheckedChange = onSetStrictCheck,
                        testTag = "settings_strict_switch"
                    )
                    SettingsToggleRow(
                        title = "Hexadecimal en mayúsculas",
                        description = "Muestra offsets, Magic Word y volcados en formato 0xABCD.",
                        checked = settings.uppercaseHex,
                        onCheckedChange = onSetUppercaseHex,
                        testTag = "settings_hexcase_switch"
                    )
                    SettingsToggleRow(
                        title = "Indexar tabla FST en Room",
                        description = "Guarda carpetas y archivos del ISO en la base local para navegación instantánea.",
                        checked = settings.cacheFstInDatabase,
                        onCheckedChange = onSetCacheFst,
                        testTag = "settings_cachefst_switch"
                    )
                }
            }

            item {
                TechPanelCard {
                    SectionHeaderRow(title = "Tamaño del búfer de streaming")
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Controla el uso de RAM durante el cálculo de checksums y la reconstrucción de copias ISO.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(64, 256, 512, 1024).forEach { sizeKb ->
                            FilterChip(
                                selected = settings.bufferSizeKb == sizeKb,
                                onClick = { onSetBufferSizeKb(sizeKb) },
                                label = { Text(if (sizeKb == 1024) "1 MB" else "$sizeKb KB") }
                            )
                        }
                    }
                }
            }

            item {
                TechPanelCard(borderColor = GcIndigo.copy(alpha = 0.45f)) {
                    SectionHeaderRow(title = "Base de datos local (Room)")
                    Spacer(Modifier.height(8.dp))
                    KeyValueMonoRow("Motor SQLite", "Room Database (local)")
                    KeyValueMonoRow("Juegos registrados", "$gamesCount")
                    KeyValueMonoRow("Entradas FST cacheadas", "$fstCount")
                    KeyValueMonoRow("Parches guardados", "$patchCount")
                    KeyValueMonoRow("Entradas de historial", "$historyCount")
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onClearFstCache,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = GcWarning)
                            Spacer(Modifier.width(6.dp))
                            Text("Vaciar FST", color = GcWarning)
                        }
                        OutlinedButton(
                            onClick = onClearAllErrors,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = GcError)
                            Spacer(Modifier.width(6.dp))
                            Text("Borrar errores", color = GcError)
                        }
                    }
                }
            }

            item {
                TechPanelCard(borderColor = GcSuccess.copy(alpha = 0.45f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = GcSuccess)
                        Column {
                            Text("Privacidad y reglas del proyecto", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(2.dp))
                            GlowStatusPill(text = "100% OFFLINE • ZERO PERMISOS AMPLIOS", color = GcSuccess)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    KeyValueMonoRow("Firebase / Nube", "No utilizado", GcSuccess)
                    KeyValueMonoRow("Suscripciones / Pagos", "Ninguno", GcSuccess)
                    KeyValueMonoRow("Acceso a archivos", "Storage Access Framework (SAF)", GcCyan)
                    KeyValueMonoRow("Engine actual", NativeIsoBridge.engineVersion, GcIndigo)
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
