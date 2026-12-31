package com.l0gic0l.anduino.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.l0gic0l.anduino.AppContainer
import com.l0gic0l.anduino.ui.adaptive.Fold
import com.l0gic0l.anduino.ui.adaptive.LocalFold
import com.l0gic0l.anduino.ui.adaptive.rememberFold
import com.l0gic0l.anduino.ui.code.CodeScreen
import com.l0gic0l.anduino.ui.code.IdeViewModel
import com.l0gic0l.anduino.ui.manager.ManagerScreen
import com.l0gic0l.anduino.ui.manager.ManagerViewModel
import com.l0gic0l.anduino.ui.motion.NavigationIcon
import com.l0gic0l.anduino.ui.motion.ScreenChange
import com.l0gic0l.anduino.ui.serial.CrashSheet
import com.l0gic0l.anduino.ui.serial.SerialScreen
import com.l0gic0l.anduino.ui.serial.SerialViewModel
import com.l0gic0l.anduino.ui.settings.AnduinoSettings
import com.l0gic0l.anduino.ui.setup.SetupScreen
import com.l0gic0l.anduino.ui.sketchbook.SketchbookScreen
import com.l0gic0l.anduino.ui.theme.AnduinoTheme
import kotlinx.coroutines.flow.merge

enum class Destination(val label: String, val icon: ImageVector) {
    CODE("Code", Icons.Default.Code),
    SKETCHBOOK("Sketches", Icons.Default.FolderOpen),
    SERIAL("Serial", Icons.Default.Terminal),
    MANAGER("Manager", Icons.Default.DeveloperBoard),
    SETTINGS("Settings", Icons.Default.Settings),
}

/** The whole app in the look chosen in Settings. */
@Composable
fun AnduinoContent(c: AppContainer, fold: Fold = rememberFold()) {
    val prefs by c.prefs.look.collectAsStateWithLifecycle()
    AnduinoTheme(prefs) { CompositionLocalProvider(LocalFold provides fold) { AppRoot(c) } }
}

@Composable
private fun AppRoot(c: AppContainer) {
    val ready by c.envReady.collectAsStateWithLifecycle()
    ScreenChange(ready) { if (it) MainScaffold(c) else SetupScreen(c) }
}

@Composable
private fun MainScaffold(c: AppContainer) {
    var dest by rememberSaveable { mutableStateOf(Destination.CODE) }
    /** The page of Settings that is open, if any. */
    var settingsPage by rememberSaveable { mutableStateOf<String?>(null) }
    var managerTab by rememberSaveable { mutableIntStateOf(0) }
    var librarySearch by rememberSaveable { mutableStateOf("") }
    val ide: IdeViewModel = viewModel { IdeViewModel(c) }
    val serial: SerialViewModel = viewModel { SerialViewModel(c) }
    val manager: ManagerViewModel = viewModel { ManagerViewModel(c) }
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        merge(ide.messages, serial.messages, manager.messages).collect { snackbar.showSnackbar(it) }
    }

    // While typing (code, serial input, search), give the screen everything above the keyboard.
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val adaptiveType = NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(currentWindowAdaptiveInfoV2())
    val layoutType = if (imeVisible) NavigationSuiteType.None else adaptiveType
    val contentInsets = when (layoutType) {
        NavigationSuiteType.NavigationBar -> Modifier
        NavigationSuiteType.None -> Modifier.imePadding().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
        else -> Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End + WindowInsetsSides.Bottom))
    }

    NavigationSuiteScaffold(
        layoutType = layoutType,
        navigationSuiteItems = {
            Destination.entries.forEach { d ->
                item(
                    selected = dest == d,
                    onClick = {
                        // Settings, touched again, goes back to its list of pages.
                        if (dest == d) settingsPage = null
                        dest = d
                    },
                    icon = { NavigationIcon(d.icon, dest == d, turn = if (d == Destination.SETTINGS) 90f else 0f) },
                    label = { Text(d.label) },
                )
            }
        },
    ) {
        Box(Modifier.fillMaxSize().then(contentInsets)) {
            ScreenChange(dest) { shown ->
                when (shown) {
                    Destination.CODE -> CodeScreen(
                        vm = ide,
                        serialVm = serial,
                        prefs = c.prefs,
                        onOpenSketchbook = { dest = Destination.SKETCHBOOK },
                        onOpenBoardsManager = { managerTab = 0; dest = Destination.MANAGER },
                        onFindLibrary = { librarySearch = it; managerTab = 1; dest = Destination.MANAGER },
                    )
                    Destination.SKETCHBOOK -> SketchbookScreen(ide, onOpened = { dest = Destination.CODE })
                    Destination.SERIAL -> SerialScreen(serial)
                    Destination.MANAGER -> ManagerScreen(manager, managerTab, librarySearch, onSearched = { librarySearch = "" })
                    Destination.SETTINGS -> AnduinoSettings(c, settingsPage, onOpen = { settingsPage = it })
                }
            }
            val crash by serial.crashReport.collectAsStateWithLifecycle()
            crash?.let { report ->
                CrashSheet(
                    report,
                    onOpen = {
                        serial.closeCrashReport()
                        if (ide.goTo(report.problem(it))) dest = Destination.CODE
                    },
                    onCopy = { serial.copyCrash(context, report) },
                    onDismiss = serial::closeCrashReport,
                )
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
    }
}
