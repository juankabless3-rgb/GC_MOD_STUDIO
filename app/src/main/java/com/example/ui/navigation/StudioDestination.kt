package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Healing
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.ui.graphics.vector.ImageVector

enum class StudioSection(val label: String) {
    CORE("NÚCLEO"),
    ENGINEERING("ANÁLISIS Y ARCHIVOS"),
    MODDING("EDICIÓN Y MODS"),
    SYSTEM("SISTEMA")
}

enum class StudioDestination(
    val route: String,
    val title: String,
    val shortLabel: String,
    val subtitle: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val section: StudioSection,
    val showInBottomBar: Boolean = false
) {
    DASHBOARD(
        route = "dashboard",
        title = "Dashboard",
        shortLabel = "Inicio",
        subtitle = "Panel de control y telemetría local",
        selectedIcon = Icons.Rounded.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard,
        section = StudioSection.CORE,
        showInBottomBar = true
    ),
    MY_GAMES(
        route = "games",
        title = "Games",
        shortLabel = "Juegos",
        subtitle = "Biblioteca local de imágenes ISO/GCM",
        selectedIcon = Icons.Rounded.SportsEsports,
        unselectedIcon = Icons.Outlined.SportsEsports,
        section = StudioSection.CORE,
        showInBottomBar = true
    ),
    IMPORT_ISO(
        route = "import_iso",
        title = "Import ISO",
        shortLabel = "Importar",
        subtitle = "Selector SAF por streams (.iso / .gcm)",
        selectedIcon = Icons.Rounded.FileOpen,
        unselectedIcon = Icons.Outlined.FileOpen,
        section = StudioSection.CORE,
        showInBottomBar = true
    ),
    ANALYZER(
        route = "analyzer",
        title = "ISO Analyzer",
        shortLabel = "Analizar",
        subtitle = "ISO_ENGINE, DOL, Recognition y Hex",
        selectedIcon = Icons.Rounded.Memory,
        unselectedIcon = Icons.Outlined.Memory,
        section = StudioSection.ENGINEERING,
        showInBottomBar = true
    ),
    EXPLORER(
        route = "explorer",
        title = "File Explorer",
        shortLabel = "Archivos",
        subtitle = "FST Analyzer, detección y extracción",
        selectedIcon = Icons.Rounded.FolderOpen,
        unselectedIcon = Icons.Outlined.FolderOpen,
        section = StudioSection.ENGINEERING
    ),
    MODS(
        route = "mods",
        title = "Modifications",
        shortLabel = "Mods",
        subtitle = "Mod Manager, manifiestos y personajes",
        selectedIcon = Icons.Rounded.Extension,
        unselectedIcon = Icons.Outlined.Extension,
        section = StudioSection.MODDING
    ),
    PATCHES(
        route = "patches",
        title = "Patch Manager",
        shortLabel = "Parches",
        subtitle = "IPS, BPS, UPS, PPF, xdelta y backups",
        selectedIcon = Icons.Rounded.Healing,
        unselectedIcon = Icons.Outlined.Healing,
        section = StudioSection.MODDING,
        showInBottomBar = true
    ),
    TEXTURE_EDITOR(
        route = "texture_editor",
        title = "Texture Editor",
        shortLabel = "Texturas",
        subtitle = "TPL, BTI, PNG, JPEG y BMP reales",
        selectedIcon = Icons.Rounded.Image,
        unselectedIcon = Icons.Outlined.Image,
        section = StudioSection.MODDING
    ),
    MODEL_MANAGER(
        route = "model_manager",
        title = "Model Manager",
        shortLabel = "Modelos",
        subtitle = "Visor 3D OBJ, glTF, GLB y personajes",
        selectedIcon = Icons.Rounded.ViewInAr,
        unselectedIcon = Icons.Outlined.ViewInAr,
        section = StudioSection.MODDING
    ),
    AUDIO_EDITOR(
        route = "audio_editor",
        title = "Audio Editor",
        shortLabel = "Audio",
        subtitle = "DSP ADPCM, PCM, WAV, AIFF y player",
        selectedIcon = Icons.Rounded.GraphicEq,
        unselectedIcon = Icons.Outlined.GraphicEq,
        section = StudioSection.MODDING
    ),
    PARAMETERS(
        route = "parameters",
        title = "Parameters",
        shortLabel = "Params",
        subtitle = "Boot Header, JSON, INI/CFG y validación",
        selectedIcon = Icons.Rounded.Tune,
        unselectedIcon = Icons.Outlined.Tune,
        section = StudioSection.MODDING
    ),
    ISO_BUILDER(
        route = "iso_builder",
        title = "ISO Builder Pro",
        shortLabel = "Builder",
        subtitle = "Reconstrucción verificada de copia ISO",
        selectedIcon = Icons.Rounded.Build,
        unselectedIcon = Icons.Outlined.Build,
        section = StudioSection.MODDING
    ),
    NINTENDONT(
        route = "nintendont",
        title = "Nintendont USB",
        shortLabel = "USB",
        subtitle = "Validación y estructura games/<ID>/game.iso",
        selectedIcon = Icons.Rounded.Usb,
        unselectedIcon = Icons.Outlined.Usb,
        section = StudioSection.ENGINEERING
    ),
    TOOLS(
        route = "tools",
        title = "Tools",
        shortLabel = "Tools",
        subtitle = "Diagnóstico NDK, Hash y Diff binario",
        selectedIcon = Icons.Rounded.Build,
        unselectedIcon = Icons.Outlined.Build,
        section = StudioSection.SYSTEM
    ),
    HISTORY(
        route = "history",
        title = "History",
        shortLabel = "Historial",
        subtitle = "Escaneos, backups y registro de errores",
        selectedIcon = Icons.Rounded.History,
        unselectedIcon = Icons.Outlined.History,
        section = StudioSection.SYSTEM
    ),
    SETTINGS(
        route = "settings",
        title = "Settings",
        shortLabel = "Ajustes",
        subtitle = "Motor local, búferes y migraciones",
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        section = StudioSection.SYSTEM
    );

    companion object {
        val bottomBarItems: List<StudioDestination> = entries.filter { it.showInBottomBar }
        fun fromRoute(route: String?): StudioDestination =
            entries.firstOrNull { it.route == route } ?: DASHBOARD
    }
}
