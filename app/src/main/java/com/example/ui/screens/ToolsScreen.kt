package com.example.ui.screens

import android.net.Uri
import android.os.Build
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
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.BinaryDiffSummary
import com.example.core.BinaryUtils
import com.example.core.NativeIsoBridge
import com.example.ui.components.GlowStatusPill
import com.example.ui.components.KeyValueMonoRow
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.TechPanelCard
import com.example.ui.theme.GcCyan
import com.example.ui.theme.GcIndigo
import com.example.ui.theme.GcSuccess
import com.example.ui.theme.GcWarning
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun ToolsScreen(
    hashResult: Triple<String, String, String>?,
    diffResult: BinaryDiffSummary?,
    leftDiffName: String?,
    rightDiffName: String?,
    uppercaseHex: Boolean,
    onPickFileForHash: () -> Unit,
    onPickLeftDiff: () -> Unit,
    onPickRightDiff: () -> Unit,
    onRunDiff: () -> Unit,
    onSaveDiffAsPatch: (BinaryDiffSummary) -> Unit
) {
    val backend = NativeIsoBridge.activeBackend
    val nativeLoaded = NativeIsoBridge.isNativeLibraryLoaded()

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Engine Diagnostics
            item {
                TechPanelCard(borderColor = GcCyan.copy(alpha = 0.5f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Memory, contentDescription = null, tint = GcCyan)
                            Text("Diagnóstico del motor", style = MaterialTheme.typography.titleMedium)
                        }
                        GlowStatusPill(text = backend.badge, color = if (nativeLoaded) GcSuccess else GcCyan, pulse = true)
                    }
                    Spacer(Modifier.height(8.dp))
                    KeyValueMonoRow("Backend activo", backend.displayName, GcCyan)
                    KeyValueMonoRow("Versión del motor", NativeIsoBridge.engineVersion)
                    KeyValueMonoRow(
                        "Librería C++ NDK",
                        if (nativeLoaded) "Cargada (libgcm_iso_engine.so)" else "Código fuente listo en app/src/main/cpp/",
                        if (nativeLoaded) GcSuccess else GcWarning
                    )
                    KeyValueMonoRow("ABI principal", Build.SUPPORTED_ABIS.firstOrNull() ?: "Desconocida")
                    KeyValueMonoRow("Android API", "${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})")
                }
            }

            // Standalone Checksum Calculator
            item {
                TechPanelCard(borderColor = GcIndigo.copy(alpha = 0.45f)) {
                    SectionHeaderRow(title = "Calculador CRC32 / SHA-256")
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Selecciona cualquier archivo del dispositivo vía SAF para obtener sus sumas de verificación reales.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onPickFileForHash,
                        colors = ButtonDefaults.buttonColors(containerColor = GcIndigo),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("tool_hash_button")
                    ) {
                        Icon(Icons.Rounded.Fingerprint, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Seleccionar archivo y calcular")
                    }
                    if (hashResult != null) {
                        Spacer(Modifier.height(10.dp))
                        KeyValueMonoRow("Archivo", hashResult.first)
                        KeyValueMonoRow("CRC32", hashResult.second, GcSuccess)
                        KeyValueMonoRow("SHA-256", hashResult.third.chunked(16).joinToString(" "), GcCyan)
                    }
                }
            }

            // Real Binary Diff Comparator
            item {
                TechPanelCard(borderColor = GcWarning.copy(alpha = 0.45f)) {
                    SectionHeaderRow(title = "Comparador binario (Diff -> Parche)")
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Compara dos archivos reales byte a byte para detectar diferencias exactas y convertirlas directamente en un parche verificable.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPickLeftDiff,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("tool_diff_left_button")
                        ) {
                            Text(leftDiffName?.take(14) ?: "Archivo A", maxLines = 1, color = GcCyan)
                        }
                        OutlinedButton(
                            onClick = onPickRightDiff,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("tool_diff_right_button")
                        ) {
                            Text(rightDiffName?.take(14) ?: "Archivo B", maxLines = 1, color = GcIndigo)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onRunDiff,
                        enabled = leftDiffName != null && rightDiffName != null,
                        colors = ButtonDefaults.buttonColors(containerColor = GcCyan),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("tool_diff_run_button")
                    ) {
                        Icon(
                            Icons.Rounded.CompareArrows,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Comparar byte a byte", color = MaterialTheme.colorScheme.onSecondary)
                    }
                }
            }

            if (diffResult != null) {
                item {
                    TechPanelCard(borderColor = GcSuccess.copy(alpha = 0.45f)) {
                        SectionHeaderRow(
                            title = "Resultado de comparación",
                            badge = "${diffResult.diffSegments.size} DIFF"
                        )
                        Spacer(Modifier.height(6.dp))
                        KeyValueMonoRow("Bytes comparados", BinaryUtils.formatBytes(diffResult.comparedBytes))
                        KeyValueMonoRow(
                            "Tamaños",
                            "${BinaryUtils.formatBytes(diffResult.leftSize)} vs ${BinaryUtils.formatBytes(diffResult.rightSize)}",
                            if (diffResult.sizeMismatch) GcWarning else GcSuccess
                        )
                        KeyValueMonoRow("Tiempo", BinaryUtils.formatDuration(diffResult.durationMs))
                        if (diffResult.truncated) {
                            Text(
                                "Mostrando los primeros ${diffResult.diffSegments.size} segmentos distintos.",
                                style = MaterialTheme.typography.bodySmall,
                                color = GcWarning
                            )
                        }
                        if (diffResult.diffSegments.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = { onSaveDiffAsPatch(diffResult) },
                                colors = ButtonDefaults.buttonColors(containerColor = GcSuccess),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Save,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Exportar diff como parche", color = MaterialTheme.colorScheme.onTertiary)
                            }
                        }
                    }
                }

                items(diffResult.diffSegments.take(20)) { seg ->
                    TechPanelCard {
                        Text(
                            text = "Offset ${BinaryUtils.formatHex(seg.offset, uppercase = uppercaseHex)} (${seg.leftBytes.size} B)",
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelMedium,
                            color = GcCyan
                        )
                        Spacer(Modifier.height(4.dp))
                        KeyValueMonoRow("A", BinaryUtils.bytesToHex(seg.leftBytes, uppercase = uppercaseHex).take(40), GcWarning)
                        KeyValueMonoRow("B", BinaryUtils.bytesToHex(seg.rightBytes, uppercase = uppercaseHex).take(40), GcSuccess)
                    }
                }
            }
        }
    }
}
