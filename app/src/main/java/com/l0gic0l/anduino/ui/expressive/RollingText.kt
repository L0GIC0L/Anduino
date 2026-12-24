package com.l0gic0l.anduino.ui.expressive

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import com.l0gic0l.anduino.ui.motion.decorativeMotion

/** A number whose digits roll like a counter's when it changes. TalkBack reads it as one piece of text. */
@Composable
fun RollingText(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.headlineSmall, color: Color = LocalContentColor.current) {
    if (!decorativeMotion()) {
        Text(text, modifier, style = style, color = color, maxLines = 1)
        return
    }
    val spatial = MaterialTheme.motionScheme.fastSpatialSpec<androidx.compose.ui.unit.IntOffset>()
    val effects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val sizes = MaterialTheme.motionScheme.fastSpatialSpec<androidx.compose.ui.unit.IntSize>()
    Row(modifier.clearAndSetSemantics { this.text = AnnotatedString(text) }) {
        // Counted from the right, so the units keep their place when a digit is added in front.
        text.forEachIndexed { i, c ->
            androidx.compose.runtime.key(text.length - i) {
                AnimatedContent(
                    c,
                    transitionSpec = {
                        val up = if (targetState > initialState) 1 else -1
                        (slideInVertically(spatial) { up * it } + fadeIn(effects)) togetherWith
                            (slideOutVertically(spatial) { -up * it } + fadeOut(effects)) using SizeTransform(clip = false) { _, _ -> sizes }
                    },
                    label = "digit",
                ) { Text(it.toString(), style = style, color = color, maxLines = 1, softWrap = false) }
            }
        }
    }
}
