package com.example.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.BinaryUtils
import com.example.core.audio.AudioEngine
import com.example.core.audio.DecodedAudio
import com.example.ui.components.GlowStatusPill
import com.example.ui.components.KeyValueMonoRow
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.TechPanelCard
import com.example.ui.theme.GcCyan
import com.example.ui.theme.GcError
import com.example.ui.theme.GcIndigo
import com.example.ui.theme.GcOutlineSubtle
import com.example.ui.theme.GcSuccess

/**
 * Fase 16: Real Audio Editor supporting DSP ADPCM, PCM, WAV, and AIFF with real AudioTrack playback
 * and waveform Canvas computed directly from decoded PCM samples.
 */
@Composable
fun AudioEditorScreen(
    audioName: String?,
    originalAudio: DecodedAudio?,
    modifiedAudio: DecodedAudio?,
    isPlaying: Boolean,
    onOpenAudioClick: () -> Unit,
    onGainChange: (Float) -> Unit,
    onTogglePlayback: () -> Unit,
    onExportAudio: (String) -> Unit
) {
    var gain by remember(originalAudio) { mutableFloatStateOf(1f) }
    var exportFmt by remember { mutableStateOf("WAV") }
    val activeAudio = modifiedAudio ?: originalAudio
    val waveform = remember(activeAudio) {
        activeAudio?.let { AudioEngine.buildWaveformBars(it.pcmSamples, 64) } ?: emptyList()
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
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = GcCyan)
                            Text("Editor de audio real", style = MaterialTheme.typography.titleMedium)
                        }
                        GlowStatusPill(text = "DSP / WAV / AIFF", color = GcCyan)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Decodifica DSP ADPCM nativo de GameCube (16 coeficientes), WAV PCM y AIFF. Permite reproducción real por AudioTrack, escala de volumen y exportación.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onOpenAudioClick,
                        colors = ButtonDefaults.buttonColors(containerColor = GcIndigo),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("audio_open_button")
                    ) {
                        Icon(Icons.Rounded.FileOpen, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Importar archivo DSP / WAV / AIFF")
                    }
                }
            }

            if (activeAudio != null) {
                item {
                    TechPanelCard(borderColor = GcIndigo.copy(alpha = 0.5f)) {
                        SectionHeaderRow(
                            title = audioName ?: "Pista cargada",
                            badge = activeAudio.sourceFormat
                        )
                        Spacer(Modifier.height(8.dp))
                        KeyValueMonoRow("Frecuencia muestreo", "${activeAudio.sampleRate} Hz", GcCyan)
                        KeyValueMonoRow("Canales / Bits", "${activeAudio.channels} ch • ${activeAudio.bitsPerSample}-bit")
                        KeyValueMonoRow("Duración", BinaryUtils.formatDuration(activeAudio.durationMs), GcSuccess)
                        KeyValueMonoRow("Muestras PCM", "${activeAudio.pcmSamples.size}")
                        KeyValueMonoRow("Loop DSP", if (activeAudio.loopEnabled) "Activado" else "No")

                        Spacer(Modifier.height(12.dp))
                        // Real Waveform Canvas
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF060910))
                                .border(1.dp, GcOutlineSubtle, RoundedCornerShape(12.dp))
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val midY = size.height / 2f
                                val stepX = size.width / maxOf(1, waveform.size)
                                waveform.forEachIndexed { idx, amp ->
                                    val x = idx * stepX + stepX / 2f
                                    val halfH = (amp * size.height * 0.44f).coerceAtLeast(3f)
                                    val color = if (idx % 2 == 0) GcCyan else GcIndigo
                                    drawLine(
                                        color = color,
                                        start = Offset(x, midY - halfH),
                                        end = Offset(x, midY + halfH),
                                        strokeWidth = (stepX * 0.55f).coerceAtLeast(2f),
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Ganancia de volumen: ${String.format("%.2fx", gain)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = GcCyan
                        )
                        Slider(
                            value = gain,
                            onValueChange = {
                                gain = it
                                onGainChange(it)
                            },
                            valueRange = 0f..2.0f
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = onTogglePlayback,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isPlaying) GcError else GcSuccess
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("audio_play_button")
                        ) {
                            Icon(
                                if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (isPlaying) "Detener reproducción" else "Reproducir pista PCM",
                                color = MaterialTheme.colorScheme.onTertiary
                            )
                        }
                    }
                }

                item {
                    TechPanelCard {
                        SectionHeaderRow(title = "Exportar audio procesado")
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("WAV", "AIFF").forEach { fmt ->
                                FilterChip(
                                    selected = exportFmt == fmt,
                                    onClick = { exportFmt = fmt },
                                    label = { Text(fmt) }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { onExportAudio(exportFmt) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, tint = GcCyan)
                            Spacer(Modifier.width(8.dp))
                            Text("Exportar como $exportFmt", color = GcCyan)
                        }
                    }
                }
            } else {
                item {
                    TechPanelCard {
                        Text(
                            "No hay audio cargado. Selecciona un archivo real .dsp, .wav o .aiff desde tu dispositivo para visualizar su onda, escuchar la pista y exportar una versión ajustada.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
