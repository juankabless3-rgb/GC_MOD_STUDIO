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
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.params.EditableParameter
import com.example.core.params.ParamValueType
import com.example.core.params.ParameterChangeRecord
import com.example.core.params.ParameterEditorEngine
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
import com.example.ui.theme.GcTextMuted
import com.example.ui.theme.GcWarning

/**
 * Fase 25: Safe structured Parameter Editor for known GameCube Boot Header fields, JSON, and INI/CFG files.
 */
@Composable
fun ParametersScreen(
    selectedGame: GameEntity?,
    sourceLabel: String,
    parameters: List<EditableParameter>,
    changeHistory: List<ParameterChangeRecord>,
    onLoadGameHeader: (GameEntity) -> Unit,
    onImportConfigClick: () -> Unit,
    onUpdateParameter: (String, String) -> Unit,
    onRestoreAll: () -> Unit,
    onStageHeaderOpsToBuilder: () -> Unit,
    onExportConfigJson: () -> Unit
) {
    val modifiedCount = parameters.count { it.isModified }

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
                            Icon(Icons.Rounded.Tune, contentDescription = null, tint = GcCyan)
                            Text("Editor de parámetros", style = MaterialTheme.typography.titleMedium)
                        }
                        GlowStatusPill(
                            text = if (modifiedCount > 0) "$modifiedCount cambios" else "ORIGINAL",
                            color = if (modifiedCount > 0) GcWarning else GcSuccess
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Edita únicamente estructuras documentadas (Boot Header GameCube, JSON, INI/CFG). Nunca altera offsets binarios desconocidos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { if (selectedGame != null) onLoadGameHeader(selectedGame) },
                            enabled = selectedGame != null,
                            colors = ButtonDefaults.buttonColors(containerColor = GcIndigo),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("params_load_header_button")
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Header ISO")
                        }
                        OutlinedButton(
                            onClick = onImportConfigClick,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("params_import_config_button")
                        ) {
                            Icon(Icons.Rounded.FileOpen, contentDescription = null, tint = GcCyan)
                            Spacer(Modifier.width(6.dp))
                            Text("JSON / INI", color = GcCyan)
                        }
                    }
                }
            }

            if (parameters.isEmpty()) {
                item {
                    TechPanelCard {
                        Text(
                            "Carga la cabecera Boot de un ISO GameCube o importa un archivo .json / .ini / .cfg real para editar parámetros con validación de límites.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onRestoreAll,
                            enabled = modifiedCount > 0,
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, tint = GcWarning)
                            Spacer(Modifier.width(6.dp))
                            Text("Restaurar", color = GcWarning)
                        }
                        if (sourceLabel == "Boot Header") {
                            Button(
                                onClick = onStageHeaderOpsToBuilder,
                                enabled = modifiedCount > 0,
                                colors = ButtonDefaults.buttonColors(containerColor = GcBlue),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("params_stage_builder_button")
                            ) {
                                Icon(Icons.Rounded.Build, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Enviar a Builder")
                            }
                        } else {
                            Button(
                                onClick = onExportConfigJson,
                                colors = ButtonDefaults.buttonColors(containerColor = GcSuccess),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Save, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiary)
                                Spacer(Modifier.width(6.dp))
                                Text("Exportar JSON", color = MaterialTheme.colorScheme.onTertiary)
                            }
                        }
                    }
                }

                item { SectionHeaderRow(title = "Fuente: $sourceLabel", badge = "${parameters.size}") }

                items(parameters, key = { it.key }) { param ->
                    val validationErr = ParameterEditorEngine.validateParameterValue(param, param.currentValue)
                    TechPanelCard(
                        borderColor = when {
                            validationErr != null -> GcError.copy(alpha = 0.7f)
                            param.isModified -> GcWarning.copy(alpha = 0.55f)
                            else -> GcIndigo.copy(alpha = 0.3f)
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(param.label, style = MaterialTheme.typography.titleSmall)
                                if (param.description.isNotBlank()) {
                                    Text(param.description, style = MaterialTheme.typography.labelSmall, color = GcTextMuted)
                                }
                            }
                            if (param.isModified) {
                                IconButton(onClick = { onUpdateParameter(param.key, param.originalValue) }) {
                                    Icon(Icons.Rounded.Restore, contentDescription = "Restaurar ${param.label}", tint = GcWarning)
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        if (param.type == ParamValueType.BOOLEAN) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Original: ${param.originalValue} → Actual: ${param.currentValue}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (param.isModified) GcWarning else GcSuccess
                                )
                                Switch(
                                    checked = param.currentValue.toBoolean(),
                                    onCheckedChange = { onUpdateParameter(param.key, it.toString()) }
                                )
                            }
                        } else {
                            OutlinedTextField(
                                value = param.currentValue,
                                onValueChange = { onUpdateParameter(param.key, it) },
                                singleLine = true,
                                isError = validationErr != null,
                                label = {
                                    val range = if (param.minValue != null && param.maxValue != null) {
                                        " (${param.minValue}..${param.maxValue})"
                                    } else if (param.maxLength != null) {
                                        " (máx ${param.maxLength})"
                                    } else ""
                                    Text("Original: ${param.originalValue}$range")
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (validationErr != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(validationErr, style = MaterialTheme.typography.labelSmall, color = GcError)
                        }
                    }
                }
            }

            if (changeHistory.isNotEmpty()) {
                item { SectionHeaderRow(title = "Historial de cambios", badge = "${changeHistory.size}") }
                items(changeHistory.take(12)) { rec ->
                    TechPanelCard(borderColor = GcCyan.copy(alpha = 0.25f)) {
                        KeyValueMonoRow(rec.key, "${rec.oldValue} → ${rec.newValue}", GcCyan)
                    }
                }
            }
        }
    }
}
