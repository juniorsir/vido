package io.github.juniorsir.vido.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.juniorsir.vido.R
import io.github.juniorsir.vido.core.model.UpdateCheckResult
import io.github.juniorsir.vido.ui.theme.VidoIcons
import io.github.juniorsir.vido.ui.theme.VidoMotion

/**
 * Non-dismissible mandatory engine-update dialog matching [AppUpdatePromptDialog].
 * Single unified action button updates the engine and triggers an automatic app restart.
 */
@Composable
fun ForcedUpdateDialog(
    candidate: UpdateCheckResult.UpdateAvailable?,
    updateState: UpdateCheckResult,
    onUpdateClick: () -> Unit
) {
    if (candidate == null) return
    val shouldShow = updateState is UpdateCheckResult.UpdateAvailable ||
        updateState is UpdateCheckResult.Updating ||
        updateState is UpdateCheckResult.Updated ||
        updateState is UpdateCheckResult.Failed
    if (!shouldShow) return

    val isUpdating = updateState is UpdateCheckResult.Updating
    val isUpdated = updateState is UpdateCheckResult.Updated
    val errorText = (updateState as? UpdateCheckResult.Failed)?.error

    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val dialogAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = VidoMotion.fluidTween(VidoMotion.DURATION_MEDIUM),
        label = "update_dialog_alpha"
    )
    val dialogScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.94f,
        animationSpec = VidoMotion.fluidSpring(),
        label = "update_dialog_scale"
    )

    Dialog(
        onDismissRequest = { /* Mandatory update — cannot dismiss */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = dialogAlpha
                    scaleX = dialogScale
                    scaleY = dialogScale
                }
                .testTag("forced_update_dialog")
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ActionIconBadge(
                    icon = VidoIcons.Rounded.SystemUpdate,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    containerColor = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = when {
                        isUpdated -> "Update Complete"
                        isUpdating -> "Updating Vido"
                        else -> stringResource(R.string.app_update_dialog_title)
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                when {
                    isUpdated -> {
                        Text(
                            text = "Restarting app to apply the update…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                    isUpdating -> {
                        Text(
                            text = updateState.stage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    }
                    errorText != null -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    else -> {
                        Text(
                            text = "A newer engine update is required to continue. Vido will restart automatically once finished.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                Button(
                    enabled = !isUpdating && !isUpdated,
                    onClick = onUpdateClick,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("unified_update_button")
                ) {
                    if (isUpdating || isUpdated) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(if (isUpdated) "Restarting…" else "Updating…")
                    } else {
                        Text(
                            if (errorText != null) stringResource(R.string.app_update_retry)
                            else stringResource(R.string.app_update_now)
                        )
                    }
                }
            }
        }
    }
}
