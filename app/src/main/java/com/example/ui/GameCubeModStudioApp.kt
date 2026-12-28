package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.core.IsoBinaryParser
import com.example.core.NativeIsoBridge
import com.example.data.local.GameEntity
import com.example.data.local.GameFileEntity
import com.example.data.local.ModificationEntity
import com.example.ui.components.BrandCubeIcon
import com.example.ui.components.GlowStatusPill
import com.example.ui.components.ScanProgressBanner
import com.example.ui.components.cyberGridBackground
import com.example.ui.navigation.StudioDestination
import com.example.ui.navigation.StudioSection
import com.example.ui.screens.AnalyzerScreen
import com.example.ui.screens.AudioEditorScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExplorerScreen
import com.example.ui.screens.GamesLibraryScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ImportIsoScreen
import com.example.ui.screens.IsoBuilderScreen
import com.example.ui.screens.ModelManagerScreen
import com.example.ui.screens.ModsScreen
import com.example.ui.screens.NintendontScreen
import com.example.ui.screens.ParametersScreen
import com.example.ui.screens.PatchesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TextureEditorScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.theme.GcCyan
import com.example.ui.theme.GcError
import com.example.ui.theme.GcIndigo
import com.example.ui.theme.GcIndigoContainer
import com.example.ui.theme.GcObsidian
import com.example.ui.theme.GcOutlineSubtle
import com.example.ui.theme.GcPanel
import com.example.ui.theme.GcSurfaceDark
import com.example.ui.theme.GcTextMuted
import com.example.ui.viewmodel.PendingExtractRequest
import com.example.ui.viewmodel.StudioViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameCubeModStudioApp(viewModel: StudioViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val navBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStack?.destination?.route
    val currentDestination = StudioDestination.fromRoute(currentRoute)

    val games by viewModel.games.collectAsStateWithLifecycle()
    val modifications by viewModel.modifications.collectAsStateWithLifecycle()
    val patches by viewModel.patches.collectAsStateWithLifecycle()
    val appliedMods by viewModel.appliedMods.collectAsStateWithLifecycle()
    val backups by viewModel.backups.collectAsStateWithLifecycle()
    val historyLogs by viewModel.historyLogs.collectAsStateWithLifecycle()
    val errorLogs by viewModel.errorLogs.collectAsStateWithLifecycle()
    val unresolvedErrors by viewModel.unresolvedErrorCount.collectAsStateWithLifecycle()
    val totalFilesCount by viewModel.totalFilesCount.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedGameId by viewModel.selectedGameId.collectAsStateWithLifecycle()
    val availableExtensions by viewModel.availableExtensions.collectAsStateWithLifecycle()
    val modConflictReport by viewModel.modConflictReport.collectAsStateWithLifecycle()
    val characterGroups by viewModel.characterGroups.collectAsStateWithLifecycle()
    val operation by viewModel.operation.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val lastReport by viewModel.lastReport.collectAsStateWithLifecycle()
    val activeDolInfo by viewModel.activeDolInfo.collectAsStateWithLifecycle()
    val hexOffset by viewModel.hexOffset.collectAsStateWithLifecycle()
    val hexLines by viewModel.hexLines.collectAsStateWithLifecycle()
    val hexError by viewModel.hexError.collectAsStateWithLifecycle()
    val currentFstPath by viewModel.currentFstPath.collectAsStateWithLifecycle()
    val fstSearchQuery by viewModel.fstSearchQuery.collectAsStateWithLifecycle()
    val fstExtensionFilter by viewModel.fstExtensionFilter.collectAsStateWithLifecycle()
    val fstSearchResults by viewModel.fstSearchResults.collectAsStateWithLifecycle()
    val currentFstChildren by viewModel.currentFstChildren.collectAsStateWithLifecycle()
    val previewEntry by viewModel.previewEntry.collectAsStateWithLifecycle()
    val previewHexLines by viewModel.previewHexLines.collectAsStateWithLifecycle()
    val loadedTextureName by viewModel.loadedTextureName.collectAsStateWithLifecycle()
    val originalTexture by viewModel.originalTexture.collectAsStateWithLifecycle()
    val replacementTexture by viewModel.replacementTexture.collectAsStateWithLifecycle()
    val textureError by viewModel.textureError.collectAsStateWithLifecycle()
    val originalModel by viewModel.originalModel.collectAsStateWithLifecycle()
    val replacementModel by viewModel.replacementModel.collectAsStateWithLifecycle()
    val loadedAudioName by viewModel.loadedAudioName.collectAsStateWithLifecycle()
    val originalAudio by viewModel.originalAudio.collectAsStateWithLifecycle()
    val modifiedAudio by viewModel.modifiedAudio.collectAsStateWithLifecycle()
    val isPlayingAudio by viewModel.isPlayingAudio.collectAsStateWithLifecycle()
    val lastPatchSummary by viewModel.lastPatchSummary.collectAsStateWithLifecycle()
    val toolHashResult by viewModel.toolHashResult.collectAsStateWithLifecycle()
    val toolDiffResult by viewModel.toolDiffResult.collectAsStateWithLifecycle()
    val pendingExtract by viewModel.pendingExtract.collectAsStateWithLifecycle()
    val pendingPatchApply by viewModel.pendingPatchApply.collectAsStateWithLifecycle()
    val parameterSourceLabel by viewModel.parameterSourceLabel.collectAsStateWithLifecycle()
    val parameters by viewModel.parameters.collectAsStateWithLifecycle()
    val parameterHistory by viewModel.parameterHistory.collectAsStateWithLifecycle()
    val stagedReplacements by viewModel.stagedReplacements.collectAsStateWithLifecycle()
    val stagedHeaderOps by viewModel.stagedHeaderOps.collectAsStateWithLifecycle()
    val lastBuildResult by viewModel.lastBuildResult.collectAsStateWithLifecycle()
    val lastNintendontExport by viewModel.lastNintendontExport.collectAsStateWithLifecycle()

    val selectedGame = remember(games, selectedGameId) {
        games.firstOrNull { it.id == selectedGameId } ?: games.firstOrNull()
    }

    // SAF state holders
    var pendingChecksumFlag by remember { mutableStateOf(true) }
    var diffLeftUri by remember { mutableStateOf<Uri?>(null) }
    var diffLeftName by remember { mutableStateOf<String?>(null) }
    var diffRightUri by remember { mutableStateOf<Uri?>(null) }
    var diffRightName by remember { mutableStateOf<String?>(null) }
    var pendingFstExportGame by remember { mutableStateOf<GameEntity?>(null) }
    var pendingManifestExport by remember { mutableStateOf<ModificationEntity?>(null) }
    var pendingTextureExportFmt by remember { mutableStateOf("PNG") }
    var pendingAudioExportFmt by remember { mutableStateOf("WAV") }
    var pendingReplaceTarget by remember { mutableStateOf<Pair<GameEntity, GameFileEntity>?>(null) }
    var pendingBuildGame by remember { mutableStateOf<GameEntity?>(null) }
    var pendingNintendontExport by remember { mutableStateOf<Pair<GameEntity, String>?>(null) }

    val navigateTo: (StudioDestination) -> Unit = { dest ->
        scope.launch { drawerState.close() }
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // SAF Launchers (zero broad storage permissions!)
    val openIsoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importIso(uri, computeChecksums = pendingChecksumFlag) {
                navigateTo(StudioDestination.ANALYZER)
            }
        }
    }

    val openPatchLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importPatchFile(uri)
    }

    val extractFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { destUri ->
        if (destUri != null) viewModel.executePendingExtract(destUri)
        else viewModel.clearPendingExtract()
    }

    val applyPatchOutputLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { destUri ->
        if (destUri != null) viewModel.executePendingPatchApply(destUri)
        else viewModel.clearPendingPatchApply()
    }

    val exportErrorLogLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { destUri ->
        if (destUri != null) viewModel.exportErrorLog(destUri)
    }

    val exportFstReportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { destUri ->
        val game = pendingFstExportGame
        pendingFstExportGame = null
        if (destUri != null && game != null) viewModel.exportFstReport(game, destUri)
    }

    val importManifestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importModManifest(uri)
    }

    val exportManifestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { destUri ->
        val mod = pendingManifestExport
        pendingManifestExport = null
        if (destUri != null && mod != null) viewModel.exportModManifest(mod, destUri)
    }

    val openTextureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.loadTextureUri(uri, asReplacement = false)
    }

    val replaceTextureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.loadTextureUri(uri, asReplacement = true)
    }

    val exportTextureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { destUri ->
        if (destUri != null) viewModel.exportActiveTexture(pendingTextureExportFmt, destUri)
    }

    val openModelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.loadModelUri(uri, asReplacement = false)
    }

    val compareModelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.loadModelUri(uri, asReplacement = true)
    }

    val exportModelObjLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { destUri ->
        if (destUri != null) viewModel.exportModelObj(destUri)
    }

    val openAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.loadAudioUri(uri)
    }

    val exportAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { destUri ->
        if (destUri != null) viewModel.exportActiveAudio(pendingAudioExportFmt, destUri)
    }

    val toolHashLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.runStandaloneChecksum(uri)
    }

    val toolDiffLeftLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            diffLeftUri = uri
            diffLeftName = IsoBinaryParser(context.contentResolver).queryFileMeta(uri).first
        }
    }

    val toolDiffRightLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            diffRightUri = uri
            diffRightName = IsoBinaryParser(context.contentResolver).queryFileMeta(uri).first
        }
    }

    val stageReplacementLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val target = pendingReplaceTarget
        pendingReplaceTarget = null
        if (uri != null && target != null) {
            viewModel.stageFileReplacement(target.first, target.second, uri)
            navigateTo(StudioDestination.ISO_BUILDER)
        }
    }

    val importConfigLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importConfigFile(uri)
    }

    val exportConfigLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { destUri ->
        if (destUri != null) viewModel.exportParametersJson(destUri)
    }

    val rebuildIsoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { destUri ->
        val game = pendingBuildGame
        pendingBuildGame = null
        if (destUri != null && game != null) viewModel.rebuildIso(game, destUri)
    }

    val nintendontTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        val req = pendingNintendontExport
        pendingNintendontExport = null
        if (treeUri != null && req != null) {
            viewModel.exportGameToNintendontUsb(req.first, treeUri, req.second)
        }
    }

    LaunchedEffect(pendingExtract) {
        pendingExtract?.let { req ->
            extractFileLauncher.launch(req.entryName)
        }
    }

    LaunchedEffect(pendingPatchApply) {
        pendingPatchApply?.let { req ->
            val suggested = "${req.game.gameId}_patched.iso"
            applyPatchOutputLauncher.launch(suggested)
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = GcSurfaceDark,
                drawerContentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 20.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.linearGradient(listOf(GcIndigoContainer, GcPanel))
                            )
                            .border(1.dp, GcIndigo.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .padding(14.dp)
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                BrandCubeIcon(sizeDp = 30)
                                Column(modifier = Modifier.padding(start = 10.dp)) {
                                    Text(
                                        text = "GC Mod Studio",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.brand_subtitle),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GcCyan
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            GlowStatusPill(
                                text = "${NativeIsoBridge.activeBackend.badge} • 100% LOCAL",
                                color = GcCyan,
                                pulse = true
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    StudioSection.entries.forEach { section ->
                        Text(
                            text = section.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = GcTextMuted,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                        StudioDestination.entries
                            .filter { it.section == section }
                            .forEach { dest ->
                                val selected = dest == currentDestination
                                NavigationDrawerItem(
                                    label = { Text(dest.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    selected = selected,
                                    onClick = { navigateTo(dest) },
                                    icon = {
                                        Icon(
                                            if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = null
                                        )
                                    },
                                    badge = if (dest == StudioDestination.HISTORY && unresolvedErrors > 0) {
                                        {
                                            Text(
                                                text = "$unresolvedErrors",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = GcError
                                            )
                                        }
                                    } else null,
                                    colors = NavigationDrawerItemDefaults.colors(
                                        selectedContainerColor = GcIndigoContainer,
                                        selectedIconColor = GcCyan,
                                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                        unselectedContainerColor = Color.Transparent
                                    ),
                                    modifier = Modifier
                                        .padding(vertical = 2.dp)
                                        .testTag("drawer_item_${dest.route}")
                                )
                            }
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = GcOutlineSubtle
                        )
                    }
                }
            }
        }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpandedWidth = maxWidth >= 840.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (isExpandedWidth) {
                    NavigationRail(
                        containerColor = GcSurfaceDark,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        Spacer(Modifier.height(12.dp))
                        StudioDestination.bottomBarItems.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest) },
                                icon = {
                                    Icon(
                                        if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.title
                                    )
                                },
                                label = { Text(dest.shortLabel, maxLines = 1) }
                            )
                        }
                    }
                }

                Scaffold(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .cyberGridBackground(),
                    containerColor = Color.Transparent,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = GcObsidian.copy(alpha = 0.88f),
                                titleContentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            navigationIcon = {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("open_drawer_button")
                                ) {
                                    Icon(
                                        Icons.Rounded.Menu,
                                        contentDescription = stringResource(R.string.cd_open_menu),
                                        tint = GcCyan
                                    )
                                }
                            },
                            title = {
                                Column {
                                    Text(
                                        text = currentDestination.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = currentDestination.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GcTextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = { navigateTo(StudioDestination.HISTORY) },
                                    modifier = Modifier.testTag("topbar_errors_button")
                                ) {
                                    BadgedBox(
                                        badge = {
                                            if (unresolvedErrors > 0) {
                                                Badge(containerColor = GcError) {
                                                    Text("$unresolvedErrors")
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            Icons.Rounded.ErrorOutline,
                                            contentDescription = "Ver historial y errores",
                                            tint = if (unresolvedErrors > 0) GcError else GcTextMuted
                                        )
                                    }
                                }
                            }
                        )
                    },
                    bottomBar = {
                        if (!isExpandedWidth) {
                            NavigationBar(
                                containerColor = GcSurfaceDark,
                                tonalElevation = 4.dp
                            ) {
                                StudioDestination.bottomBarItems.forEach { dest ->
                                    val selected = currentDestination == dest
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTo(dest) },
                                        icon = {
                                            Icon(
                                                if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.title
                                            )
                                        },
                                        label = {
                                            Text(
                                                dest.shortLabel,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = GcCyan,
                                            selectedTextColor = GcCyan,
                                            indicatorColor = GcIndigoContainer,
                                            unselectedIconColor = GcTextMuted,
                                            unselectedTextColor = GcTextMuted
                                        ),
                                        modifier = Modifier.testTag("bottom_nav_${dest.route}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        ScanProgressBanner(
                            state = operation,
                            onCancel = viewModel::cancelActiveOperation
                        )

                        Box(modifier = Modifier.weight(1f)) {
                            NavHost(
                                navController = navController,
                                startDestination = StudioDestination.DASHBOARD.route
                            ) {
                                composable(StudioDestination.DASHBOARD.route) {
                                    DashboardScreen(
                                        games = games,
                                        patchCount = patches.size,
                                        unresolvedErrors = unresolvedErrors,
                                        historyLogs = historyLogs,
                                        totalFstEntries = totalFilesCount,
                                        onNavigate = navigateTo,
                                        onSelectGameAndAnalyze = { game ->
                                            viewModel.selectGame(game)
                                            navigateTo(StudioDestination.ANALYZER)
                                        }
                                    )
                                }

                                composable(StudioDestination.MY_GAMES.route) {
                                    GamesLibraryScreen(
                                        games = games,
                                        onImportClick = { navigateTo(StudioDestination.IMPORT_ISO) },
                                        onAnalyzeGame = { game ->
                                            viewModel.selectGame(game)
                                            navigateTo(StudioDestination.ANALYZER)
                                        },
                                        onExploreGame = { game ->
                                            viewModel.selectGame(game)
                                            navigateTo(StudioDestination.EXPLORER)
                                        },
                                        onPatchGame = { game ->
                                            viewModel.selectGame(game)
                                            navigateTo(StudioDestination.PATCHES)
                                        },
                                        onDeleteGame = viewModel::deleteGame
                                    )
                                }

                                composable(StudioDestination.IMPORT_ISO.route) {
                                    ImportIsoScreen(
                                        settings = settings,
                                        lastReport = lastReport,
                                        isBusy = operation.isRunning,
                                        onLaunchFilePicker = { withChecksums ->
                                            pendingChecksumFlag = withChecksums
                                            openIsoLauncher.launch(arrayOf("*/*"))
                                        },
                                        onOpenAnalyzer = { navigateTo(StudioDestination.ANALYZER) },
                                        onOpenExplorer = { navigateTo(StudioDestination.EXPLORER) }
                                    )
                                }

                                composable(StudioDestination.ANALYZER.route) {
                                    AnalyzerScreen(
                                        games = games,
                                        selectedGame = selectedGame,
                                        dolInfo = activeDolInfo,
                                        hexOffset = hexOffset,
                                        hexLines = hexLines,
                                        hexError = hexError,
                                        uppercaseHex = settings.uppercaseHex,
                                        onSelectGame = viewModel::selectGame,
                                        onImportClick = { navigateTo(StudioDestination.IMPORT_ISO) },
                                        onRecalculateHashes = viewModel::recalculateHashes,
                                        onJumpHexOffset = viewModel::loadHexWindow,
                                        onExtractDol = { game ->
                                            viewModel.queueExtract(
                                                PendingExtractRequest(
                                                    game = game,
                                                    entryName = "${game.gameId}_main.dol",
                                                    offset = game.dolOffset,
                                                    size = game.dolSizeBytes
                                                )
                                            )
                                        },
                                        onOpenExplorer = { navigateTo(StudioDestination.EXPLORER) }
                                    )
                                }

                                composable(StudioDestination.EXPLORER.route) {
                                    val visibleEntries = fstSearchResults ?: currentFstChildren
                                    ExplorerScreen(
                                        games = games,
                                        selectedGame = selectedGame,
                                        currentPath = currentFstPath,
                                        searchQuery = fstSearchQuery,
                                        extensionFilter = fstExtensionFilter,
                                        availableExtensions = availableExtensions,
                                        entries = visibleEntries,
                                        previewEntry = previewEntry,
                                        previewHexLines = previewHexLines,
                                        uppercaseHex = settings.uppercaseHex,
                                        onSelectGame = viewModel::selectGame,
                                        onImportClick = { navigateTo(StudioDestination.IMPORT_ISO) },
                                        onOpenFolder = viewModel::navigateFstTo,
                                        onNavigateUp = viewModel::navigateFstUp,
                                        onSearchChange = viewModel::updateFstSearch,
                                        onInspectFile = viewModel::previewFstEntry,
                                        onDismissPreview = viewModel::dismissFstPreview,
                                        onExtractFile = { game, entry ->
                                            viewModel.queueExtract(
                                                PendingExtractRequest(
                                                    game = game,
                                                    entryName = entry.name,
                                                    offset = entry.fileOffset,
                                                    size = entry.fileSize
                                                )
                                            )
                                        },
                                        onOpenInTextureEditor = { game, entry ->
                                            viewModel.loadTextureFromIso(game, entry)
                                            navigateTo(StudioDestination.TEXTURE_EDITOR)
                                        },
                                        onStageReplacement = { game, entry ->
                                            pendingReplaceTarget = game to entry
                                            stageReplacementLauncher.launch(arrayOf("*/*"))
                                        },
                                        onExportFstReport = { game ->
                                            pendingFstExportGame = game
                                            exportFstReportLauncher.launch("${game.gameId}_fst_report.json")
                                        }
                                    )
                                }

                                composable(StudioDestination.MODS.route) {
                                    ModsScreen(
                                        engines = viewModel.modEngines,
                                        modifications = modifications,
                                        conflictReport = modConflictReport,
                                        characterGroups = characterGroups,
                                        selectedGame = selectedGame,
                                        onCreateTitlePatch = viewModel::createTitlePatch,
                                        onCreateModManifest = { manifest ->
                                            viewModel.createModPackage(manifest)
                                        },
                                        onImportManifest = {
                                            importManifestLauncher.launch(arrayOf("application/json", "*/*"))
                                        },
                                        onExportManifest = { mod ->
                                            pendingManifestExport = mod
                                            exportManifestLauncher.launch("${mod.packageId}.json")
                                        },
                                        onToggleMod = viewModel::toggleModEnabled,
                                        onDeleteMod = viewModel::deleteMod,
                                        onOpenPatches = { navigateTo(StudioDestination.PATCHES) },
                                        onImportPatch = { openPatchLauncher.launch(arrayOf("*/*")) }
                                    )
                                }

                                composable(StudioDestination.PATCHES.route) {
                                    PatchesScreen(
                                        games = games,
                                        selectedGame = selectedGame,
                                        patches = patches,
                                        lastPatchSummary = lastPatchSummary,
                                        onSelectGame = viewModel::selectGame,
                                        onImportPatchClick = { openPatchLauncher.launch(arrayOf("*/*")) },
                                        onCreateBytePatch = viewModel::createBytePatch,
                                        onApplyPatch = viewModel::queuePatchApply,
                                        onDeletePatch = viewModel::deletePatch
                                    )
                                }

                                composable(StudioDestination.TEXTURE_EDITOR.route) {
                                    TextureEditorScreen(
                                        textureName = loadedTextureName,
                                        originalTexture = originalTexture,
                                        replacementTexture = replacementTexture,
                                        textureError = textureError,
                                        onOpenTextureClick = { openTextureLauncher.launch(arrayOf("*/*")) },
                                        onImportReplacementClick = { replaceTextureLauncher.launch(arrayOf("*/*")) },
                                        onExportFormat = { fmt ->
                                            pendingTextureExportFmt = fmt
                                            val base = (loadedTextureName ?: "texture").substringBeforeLast('.')
                                            exportTextureLauncher.launch("${base}_mod.${fmt.lowercase()}")
                                        }
                                    )
                                }

                                composable(StudioDestination.MODEL_MANAGER.route) {
                                    ModelManagerScreen(
                                        originalModel = originalModel,
                                        replacementModel = replacementModel,
                                        characterGroups = characterGroups,
                                        onImportModelClick = { openModelLauncher.launch(arrayOf("*/*")) },
                                        onImportReplacementClick = { compareModelLauncher.launch(arrayOf("*/*")) },
                                        onExportObjClick = {
                                            val base = (replacementModel ?: originalModel)?.name?.substringBeforeLast('.') ?: "model"
                                            exportModelObjLauncher.launch("${base}_export.obj")
                                        }
                                    )
                                }

                                composable(StudioDestination.AUDIO_EDITOR.route) {
                                    AudioEditorScreen(
                                        audioName = loadedAudioName,
                                        originalAudio = originalAudio,
                                        modifiedAudio = modifiedAudio,
                                        isPlaying = isPlayingAudio,
                                        onOpenAudioClick = { openAudioLauncher.launch(arrayOf("*/*")) },
                                        onGainChange = viewModel::applyAudioGain,
                                        onTogglePlayback = viewModel::toggleAudioPlayback,
                                        onExportAudio = { fmt ->
                                            pendingAudioExportFmt = fmt
                                            val base = (loadedAudioName ?: "audio").substringBeforeLast('.')
                                            exportAudioLauncher.launch("${base}_mod.${fmt.lowercase()}")
                                        }
                                    )
                                }

                                composable(StudioDestination.PARAMETERS.route) {
                                    ParametersScreen(
                                        selectedGame = selectedGame,
                                        sourceLabel = parameterSourceLabel,
                                        parameters = parameters,
                                        changeHistory = parameterHistory,
                                        onLoadGameHeader = viewModel::loadGameHeaderParams,
                                        onImportConfigClick = {
                                            importConfigLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                        },
                                        onUpdateParameter = viewModel::updateParameter,
                                        onRestoreAll = viewModel::restoreAllParameters,
                                        onStageHeaderOpsToBuilder = {
                                            viewModel.stageHeaderParamsToBuilder()
                                            navigateTo(StudioDestination.ISO_BUILDER)
                                        },
                                        onExportConfigJson = {
                                            val safeName = parameterSourceLabel
                                                .substringBeforeLast('.')
                                                .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                                                .ifBlank { "params" }
                                            exportConfigLauncher.launch("${safeName}_modified.json")
                                        }
                                    )
                                }

                                composable(StudioDestination.ISO_BUILDER.route) {
                                    IsoBuilderScreen(
                                        selectedGame = selectedGame,
                                        stagedReplacements = stagedReplacements,
                                        stagedHeaderOps = stagedHeaderOps,
                                        lastBuildResult = lastBuildResult,
                                        isBusy = operation.isRunning,
                                        onRemoveReplacement = viewModel::removeStagedReplacement,
                                        onClearQueue = viewModel::clearBuilderQueue,
                                        onStartRebuildClick = { game ->
                                            pendingBuildGame = game
                                            rebuildIsoLauncher.launch("${game.gameId}_rebuilt.iso")
                                        },
                                        onOpenExplorer = { navigateTo(StudioDestination.EXPLORER) },
                                        onOpenParameters = { navigateTo(StudioDestination.PARAMETERS) }
                                    )
                                }

                                composable(StudioDestination.NINTENDONT.route) {
                                    NintendontScreen(
                                        selectedGame = selectedGame,
                                        lastExport = lastNintendontExport,
                                        isBusy = operation.isRunning,
                                        onExportToUsbFolder = { game, title ->
                                            pendingNintendontExport = game to title
                                            nintendontTreeLauncher.launch(null)
                                        }
                                    )
                                }

                                composable(StudioDestination.TOOLS.route) {
                                    ToolsScreen(
                                        hashResult = toolHashResult,
                                        diffResult = toolDiffResult,
                                        leftDiffName = diffLeftName,
                                        rightDiffName = diffRightName,
                                        uppercaseHex = settings.uppercaseHex,
                                        onPickFileForHash = { toolHashLauncher.launch(arrayOf("*/*")) },
                                        onPickLeftDiff = { toolDiffLeftLauncher.launch(arrayOf("*/*")) },
                                        onPickRightDiff = { toolDiffRightLauncher.launch(arrayOf("*/*")) },
                                        onRunDiff = {
                                            val l = diffLeftUri
                                            val r = diffRightUri
                                            if (l != null && r != null) viewModel.runBinaryDiff(l, r)
                                        },
                                        onSaveDiffAsPatch = { diff ->
                                            viewModel.saveDiffAsPatch(
                                                diff = diff,
                                                name = "Diff ${selectedGame?.gameId ?: "ISO"}",
                                                targetGameId = selectedGame?.gameId ?: "*"
                                            )
                                            navigateTo(StudioDestination.PATCHES)
                                        }
                                    )
                                }

                                composable(StudioDestination.HISTORY.route) {
                                    HistoryScreen(
                                        historyLogs = historyLogs,
                                        backups = backups,
                                        appliedMods = appliedMods,
                                        errorLogs = errorLogs,
                                        onMarkErrorResolved = viewModel::markErrorResolved,
                                        onClearResolvedErrors = viewModel::clearResolvedErrors,
                                        onClearHistory = viewModel::clearHistory,
                                        onMarkBackupRestored = viewModel::markBackupRestored,
                                        onExportErrors = {
                                            exportErrorLogLauncher.launch("gc_mod_studio_errors.txt")
                                        }
                                    )
                                }

                                composable(StudioDestination.SETTINGS.route) {
                                    SettingsScreen(
                                        settings = settings,
                                        gamesCount = games.size,
                                        fstCount = totalFilesCount,
                                        patchCount = patches.size,
                                        historyCount = historyLogs.size,
                                        onSetAutoHash = viewModel::setAutoHash,
                                        onSetStrictCheck = viewModel::setStrictCheck,
                                        onSetUppercaseHex = viewModel::setUppercaseHex,
                                        onSetBufferSizeKb = viewModel::setBufferSizeKb,
                                        onSetCacheFst = viewModel::setCacheFst,
                                        onClearFstCache = viewModel::clearFstCache,
                                        onClearAllErrors = viewModel::clearAllErrors
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
