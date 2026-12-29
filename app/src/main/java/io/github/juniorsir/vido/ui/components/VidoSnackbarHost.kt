package io.github.juniorsir.vido.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.juniorsir.vido.R
import io.github.juniorsir.vido.ui.theme.VidoMotion
import io.github.juniorsir.vido.ui.theme.vidoPressScale
import java.util.Locale

enum class VidoToastTone {
    SUCCESS,
    INFO,
    ERROR
}

/**
 * Classifies in-app snackbar text into semantic visual tones so existing callers
 * immediately receive matched icons and subtle accent styling without changing call sites.
 */
fun classifyToastTone(message: String): VidoToastTone {
    val lower = message.lowercase(Locale.ROOT)
    val errorKeywords = listOf(
        "failed",
        "error",
        "invalid",
        "could not",
        "couldn't",
        "no valid",
        "no direct stream",
        "discarded",
        "enter a valid",
        "enter a github",
        "finish or pause",
        "insufficient"
    )
    if (errorKeywords.any { lower.contains(it) }) {
        return VidoToastTone.ERROR
    }
    val successKeywords = listOf(
        "saved",
        "copied",
        "verified",
        "imported",
        "up to date",
        "added to download queue",
        "queued ",
        "cleared",
        "deleted",
        "removed",
        "freed"
    )
    if (successKeywords.any { lower.contains(it) }) {
        return VidoToastTone.SUCCESS
    }
    return VidoToastTone.INFO
}

@Composable
fun VidoSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    SnackbarHost(
        hostState = hostState,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        snackbar = { data ->
            VidoFloatingToast(data = data)
        }
    )
}

@Composable
private fun VidoFloatingToast(
    data: SnackbarData,
    modifier: Modifier = Modifier
) {
    val message = data.visuals.message
    val tone = remember(message) { classifyToastTone(message) }
    val shape = RoundedCornerShape(24.dp)
    val containerColor = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.96f)
    val contentColor = MaterialTheme.colorScheme.inverseOnSurface
    val borderColor = contentColor.copy(alpha = 0.14f)

    val badgeAccent: Color
    val iconVector = when (tone) {
        VidoToastTone.SUCCESS -> {
            badgeAccent = colorResource(R.color.vido_notification_success)
            Icons.Rounded.Check
        }
        VidoToastTone.ERROR -> {
            badgeAccent = MaterialTheme.colorScheme.error
            Icons.Rounded.Warning
        }
        VidoToastTone.INFO -> {
            badgeAccent = contentColor
            Icons.Rounded.Info
        }
    }

    val badgeBg = when (tone) {
        VidoToastTone.INFO -> contentColor.copy(alpha = 0.14f)
        else -> badgeAccent.copy(alpha = 0.22f)
    }
    val badgeIconColor = when (tone) {
        VidoToastTone.INFO -> contentColor
        else -> badgeAccent
    }
    val actionLabel = data.visuals.actionLabel
    var visible by remember(data) { mutableStateOf(false) }
    LaunchedEffect(data) {
        visible = true
    }
    val offsetPx = with(LocalDensity.current) { 18.dp.toPx() }
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.92f,
        animationSpec = VidoMotion.fluidSpring(),
        label = "toast_scale"
    )
    val translateY by animateFloatAsState(
        targetValue = if (visible) 0f else offsetPx,
        animationSpec = VidoMotion.fluidSpring(),
        label = "toast_translate_y"
    )
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = VidoMotion.fluidTween(VidoMotion.DURATION_SHORT),
        label = "toast_alpha"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                this.alpha = alpha
                this.translationY = translateY
                this.scaleX = scale
                this.scaleY = scale
            }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
            modifier = Modifier
                .widthIn(max = 520.dp)
                .shadow(elevation = 14.dp, shape = shape, clip = false)
                .clip(shape)
                .background(containerColor)
                .border(width = 0.75.dp, color = borderColor, shape = shape)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag("vido_snackbar_card")
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(badgeBg)
                    .testTag("vido_snackbar_icon_${tone.name.lowercase(Locale.ROOT)}")
            ) {
                Icon(
                    imageVector = iconVector,
                    contentDescription = null,
                    tint = badgeIconColor,
                    modifier = Modifier.size(16.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = contentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )

            if (!actionLabel.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                val actionInteraction = remember { MutableInteractionSource() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .vidoPressScale(actionInteraction, pressedScale = 0.94f)
                        .clip(CircleShape)
                        .background(contentColor.copy(alpha = 0.14f))
                        .clickable(
                            interactionSource = actionInteraction,
                            indication = null
                        ) { data.performAction() }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("vido_snackbar_action")
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = contentColor
                    )
                }
            }

            IconButton(
                onClick = { data.dismiss() },
                modifier = Modifier.testTag("vido_snackbar_dismiss")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss message",
                    tint = contentColor.copy(alpha = 0.68f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
