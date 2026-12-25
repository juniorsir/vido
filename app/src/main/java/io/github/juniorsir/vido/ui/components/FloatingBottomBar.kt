package io.github.juniorsir.vido.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import io.github.juniorsir.vido.ui.navigation.HistoryRoute
import io.github.juniorsir.vido.ui.navigation.HomeRoute
import io.github.juniorsir.vido.ui.navigation.QueueRoute
import io.github.juniorsir.vido.ui.navigation.SettingsRoute
import io.github.juniorsir.vido.ui.navigation.TopLevelDestination
import io.github.juniorsir.vido.ui.theme.BodyFontFamily
import io.github.juniorsir.vido.ui.theme.VidoMotion
import io.github.juniorsir.vido.ui.theme.vidoPressScale

/**
 * Sleek monochrome floating capsule navigation bar with concentric pill ends,
 * spring-gliding solid-black active capsule, cutout count badge for active downloads,
 * tactile press-scale feedback, and safe navigation-bar insets.
 */
@Composable
fun FloatingBottomBar(
    destinations: List<TopLevelDestination>,
    currentDestination: NavDestination?,
    activeDownloadCount: Int,
    onNavigate: (Any) -> Unit,
    modifier: Modifier = Modifier
) {
    val pillShape = CircleShape
    val shadowColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f)
    val dockContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.96f)

    val selectedIndex = destinations.indexOfFirst { dest ->
        when (dest.route) {
            HomeRoute -> currentDestination?.hasRoute<HomeRoute>() == true
            QueueRoute -> currentDestination?.hasRoute<QueueRoute>() == true
            HistoryRoute -> currentDestination?.hasRoute<HistoryRoute>() == true
            SettingsRoute -> currentDestination?.hasRoute<SettingsRoute>() == true
            else -> false
        }
    }.coerceAtLeast(0)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 24.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = pillShape,
            color = dockContainerColor,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .shadow(
                    elevation = 16.dp,
                    shape = pillShape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor
                )
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(5.dp)
            ) {
                val gap = 4.dp
                val count = destinations.size.coerceAtLeast(1)
                val tabWidth = (maxWidth - gap * (count - 1)) / count
                val indicatorOffset by animateDpAsState(
                    targetValue = (tabWidth + gap) * selectedIndex,
                    animationSpec = VidoMotion.dpTabSpring(),
                    label = "floating_nav_indicator_offset"
                )

                // Continuous sliding solid-black active capsule
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(tabWidth)
                        .height(50.dp)
                        .clip(pillShape)
                        .background(MaterialTheme.colorScheme.primary, pillShape)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    destinations.forEachIndexed { index, dest ->
                        val selected = index == selectedIndex
                        val label = stringResource(dest.labelRes)
                        val interactionSource = remember { MutableInteractionSource() }

                        val contentColor by animateColorAsState(
                            targetValue = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.88f)
                            },
                            animationSpec = VidoMotion.fluidTween(180),
                            label = "floating_nav_fg"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected) 1.05f else 1f,
                            animationSpec = VidoMotion.fluidSpring(),
                            label = "floating_nav_icon_scale"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .heightIn(min = 48.dp)
                                .vidoPressScale(interactionSource, pressedScale = 0.94f)
                                .clip(pillShape)
                                .selectable(
                                    selected = selected,
                                    onClick = { onNavigate(dest.route) },
                                    role = Role.Tab,
                                    interactionSource = interactionSource,
                                    indication = ripple(color = contentColor)
                                )
                                .testTag(dest.testTag)
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                            ) {
                                val badgeContainer by animateColorAsState(
                                    targetValue = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    animationSpec = VidoMotion.fluidTween(180),
                                    label = "floating_nav_badge_bg"
                                )
                                val badgeContent by animateColorAsState(
                                    targetValue = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onPrimary
                                    },
                                    animationSpec = VidoMotion.fluidTween(180),
                                    label = "floating_nav_badge_fg"
                                )
                                val badgeCutout by animateColorAsState(
                                    targetValue = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLowest
                                    },
                                    animationSpec = VidoMotion.fluidTween(180),
                                    label = "floating_nav_badge_cutout"
                                )

                                Box(
                                    modifier = Modifier.width(34.dp).height(21.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label,
                                        tint = contentColor,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .graphicsLayer {
                                                scaleX = iconScale
                                                scaleY = iconScale
                                            }
                                    )

                                    if (dest.route == QueueRoute) {
                                        androidx.compose.animation.AnimatedVisibility(
                                            visible = activeDownloadCount > 0,
                                            enter = scaleIn(VidoMotion.fluidSpring()) + fadeIn(VidoMotion.fluidTween(180)),
                                            exit = scaleOut(VidoMotion.fluidTween(180)) + fadeOut(VidoMotion.fluidTween(180)),
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .offset(x = 1.dp, y = (-3).dp)
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .defaultMinSize(minWidth = 15.dp, minHeight = 15.dp)
                                                    .clip(CircleShape)
                                                    .background(badgeContainer, CircleShape)
                                                    .border(1.5.dp, badgeCutout, CircleShape)
                                                    .padding(horizontal = 3.dp)
                                            ) {
                                                AnimatedContent(
                                                    targetState = activeDownloadCount,
                                                    transitionSpec = {
                                                        (slideInVertically { -it } + fadeIn(VidoMotion.fluidTween(180)))
                                                            .togetherWith(slideOutVertically { it } + fadeOut(VidoMotion.fluidTween(180)))
                                                    },
                                                    label = "queue_badge_count"
                                                ) { countValue ->
                                                    Text(
                                                        text = if (countValue > 99) "99+" else "$countValue",
                                                        fontFamily = BodyFontFamily,
                                                        fontSize = 9.sp,
                                                        lineHeight = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = badgeContent
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Text(
                                    text = label,
                                    fontFamily = BodyFontFamily,
                                    fontSize = 10.5.sp,
                                    lineHeight = 12.sp,
                                    letterSpacing = 0.1.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = contentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
