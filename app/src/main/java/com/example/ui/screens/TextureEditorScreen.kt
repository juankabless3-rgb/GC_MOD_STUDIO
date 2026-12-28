package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.texture.DecodedTexture
import com.example.ui.components.GlowStatusPill
import com.example.ui.components.KeyValueMonoRow
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.TechPanelCard
import com.example.ui.theme.GcBlue
import com.example.ui.theme.GcCyan
import com.example.ui.theme.GcError
import com.example.ui.theme.GcIndigo
import com.example.ui.theme.GcOutlineSubtle
import com.example.ui.theme.GcSuccess
import com.example.ui.theme.GcWarning

/**
 * Fase 13: Real Texture Editor supporting TPL, BTI, PNG, JPEG, and BMP codecs.
 */
@Composable
fun TextureEditorScreen(
    textureName: String?,
    originalTexture: DecodedTexture?,
    replacementTexture: DecodedTexture?,
    textureError: String?,
    onOpenTextureClick: () -> Unit,
    onImportReplacementClick: () -> Unit,
    onExportFormat: (String) -> Unit
) {
    var selectedExportFmt by remember { mutableStateOf("PNG") }
    val origBitmap = remember(originalTexture) { originalTexture?.toBitmap()?.asImageBitmap() }
    val replBitmap = remember(replacementTexture) { replacementTexture?.toBitmap()?.asImageBitmap() }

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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null, tint = GcCyan)
                            Text("Codec real de texturas", style = MaterialTheme.typography.titleMedium)
                        }
                        GlowStatusPill(text = "TPL/BTI/PNG/BMP", color = GcCyan)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Decodifica y codifica texturas GameCube por tiles (I4, I8, IA4, IA8, RGB565, RGB5A3, RGBA8) y formatos estándar. Valida dimensiones exactas antes de sustituir.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onOpenTextureClick,
                            colors = ButtonDefaults.buttonColors(containerColor = GcIndigo),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("texture_open_button")
                        ) {
                            Icon(Icons.Rounded.FileOpen, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Abrir textura")
                        }
                        OutlinedButton(
                            onClick = onImportReplacementClick,
                            enabled = originalTexture != null,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("texture_replace_button")
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = GcCyan)
                            Spacer(Modifier.width(6.dp))
                            Text("Reemplazar", color = GcCyan)
                        }
                    }
                }
            }

            if (textureError != null) {
                item {
                    TechPanelCard(borderColor = GcError.copy(alpha = 0.6f)) {
                        Text(textureError, style = MaterialTheme.typography.bodySmall, color = GcError)
                    }
                }
            }

            if (originalTexture != null && origBitmap != null) {
                item {
                    TechPanelCard(borderColor = GcBlue.copy(alpha = 0.45f)) {
                        SectionHeaderRow(
                            title = textureName ?: "Textura cargada",
                            badge = "${originalTexture.width}x${originalTexture.height}"
                        )
                        Spacer(Modifier.height(8.dp))
                        KeyValueMonoRow("Formato", originalTexture.sourceFormat, GcCyan)
                        KeyValueMonoRow("Dimensiones", "${originalTexture.width} × ${originalTexture.height} px")
                        KeyValueMonoRow("Píxeles", "${originalTexture.pixelCount}")
                        KeyValueMonoRow("Imágenes en contenedor", "${originalTexture.imageCount}")
                        KeyValueMonoRow(
                            "Paleta detectada",
                            if (originalTexture.paletteDetected) "Sí" else "No",
                            if (originalTexture.paletteDetected) GcWarning else GcSuccess
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("Original", style = MaterialTheme.typography.labelLarge, color = GcCyan)
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF070A12))
                                .border(1.dp, GcOutlineSubtle, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = origBitmap,
                                contentDescription = "Vista previa textura original",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                if (replacementTexture != null && replBitmap != null) {
                    item {
                        TechPanelCard(borderColor = GcSuccess.copy(alpha = 0.55f)) {
                            SectionHeaderRow(
                                title = "Vista previa modificada",
                                badge = "COMPATIBLE"
                            )
                            Spacer(Modifier.height(8.dp))
                            KeyValueMonoRow("Formato origen", replacementTexture.sourceFormat, GcSuccess)
                            KeyValueMonoRow("Validación dimensiones", "${replacementTexture.width}×${replacementTexture.height} OK", GcSuccess)
                            Spacer(Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF070A12))
                                    .border(1.dp, GcSuccess.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = replBitmap,
                                    contentDescription = "Vista previa textura modificada",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }

                item {
                    TechPanelCard {
                        SectionHeaderRow(title = "Exportar textura codificada")
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("PNG", "BMP", "TPL", "BTI").forEach { fmt ->
                                FilterChip(
                                    selected = selectedExportFmt == fmt,
                                    onClick = { selectedExportFmt = fmt },
                                    label = { Text(fmt) }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { onExportFormat(selectedExportFmt) },
                            colors = ButtonDefaults.buttonColors(containerColor = GcSuccess),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("texture_export_button")
                        ) {
                            Icon(
                                Icons.Rounded.Download,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Exportar como $selectedExportFmt", color = MaterialTheme.colorScheme.onTertiary)
                        }
                    }
                }
            } else {
                item {
                    TechPanelCard {
                        Text(
                            "No hay ninguna textura cargada. Abre un archivo .tpl, .bti, .png, .jpg o .bmp real desde tu dispositivo o desde el File Explorer.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
