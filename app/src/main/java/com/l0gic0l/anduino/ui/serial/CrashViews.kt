package com.l0gic0l.anduino.ui.serial

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.l0gic0l.anduino.core.CrashReport
import com.l0gic0l.anduino.core.Frame
import com.l0gic0l.anduino.ui.expressive.StackRow
import com.l0gic0l.anduino.ui.theme.MonoFamily
import com.l0gic0l.anduino.ui.theme.corner

/** Says that the board crashed, and offers to look up where. */
@Composable
fun CrashBar(vm: SerialViewModel) {
    val crash by vm.crash.collectAsStateWithLifecycle()
    val decoding by vm.decoding.collectAsStateWithLifecycle()
    val shown = crash ?: return
    Surface(
        shape = corner(24.dp), color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp)) {
            Icon(Icons.Default.BugReport, null)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text("The board crashed", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                Text(shown.reason, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = vm::explainCrash, enabled = !decoding) { Text(if (decoding) "Looking…" else "Find the line") }
            IconButton(onClick = vm::dismissCrash) { Icon(Icons.Default.Close, "Dismiss") }
        }
    }
}

/** The calls that led to a crash. A tap on a line of the sketch goes there. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrashSheet(report: CrashReport, onOpen: (Frame) -> Unit, onCopy: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        CrashDetails(report, onOpen, onCopy, Modifier.navigationBarsPadding())
    }
}

@Composable
fun CrashDetails(report: CrashReport, onOpen: (Frame) -> Unit, onCopy: () -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        item(key = "head") {
            Column(Modifier.padding(horizontal = 8.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(report.crash.reason, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    IconButton(onClick = onCopy) { Icon(Icons.Default.ContentCopy, "Copy") }
                }
                report.crash.hint?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                if (!report.sameBuild) {
                    Text(
                        "The board does not run the last build, so these lines can be wrong. Upload the sketch and let it crash again.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        frames("Calls, the last one first", report.calls, report, onOpen)
        frames("On the stack; some may be left over from earlier", report.stack, report, onOpen)
        item(key = "end") { Spacer(Modifier.padding(8.dp)) }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.frames(title: String, frames: List<Frame>, report: CrashReport, onOpen: (Frame) -> Unit) {
    if (frames.isEmpty()) return
    item(key = title) {
        Text(
            title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 6.dp),
        )
    }
    itemsIndexed(frames) { i, frame ->
        val own = report.isOwn(frame)
        StackRow(
            i, frames.size,
            title = { Text(frame.function, fontFamily = MonoFamily, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            color = if (own) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
            subtitle = { Text(frame.fileName?.let { "$it, line ${frame.line}" } ?: "0x%08x".format(frame.address)) },
            onClick = if (own) ({ onOpen(frame) }) else null,
        )
    }
}
