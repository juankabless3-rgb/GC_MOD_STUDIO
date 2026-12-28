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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.BinaryUtils
import com.example.data.local.GameEntity
import com.example.ui.components.EmptyStateArtPanel
import com.example.ui.components.GlowStatusPill
import com.example.ui.components.KeyValueMonoRow
import com.example.ui.components.TechPanelCard
import com.example.ui.theme.GcCyan
import com.example.ui.theme.GcError
import com.example.ui.theme.GcIndigo
import com.example.ui.theme.GcSuccess
import com.example.ui.theme.GcWarning

@Composable
fun GamesLibraryScreen(
    games: List<GameEntity>,
    onImportClick: () -> Unit,
    onAnalyzeGame: (GameEntity) -> Unit,
    onExploreGame: (GameEntity) -> Unit,
    onPatchGame: (GameEntity) -> Unit,
    onDeleteGame: (GameEntity) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("ALL") }
    var gamePendingDelete by remember { mutableStateOf<GameEntity?>(null) }

    val filtered = remember(games, search, filterMode) {
        games.filter { game ->
            val matchesFilter = when (filterMode) {
                "VALID" -> game.isValidGameCubeIso
                "HASHED" -> !game.sha256Hex.isNullOrBlank()
                "INVALID" -> !game.isValidGameCubeIso
                else -> true
            }
            val matchesQuery = search.isBlank() ||
                game.displayName.contains(search, ignoreCase = true) ||
                game.gameId.contains(search, ignoreCase = true) ||
                game.fileName.contains(search, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("games_search_input"),
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    label = { Text("Buscar por título, Game ID o archivo") },
                    singleLine = true
                )
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = filterMode == "ALL",
                        onClick = { filterMode = "ALL" },
                        label = { Text("Todos (${games.size})") }
                    )
                    FilterChip(
                        selected = filterMode == "VALID",
                        onClick = { filterMode = "VALID" },
                        label = { Text("Válidos") }
                    )
                    FilterChip(
                        selected = filterMode == "HASHED",
                        onClick = { filterMode = "HASHED" },
                        label = { Text("Con Hash") }
                    )
                }
            }

            if (games.isEmpty()) {
                item {
                    EmptyStateArtPanel(
                        drawableRes = R.drawable.img_iso_empty_disc,
                        contentDescription = stringResource(R.string.cd_empty_disc),
                        title = "Biblioteca local vacía",
                        message = "No hay imágenes ISO importadas. Utiliza Storage Access Framework para registrar archivos .iso o .gcm reales desde tu dispositivo.",
                        ctaLabel = "Importar primer ISO",
                        onCtaClick = onImportClick,
                        ctaTestTag = "games_empty_import_button"
                    )
                }
            } else if (filtered.isEmpty()) {
                item {
                    TechPanelCard {
                        Text(
                            text = "Ningún videojuego coincide con los filtros actuales.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(filtered, key = { it.id }) { game ->
                    TechPanelCard(
                        borderColor = if (game.isValidGameCubeIso) GcIndigo.copy(alpha = 0.5f) else GcWarning.copy(alpha = 0.6f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                GlowStatusPill(
                                    text = game.gameId,
                                    color = if (game.isValidGameCubeIso) GcCyan else GcWarning
                                )
                                GlowStatusPill(
                                    text = if (game.isValidGameCubeIso) "MAGIC OK" else "NO GC",
                                    color = if (game.isValidGameCubeIso) GcSuccess else GcWarning
                                )
                                if (!game.crc32Hex.isNullOrBlank()) {
                                    GlowStatusPill(text = "HASH OK", color = GcIndigo)
                                }
                            }
                            IconButton(
                                onClick = { gamePendingDelete = game },
                                modifier = Modifier.testTag("delete_game_${game.id}")
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Eliminar ${game.displayName}",
                                    tint = GcError
                                )
                            }
                        }

                        Text(
                            text = game.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = game.fileName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(Modifier.height(8.dp))
                        KeyValueMonoRow("Región / Editor", "${game.regionLabel} • ${game.publisherName}")
                        KeyValueMonoRow("Tamaño / FST", "${BinaryUtils.formatBytes(game.fileSizeBytes)} • ${game.totalFiles} archivos")
                        KeyValueMonoRow(
                            "CRC32",
                            game.crc32Hex ?: "Pendiente de cálculo",
                            valueColor = if (game.crc32Hex != null) GcSuccess else GcWarning
                        )

                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onAnalyzeGame(game) },
                                colors = ButtonDefaults.buttonColors(containerColor = GcIndigo),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("analyze_game_${game.id}")
                            ) {
                                Icon(Icons.Rounded.Memory, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Analizar", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onExploreGame(game) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = GcCyan)
                                Spacer(Modifier.width(4.dp))
                                Text("FST", color = GcCyan, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onPatchGame(game) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Healing, contentDescription = null, tint = GcSuccess)
                                Spacer(Modifier.width(4.dp))
                                Text("Parche", color = GcSuccess, maxLines = 1)
                            }
                        }
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = onImportClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Rounded.FileOpen, contentDescription = null, tint = GcCyan)
                    Spacer(Modifier.width(8.dp))
                    Text("Importar otro archivo ISO / GCM", color = GcCyan)
                }
            }
        }
    }

    gamePendingDelete?.let { game ->
        AlertDialog(
            onDismissRequest = { gamePendingDelete = null },
            title = { Text("Quitar del catálogo") },
            text = {
                Text("Se eliminará el registro local de '${game.displayName}' y su caché FST en Room. El archivo ISO original en tu almacenamiento NO será modificado ni borrado.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteGame(game)
                        gamePendingDelete = null
                    }
                ) {
                    Text("Eliminar", color = GcError)
                }
            },
            dismissButton = {
                TextButton(onClick = { gamePendingDelete = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}
