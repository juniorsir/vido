package io.github.juniorsir.vido.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.juniorsir.vido.ui.theme.VidoMotion
import kotlin.math.roundToInt

/**
 * Refined monochrome discrete slider built on M3 Slider for full accessibility
 * and drag semantics, with a slim 6.dp track, circular white-and-black thumb,
 * haptic step ticks, and a crisp value pill badge.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VidoStepSlider(
    label: String,
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    valueText: String = value.toString(),
    testTag: String? = null
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isDragged by interactionSource.collectIsDraggedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val isActive = isDragged || isPressed

    val thumbSize by animateDpAsState(
        targetValue = if (isActive) 26.dp else 22.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "slider_thumb_size"
    )
    val thumbBorder by animateDpAsState(
        targetValue = if (isActive) 3.dp else 2.5.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "slider_thumb_border"
    )
    val thumbElevation by animateDpAsState(
        targetValue = if (isActive) 6.dp else 3.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "slider_thumb_elevation"
    )

    val stepsCount = (range.last - range.first - 1).coerceAtLeast(0)
    val coercedValue = value.coerceIn(range.first, range.last)
    val primaryColor = MaterialTheme.colorScheme.primary
    val inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val thumbFill = MaterialTheme.colorScheme.surfaceContainerLowest
    val shadowColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.22f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = primaryColor
            ) {
                AnimatedContent(
                    targetState = valueText,
                    transitionSpec = {
                        (slideInVertically(VidoMotion.fluidOffsetTween(200)) { -it / 2 } +
                            fadeIn(VidoMotion.fluidTween(180)))
                            .togetherWith(
                                slideOutVertically(VidoMotion.fluidOffsetTween(200)) { it / 2 } +
                                    fadeOut(VidoMotion.fluidTween(160))
                            )
                    },
                    label = "slider_value_pill"
                ) { displayText ->
                    Text(
                        text = displayText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
        }

        Slider(
            value = coercedValue.toFloat(),
            onValueChange = { raw ->
                val snapped = raw.roundToInt().coerceIn(range.first, range.last)
                if (snapped != coercedValue) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onValueChange(snapped)
                }
            },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = stepsCount,
            interactionSource = interactionSource,
            colors = SliderDefaults.colors(
                thumbColor = thumbFill,
                activeTrackColor = primaryColor,
                inactiveTrackColor = inactiveTrackColor
            ),
            thumb = {
                Box(
                    modifier = Modifier
                        .size(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(thumbSize)
                            .shadow(
                                elevation = thumbElevation,
                                shape = CircleShape,
                                ambientColor = shadowColor,
                                spotColor = shadowColor
                            )
                            .clip(CircleShape)
                            .background(thumbFill, CircleShape)
                            .border(thumbBorder, primaryColor, CircleShape)
                    )
                }
            },
            track = { sliderState ->
                val totalSpan = (sliderState.valueRange.endInclusive - sliderState.valueRange.start)
                    .takeIf { it > 0f } ?: 1f
                val fraction = ((sliderState.value - sliderState.valueRange.start) / totalSpan)
                    .coerceIn(0f, 1f)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(inactiveTrackColor)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(primaryColor)
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (step in range) {
                val isSelected = step == coercedValue
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    label = "slider_step_color"
                )
                Text(
                    text = step.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = textColor,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
