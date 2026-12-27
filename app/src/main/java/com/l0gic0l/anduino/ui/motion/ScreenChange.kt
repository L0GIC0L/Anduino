package com.l0gic0l.anduino.ui.motion

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/**
 * The screen [target], with the change from the last one animated: the old one fades away and the new one comes up from a
 * little further back. Screens for which [still] is true come and go at once.
 */
@Composable
fun <T> ScreenChange(target: T, modifier: Modifier = Modifier, still: (T) -> Boolean = { false }, screen: @Composable AnimatedContentScope.(T) -> Unit) {
    val decorative = decorativeMotion()
    AnimatedContent(
        target, modifier,
        transitionSpec = {
            val fade = fadeIn(tween(220, 60))
            val come = if (decorative) fade + scaleIn(tween(280, 60, LinearOutSlowInEasing), 0.96f) else fade
            (if (still(targetState)) EnterTransition.None else come) togetherWith
                (if (still(initialState) || still(targetState)) ExitTransition.None else fadeOut(tween(90)))
        },
        label = "screen",
        content = screen,
    )
}

/** The icon of a navigation bar's item: it hops when it is chosen, or with [turn] turns that many degrees. */
@Composable
fun NavigationIcon(icon: ImageVector, chosen: Boolean, turn: Float = 0f) {
    val decorative = decorativeMotion()
    val at by animateFloatAsState(if (chosen) 1f else 0f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "chosen")
    Icon(icon, contentDescription = null, modifier = Modifier.graphicsLayer {
        if (!decorative) return@graphicsLayer
        if (turn != 0f) rotationZ = turn * at else translationY = -8.dp.toPx() * at * (1 - at) * 4
    })
}
