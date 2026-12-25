package io.github.juniorsir.vido.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class VidoStatusColors(
    val success: Color,
    val successDark: Color,
    val successDeep: Color,
    val warning: Color,
    val attention: Color,
    val goldAccent: Color,
    val merging: Color,
    val paused: Color
)

val LocalVidoStatusColors = staticCompositionLocalOf {
    VidoStatusColors(
        success = SolidBlack,
        successDark = Charcoal,
        successDeep = SolidBlack,
        warning = SlateGray,
        attention = Charcoal,
        goldAccent = Charcoal,
        merging = MidCharcoal,
        paused = MutedGray
    )
}

private val MonochromeLightColorScheme = lightColorScheme(
    primary = SolidBlack,
    onPrimary = PureWhite,
    primaryContainer = SoftGrayHigh,
    onPrimaryContainer = SolidBlack,
    secondary = Charcoal,
    onSecondary = PureWhite,
    secondaryContainer = SoftGrayHigh,
    onSecondaryContainer = SolidBlack,
    tertiary = MidCharcoal,
    onTertiary = PureWhite,
    tertiaryContainer = SoftGrayHigh,
    onTertiaryContainer = SolidBlack,
    background = PureWhite,
    onBackground = SolidBlack,
    surface = OffWhiteSurface,
    onSurface = SolidBlack,
    surfaceVariant = SoftGrayHigh,
    onSurfaceVariant = SlateGray,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = OffWhiteSurface,
    surfaceContainer = LightGrayCard,
    surfaceContainerHigh = SoftGrayHigh,
    surfaceContainerHighest = TrackGrayHighest,
    outline = InputBorder,
    outlineVariant = HairlineBorder,
    error = ErrorInk,
    onError = PureWhite,
    errorContainer = ErrorContainerMono,
    onErrorContainer = OnErrorContainerMono
)

private val VidoShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VidoTheme(
    content: @Composable () -> Unit
) {
    val statusColors = VidoStatusColors(
        success = SolidBlack,
        successDark = Charcoal,
        successDeep = SolidBlack,
        warning = SlateGray,
        attention = Charcoal,
        goldAccent = Charcoal,
        merging = MidCharcoal,
        paused = MutedGray
    )

    CompositionLocalProvider(LocalVidoStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = MonochromeLightColorScheme,
            typography = VidoTypography,
            shapes = VidoShapes,
            content = content
        )
    }
}
