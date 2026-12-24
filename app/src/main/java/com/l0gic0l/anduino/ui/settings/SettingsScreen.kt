@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.l0gic0l.anduino.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.l0gic0l.anduino.ui.adaptive.HingeSplit
import com.l0gic0l.anduino.ui.adaptive.LocalScreenSettled
import com.l0gic0l.anduino.ui.adaptive.currentFold
import com.l0gic0l.anduino.ui.components.PageColumn
import com.l0gic0l.anduino.ui.components.PageScaffold
import com.l0gic0l.anduino.ui.components.SearchBar
import com.l0gic0l.anduino.ui.components.SearchPill
import com.l0gic0l.anduino.ui.components.bottomInsets
import com.l0gic0l.anduino.ui.components.pagePadding
import com.l0gic0l.anduino.ui.components.roomForLargeTitle
import com.l0gic0l.anduino.ui.expressive.Badge
import com.l0gic0l.anduino.ui.expressive.SectionTitle
import com.l0gic0l.anduino.ui.expressive.ShapeBadge
import com.l0gic0l.anduino.ui.expressive.Stack
import com.l0gic0l.anduino.ui.expressive.TabPages
import com.l0gic0l.anduino.ui.expressive.arriving
import com.l0gic0l.anduino.ui.expressive.pressedStackShape
import com.l0gic0l.anduino.ui.theme.tint

/** Settings: the list of its [pages], one of them, or a search through every setting. [open] is the id of the page on show, if any. */
@Composable
internal fun SettingsScreen(pages: List<SettingPage>, open: String?, onOpen: (String?) -> Unit) {
    // Null while the search is closed.
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(open != null) { onOpen(null) }
    BackHandler(open == null && query != null) { query = null }
    TabPages(pages.indexOfFirst { it.id == open } + 1) { at ->
        val page = pages.getOrNull(at - 1)
        CompositionLocalProvider(LocalScreenSettled provides !transition.isRunning) {
            if (page == null) PageList(pages, query, { query = it }, onOpen) else SettingsPageScreen(page) { onOpen(null) }
        }
    }
}

@Composable
internal fun ResetDialog(onReset: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    icon = { Icon(Icons.Rounded.RestartAlt, contentDescription = null) },
    title = { Text("Reset settings?") },
    text = { Text("Puts every setting back to its default. $STAYS") },
    confirmButton = { TextButton({ onReset(); onDismiss() }, shapes = ButtonDefaults.shapes()) { Text("Reset") } },
    dismissButton = { TextButton(onDismiss, shapes = ButtonDefaults.shapes()) { Text("Cancel") } },
)

@Composable
private fun PageList(pages: List<SettingPage>, query: String?, onQuery: (String?) -> Unit, onOpen: (String) -> Unit) {
    AnimatedContent(query != null, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "settings") { searching ->
        if (searching) {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = { SearchBar(query.orEmpty(), "Search settings", onChange = onQuery, onClose = { onQuery(null) }) },
            ) { padding -> FoundSettings(pages, query.orEmpty(), Modifier.pagePadding(padding)) }
        } else {
            PageScaffold("Settings", onBack = null) { m ->
                PageColumn(m) {
                    SearchPill("Search settings", { onQuery("") }, Modifier.fillMaxWidth())
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        pages.forEachIndexed { i, page -> PageRow(page, i, pages.size, Modifier.arriving(i)) { onOpen(page.id) } }
                    }
                }
            }
        }
    }
}

/**
 * One page of Settings. On a phone its preview stays put while the settings scroll below it, on a wide screen it
 * stands beside them, and on a foldable half open the hinge runs between the two.
 */
@Composable
private fun SettingsPageScreen(page: SettingPage, onBack: () -> Unit) {
    val tall = roomForLargeTitle()
    val fold = currentFold()
    PageScaffold(page.title, onBack) { m ->
        BoxWithConstraints(m.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val preview = page.preview
            when {
                preview != null && fold.halfOpen -> HingeSplit(
                    fold.book, fold.hinge,
                    first = { n -> Box(n.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 12.dp), contentAlignment = Alignment.TopCenter) { Box(Modifier.widthIn(max = 720.dp)) { preview() } } },
                    second = { n -> PageRows(page, n) },
                )
                preview != null && maxWidth >= 700.dp -> Row(Modifier.widthIn(max = 1100.dp)) {
                    Box(Modifier.weight(0.42f).verticalScroll(rememberScrollState()).windowInsetsPadding(bottomInsets).padding(start = 16.dp, bottom = 16.dp)) { preview() }
                    PageRows(page, Modifier.weight(0.58f))
                }
                preview != null && tall -> Column {
                    Box(Modifier.widthIn(max = 720.dp).padding(horizontal = 16.dp).padding(bottom = 4.dp).align(Alignment.CenterHorizontally)) { preview() }
                    PageRows(page, Modifier.weight(1f))
                }
                else -> PageRows(page, Modifier, preview)
            }
        }
    }
}

@Composable
private fun PageRows(page: SettingPage, modifier: Modifier, first: (@Composable () -> Unit)? = null) {
    CompositionLocalProvider(LocalPageTint provides tint(page.turn)) {
        PageColumn(modifier) {
            first?.invoke()
            page.groups.forEachIndexed { i, group ->
                Column(Modifier.arriving(i)) {
                    if (group.title != null) SectionTitle(group.title, Modifier.padding(bottom = 8.dp))
                    SettingStack(group.rows)
                }
            }
        }
    }
}

@Composable
private fun SettingStack(rows: List<SettingRow>) = Stack(rows) { row, shape ->
    Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) { row.content() }
}

/** A page in the list: its badge changes shape while it is pressed. */
@Composable
private fun PageRow(page: SettingPage, index: Int, count: Int, modifier: Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val colors = tint(page.turn)
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = pressedStackShape(index, count, pressed),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.heightIn(min = 84.dp).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            ShapeBadge(page.icon, pageBadges[index % pageBadges.size], colors.strong, colors.onStrong, size = 54.dp, active = pressed)
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Text(page.title, style = MaterialTheme.typography.titleLarge)
                Text(page.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val pageBadges = listOf(Badge.COOKIE, Badge.PUFFY)

/** Every setting whose name or description has all the words of [query], ready to change on the spot. */
@Composable
private fun FoundSettings(pages: List<SettingPage>, query: String, modifier: Modifier) {
    val found = findSettings(pages, query)
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (query.isNotBlank() && found.isEmpty()) {
            Text("Nothing matches “${query.trim()}”", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 56.dp, start = 24.dp, end = 24.dp))
        }
        LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize().windowInsetsPadding(bottomInsets), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(found, key = { it.first.id }) { (page, rows) ->
                CompositionLocalProvider(LocalPageTint provides tint(page.turn)) {
                    Column(Modifier.animateItem()) {
                        SectionTitle(page.title, Modifier.padding(bottom = 8.dp))
                        SettingStack(rows)
                    }
                }
            }
        }
    }
}

internal fun findSettings(pages: List<SettingPage>, query: String): List<Pair<SettingPage, List<SettingRow>>> {
    val words = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    return pages.map { page ->
        page to page.groups.flatMap { it.rows }.filter { row ->
            // American and British spellings of color both find it.
            val text = "${row.title} ${row.words} ${page.title}".lowercase().let { "$it ${it.replace("color", "colour")}" }
            words.all { it in text }
        }
    }.filter { it.second.isNotEmpty() }
}
