package com.l0gic0l.anduino.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color

/** A strong color and a pale one, each with the color that reads on it. */
@Immutable
data class Tint(val strong: Color, val onStrong: Color, val container: Color, val onContainer: Color)

/** The theme's main colors, turned [turn] degrees round the color wheel. */
@Composable
fun tint(turn: Float): Tint {
    val s = MaterialTheme.colorScheme
    return remember(turn, s.primary, s.onPrimary, s.primaryContainer, s.onPrimaryContainer) {
        Tint(s.primary.tuned(turn), s.onPrimary.tuned(turn), s.primaryContainer.tuned(turn), s.onPrimaryContainer.tuned(turn))
    }
}
