package com.l0gic0l.anduino.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.l0gic0l.anduino.data.UiPrefs
import com.l0gic0l.anduino.ui.expressive.Badge
import com.l0gic0l.anduino.ui.expressive.Fitting
import com.l0gic0l.anduino.ui.expressive.RollingText
import com.l0gic0l.anduino.ui.expressive.ShapeBadge
import com.l0gic0l.anduino.ui.theme.corner
import kotlinx.coroutines.delay

/*
 * The card on top of a Settings page: a small working model of what the page changes. TalkBack skips
 * those that only show how something looks.
 */

@Composable
private fun PreviewCard(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surfaceContainerHigh, content: @Composable () -> Unit) {
    Surface(shape = corner(28.dp), color = color, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = modifier.fillMaxWidth()) { content() }
}

/** The board beside a list of three sketches: colors, contrast and corners at a glance. */
@Composable
internal fun LookPreview() {
    val scheme = MaterialTheme.colorScheme
    PreviewCard(Modifier.clearAndSetSemantics {}, scheme.background) {
        Row(Modifier.height(168.dp).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(
                Modifier.weight(0.42f).fillMaxHeight().clip(corner(18.dp)).background(scheme.primaryContainer),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            ) {
                Text("ESP32", style = MaterialTheme.typography.headlineMedium, color = scheme.onPrimaryContainer)
                Fitting("115200 baud", Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.titleMedium, color = scheme.onPrimaryContainer)
                Box(Modifier.width(72.dp).height(12.dp).background(scheme.primary, corner(6.dp)))
            }
            Column(Modifier.weight(0.58f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val rows = listOf(
                    Triple("Blink", scheme.primary, scheme.onPrimary), Triple("SmartDial", scheme.secondary, scheme.onSecondary), Triple("Weather", scheme.tertiary, scheme.onTertiary),
                )
                for ((name, color, onColor) in rows) {
                    Row(
                        Modifier.weight(1f).fillMaxWidth().clip(corner(14.dp)).background(scheme.surfaceContainer).padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ShapeBadge(Icons.Rounded.Code, Badge.COOKIE, color, onColor, size = 32.dp)
                        Fitting(name, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

/** Plays a page that opens, a spring and a new number. It plays again after every change, and on a tap. */
@Composable
internal fun MotionPreview(prefs: UiPrefs) {
    var round by remember { mutableIntStateOf(0) }
    LaunchedEffect(prefs.motion, prefs.motionSpeed, prefs.reduceMotion) { round++ }
    PreviewCard {
        Box(Modifier.clickable(onClickLabel = "Play again") { round++ }) {
            Row(Modifier.height(168.dp).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ScreenModel(round)
                Column(Modifier.weight(1f).fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                    SpringModel(round)
                    NumberModel(round)
                }
            }
            IconButton(onClick = { round++ }, modifier = Modifier.align(Alignment.TopEnd)) { Icon(Icons.Rounded.Replay, contentDescription = "Play again") }
        }
    }
}

/** A small phone on which a page slides in over the list. */
@Composable
private fun ScreenModel(round: Int) {
    val scheme = MaterialTheme.colorScheme
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val open = remember { Animatable(1f) }
    LaunchedEffect(round) {
        open.snapTo(0f)
        delay(350)
        open.animateTo(1f, spec)
    }
    Box(Modifier.width(80.dp).fillMaxHeight().clearAndSetSemantics {}.clip(corner(16.dp)).background(scheme.surfaceContainerLowest)) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in 0..3) Box(Modifier.fillMaxWidth().height(24.dp).background(if (i == 1) scheme.primary else scheme.primaryContainer, corner(8.dp)))
        }
        Column(
            Modifier.fillMaxSize().graphicsLayer { translationX = (1f - open.value) * size.width }.background(scheme.primary, corner(16.dp)).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.width(36.dp).height(8.dp).background(scheme.onPrimary, corner(4.dp)))
            for (i in 0..2) Box(Modifier.fillMaxWidth().height(20.dp).background(scheme.onPrimary.copy(alpha = 0.25f), corner(6.dp)))
        }
    }
}

/** A badge that jumps from one end of a track to the other. */
@Composable
private fun SpringModel(round: Int) {
    val scheme = MaterialTheme.colorScheme
    val at by animateFloatAsState(if (round % 2 == 0) 0f else 1f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "spring")
    BoxWithConstraints(Modifier.padding(end = 40.dp).fillMaxWidth().height(48.dp).clearAndSetSemantics {}, contentAlignment = Alignment.CenterStart) {
        val run = maxWidth - 44.dp
        Box(Modifier.fillMaxWidth().height(6.dp).background(scheme.primaryContainer, corner(3.dp)))
        ShapeBadge(Icons.Rounded.Bolt, Badge.COOKIE, scheme.primary, scheme.onPrimary, Modifier.graphicsLayer { translationX = run.toPx() * at }, size = 44.dp)
    }
}

/** A percentage that changes. With Reduce motion on its digits do not roll. */
@Composable
private fun NumberModel(round: Int) {
    Box(Modifier.fillMaxWidth().height(72.dp).clearAndSetSemantics {}.clip(corner(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerLowest), contentAlignment = Alignment.CenterEnd) {
        RollingText(if (round % 2 == 0) "62%" else "98%", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold))
    }
}
