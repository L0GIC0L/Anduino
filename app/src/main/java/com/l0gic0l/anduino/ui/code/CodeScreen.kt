package com.l0gic0l.anduino.ui.code

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.DriveFolderUpload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.l0gic0l.anduino.core.BuildActions
import com.l0gic0l.anduino.core.Prefs
import com.l0gic0l.anduino.core.Problem
import com.l0gic0l.anduino.ui.common.JobBar
import com.l0gic0l.anduino.ui.common.SplitHandle
import com.l0gic0l.anduino.ui.expressive.Fitting
import com.l0gic0l.anduino.ui.expressive.TabPages
import com.l0gic0l.anduino.ui.serial.MonitorPanel
import com.l0gic0l.anduino.ui.serial.PlotterPanel
import com.l0gic0l.anduino.ui.serial.SerialToolbar
import com.l0gic0l.anduino.ui.serial.SerialViewModel
import com.l0gic0l.anduino.ui.theme.LocalDark
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.EditorSearcher
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CodeScreen(
    vm: IdeViewModel,
    serialVm: SerialViewModel,
    prefs: Prefs,
    onOpenSketchbook: () -> Unit,
    onOpenBoardsManager: () -> Unit,
    onFindLibrary: (String) -> Unit,
) {
    val sketchDir by vm.sketchDir.collectAsStateWithLifecycle()
    val files by vm.files.collectAsStateWithLifecycle()
    val currentIndex by vm.currentIndex.collectAsStateWithLifecycle()
    val dirty by vm.dirty.collectAsStateWithLifecycle()
    val boardName by vm.boardName.collectAsStateWithLifecycle()
    val fqbn by vm.fqbn.collectAsStateWithLifecycle()
    val port by vm.port.collectAsStateWithLifecycle()
    val ports by vm.ports.collectAsStateWithLifecycle()
    val job by vm.job.collectAsStateWithLifecycle()
    val boardDetails by vm.boardDetails.collectAsStateWithLifecycle()
    val problems by vm.problems.collectAsStateWithLifecycle()
    val jump by vm.jump.collectAsStateWithLifecycle()
    val repairNeeded by vm.repairNeeded.collectAsStateWithLifecycle()
    val fontSize by prefs.editorFontSize.flow.collectAsStateWithLifecycle()
    val tabSize by prefs.tabSize.flow.collectAsStateWithLifecycle()
    val wordWrap by prefs.wordWrap.flow.collectAsStateWithLifecycle()
    val otaPassword by prefs.otaPassword.flow.collectAsStateWithLifecycle()
    val dark = LocalDark.current

    var editor by remember { mutableStateOf<CodeEditor?>(null) }
    var dialog by remember { mutableStateOf<CodeDialog?>(null) }
    var showFind by rememberSaveable { mutableStateOf(false) }
    var panelTab by rememberSaveable { mutableIntStateOf(0) }
    var panelOpen by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val addFileFromDevice = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.addFileFromDevice(context, uri)
    }
    val openFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.importFolder(context, uri)
    }

    // Autosave like IDE 2: when the app goes to the background or this screen is left.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.saveAllAsync() }
    DisposableEffect(Unit) { onDispose { vm.saveAllAsync() } }

    // Open the output panel whenever a build starts, like the IDE does.
    LaunchedEffect(job?.title) {
        if (job != null) {
            panelOpen = true
            panelTab = 0
        }
    }

    val currentFile = files.getOrNull(currentIndex)
    // Once the editor shows the file in question, not before.
    LaunchedEffect(editor, currentFile, problems) {
        val e = editor ?: return@LaunchedEffect
        val file = currentFile ?: return@LaunchedEffect
        while (e.text !== vm.contentFor(file)) withFrameNanos {}
        showProblems(e, problems.filter { it.fileName == file.name })
    }
    LaunchedEffect(editor, currentFile, jump) {
        val e = editor ?: return@LaunchedEffect
        val target = jump ?: return@LaunchedEffect
        val file = currentFile?.takeIf { it.name == target.fileName } ?: return@LaunchedEffect
        while (e.text !== vm.contentFor(file)) withFrameNanos {}
        moveTo(e, target)
        vm.jumped()
    }
    val openProblem: (Problem) -> Unit = { if (!vm.goTo(it)) vm.message("${it.fileName} is not part of this sketch") }

    val title = (sketchDir?.name ?: "") + if (dirty.isNotEmpty()) " •" else ""

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 8.dp),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, // five buttons leave little room for the name
                )
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            actions = {
                FilledTonalIconButton(onClick = vm::verify, enabled = job == null, shapes = IconButtonDefaults.shapes()) { Icon(Icons.Default.Check, "Verify") }
                FilledIconButton(onClick = vm::upload, enabled = job == null, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, "Upload")
                }
                IconButton(onClick = { editor?.undo() }) { Icon(Icons.AutoMirrored.Filled.Undo, "Undo") }
                IconButton(onClick = { editor?.redo() }) { Icon(Icons.AutoMirrored.Filled.Redo, "Redo") }
                IconButton(onClick = { showFind = !showFind }) { Icon(Icons.Default.Search, "Find") }
                Box {
                    var menu by remember { mutableStateOf(false) }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Save") }, leadingIcon = { Icon(Icons.Default.Save, null) }, onClick = { menu = false; vm.saveAllAsync() })
                        DropdownMenuItem(text = { Text("New sketch") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.NoteAdd, null) }, onClick = { menu = false; dialog = CodeDialog.NewSketch })
                        DropdownMenuItem(text = { Text("Sketchbook & examples") }, leadingIcon = { Icon(Icons.Default.FolderOpen, null) }, onClick = { menu = false; onOpenSketchbook() })
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text("Open sketch folder…") }, leadingIcon = { Icon(Icons.Default.DriveFolderUpload, null) }, onClick = { menu = false; openFolder.launch(null) })
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text("New tab (file)") }, leadingIcon = { Icon(Icons.Default.Add, null) }, onClick = { menu = false; dialog = CodeDialog.NewFile })
                        DropdownMenuItem(
                            text = { Text("Add file from device…") },
                            leadingIcon = { Icon(Icons.Default.UploadFile, null) },
                            onClick = { menu = false; addFileFromDevice.launch(arrayOf("*/*")) },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete this tab") },
                            leadingIcon = { Icon(Icons.Default.Delete, null) },
                            enabled = currentIndex > 0,
                            onClick = { menu = false; vm.deleteCurrentFile() },
                        )
                        DropdownMenuItem(text = { Text("Rename sketch") }, leadingIcon = { Icon(Icons.Default.Edit, null) }, onClick = { menu = false; dialog = CodeDialog.Rename })
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text("Board options") }, leadingIcon = { Icon(Icons.Default.Tune, null) }, onClick = { menu = false; dialog = CodeDialog.Options })
                        DropdownMenuItem(
                            text = { Text("Export compiled binary") },
                            leadingIcon = { Icon(Icons.Default.IosShare, null) },
                            onClick = {
                                menu = false
                                scope.launch {
                                    val file = vm.exportBinary(context)
                                    if (file == null) {
                                        vm.message("Verify the sketch first")
                                    } else {
                                        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
                                        val send = Intent(Intent.ACTION_SEND)
                                            .setType("application/octet-stream")
                                            .putExtra(Intent.EXTRA_STREAM, uri)
                                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        context.startActivity(Intent.createChooser(send, file.name))
                                    }
                                }
                            },
                        )
                    }
                }
            },
        )
        JobBar(job, vm::cancelJob)
        // Board / options / port — the IDE 2 toolbar selectors.
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            AssistChip(
                onClick = { dialog = CodeDialog.Board },
                label = { Text(boardName ?: "Select board", maxLines = 1) },
                leadingIcon = { Icon(Icons.Default.DeveloperBoard, null, Modifier.size(18.dp)) },
                trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
            )
            if (fqbn != null) {
                AssistChip(
                    onClick = { vm.refreshBoardDetails(); dialog = CodeDialog.Options },
                    label = { Text("Options") },
                    leadingIcon = { Icon(Icons.Default.Tune, null, Modifier.size(18.dp)) },
                )
            }
            val isOta = port?.startsWith(BuildActions.OTA_PREFIX) == true
            val portLabel = when {
                isOta -> port!!.removePrefix(BuildActions.OTA_PREFIX)
                else -> ports.firstOrNull { it.deviceName == port }?.label
                    ?: ports.singleOrNull()?.label
                    ?: if (ports.isEmpty()) "No port" else "Select port"
            }
            AssistChip(
                onClick = { dialog = CodeDialog.Port },
                label = { Text(portLabel, maxLines = 1) },
                leadingIcon = { Icon(if (isOta) Icons.Default.Wifi else Icons.Default.Usb, null, Modifier.size(18.dp)) },
                trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
            )
        }
        ProblemBar(problems, openProblem, onFindLibrary, vm::clearProblems)
        // File tabs
        if (files.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PrimaryScrollableTabRow(
                    selectedTabIndex = currentIndex.coerceIn(0, files.size - 1),
                    edgePadding = 8.dp,
                    divider = {},
                    modifier = Modifier.weight(1f),
                ) {
                    files.forEachIndexed { i, f ->
                        Tab(
                            selected = i == currentIndex,
                            onClick = { vm.selectFile(i) },
                            text = { Text(f.name + if (f in dirty) " •" else "", maxLines = 1) },
                        )
                    }
                }
                IconButton(onClick = { dialog = CodeDialog.NewFile }) { Icon(Icons.Default.Add, "New tab") }
            }
        }
        HorizontalDivider()
        AnimatedVisibility(showFind, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) { FindBar(editor, onClose = { showFind = false }) }

        Workspace(
            panelOpen = panelOpen,
            onTogglePanel = { panelOpen = !panelOpen },
            panelTab = panelTab,
            onPanelTab = { panelTab = it; panelOpen = true },
            editorPane = { modifier ->
                Column(modifier) {
                    CodeEditorView(
                        content = currentFile?.let(vm::contentFor),
                        fontSize = fontSize,
                        tabSize = tabSize,
                        wordWrap = wordWrap,
                        dark = dark,
                        onEdited = { currentFile?.let(vm::markDirty) },
                        onEditorReady = { editor = it },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                    SymbolBar(editor)
                }
            },
            panelContent = { tab, modifier ->
                TabPages(tab, modifier.clipToBounds()) { page ->
                    when (page) {
                        0 -> ConsolePane(vm.console.collectAsStateWithLifecycle().value, Modifier.fillMaxSize(), openProblem)
                        1 -> Column(Modifier.fillMaxSize()) { SerialToolbar(serialVm); MonitorPanel(serialVm, Modifier.weight(1f)) }
                        else -> Column(Modifier.fillMaxSize()) { SerialToolbar(serialVm); PlotterPanel(serialVm, Modifier.weight(1f)) }
                    }
                }
            },
            onClearOutput = vm::clearConsole,
        )
    }

    if (repairNeeded) {
        AlertDialog(
            onDismissRequest = vm::dismissRepair,
            title = { Text("Repair installed toolchains?") },
            text = {
                Text(
                    "Some compiler files of your installed cores were unpacked incorrectly by an earlier " +
                        "version of Anduino, so compiling fails (\"…-g++ is not exist\"). Repair reinstalls the " +
                        "cores at the same version from the download cache; it takes a few minutes and " +
                        "downloads nothing.",
                )
            },
            confirmButton = { TextButton(onClick = vm::repairToolchains) { Text("Repair") } },
            dismissButton = { TextButton(onClick = vm::dismissRepair) { Text("Later") } },
        )
    }

    when (dialog) {
        CodeDialog.Board -> BoardPickerDialog(vm, onDismiss = { dialog = null }, onOpenBoardsManager = onOpenBoardsManager)
        CodeDialog.Options -> BoardOptionsDialog(
            details = boardDetails,
            onSelect = vm::setBoardOption,
            onReset = vm::resetBoardOptions,
            onDismiss = { dialog = null },
        )
        CodeDialog.Port -> PortPickerDialog(
            ports = ports,
            selected = port,
            otaPassword = otaPassword,
            onSelect = vm::selectPort,
            onOtaPassword = prefs.otaPassword::set,
            onRefresh = vm::refreshPorts,
            onDismiss = { dialog = null },
        )
        CodeDialog.NewFile -> TextInputDialog(
            title = "New tab",
            label = "File name (e.g. helpers.h)",
            confirm = "Create",
            onConfirm = vm::addFile,
            onDismiss = { dialog = null },
        )
        CodeDialog.NewSketch -> TextInputDialog(
            title = "New sketch",
            label = "Sketch name",
            confirm = "Create",
            onConfirm = { vm.newSketch(it) },
            onDismiss = { dialog = null },
        )
        CodeDialog.Rename -> TextInputDialog(
            title = "Rename sketch",
            label = "New name",
            initial = sketchDir?.name ?: "",
            confirm = "Rename",
            onConfirm = vm::renameSketch,
            onDismiss = { dialog = null },
        )
        null -> Unit
    }
}

private enum class CodeDialog { Board, Options, Port, NewFile, NewSketch, Rename }

private val PANEL_TABS = listOf("Output", "Monitor", "Plotter")

/**
 * Lays out the editor and the Output/Monitor/Plotter panel for the current window:
 * - Foldable in tabletop posture: editor above the hinge, panel below it.
 * - Foldable opened like a book with a separating hinge: one pane on each side.
 * - Wide windows (landscape, tablets, unfolded): side by side with a draggable divider.
 * - Phones in portrait: editor with a collapsible, resizable bottom panel.
 */
@Composable
private fun Workspace(
    panelOpen: Boolean,
    onTogglePanel: () -> Unit,
    panelTab: Int,
    onPanelTab: (Int) -> Unit,
    editorPane: @Composable (Modifier) -> Unit,
    panelContent: @Composable (Int, Modifier) -> Unit,
    onClearOutput: () -> Unit,
) {
    val posture = currentWindowAdaptiveInfoV2().windowPosture
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    var sideFraction by rememberSaveable { mutableFloatStateOf(0.6f) }
    var bottomFraction by rememberSaveable { mutableFloatStateOf(0.6f) }

    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }) {
        val totalW = maxWidth
        val totalH = maxHeight
        val hinge = posture.hingeList.firstOrNull { it.isSeparating || !it.isFlat }
        val header: @Composable (Boolean) -> Unit = { showToggle ->
            PanelHeader(panelTab, onPanelTab, panelOpen, showToggle, onTogglePanel, onClearOutput)
        }
        when {
            posture.isTabletop && hinge != null && !hinge.isVertical -> {
                val top = with(density) { (hinge.bounds.top - origin.y).toDp() }.coerceIn(120.dp, totalH - 120.dp)
                val gap = with(density) { hinge.bounds.height.toDp() }
                Column(Modifier.fillMaxSize()) {
                    editorPane(Modifier.fillMaxWidth().height(top))
                    Spacer(Modifier.height(gap))
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxSize()) {
                        Column { header(false); panelContent(panelTab, Modifier.weight(1f)) }
                    }
                }
            }
            hinge != null && hinge.isVertical && hinge.isSeparating -> {
                val left = with(density) { (hinge.bounds.left - origin.x).toDp() }.coerceIn(200.dp, totalW - 200.dp)
                val gap = with(density) { hinge.bounds.width.toDp() }
                Row(Modifier.fillMaxSize()) {
                    editorPane(Modifier.fillMaxHeight().width(left))
                    Spacer(Modifier.width(gap))
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxSize()) {
                        Column { header(false); panelContent(panelTab, Modifier.weight(1f)) }
                    }
                }
            }
            totalW >= 600.dp && (totalW > totalH || totalW >= 840.dp) -> {
                val editorW: Dp = totalW * sideFraction
                Row(Modifier.fillMaxSize()) {
                    editorPane(Modifier.fillMaxHeight().width(editorW))
                    SplitHandle(vertical = true, onDrag = { dx ->
                        val px = with(density) { totalW.toPx() }
                        sideFraction = (sideFraction + dx / px).coerceIn(0.3f, 0.8f)
                    })
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxSize()) {
                        Column { header(false); panelContent(panelTab, Modifier.weight(1f)) }
                    }
                }
            }
            else -> {
                // How far the panel is open. It ends without a bounce, as the editor would jump about with one.
                val openness by animateFloatAsState(if (panelOpen) 1f else 0f, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "panel")
                val content = (totalH * (1 - bottomFraction) - HANDLE - PANEL_TABS_HEIGHT).coerceAtLeast(0.dp)
                Column(Modifier.fillMaxSize()) {
                    editorPane(Modifier.fillMaxWidth().weight(1f))
                    if (openness > 0f) {
                        SplitHandle(vertical = false, modifier = Modifier.height(HANDLE * openness).clipToBounds(), onDrag = { dy ->
                            val px = with(density) { totalH.toPx() }
                            bottomFraction = (bottomFraction + dy / px).coerceIn(0.2f, 0.8f)
                        })
                    }
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                        Column {
                            header(true)
                            if (openness > 0f) {
                                // The page keeps its full height and is uncovered, so that its text does not wrap anew in every frame.
                                Box(Modifier.fillMaxWidth().height(content * openness).clipToBounds()) {
                                    panelContent(panelTab, Modifier.wrapContentHeight(Alignment.Top, unbounded = true).height(content))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val HANDLE = 16.dp
private val PANEL_TABS_HEIGHT = 48.dp

@Composable
private fun PanelHeader(
    tab: Int,
    onTab: (Int) -> Unit,
    open: Boolean,
    showToggle: Boolean,
    onToggle: () -> Unit,
    onClearOutput: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PrimaryTabRow(selectedTabIndex = tab, modifier = Modifier.weight(1f), containerColor = Color.Transparent, divider = {}) {
            PANEL_TABS.forEachIndexed { i, name ->
                Tab(selected = tab == i, onClick = { onTab(i) }, text = { Fitting(name, style = LocalTextStyle.current) })
            }
        }
        if (tab == 0) IconButton(onClick = onClearOutput) { Icon(Icons.Default.DeleteSweep, "Clear output") }
        if (showToggle) {
            IconButton(onClick = onToggle) {
                val turn by animateFloatAsState(if (open) 180f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "chevron")
                Icon(Icons.Default.ExpandLess, if (open) "Hide panel" else "Show panel", Modifier.rotate(turn))
            }
        }
    }
}

/** Symbols that are awkward to reach on a phone keyboard; shown while the keyboard is up. */
@Composable
private fun SymbolBar(editor: CodeEditor?) {
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    if (!imeVisible || editor == null) return
    val symbols = listOf("⇥", "{", "}", "(", ")", ";", "[", "]", "<", ">", "=", "\"", "'", "/", "\\", "&", "|", "!", "+", "-", "*", "#", ",", ".", ":", "_", "%")
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            symbols.forEach { s ->
                TextButton(
                    onClick = {
                        if (s == "⇥") editor.indentOrCommitTab() else editor.insertText(s, 1)
                    },
                    modifier = Modifier.width(44.dp),
                ) { Text(s, fontFamily = FontFamily.Monospace) }
            }
        }
    }
}

@Composable
private fun FindBar(editor: CodeEditor?, onClose: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var replacement by rememberSaveable { mutableStateOf("") }
    var showReplace by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(query, editor) {
        val searcher = editor?.searcher ?: return@LaunchedEffect
        if (query.isEmpty()) searcher.stopSearch()
        else searcher.search(query, EditorSearcher.SearchOptions(EditorSearcher.SearchOptions.TYPE_NORMAL, true))
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("Find") },
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { runCatching { editor?.searcher?.gotoPrevious() } }) { Icon(Icons.Default.ExpandLess, "Previous") }
                IconButton(onClick = { runCatching { editor?.searcher?.gotoNext() } }) { Icon(Icons.Default.ExpandMore, "Next") }
                TextButton(onClick = { showReplace = !showReplace }) { Text("Replace") }
                IconButton(onClick = { editor?.searcher?.stopSearch(); onClose() }) { Icon(Icons.Default.Close, "Close find") }
            }
            if (showReplace) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = replacement,
                        onValueChange = { replacement = it },
                        singleLine = true,
                        placeholder = { Text("Replace with") },
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { runCatching { editor?.searcher?.replaceCurrentMatch(replacement) } }) { Text("One") }
                    TextButton(onClick = { runCatching { editor?.searcher?.replaceAll(replacement) } }) { Text("All") }
                }
            }
        }
    }
}
