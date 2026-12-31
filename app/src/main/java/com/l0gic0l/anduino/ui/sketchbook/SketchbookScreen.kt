package com.l0gic0l.anduino.ui.sketchbook

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFolderUpload
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.l0gic0l.anduino.sketch.SketchArchive
import com.l0gic0l.anduino.sketch.SketchInfo
import com.l0gic0l.anduino.ui.code.IdeViewModel
import com.l0gic0l.anduino.ui.code.TextInputDialog
import com.l0gic0l.anduino.ui.common.EmptyState
import com.l0gic0l.anduino.ui.common.FilterField
import com.l0gic0l.anduino.ui.common.Loading
import com.l0gic0l.anduino.ui.expressive.Badge
import com.l0gic0l.anduino.ui.expressive.ShapeBadge
import com.l0gic0l.anduino.ui.expressive.StackRow
import com.l0gic0l.anduino.ui.expressive.TabPages
import com.l0gic0l.anduino.ui.expressive.arriving
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SketchbookScreen(vm: IdeViewModel, onOpened: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var newDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val openDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.openFile(context, uri, onOpened)
    }
    val backUp = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.backUp(context, uri)
    }
    var menu by remember { mutableStateOf(false) }
    val openFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            vm.importFolder(context, uri)
            onOpened()
        }
    }
    LaunchedEffect(Unit) { vm.refreshSketches() }
    Scaffold(
        // The navigation suite and the top app bar already handle the system bars.
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("Sketchbook", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { openFolder.launch(null) }) { Icon(Icons.Default.DriveFolderUpload, "Open sketch folder") }
                    IconButton(onClick = { openDocument.launch(arrayOf("*/*")) }) { Icon(Icons.Default.FileOpen, "Open .ino or .zip file") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More options") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Back up all sketches") },
                                leadingIcon = { Icon(Icons.Default.Archive, null) },
                                onClick = { menu = false; backUp.launch("anduino-sketchbook-${LocalDate.now()}.zip") },
                            )
                            DropdownMenuItem(
                                text = { Text("Restore a backup") },
                                leadingIcon = { Icon(Icons.Default.Unarchive, null) },
                                onClick = { menu = false; openDocument.launch(arrayOf("application/zip", "application/octet-stream")) },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (tab == 0) {
                ExtendedFloatingActionButton(
                    onClick = { newDialog = true },
                    icon = { Icon(Icons.Default.Add, null) },
                    text = { Text("New sketch") },
                )
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("My sketches") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Examples") })
            }
            TabPages(tab) { if (it == 0) SketchList(vm, onOpened) else ExamplesList(vm, onOpened) }
        }
    }
    if (newDialog) {
        TextInputDialog(
            title = "New sketch",
            label = "Sketch name",
            confirm = "Create",
            onConfirm = { vm.newSketch(it); onOpened() },
            onDismiss = { newDialog = false },
        )
    }
}

@Composable
private fun SketchList(vm: IdeViewModel, onOpened: () -> Unit) {
    val sketches by vm.sketches.collectAsStateWithLifecycle()
    val current by vm.sketchDir.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf<SketchInfo?>(null) }
    var askSecrets by remember { mutableStateOf<Pair<SketchInfo, List<String>>?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun share(sketch: SketchInfo, withSecrets: Boolean) = scope.launch {
        val file = vm.zipped(context, sketch, withSecrets) ?: return@launch
        val send = Intent(Intent.ACTION_SEND).setType("application/zip")
            .putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(context, context.packageName + ".files", file))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, file.name))
    }
    if (sketches.isEmpty()) {
        EmptyState(Icons.Default.Folder, "No sketches yet", "Create one, or open an example.")
        return
    }
    // Room at the end, so the button does not hide the last sketch.
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        itemsIndexed(sketches, key = { _, it -> it.dir.path }) { i, s ->
            val open = s.dir == current
            val colors = MaterialTheme.colorScheme
            StackRow(
                i, sketches.size, modifier = Modifier.animateItem().arriving(i),
                leading = {
                    ShapeBadge(Icons.Default.Code, Badge.COOKIE, if (open) colors.primary else colors.primaryContainer, if (open) colors.onPrimary else colors.onPrimaryContainer, size = 42.dp, active = open)
                },
                title = { Text(s.name + if (open) "  (open)" else "") },
                subtitle = { Text(DateFormat.getDateTimeInstance().format(Date(s.lastModified))) },
                trailing = {
                    Row {
                        IconButton(onClick = {
                            val secrets = SketchArchive.secrets(s.dir).map { it.name }
                            if (secrets.isEmpty()) share(s, withSecrets = true) else askSecrets = s to secrets
                        }) { Icon(Icons.Default.Share, "Share ${s.name}") }
                        IconButton(onClick = { confirmDelete = s }) { Icon(Icons.Default.Delete, "Delete ${s.name}") }
                    }
                },
                onClick = { vm.openSketch(s.dir); onOpened() },
            )
        }
    }
    askSecrets?.let { (s, names) ->
        AlertDialog(
            onDismissRequest = { askSecrets = null },
            title = { Text("Leave out ${names.joinToString()}?") },
            text = { Text("It may hold passwords, such as the one of your Wi-Fi. Whoever gets the sketch can read what is in it.") },
            confirmButton = { TextButton(onClick = { askSecrets = null; share(s, withSecrets = false) }) { Text("Leave out") } },
            dismissButton = { TextButton(onClick = { askSecrets = null; share(s, withSecrets = true) }) { Text("Share everything") } },
        )
    }
    confirmDelete?.let { s ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete ${s.name}?") },
            text = { Text("The sketch folder and all its files will be removed.") },
            confirmButton = { TextButton(onClick = { vm.deleteSketch(s); confirmDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ExamplesList(vm: IdeViewModel, onOpened: () -> Unit) {
    val examples by vm.examples.collectAsStateWithLifecycle()
    val fqbn by vm.fqbn.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var expanded by remember { mutableStateOf(setOf<String>()) }
    LaunchedEffect(fqbn) { vm.loadExamples() }
    Column(Modifier.fillMaxSize()) {
        FilterField(query, "Filter examples", { query = it })
        val list = examples
        if (list == null) {
            Loading()
            return
        }
        if (list.isEmpty()) {
            EmptyState(
                Icons.Default.Folder,
                "No examples",
                "Examples come with installed libraries and with the core of the selected board.",
            )
            return
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
            list.forEach { group ->
                val lib = group.library?.name ?: "Other"
                val matching = group.examples.filter {
                    query.isBlank() || lib.contains(query, true) || it.substringAfterLast('/').contains(query, true)
                }
                if (matching.isEmpty()) return@forEach
                val open = lib in expanded || query.isNotBlank()
                // A library and its examples are one stack.
                val rows = if (open) matching.size + 1 else 1
                item(key = "lib:$lib") {
                    val turn by animateFloatAsState(if (open) 180f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "chevron")
                    StackRow(
                        0, rows, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.animateItem().padding(top = 8.dp),
                        title = { Text(lib, style = MaterialTheme.typography.titleSmall) },
                        subtitle = {
                            Text(
                                listOfNotNull(group.library?.containerPlatform?.takeIf { it.isNotBlank() }, if (matching.size == 1) "1 example" else "${matching.size} examples")
                                    .joinToString(" · "),
                            )
                        },
                        trailing = { Icon(Icons.Default.ExpandMore, null, Modifier.rotate(turn)) },
                        onClick = { expanded = if (lib in expanded) expanded - lib else expanded + lib },
                    )
                }
                if (open) {
                    itemsIndexed(matching, key = { _, it -> "ex:$it" }) { i, path ->
                        val base = group.library?.installDir?.let { "$it/examples/" }
                        val label = base?.let { path.removePrefix(it) } ?: path.substringAfterLast('/')
                        StackRow(
                            i + 1, rows, title = { Text(label) }, modifier = Modifier.animateItem().padding(top = 2.dp),
                            onClick = { vm.openExample(path); onOpened() },
                        )
                    }
                }
            }
        }
    }
}
