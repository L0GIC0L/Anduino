package com.l0gic0l.anduino.ui.expressive

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset

/** The page of the chosen [tab]; a new one comes in from the side its tab is on. */
@Composable
fun TabPages(tab: Int, modifier: Modifier = Modifier, page: @Composable AnimatedContentScope.(Int) -> Unit) {
    val slide = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    AnimatedContent(
        tab, modifier,
        transitionSpec = {
            val side = if (targetState > initialState) 1 else -1
            (slideInHorizontally(slide) { side * it / 3 } + fadeIn(fade)) togetherWith
                (slideOutHorizontally(slide) { -side * it / 3 } + fadeOut(fade)) using SizeTransform(clip = false)
        },
        label = "tab",
    ) { page(it) }
}
