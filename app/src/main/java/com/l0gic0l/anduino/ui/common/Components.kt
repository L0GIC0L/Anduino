package com.l0gic0l.anduino.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.l0gic0l.anduino.core.JobState
import com.l0gic0l.anduino.ui.expressive.Badge
import com.l0gic0l.anduino.ui.expressive.RollingText
import com.l0gic0l.anduino.ui.expressive.ShapeBadge
import com.l0gic0l.anduino.ui.expressive.arriving
import com.l0gic0l.anduino.ui.motion.decorativeMotion
import com.l0gic0l.anduino.ui.theme.corner
import kotlinx.coroutines.delay

/** Thin status strip shown while a background job (compile, install...) runs. */
@Composable
fun JobBar(state: JobState?, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    // The last job, kept while the strip closes.
    var last by remember { mutableStateOf(state) }
    if (state != null && state != last) last = state
    AnimatedVisibility(
        state != null, modifier,
        enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(),
        exit = shrinkVertically(MaterialTheme.motionScheme.fastEffectsSpec()) + fadeOut(),
    ) { last?.let { JobStrip(it, onCancel) } }
}

@Composable
private fun JobStrip(state: JobState, onCancel: () -> Unit) {
    Surface(
        shape = corner(24.dp), color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp, end = 4.dp)) {
            // A ticking clock shows the job is alive even when a step takes minutes.
            val elapsed by produceState(0L, state.startedAt) {
                while (true) {
                    value = (System.currentTimeMillis() - state.startedAt) / 1000
                    delay(1000)
                }
            }
            Column(Modifier.weight(1f).padding(start = 4.dp, top = 10.dp, bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(state.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(8.dp))
                    RollingText("%d:%02d".format(elapsed / 60, elapsed % 60), style = MaterialTheme.typography.labelLarge)
                }
                state.step?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                JobProgress(state.progress, Modifier.padding(top = 8.dp))
            }
            IconButton(onClick = onCancel) { Icon(Icons.Default.Close, contentDescription = "Cancel") }
        }
    }
}

/** How far a job is, as a wave that moves while it runs; [progress] is null while nobody knows. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun JobProgress(progress: Float?, modifier: Modifier = Modifier) {
    val moving = decorativeMotion()
    val track = LocalContentColor.current.copy(alpha = 0.2f)
    if (progress != null) {
        val shown by animateFloatAsState(progress, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "progress")
        LinearWavyProgressIndicator({ shown }, modifier.fillMaxWidth(), trackColor = track, amplitude = { if (moving && it in 0.05f..0.95f) 1f else 0f })
    } else {
        LinearWavyProgressIndicator(modifier.fillMaxWidth(), trackColor = track, amplitude = if (moving) 1f else 0f)
    }
}

/** A field that narrows down the list below it. */
@Composable
fun FilterField(query: String, hint: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, busy: Boolean = false) {
    TextField(
        value = query,
        onValueChange = onChange,
        leadingIcon = { Icon(Icons.Default.Search, null) },
        trailingIcon = {
            if (busy) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
            } else if (query.isNotEmpty()) {
                IconButton(onClick = { onChange("") }) { Icon(Icons.Default.Close, contentDescription = "Clear search") }
            }
        },
        placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        shape = corner(28.dp),
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier, action: @Composable (() -> Unit)? = null) {
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ShapeBadge(icon, Badge.COOKIE, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, Modifier.arriving(0), size = 88.dp)
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp).arriving(1))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp).widthIn(max = 420.dp).arriving(2),
        )
        if (action != null) Box(Modifier.padding(top = 16.dp)) { action() }
    }
}

/** Shown while a list loads. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Loading() = Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }

/**
 * A draggable divider between two panes. [onDrag] receives the pointer delta in px
 * along the split axis.
 */
@Composable
fun SplitHandle(vertical: Boolean, onDrag: (Float) -> Unit, modifier: Modifier = Modifier) {
    val state = rememberDraggableState(onDrag)
    val touch: Dp = 16.dp
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .then(if (vertical) Modifier.fillMaxHeight().width(touch) else Modifier.fillMaxWidth().height(touch))
            .draggable(state, if (vertical) Orientation.Horizontal else Orientation.Vertical)
            .semantics { contentDescription = "Resize panes" },
    ) {
        Box(
            Modifier
                .then(if (vertical) Modifier.width(4.dp).height(40.dp) else Modifier.height(4.dp).width(40.dp))
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.outline),
        )
    }
}
