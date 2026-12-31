package com.l0gic0l.anduino.ui.code

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.l0gic0l.anduino.core.Definition
import com.l0gic0l.anduino.ui.expressive.StackRow
import kotlinx.coroutines.launch

/** The functions of the sketch, file by file; a tap goes there. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FunctionsSheet(all: List<Definition>, onOpen: (Definition) -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (all.isEmpty()) item { Text("No functions in this sketch yet.", Modifier.padding(8.dp)) }
            all.groupBy { it.path }.forEach { (path, own) ->
                item(key = path) {
                    Text(
                        path.substringAfterLast('/'), Modifier.padding(start = 8.dp, top = 12.dp, bottom = 6.dp),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    )
                }
                itemsIndexed(own) { i, d ->
                    StackRow(
                        i, own.size, color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        title = { Text(if (d.isType) d.name else "${d.name}(${d.arguments})", maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        subtitle = { Text("Line ${d.line}") },
                        leading = { Icon(if (d.isType) Icons.Default.Category else Icons.Default.Functions, null, tint = MaterialTheme.colorScheme.primary) },
                    ) {
                        onOpen(d)
                        scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() }
                    }
                }
            }
        }
    }
}
