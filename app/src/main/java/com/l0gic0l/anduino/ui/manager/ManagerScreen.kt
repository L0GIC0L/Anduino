package com.l0gic0l.anduino.ui.manager

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.l0gic0l.anduino.cli.PlatformSummary
import com.l0gic0l.anduino.ui.common.EmptyState
import com.l0gic0l.anduino.ui.common.FilterField
import com.l0gic0l.anduino.ui.common.JobBar
import com.l0gic0l.anduino.ui.common.Loading
import com.l0gic0l.anduino.ui.expressive.Badge
import com.l0gic0l.anduino.ui.expressive.ConnectedChoice
import com.l0gic0l.anduino.ui.expressive.ShapeBadge
import com.l0gic0l.anduino.ui.expressive.TabPages
import com.l0gic0l.anduino.ui.expressive.arriving
import com.l0gic0l.anduino.ui.theme.corner

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManagerScreen(vm: ManagerViewModel, initialTab: Int = 0, search: String = "", onSearched: () -> Unit = {}) {
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    LaunchedEffect(initialTab) { tab = initialTab }
    val job by vm.job.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.installZip(context, uri)
    }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(if (tab == 0) "Boards Manager" else "Library Manager", fontWeight = FontWeight.Bold) },
            actions = {
                if (tab == 1) {
                    IconButton(onClick = { zipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) }) {
                        Icon(Icons.Default.FolderZip, "Add .ZIP library")
                    }
                }
                IconButton(onClick = vm::updateIndexes, enabled = job == null) { Icon(Icons.Default.Refresh, "Update indexes") }
            },
        )
        JobBar(job, vm::cancelJob)
        PrimaryTabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Boards") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Libraries") })
        }
        TabPages(tab) { if (it == 0) BoardsTab(vm, busy = job != null) else LibrariesTab(vm, busy = job != null, search, onSearched) }
    }
}

@Composable
private fun BoardsTab(vm: ManagerViewModel, busy: Boolean) {
    val platforms by vm.platforms.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.loadPlatforms() }
    Column(Modifier.fillMaxSize()) {
        FilterField(query, "Filter cores (esp32, avr, rp2040…)", { query = it })
        val list = platforms
        when {
            list == null -> Loading()
            list.isEmpty() -> EmptyState(
                Icons.Default.DeveloperBoard,
                "No board packages",
                "Tap refresh to download the package indexes. Extra indexes (ESP32, RP2040, STM32…) are set in Settings.",
            )
            else -> {
                val filtered = list.filter { p ->
                    query.isBlank() || p.name.contains(query, true) || p.id.contains(query, true) ||
                        p.releases.values.lastOrNull()?.boards?.any { it.name.contains(query, true) } == true
                }
                CardGrid {
                    itemsIndexed(filtered, key = { _, it -> it.id }) { i, p -> Box(Modifier.animateItem().arriving(i)) { PlatformCard(p, busy, vm) } }
                }
            }
        }
    }
}

/** One column of cards on a phone, more where there is room. */
@Composable
private fun CardGrid(content: LazyStaggeredGridScope.() -> Unit) = LazyVerticalStaggeredGrid(
    StaggeredGridCells.Adaptive(320.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalItemSpacing = 8.dp, content = content,
)

/** The head of a board package's or library's card. The badge turns into a disc once it is [installed]. */
@Composable
private fun CardHead(icon: ImageVector, name: String, by: String, installed: Boolean) = Row(verticalAlignment = Alignment.CenterVertically) {
    val colors = MaterialTheme.colorScheme
    ShapeBadge(icon, Badge.COOKIE, if (installed) colors.primary else colors.primaryContainer, if (installed) colors.onPrimary else colors.onPrimaryContainer, size = 42.dp, active = installed)
    Column(Modifier.padding(start = 12.dp)) {
        Text(name, style = MaterialTheme.typography.titleMedium)
        if (by.isNotBlank()) Text(by, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PlatformCard(p: PlatformSummary, busy: Boolean, vm: ManagerViewModel) {
    var versionMenu by remember { mutableStateOf(false) }
    val installed = p.installed
    Surface(Modifier.fillMaxWidth(), shape = corner(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(16.dp)) {
            CardHead(Icons.Default.DeveloperBoard, p.name, "${p.id} · by ${p.maintainer}", installed != null)
            val boards = p.releases[p.latest ?: ""]?.boards.orEmpty()
            if (boards.isNotEmpty()) {
                Text(
                    "Boards: " + boards.joinToString(", ") { it.name },
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Text(
                    if (installed != null) "Installed $installed" else "Latest ${p.latest ?: "?"}",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                if (installed != null) {
                    OutlinedButton(onClick = { vm.uninstallCore(p) }, enabled = !busy) { Text("Remove") }
                    if (p.updatable) Button(onClick = { vm.installCore(p) }, enabled = !busy) { Text("Update") }
                } else {
                    Box {
                        TextButton(onClick = { versionMenu = true }, enabled = !busy) { Text("Version") }
                        DropdownMenu(expanded = versionMenu, onDismissRequest = { versionMenu = false }) {
                            p.releases.keys.reversed().take(15).forEach { v ->
                                DropdownMenuItem(text = { Text(v) }, onClick = { versionMenu = false; vm.installCore(p, v) })
                            }
                        }
                    }
                    Button(onClick = { vm.installCore(p) }, enabled = !busy) { Text("Install") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibrariesTab(vm: ManagerViewModel, busy: Boolean, search: String, onSearched: () -> Unit) {
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    val installed by vm.installedLibs.collectAsStateWithLifecycle()
    val results by vm.libResults.collectAsStateWithLifecycle()
    val searching by vm.libSearching.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadInstalledLibs() }
    // A library that the sketch is missing.
    LaunchedEffect(search) {
        if (search.isNotEmpty()) {
            mode = 1
            query = search
            vm.searchLibraries(search)
            onSearched()
        }
    }
    val installedVersions = installed.orEmpty().associate { (it.library?.name ?: "") to (it.library?.version ?: "") }

    Column(Modifier.fillMaxSize()) {
        ConnectedChoice(listOf("Installed", "Search all"), mode, Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) { mode = it }
        if (mode == 1) {
            FilterField(query, "Search the Arduino library index", { query = it; vm.searchLibraries(it) }, busy = searching)
            if (query.isBlank()) {
                EmptyState(Icons.AutoMirrored.Filled.LibraryBooks, "Every Arduino library", "Search by name, author or topic, e.g. \"neopixel\" or \"bme280\".")
            } else {
                CardGrid {
                    items(results, key = { it.name }) { lib ->
                        val inst = installedVersions[lib.name]
                        LibraryCard(
                            modifier = Modifier.animateItem(),
                            name = lib.name,
                            author = lib.latest?.author ?: "",
                            sentence = lib.latest?.sentence ?: "",
                            version = lib.latest?.version ?: "",
                            installedVersion = inst,
                            versions = lib.availableVersions,
                            busy = busy,
                            onInstall = { v -> vm.installLibrary(lib.name, v) },
                            onRemove = { vm.uninstallLibrary(lib.name) },
                        )
                    }
                }
            }
        } else {
            val list = installed
            when {
                list == null -> Loading()
                list.isEmpty() -> EmptyState(Icons.AutoMirrored.Filled.LibraryBooks, "No libraries installed", "Switch to \"Search all\" to find one.")
                else -> CardGrid {
                    itemsIndexed(list, key = { _, it -> (it.library?.name ?: "") + (it.library?.installDir ?: "") }) { i, item ->
                        val lib = item.library ?: return@itemsIndexed
                        val bundled = lib.location.contains("platform", true) || lib.location.contains("builtin", true)
                        LibraryCard(
                            modifier = Modifier.animateItem().arriving(i),
                            name = lib.name,
                            author = lib.author,
                            sentence = lib.sentence,
                            version = item.release?.version ?: lib.version,
                            installedVersion = lib.version,
                            versions = emptyList(),
                            busy = busy || bundled,
                            onInstall = { v -> vm.installLibrary(lib.name, v) },
                            onRemove = { vm.uninstallLibrary(lib.name) },
                            note = if (bundled) "Bundled with ${lib.containerPlatform.ifBlank { "the core" }}" else null,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryCard(
    name: String,
    author: String,
    sentence: String,
    version: String,
    installedVersion: String?,
    versions: List<String>,
    busy: Boolean,
    onInstall: (String?) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
) {
    var versionMenu by remember { mutableStateOf(false) }
    Surface(modifier.fillMaxWidth(), shape = corner(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(16.dp)) {
            CardHead(Icons.AutoMirrored.Filled.LibraryBooks, name, if (author.isBlank()) "" else "by $author", installedVersion != null)
            if (sentence.isNotBlank()) Text(sentence, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 12.dp))
            note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                Text(
                    if (installedVersion != null) "Installed $installedVersion" else version,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                if (installedVersion != null) {
                    OutlinedButton(onClick = onRemove, enabled = !busy) { Text("Remove") }
                    if (versions.isNotEmpty() && version.isNotBlank() && version != installedVersion) {
                        FilledTonalButton(onClick = { onInstall(version) }, enabled = !busy) { Text("Update") }
                    }
                } else {
                    if (versions.size > 1) {
                        Box {
                            TextButton(onClick = { versionMenu = true }, enabled = !busy) { Text("Version") }
                            DropdownMenu(expanded = versionMenu, onDismissRequest = { versionMenu = false }) {
                                versions.reversed().take(15).forEach { v ->
                                    DropdownMenuItem(text = { Text(v) }, onClick = { versionMenu = false; onInstall(v) })
                                }
                            }
                        }
                    }
                    Button(onClick = { onInstall(null) }, enabled = !busy) { Text("Install") }
                }
            }
        }
    }
}
