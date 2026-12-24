package com.l0gic0l.anduino.ui.motion

import android.animation.ValueAnimator
import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.graphicsLayer
import com.l0gic0l.anduino.ui.theme.LocalPrefs

/**
 * Sets the length of every Compose animation in the app at once: the system's animator setting times
 * the speed chosen in Settings. MainActivity installs it in the window's recomposer, so no animation
 * has to know about it.
 */
object AnimationSpeed : MotionDurationScale {
    var user by mutableFloatStateOf(1f)
    private var system by mutableFloatStateOf(1f)
    override val scaleFactor: Float get() = user * system

    /** Reads the system's animator duration scale; it can change while the app is in the background. */
    fun refresh(context: Context) {
        system = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }
}

/** True when decoration may move: neither Reduce motion nor the system's "Remove animations" is on. */
@Composable
fun decorativeMotion(): Boolean = !LocalPrefs.current.reduceMotion && remember { ValueAnimator.areAnimatorsEnabled() }

/** Shrinks to [to] while pressed and springs back. */
@Composable
fun Modifier.pressScale(interaction: InteractionSource, to: Float = 0.94f): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) to else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "press")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
