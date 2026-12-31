package com.l0gic0l.anduino.ui.code

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.l0gic0l.anduino.core.SearchHit
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.EditorSearcher
import java.io.File
import kotlinx.coroutines.delay

/** Finds and replaces in [file], which the editor shows, and finds in all [fileCount] files of the sketch. */
@Composable
fun FindBar(editor: CodeEditor?, file: File?, fileCount: Int, vm: IdeViewModel, onClose: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var replacement by rememberSaveable { mutableStateOf("") }
    var showReplace by rememberSaveable { mutableStateOf(false) }
    var allFiles by rememberSaveable { mutableStateOf(false) }
    // Another file in the editor ends the search in the last one.
    LaunchedEffect(query, editor, file) {
        val e = editor ?: return@LaunchedEffect
        if (file != null) while (e.text !== vm.contentFor(file)) withFrameNanos {}
        if (query.isEmpty()) e.searcher.stopSearch()
        else e.searcher.search(query, EditorSearcher.SearchOptions(EditorSearcher.SearchOptions.TYPE_NORMAL, true))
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
                IconButton(onClick = { editor?.searcher?.stopSearch(); onClose() }) { Icon(Icons.Default.Close, "Close find") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(showReplace, { showReplace = !showReplace }, label = { Text("Replace") })
                if (fileCount > 1) FilterChip(allFiles, { allFiles = !allFiles }, label = { Text("All files") })
            }
            if (showReplace) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = replacement,
                        onValueChange = { replacement = it },
                        singleLine = true,
                        placeholder = { Text("Replace in this file with") },
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { runCatching { editor?.searcher?.replaceCurrentMatch(replacement) } }) { Text("One") }
                    TextButton(onClick = { runCatching { editor?.searcher?.replaceAll(replacement) } }) { Text("All") }
                }
            }
            if (allFiles && fileCount > 1 && query.isNotEmpty()) {
                var hits by remember { mutableStateOf<List<SearchHit>?>(null) }
                LaunchedEffect(query, file) {
                    // The text can change while the list is open.
                    while (true) {
                        hits = vm.search(query)
                        delay(1_000)
                    }
                }
                hits?.let { SearchHits(it, query.length) { hit -> vm.goTo(hit.path, hit.line, hit.column) } }
            }
        }
    }
}

@Composable
private fun SearchHits(hits: List<SearchHit>, length: Int, onOpen: (SearchHit) -> Unit) {
    val files = hits.distinctBy { it.path }.size
    Text(
        when {
            hits.isEmpty() -> "Not in this sketch"
            hits.size == 1 -> "Once in this sketch"
            files == 1 -> "${hits.size} times in one file"
            else -> "${hits.size} times in $files files"
        },
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
    LazyColumn(Modifier.heightIn(max = 240.dp)) {
        items(hits) { hit ->
            Column(
                Modifier.fillMaxWidth().clickable(onClickLabel = "Go to the line") { onOpen(hit) }.heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                val mark = SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text(
                    buildAnnotatedString {
                        // What was found stays in sight in a long line.
                        val from = if (hit.start > LEAD) hit.start - LEAD else 0
                        val to = (hit.start + length).coerceAtMost(hit.text.length)
                        if (from > 0) append("…")
                        append(hit.text.substring(from, hit.start))
                        withStyle(mark) { append(hit.text.substring(hit.start, to)) }
                        append(hit.text.substring(to))
                    },
                    style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text("${hit.fileName}, line ${hit.line}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private const val LEAD = 20
