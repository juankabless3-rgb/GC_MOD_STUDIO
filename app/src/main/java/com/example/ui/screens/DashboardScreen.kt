package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.BinaryUtils
import com.example.core.NativeIsoBridge
import com.example.data.local.GameEntity
import com.example.data.local.ScanHistoryEntity
import com.example.ui.components.BrandCubeIcon
import com.example.ui.components.GlowStatusPill
import com.example.ui.components.PulseIndicatorDot
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.TechPanelCard
import com.example.ui.components.TelemetryMetricTile
import com.example.ui.components.severityColor
import com.example.ui.navigation.StudioDestination
import com.example.ui.theme.GcBlue
import com.example.ui.theme.GcCyan
import com.example.ui.theme.GcError
import com.example.ui.theme.GcIndigo
import com.example.ui.theme.GcObsidian
import com.example.ui.theme.GcOutline
import com.example.ui.theme.GcPanel
import com.example.ui.theme.GcPanelElevated
import com.example.ui.theme.GcSuccess
import com.example.ui.theme.GcTextMuted
import com.example.ui.theme.GcWarning
import com.example.ui.theme.JetBrainsMonoFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    games: List<GameEntity>,
    patchCount: Int,
    unresolvedErrors: Int,
    historyLogs: List<ScanHistoryEntity>,
    totalFstEntries: Int,
    onNavigate: (StudioDestination) -> Unit,
    onSelectGameAndAnalyze: (GameEntity) -> Unit
) {
    val totalBytes = games.sumOf { it.fileSizeBytes }
    val validIsos = games.count { it.isValidGameCubeIso }
    val backend = NativeIsoBridge.activeBackend
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_dashboard_hero)
    } else null

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Banner
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(20.dp))
                        .border(
                            1.dp,
                            Brush.linearGradient(listOf(GcIndigo.copy(alpha = 0.75f), GcBlue.copy(alpha = 0.65f), GcCyan.copy(alpha = 0.7f))),
                            RoundedCornerShape(20.dp)
                        )
                ) {
                    AsyncImage(
                        model = R.drawable.img_dashboard_hero,
                        contentDescription = stringResource(R.string.cd_hero_banner),
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        GcObsidian.copy(alpha = 0.94f),
                                        GcObsidian.copy(alpha = 0.72f),
                                        GcObsidian.copy(alpha = 0.18f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BrandCubeIcon(sizeDp = 28)
                            GlowStatusPill(
                                text = "MOTOR ${backend.badge}",
                                color = GcCyan,
                                pulse = true
                            )
                            GlowStatusPill(
                                text = "LOCAL",
                                color = GcSuccess
                            )
                        }

                        Column(modifier = Modifier.fillMaxWidth(0.78f)) {
                            Text(
                                text = "GameCube Mod Studio",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "ISO_ENGINE, Recognition, FST, Patch Universal, Texturas TPL/BTI, Modelos 3D y Audio DSP.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onNavigate(StudioDestination.IMPORT_ISO) },
                                    colors = ButtonDefaults.buttonColors(containerColor = GcBlue),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("dashboard_import_button")
                                ) {
                                    Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Importar ISO")
                                }
                                OutlinedButton(
                                    onClick = { onNavigate(StudioDestination.ANALYZER) },
                                    border = BorderStroke(1.dp, GcCyan.copy(alpha = 0.7f)),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("dashboard_analyze_button")
                                ) {
                                    Text("Analizador", color = GcCyan)
                                }
                            }
                        }
                    }
                }
            }

            // Live Telemetry Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeaderRow(title = "Telemetría del laboratorio", badge = "TIEMPO REAL")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TelemetryMetricTile(
                            label = "ISOs cargados",
                            value = games.size.toString(),
                            sublabel = "$validIsos válidos",
                            accent = GcIndigo,
                            icon = Icons.Rounded.SportsEsports,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryMetricTile(
                            label = "Volumen real",
                            value = BinaryUtils.formatBytes(totalBytes),
                            sublabel = "$totalFstEntries nodos FST",
                            accent = GcCyan,
                            icon = Icons.Rounded.Memory,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TelemetryMetricTile(
                            label = "Parches",
                            value = patchCount.toString(),
                            sublabel = "IPS/BPS/UPS/PPF",
                            accent = GcBlue,
                            icon = Icons.Rounded.Healing,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryMetricTile(
                            label = "Alertas / Errores",
                            value = unresolvedErrors.toString(),
                            sublabel = if (unresolvedErrors == 0) "Sistema limpio" else "Revisar registro",
                            accent = if (unresolvedErrors == 0) GcSuccess else GcError,
                            icon = Icons.Rounded.Warning,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Quick Module Matrix (all Fase 2–16 editors)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeaderRow(title = "Editores y módulos")
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuickModuleCard(
                            title = "File Explorer",
                            subtitle = "FST + firmas reales",
                            icon = Icons.Rounded.FolderOpen,
                            accent = GcCyan,
                            modifier = Modifier.weight(1f).testTag("quick_explorer"),
                            onClick = { onNavigate(StudioDestination.EXPLORER) }
                        )
                        QuickModuleCard(
                            title = "Texture Editor",
                            subtitle = "TPL / BTI / PNG / BMP",
                            icon = Icons.Rounded.Image,
                            accent = GcBlue,
                            modifier = Modifier.weight(1f).testTag("quick_textures"),
                            onClick = { onNavigate(StudioDestination.TEXTURE_EDITOR) }
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuickModuleCard(
                            title = "Model Manager",
                            subtitle = "3D OBJ / glTF / GLB",
                            icon = Icons.Rounded.ViewInAr,
                            accent = GcIndigo,
                            modifier = Modifier.weight(1f).testTag("quick_models"),
                            onClick = { onNavigate(StudioDestination.MODEL_MANAGER) }
                        )
                        QuickModuleCard(
                            title = "Audio Editor",
                            subtitle = "DSP ADPCM / WAV / AIFF",
                            icon = Icons.Rounded.GraphicEq,
                            accent = GcSuccess,
                            modifier = Modifier.weight(1f).testTag("quick_audio"),
                            onClick = { onNavigate(StudioDestination.AUDIO_EDITOR) }
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuickModuleCard(
                            title = "Mod Manager",
                            subtitle = "Manifiestos y conflictos",
                            icon = Icons.Rounded.Extension,
                            accent = GcWarning,
                            modifier = Modifier.weight(1f).testTag("quick_mods"),
                            onClick = { onNavigate(StudioDestination.MODS) }
                        )
                        QuickModuleCard(
                            title = "Tools",
                            subtitle = "Hash / Diff / NDK",
                            icon = Icons.Rounded.Build,
                            accent = GcCyan,
                            modifier = Modifier.weight(1f).testTag("quick_tools"),
                            onClick = { onNavigate(StudioDestination.TOOLS) }
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuickModuleCard(
                            title = "Parameters",
                            subtitle = "Header / JSON / INI",
                            icon = Icons.Rounded.Tune,
                            accent = GcCyan,
                            modifier = Modifier.weight(1f).testTag("quick_params"),
                            onClick = { onNavigate(StudioDestination.PARAMETERS) }
                        )
                        QuickModuleCard(
                            title = "ISO Builder Pro",
                            subtitle = "Reconstrucción verificada",
                            icon = Icons.Rounded.Build,
                            accent = GcBlue,
                            modifier = Modifier.weight(1f).testTag("quick_builder"),
                            onClick = { onNavigate(StudioDestination.ISO_BUILDER) }
                        )
                    }
                    QuickModuleCard(
                        title = "Nintendont USB Prep",
                        subtitle = "Validación y estructura games/<ID>/game.iso",
                        icon = Icons.Rounded.Usb,
                        accent = GcSuccess,
                        modifier = Modifier.fillMaxWidth().testTag("quick_nintendont"),
                        onClick = { onNavigate(StudioDestination.NINTENDONT) }
                    )
                }
            }

            // Privacy & NDK Status Strip
            item {
                TechPanelCard(
                    borderColor = GcSuccess.copy(alpha = 0.35f),
                    containerColor = GcPanelElevated.copy(alpha = 0.8f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(GcSuccess.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Security, contentDescription = null, tint = GcSuccess)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Arquitectura sin nube ni servicios remotos",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Sin Firebase • Sin suscripciones • ${NativeIsoBridge.engineVersion}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Recent Imported Games
            if (games.isNotEmpty()) {
                item {
                    SectionHeaderRow(
                        title = "Últimos ISO analizados",
                        actionLabel = "Ver todos",
                        onActionClick = { onNavigate(StudioDestination.MY_GAMES) }
                    )
                }
                items(games.take(3), key = { it.id }) { game ->
                    TechPanelCard(
                        borderColor = if (game.isValidGameCubeIso) GcIndigo.copy(alpha = 0.45f) else GcWarning.copy(alpha = 0.55f),
                        onClick = { onSelectGameAndAnalyze(game) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    GlowStatusPill(
                                        text = game.gameId,
                                        color = if (game.isValidGameCubeIso) GcCyan else GcWarning
                                    )
                                    Text(
                                        text = game.regionCode,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GcTextMuted
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = game.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${BinaryUtils.formatBytes(game.fileSizeBytes)} • ${game.totalFiles} archivos FST • Magic ${game.magicWordHex}",
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = GcCyan)
                        }
                    }
                }
            }

            // Recent Activity Feed
            item {
                SectionHeaderRow(
                    title = "Actividad reciente",
                    actionLabel = "Abrir historial",
                    onActionClick = { onNavigate(StudioDestination.HISTORY) }
                )
            }
            if (historyLogs.isEmpty()) {
                item {
                    TechPanelCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PulseIndicatorDot(color = GcIndigo, sizeDp = 8)
                            Text(
                                text = "Aún no hay operaciones registradas. Importa un archivo ISO real para comenzar el análisis.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(historyLogs.take(4), key = { it.id }) { log ->
                    val accent = severityColor(log.severity)
                    val timeText = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(log.timestamp))
                    TechPanelCard(borderColor = accent.copy(alpha = 0.25f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlowStatusPill(text = log.category, color = accent)
                            Text(
                                text = timeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = GcTextMuted
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(log.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = log.details,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickModuleCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(92.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = GcPanel,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = GcTextMuted,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
