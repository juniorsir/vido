package io.github.juniorsir.vido.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.juniorsir.vido.R
import io.github.juniorsir.vido.core.model.RemoteSocial
import io.github.juniorsir.vido.core.model.RemoteUrlValidator
import io.github.juniorsir.vido.ui.theme.VidoIcons
import io.github.juniorsir.vido.ui.theme.VidoMotion
import io.github.juniorsir.vido.ui.theme.VidoStaggeredReveal
import io.github.juniorsir.vido.ui.theme.vidoPressScale
import java.util.Locale

private const val MAX_INLINE_HOME_SOCIALS = 3

/**
 * Compact frosted-glass social links bar anchored in the top-right corner of the Home screen.
 * Shows up to 3 direct icon buttons inline; any overflow opens a clean dropdown menu.
 */
@Composable
fun HomeSocialsBar(
    socials: List<RemoteSocial>,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = remember(socials) {
        socials
            .mapNotNull { social ->
                val safeUrl = RemoteUrlValidator.safeExternalUrl(social.url) ?: return@mapNotNull null
                if (social.label.isBlank() && social.platform.isBlank()) return@mapNotNull null
                social to safeUrl
            }
            .sortedBy { it.first.sortOrder }
    }
    if (visible.isEmpty()) return

    val hasOverflow = visible.size > MAX_INLINE_HOME_SOCIALS
    val inlineItems = remember(visible, hasOverflow) {
        if (hasOverflow) visible.take(2) else visible
    }
    var menuExpanded by remember { mutableStateOf(false) }

    val glassFill = MaterialTheme.colorScheme.surfaceContainerLowest
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.68f)

    val moreRotation by animateFloatAsState(
        targetValue = if (menuExpanded) 90f else 0f,
        animationSpec = VidoMotion.fluidSpring(),
        label = "socials_more_rotate"
    )
    val moreInteraction = remember { MutableInteractionSource() }

    VidoStaggeredReveal(index = 1, modifier = modifier) {
        Box {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                glassFill.copy(alpha = 0.94f),
                                glassFill.copy(alpha = 0.82f)
                            )
                        )
                    )
                    .border(1.dp, borderColor, CircleShape)
                    .padding(horizontal = 4.dp)
                    .testTag("home_socials_bar"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                inlineItems.forEach { (social, safeUrl) ->
                    val tagKey = social.platform.lowercase(Locale.ROOT).ifBlank { social.id.toString() }
                    val label = social.label.ifBlank {
                        social.platform.replaceFirstChar { it.titlecase(Locale.ROOT) }
                    }
                    val iconInteraction = remember(tagKey) { MutableInteractionSource() }
                    IconButton(
                        onClick = { onOpenUrl(safeUrl) },
                        interactionSource = iconInteraction,
                        modifier = Modifier
                            .vidoPressScale(iconInteraction, pressedScale = 0.86f)
                            .testTag("home_social_$tagKey")
                    ) {
                        Icon(
                            imageVector = socialPlatformIcon(social.platform),
                            contentDescription = label,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                if (hasOverflow) {
                    IconButton(
                        onClick = { menuExpanded = true },
                        interactionSource = moreInteraction,
                        modifier = Modifier
                            .vidoPressScale(moreInteraction, pressedScale = 0.86f)
                            .testTag("home_socials_more_button")
                    ) {
                        Icon(
                            imageVector = MoreHorizSocialIcon,
                            contentDescription = stringResource(R.string.home_socials_more),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer { rotationZ = moreRotation }
                        )
                    }
                }
            }

        if (hasOverflow) {
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 10.dp,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
            ) {
                visible.forEach { (social, safeUrl) ->
                    val tagKey = social.platform.lowercase(Locale.ROOT).ifBlank { social.id.toString() }
                    val label = social.label.ifBlank {
                        social.platform.replaceFirstChar { it.titlecase(Locale.ROOT) }
                    }
                    DropdownMenuItem(
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (social.handle.isNotBlank()) {
                                    Text(
                                        text = social.handle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = socialPlatformIcon(social.platform),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onOpenUrl(safeUrl)
                        },
                        modifier = Modifier.testTag("home_social_menu_$tagKey")
                    )
                }
            }
        }
        }
    }
}

private fun socialPlatformIcon(platform: String): ImageVector {
    return when (platform.trim().lowercase(Locale.ROOT)) {
        "github" -> GitHubSocialIcon
        "youtube", "yt" -> YouTubeSocialIcon
        "x", "twitter" -> XSocialIcon
        "telegram", "tg" -> TelegramSocialIcon
        "discord" -> DiscordSocialIcon
        "instagram", "ig" -> InstagramSocialIcon
        else -> VidoIcons.Rounded.Link
    }
}

private val GitHubSocialIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "GitHubSocial",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            curveToRelative(0f, 4.42f, 2.87f, 8.17f, 6.84f, 9.5f)
            curveToRelative(0.5f, 0.09f, 0.68f, -0.22f, 0.68f, -0.48f)
            curveToRelative(0f, -0.24f, -0.01f, -0.87f, -0.01f, -1.7f)
            curveToRelative(-2.78f, 0.6f, -3.37f, -1.34f, -3.37f, -1.34f)
            curveToRelative(-0.45f, -1.16f, -1.11f, -1.47f, -1.11f, -1.47f)
            curveToRelative(-0.91f, -0.62f, 0.07f, -0.61f, 0.07f, -0.61f)
            curveToRelative(1f, 0.07f, 1.53f, 1.03f, 1.53f, 1.03f)
            curveToRelative(0.89f, 1.53f, 2.34f, 1.09f, 2.91f, 0.83f)
            curveToRelative(0.09f, -0.65f, 0.35f, -1.09f, 0.63f, -1.34f)
            curveToRelative(-2.22f, -0.25f, -4.56f, -1.11f, -4.56f, -4.94f)
            curveToRelative(0f, -1.09f, 0.39f, -1.98f, 1.03f, -2.68f)
            curveToRelative(-0.1f, -0.25f, -0.45f, -1.27f, 0.1f, -2.65f)
            curveToRelative(0f, 0f, 0.84f, -0.27f, 2.75f, 1.02f)
            curveToRelative(0.8f, -0.22f, 1.65f, -0.33f, 2.5f, -0.33f)
            curveToRelative(0.85f, 0f, 1.7f, 0.11f, 2.5f, 0.33f)
            curveToRelative(1.91f, -1.29f, 2.75f, -1.02f, 2.75f, -1.02f)
            curveToRelative(0.55f, 1.38f, 0.2f, 2.4f, 0.1f, 2.65f)
            curveToRelative(0.64f, 0.7f, 1.03f, 1.59f, 1.03f, 2.68f)
            curveToRelative(0f, 3.84f, -2.34f, 4.68f, -4.57f, 4.93f)
            curveToRelative(0.36f, 0.31f, 0.68f, 0.92f, 0.68f, 1.85f)
            curveToRelative(0f, 1.34f, -0.01f, 2.42f, -0.01f, 2.75f)
            curveToRelative(0f, 0.27f, 0.18f, 0.58f, 0.69f, 0.48f)
            curveTo(19.14f, 20.16f, 22f, 16.42f, 22f, 12f)
            curveToRelative(0f, -5.52f, -4.48f, -10f, -10f, -10f)
            close()
        }
    }.build()
}

private val YouTubeSocialIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "YouTubeSocial",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(21.58f, 7.19f)
            curveToRelative(-0.23f, -0.86f, -0.91f, -1.54f, -1.77f, -1.77f)
            curveTo(18.25f, 5f, 12f, 5f, 12f, 5f)
            reflectiveCurveToRelative(-6.25f, 0f, -7.81f, 0.42f)
            curveToRelative(-0.86f, 0.23f, -1.54f, 0.91f, -1.77f, 1.77f)
            curveTo(2f, 8.75f, 2f, 12f, 2f, 12f)
            reflectiveCurveToRelative(0f, 3.25f, 0.42f, 4.81f)
            curveToRelative(0.23f, 0.86f, 0.91f, 1.54f, 1.77f, 1.77f)
            curveTo(5.75f, 19f, 12f, 19f, 12f, 19f)
            reflectiveCurveToRelative(6.25f, 0f, 7.81f, -0.42f)
            curveToRelative(0.86f, -0.23f, 1.54f, -0.91f, 1.77f, -1.77f)
            curveTo(22f, 15.25f, 22f, 12f, 22f, 12f)
            reflectiveCurveToRelative(0f, -3.25f, -0.42f, -4.81f)
            close()
            moveTo(10f, 15f)
            verticalLineTo(9f)
            lineToRelative(5.2f, 3f)
            lineTo(10f, 15f)
            close()
        }
    }.build()
}

private val XSocialIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "XSocial",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(18.24f, 2.25f)
            horizontalLineToRelative(3.31f)
            lineToRelative(-7.23f, 8.26f)
            lineTo(22.83f, 21.75f)
            horizontalLineToRelative(-6.66f)
            lineToRelative(-5.21f, -6.82f)
            lineToRelative(-5.97f, 6.82f)
            horizontalLineTo(1.68f)
            lineToRelative(7.73f, -8.84f)
            lineTo(1.25f, 2.25f)
            horizontalLineToRelative(6.83f)
            lineToRelative(4.71f, 6.23f)
            lineToRelative(5.45f, -6.23f)
            close()
            moveTo(17.08f, 19.77f)
            horizontalLineToRelative(1.83f)
            lineTo(7.08f, 4.13f)
            horizontalLineTo(5.12f)
            lineToRelative(11.96f, 15.64f)
            close()
        }
    }.build()
}

private val TelegramSocialIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "TelegramSocial",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(9.78f, 18.65f)
            lineToRelative(0.28f, -4.23f)
            lineToRelative(7.68f, -6.92f)
            curveToRelative(0.34f, -0.31f, -0.07f, -0.46f, -0.52f, -0.19f)
            lineTo(7.74f, 13.3f)
            lineTo(3.64f, 12f)
            curveToRelative(-0.88f, -0.25f, -0.89f, -0.86f, 0.2f, -1.3f)
            lineToRelative(15.97f, -6.16f)
            curveToRelative(0.73f, -0.33f, 1.43f, 0.18f, 1.15f, 1.3f)
            lineToRelative(-2.72f, 12.81f)
            curveToRelative(-0.19f, 0.91f, -0.74f, 1.13f, -1.5f, 0.71f)
            lineTo(12.6f, 16.3f)
            lineToRelative(-1.99f, 1.93f)
            curveToRelative(-0.23f, 0.23f, -0.42f, 0.42f, -0.83f, 0.42f)
            close()
        }
    }.build()
}

private val DiscordSocialIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "DiscordSocial",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(19.27f, 5.33f)
            curveTo(17.94f, 4.71f, 16.5f, 4.26f, 15f, 4f)
            curveToRelative(-0.19f, 0.33f, -0.4f, 0.77f, -0.55f, 1.12f)
            curveToRelative(-1.61f, -0.24f, -3.21f, -0.24f, -4.8f, 0f)
            curveTo(9.5f, 4.77f, 9.28f, 4.33f, 9.1f, 4f)
            curveTo(7.59f, 4.26f, 6.15f, 4.71f, 4.82f, 5.33f)
            curveTo(2.11f, 9.4f, 1.38f, 13.37f, 1.74f, 17.29f)
            curveToRelative(1.78f, 1.31f, 3.5f, 2.1f, 5.2f, 2.63f)
            curveToRelative(0.42f, -0.57f, 0.79f, -1.17f, 1.11f, -1.81f)
            curveToRelative(-0.61f, -0.23f, -1.2f, -0.51f, -1.75f, -0.84f)
            curveToRelative(0.15f, -0.11f, 0.29f, -0.22f, 0.43f, -0.34f)
            curveToRelative(3.38f, 1.57f, 7.05f, 1.57f, 10.39f, 0f)
            curveToRelative(0.14f, 0.12f, 0.28f, 0.23f, 0.43f, 0.34f)
            curveToRelative(-0.56f, 0.33f, -1.14f, 0.61f, -1.76f, 0.84f)
            curveToRelative(0.32f, 0.64f, 0.69f, 1.24f, 1.11f, 1.81f)
            curveToRelative(1.7f, -0.53f, 3.43f, -1.32f, 5.2f, -2.63f)
            curveToRelative(0.43f, -4.53f, -0.73f, -8.46f, -2.83f, -11.96f)
            close()
            moveTo(8.68f, 14.81f)
            curveToRelative(-1.02f, 0f, -1.85f, -0.94f, -1.85f, -2.09f)
            reflectiveCurveToRelative(0.82f, -2.09f, 1.85f, -2.09f)
            reflectiveCurveToRelative(1.86f, 0.94f, 1.85f, 2.09f)
            curveToRelative(0f, 1.15f, -0.82f, 2.09f, -1.85f, 2.09f)
            close()
            moveTo(15.32f, 14.81f)
            curveToRelative(-1.02f, 0f, -1.85f, -0.94f, -1.85f, -2.09f)
            reflectiveCurveToRelative(0.82f, -2.09f, 1.85f, -2.09f)
            reflectiveCurveToRelative(1.86f, 0.94f, 1.85f, 2.09f)
            curveToRelative(0f, 1.15f, -0.82f, 2.09f, -1.85f, 2.09f)
            close()
        }
    }.build()
}

private val MoreHorizSocialIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "MoreHorizSocial",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(6f, 10f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            reflectiveCurveToRelative(0.9f, 2f, 2f, 2f)
            reflectiveCurveToRelative(2f, -0.9f, 2f, -2f)
            reflectiveCurveToRelative(-0.9f, -2f, -2f, -2f)
            close()
            moveTo(18f, 10f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            reflectiveCurveToRelative(0.9f, 2f, 2f, 2f)
            reflectiveCurveToRelative(2f, -0.9f, 2f, -2f)
            reflectiveCurveToRelative(-0.9f, -2f, -2f, -2f)
            close()
            moveTo(12f, 10f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            reflectiveCurveToRelative(0.9f, 2f, 2f, 2f)
            reflectiveCurveToRelative(2f, -0.9f, 2f, -2f)
            reflectiveCurveToRelative(-0.9f, -2f, -2f, -2f)
            close()
        }
    }.build()
}

private val InstagramSocialIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "InstagramSocial",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(7.8f, 2f)
            horizontalLineToRelative(8.4f)
            curveTo(19.4f, 2f, 22f, 4.6f, 22f, 7.8f)
            verticalLineToRelative(8.4f)
            curveToRelative(0f, 3.2f, -2.6f, 5.8f, -5.8f, 5.8f)
            horizontalLineTo(7.8f)
            curveTo(4.6f, 22f, 2f, 19.4f, 2f, 16.2f)
            verticalLineTo(7.8f)
            curveTo(2f, 4.6f, 4.6f, 2f, 7.8f, 2f)
            close()
            moveTo(7.6f, 4f)
            curveTo(5.61f, 4f, 4f, 5.61f, 4f, 7.6f)
            verticalLineToRelative(8.8f)
            curveTo(4f, 18.39f, 5.61f, 20f, 7.6f, 20f)
            horizontalLineToRelative(8.8f)
            curveToRelative(1.99f, 0f, 3.6f, -1.61f, 3.6f, -3.6f)
            verticalLineTo(7.6f)
            curveTo(20f, 5.61f, 18.39f, 4f, 16.4f, 4f)
            horizontalLineTo(7.6f)
            close()
            moveTo(17.25f, 5.5f)
            curveToRelative(0.69f, 0f, 1.25f, 0.56f, 1.25f, 1.25f)
            reflectiveCurveTo(17.94f, 8f, 17.25f, 8f)
            reflectiveCurveTo(16f, 7.44f, 16f, 6.75f)
            reflectiveCurveTo(16.56f, 5.5f, 17.25f, 5.5f)
            close()
            moveTo(12f, 7f)
            curveToRelative(2.76f, 0f, 5f, 2.24f, 5f, 5f)
            reflectiveCurveToRelative(-2.24f, 5f, -5f, 5f)
            reflectiveCurveToRelative(-5f, -2.24f, -5f, -5f)
            reflectiveCurveToRelative(2.24f, -5f, 5f, -5f)
            close()
            moveTo(12f, 9f)
            curveToRelative(-1.66f, 0f, -3f, 1.34f, -3f, 3f)
            reflectiveCurveToRelative(1.34f, 3f, 3f, 3f)
            reflectiveCurveToRelative(3f, -1.34f, 3f, -3f)
            reflectiveCurveToRelative(-1.34f, -3f, -3f, -3f)
            close()
        }
    }.build()
}
