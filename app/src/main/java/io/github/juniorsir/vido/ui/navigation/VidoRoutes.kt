package io.github.juniorsir.vido.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.juniorsir.vido.R
import io.github.juniorsir.vido.ui.theme.VidoIcons
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object FormatSelectionRoute
@Serializable data object AllFormatsRoute
@Serializable data object StreamPlayerRoute
@Serializable data object QueueRoute
@Serializable data object HistoryRoute
@Serializable data object ToolboxRoute
@Serializable data object SettingsRoute
@Serializable data object CookieSignInRoute
@Serializable data object TermsRoute

data class TopLevelDestination(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

val primaryDestinations = listOf(
    TopLevelDestination(HomeRoute, R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    TopLevelDestination(QueueRoute, R.string.nav_queue, VidoIcons.Rounded.Download, VidoIcons.Outlined.Download, "nav_queue"),
    TopLevelDestination(HistoryRoute, R.string.nav_history, VidoIcons.Rounded.History, VidoIcons.Outlined.History, "nav_history"),
    TopLevelDestination(SettingsRoute, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
)
