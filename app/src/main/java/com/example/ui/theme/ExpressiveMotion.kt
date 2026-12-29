package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Material Expressive Physics-Based Motion system for DashBeat.
 * Uses high-bouncy springs and neighbor-reactive momentum so taps, shape morphs,
 * tab switches, and notification swipes carry lively, responsive physical momentum.
 */
object ExpressiveMotion {
    /** High-bouncy fast spatial spring for presses, favorite bursts, and quick pops. */
    val SpatialFast = spring<Float>(
        dampingRatio = 0.30f,
        stiffness = 620f
    )

    /** Expressive playful bouncy spring for shape morphs, selected cards, and swipe snaps. */
    val SpatialPlayful = spring<Float>(
        dampingRatio = 0.28f,
        stiffness = 360f
    )

    /** Extra bouncy spring for hero cards, wizard steps, and celebratory interactions. */
    val SpatialSuperBouncy = spring<Float>(
        dampingRatio = 0.24f,
        stiffness = 300f
    )

    /** Expressive slow spatial spring for larger stage entrances and panel shifts. */
    val SpatialGentle = spring<Float>(
        dampingRatio = 0.38f,
        stiffness = 260f
    )

    /** High-bouncy placement spring for LazyColumn/LazyGrid item reordering and entrances. */
    val PlacementSpring = spring<IntOffset>(
        dampingRatio = 0.34f,
        stiffness = 380f
    )

    /** Expressive bouncy spring for Dp corner radii and indicator sizing. */
    val ShapeDpSpring = spring<Dp>(
        dampingRatio = 0.32f,
        stiffness = 400f
    )

    /** Lively effects spring for colorful palette, glow, and badge transitions. */
    val EffectsColorSpring = spring<Color>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 380f
    )
}

@Composable
fun rememberExpressivePressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.87f
): State<Float> {
    val isPressed by interactionSource.collectIsPressedAsState()
    return animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = ExpressiveMotion.SpatialFast,
        label = "expressivePressScale"
    )
}

fun Modifier.expressiveBouncyTap(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.88f
): Modifier = composed {
    val scale by rememberExpressivePressScale(
        interactionSource = interactionSource,
        pressedScale = pressedScale
    )
    this.scale(scale)
}

fun Modifier.expressiveSpringScale(
    active: Boolean,
    activeScale: Float = 1.09f
): Modifier = composed {
    val scale by animateFloatAsState(
        targetValue = if (active) activeScale else 1f,
        animationSpec = ExpressiveMotion.SpatialPlayful,
        label = "expressiveActiveScale"
    )
    this.scale(scale)
}

/**
 * Computes neighbor-reactive physics offset & scale:
 * when a peer item at [activeIndex] is swiped, pressed, or focused with [intensity] (0f..1f),
 * items at distance 1 nudge away / flex with spring momentum, and items at distance 2 react softly.
 */
fun Modifier.expressiveNeighborMomentum(
    index: Int,
    activeIndex: Int?,
    intensity: Float,
    maxShiftPx: Float = 14f,
    verticalAxis: Boolean = true
): Modifier = composed {
    val distance = if (activeIndex == null) Int.MAX_VALUE else index - activeIndex
    val absDist = abs(distance)
    val clampedIntensity = intensity.coerceIn(0f, 1f)

    val targetOffset = when (absDist) {
        1 -> (if (distance > 0) 1f else -1f) * maxShiftPx * clampedIntensity
        2 -> (if (distance > 0) 1f else -1f) * (maxShiftPx * 0.40f) * clampedIntensity
        else -> 0f
    }
    val targetScale = when (absDist) {
        1 -> 1f - 0.032f * clampedIntensity
        2 -> 1f - 0.014f * clampedIntensity
        else -> 1f
    }

    val animatedOffset by animateFloatAsState(
        targetValue = targetOffset,
        animationSpec = ExpressiveMotion.SpatialPlayful,
        label = "neighborOffset"
    )
    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = ExpressiveMotion.SpatialFast,
        label = "neighborScale"
    )

    this.graphicsLayer {
        if (verticalAxis) {
            translationY = animatedOffset
        } else {
            translationX = animatedOffset
        }
        scaleX = animatedScale
        scaleY = animatedScale
    }
}

/**
 * Material Expressive grouped container shape with varied corner radii:
 * outer caps use generous rounded corners while interior seams tighten for clear visual hierarchy.
 */
fun expressiveGroupedShape(
    index: Int,
    count: Int,
    outerRadius: Dp = 26.dp,
    innerRadius: Dp = 8.dp
): Shape {
    if (count <= 1) return RoundedCornerShape(outerRadius)
    return when (index) {
        0 -> RoundedCornerShape(
            topStart = outerRadius,
            topEnd = outerRadius,
            bottomStart = innerRadius,
            bottomEnd = innerRadius
        )
        count - 1 -> RoundedCornerShape(
            topStart = innerRadius,
            topEnd = innerRadius,
            bottomStart = outerRadius,
            bottomEnd = outerRadius
        )
        else -> RoundedCornerShape(innerRadius)
    }
}

@Composable
fun animateExpressiveColor(targetColor: Color, label: String = "expressiveColor"): State<Color> =
    animateColorAsState(
        targetValue = targetColor,
        animationSpec = ExpressiveMotion.EffectsColorSpring,
        label = label
    )

@Composable
fun animateExpressiveDp(targetValue: Dp, label: String = "expressiveDp"): State<Dp> =
    animateDpAsState(
        targetValue = targetValue,
        animationSpec = ExpressiveMotion.ShapeDpSpring,
        label = label
    )
