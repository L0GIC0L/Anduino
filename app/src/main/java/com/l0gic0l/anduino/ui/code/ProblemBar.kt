package com.l0gic0l.anduino.ui.code

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.l0gic0l.anduino.core.Problem
import com.l0gic0l.anduino.ui.theme.corner

/** The errors of the last build, one at a time. A tap goes to the line, the arrows to the next one. */
@Composable
fun ProblemBar(problems: List<Problem>, onOpen: (Problem) -> Unit, onFindLibrary: (String) -> Unit, onClose: () -> Unit) {
    val errors = problems.filter { it.isError }
    // The last errors, kept while the bar closes.
    var shown by remember { mutableStateOf(errors) }
    if (errors.isNotEmpty() && errors != shown) shown = errors
    AnimatedVisibility(
        errors.isNotEmpty(),
        enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(),
        exit = shrinkVertically(MaterialTheme.motionScheme.fastEffectsSpec()) + fadeOut(),
    ) {
        var index by remember(shown) { mutableIntStateOf(0) }
        val problem = shown.getOrNull(index) ?: return@AnimatedVisibility
        fun step(by: Int) {
            index = (index + by).mod(shown.size)
            onOpen(shown[index])
        }
        Surface(
            shape = corner(24.dp), color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable(onClickLabel = "Go to the line") { onOpen(problem) }) {
                Column(Modifier.weight(1f).padding(start = 16.dp, top = 8.dp, bottom = 8.dp)) {
                    Text(problem.message, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${problem.fileName}, line ${problem.line}" + if (shown.size > 1) " · ${index + 1} of ${shown.size}" else "",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                problem.missingHeader?.let { header ->
                    TextButton(onClick = { onFindLibrary(header.substringAfterLast('/').substringBeforeLast('.')) }) { Text("Find library") }
                }
                if (shown.size > 1) {
                    IconButton(onClick = { step(-1) }) { Icon(Icons.Default.ExpandLess, "Previous error") }
                    IconButton(onClick = { step(1) }) { Icon(Icons.Default.ExpandMore, "Next error") }
                }
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Dismiss errors") }
            }
        }
    }
}
