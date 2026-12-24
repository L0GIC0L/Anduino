package com.l0gic0l.anduino.ui.expressive

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.l0gic0l.anduino.ui.motion.decorativeMotion
import com.l0gic0l.anduino.ui.theme.LocalCorners
import kotlinx.coroutines.delay

/** The shape of row [index] of [count] in a stack: large corners outside the stack, small ones inside it. */
@Composable
fun stackShape(index: Int, count: Int): Shape {
    val big = 24.dp * LocalCorners.current
    val small = 6.dp * LocalCorners.current
    val top = if (index == 0) big else small
    val bottom = if (index == count - 1) big else small
    return RoundedCornerShape(top, top, bottom, bottom)
}

/** Rows in a stack of rounded cards with a small gap between them, as in Android's Settings. */
@Composable
fun <T> Stack(items: List<T>, content: @Composable (T, Shape) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        items.forEachIndexed { i, item -> content(item, stackShape(i, items.size)) }
    }
}

/** The heading over a stack. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 16.dp, top = 4.dp),
    )
}

/**
 * Rises into place with a spring when its screen opens, each [index] a moment after the one before.
 * It plays once: not again after turning the phone or coming back to the screen.
 */
@Composable
fun Modifier.arriving(index: Int): Modifier {
    var played by rememberSaveable { mutableStateOf(false) }
    val animate = remember { !played }
    if (!animate || !decorativeMotion()) return this
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        // Past the first screenful everything arrives together, so a scroll never meets blank rows.
        delay(35L * index.coerceAtMost(10))
        progress.animateTo(1f, spec)
        played = true
    }
    return graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * 36.dp.toPx()
        scaleX = 0.94f + 0.06f * p
        scaleY = scaleX
    }
}

/** [stackShape] for a row that can be tapped: its inner corners open up while [pressed]. */
@Composable
fun pressedStackShape(index: Int, count: Int, pressed: Boolean): Shape {
    val big = 24.dp * LocalCorners.current
    val small = 6.dp * LocalCorners.current
    val inner by animateDpAsState(if (pressed) big else small, MaterialTheme.motionScheme.fastSpatialSpec(), label = "rowShape")
    val round = inner.coerceAtLeast(0.dp)
    val top = if (index == 0) big else round
    val bottom = if (index == count - 1) big else round
    return RoundedCornerShape(top, top, bottom, bottom)
}
