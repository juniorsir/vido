package io.github.juniorsir.vido.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Shared monochrome motion language for Vido: smooth, fluid transitions,
 * critically-damped springs, tactile press-scale feedback, neutral shimmer, and GPU-composited reveals.
 */
object VidoMotion {
    const val DURATION_SHORT = 200
    const val DURATION_TAB = 260
    const val DURATION_MEDIUM = 300
    const val DURATION_LONG = 380
    const val STAGGER_STEP_MS = 24L
    const val MAX_STAGGER_ITEMS = 5

    /** Smooth deceleration curve matching Vido's calm, fluid editorial feel. */
    val EaseOutFluid = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    /** Gentle symmetric curve for coordinated enter/exit screen transitions. */
    val EaseInOutFluid = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

    fun <T> fluidTween(durationMillis: Int = DURATION_MEDIUM) = tween<T>(
        durationMillis = durationMillis,
        easing = EaseOutFluid
    )

    fun fluidOffsetTween(durationMillis: Int = DURATION_MEDIUM) = tween<IntOffset>(
        durationMillis = durationMillis,
        easing = EaseOutFluid
    )

    fun <T> fluidSpring() = spring<T>(
        dampingRatio = 0.88f,
        stiffness = 420f
    )

    fun pressSpring() = spring<Float>(
        dampingRatio = 0.76f,
        stiffness = 520f
    )

    fun dpSpring() = spring<androidx.compose.ui.unit.Dp>(
        dampingRatio = 0.88f,
        stiffness = 420f
    )

    fun dpTabSpring() = spring<androidx.compose.ui.unit.Dp>(
        dampingRatio = 0.90f,
        stiffness = 560f
    )

    fun smoothExpand() = expandVertically(
        animationSpec = tween(DURATION_MEDIUM, easing = EaseOutFluid)
    ) + fadeIn(animationSpec = tween(DURATION_SHORT, easing = EaseOutFluid))

    fun smoothCollapse() = shrinkVertically(
        animationSpec = tween(DURATION_MEDIUM, easing = EaseInOutFluid)
    ) + fadeOut(animationSpec = tween(DURATION_SHORT, easing = EaseInOutFluid))
}

/** Subtle GPU-composited press-in scale response for buttons, chips, and cards. */
fun Modifier.vidoPressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.97f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = VidoMotion.pressSpring(),
        label = "vido_press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** GPU-composited reveal with saveable state so returning to a tab never re-pops or flickers. */
@Composable
fun VidoStaggeredReveal(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    var revealed by rememberSaveable { mutableStateOf(false) }
    val clampedIndex = index.coerceIn(0, VidoMotion.MAX_STAGGER_ITEMS)
    LaunchedEffect(Unit) {
        if (!revealed) {
            if (clampedIndex > 0) {
                delay(clampedIndex * VidoMotion.STAGGER_STEP_MS)
            }
            revealed = true
        }
    }
    val alpha by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(VidoMotion.DURATION_TAB, easing = VidoMotion.EaseOutFluid),
        label = "stagger_alpha"
    )
    val offsetPx = with(LocalDensity.current) { 10.dp.toPx() }
    val translateY by animateFloatAsState(
        targetValue = if (revealed) 0f else offsetPx,
        animationSpec = tween(VidoMotion.DURATION_TAB, easing = VidoMotion.EaseOutFluid),
        label = "stagger_offset"
    )
    Box(
        modifier = modifier.graphicsLayer {
            this.alpha = alpha
            this.translationY = translateY
        }
    ) {
        content()
    }
}

/** Soft monochrome silver-gray shimmer placeholder matching Vido's white-and-gray palette. */
@Composable
fun VidoShimmerBlock(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(10.dp)
) {
    val baseColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val highlightColor = MaterialTheme.colorScheme.surfaceContainerLowest
    val transition = rememberInfiniteTransition(label = "vido_shimmer")
    val translate by transition.animateFloat(
        initialValue = -400f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "vido_shimmer_translate"
    )

    val brush = Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, baseColor),
        start = Offset(translate, 0f),
        end = Offset(translate + 420f, 180f)
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
    )
}
