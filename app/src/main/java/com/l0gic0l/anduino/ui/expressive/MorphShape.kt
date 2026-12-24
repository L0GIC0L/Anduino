@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.l0gic0l.anduino.ui.expressive

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon

/** The path of [morph] at [progress], filling a box of [size] with its corner at [left], [top], turned by [degrees]. */
fun morphPath(morph: Morph, progress: Float, size: Size, degrees: Float = 0f, left: Float = 0f, top: Float = 0f): Path {
    val path = morph.toPath(progress)
    // Material's shapes fill a unit square. The last step written here happens first.
    val matrix = Matrix()
    matrix.translate(left + size.width / 2, top + size.height / 2)
    matrix.rotateZ(degrees)
    matrix.scale(size.width, size.height)
    matrix.translate(-0.5f, -0.5f)
    path.transform(matrix)
    return path
}

/** A shape part of the way from one polygon to another, for clipping and backgrounds. */
class MorphShape(private val morph: Morph, private val progress: Float, private val degrees: Float = 0f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(morphPath(morph, progress, size, degrees))
}

/** The outline a badge rests in and the one it takes while pressed or chosen. */
enum class Badge(internal val rest: RoundedPolygon, internal val active: RoundedPolygon) {
    COOKIE(MaterialShapes.Cookie9Sided, MaterialShapes.Circle),
    PUFFY(MaterialShapes.Cookie7Sided, MaterialShapes.SoftBurst),
}

/** An icon on one of Material's expressive shapes. The shape morphs, and turns a little, while [active]. */
@Composable
fun ShapeBadge(
    icon: ImageVector,
    badge: Badge,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    active: Boolean = false,
) {
    val morph = remember(badge) { Morph(badge.rest, badge.active) }
    val progress by animateFloatAsState(if (active) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "badge")
    Box(modifier.size(size).background(container, MorphShape(morph, progress, progress * 30f)), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(size * 0.52f))
    }
}

/**
 * A shape that springs from its last outline to [target] whenever that changes, turning as it goes.
 * [turn] is how far, in degrees.
 */
@Composable
fun rememberMorphingShape(target: RoundedPolygon, turn: Float = 60f): Shape {
    val morph = remember { MorphState(target) }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(target) { morph.to(target, spec) }
    return MorphShape(morph.morph, morph.progress.value, morph.progress.value * turn)
}

private class MorphState(start: RoundedPolygon) {
    private var current = start
    var morph by mutableStateOf(Morph(start, start))
        private set
    val progress = Animatable(1f)

    suspend fun to(target: RoundedPolygon, spec: FiniteAnimationSpec<Float>) {
        if (target === current) return
        val next = Morph(current, target)
        current = target
        progress.snapTo(0f)
        morph = next
        progress.animateTo(1f, spec)
    }
}
