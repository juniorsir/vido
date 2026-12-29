package io.github.juniorsir.vido.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import io.github.juniorsir.vido.core.model.AppReleaseState
import io.github.juniorsir.vido.core.model.AppUpdateInstallState
import io.github.juniorsir.vido.core.model.GitHubAppRelease
import io.github.juniorsir.vido.core.model.UpdateCheckResult
import io.github.juniorsir.vido.core.util.MediaUtils
import io.github.juniorsir.vido.ui.theme.VidoIcons
import io.github.juniorsir.vido.ui.theme.VidoMotion

/**
 * Minimal non-dismissible popup handling app updates, engine updates, or both together.
 * Idle state shows only the icon, title, compact version pill, and a single primary button.
 */
@Composable
fun UnifiedUpdateDialog(
    appUpdate: AppReleaseState.UpdateAvailable?,
    appInstallState: AppUpdateInstallState,
    engineCandidate: UpdateCheckResult.UpdateAvailable?,
    engineUpdateState: UpdateCheckResult,
    canInstallUnknownApps: Boolean = true,
    appInstallError: String? = null,
    onUpdateApp: (GitHubAppRelease) -> Unit,
    onInstallVerifiedApk: (String) -> Unit,
    onOpenReleasePage: (() -> Unit)? = null,
    onContinueAnyway: (() -> Unit)? = null,
    onUpdateEngine: () -> Unit,
    onRestartApp: (() -> Unit)? = null
) {
    val showApp = appUpdate != null
    val showEngine = engineCandidate != null && (
        engineUpdateState is UpdateCheckResult.UpdateAvailable ||
            engineUpdateState is UpdateCheckResult.Updating ||
            engineUpdateState is UpdateCheckResult.Updated ||
            engineUpdateState is UpdateCheckResult.Failed
        )
    if (!showApp && !showEngine) return

    val bothAvailable = showApp && showEngine
    val engineUpdating = showEngine && engineUpdateState is UpdateCheckResult.Updating
    val engineUpdated = showEngine && engineUpdateState is UpdateCheckResult.Updated
    val engineError = (engineUpdateState as? UpdateCheckResult.Failed)?.error.takeIf { showEngine }

    val appBusy = showApp && (
        appInstallState is AppUpdateInstallState.Downloading ||
            appInstallState is AppUpdateInstallState.Verifying
        )
    val blockingEngineRestart = !showApp && engineUpdated
    val anyBusy = appBusy || engineUpdating || blockingEngineRestart

    val dialogTestTag = when {
        bothAvailable -> "unified_update_dialog"
        showApp -> "app_update_prompt_dialog"
        else -> "forced_update_dialog"
    }

    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val dialogAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = VidoMotion.fluidTween(VidoMotion.DURATION_MEDIUM),
        label = "unified_update_dialog_alpha"
    )
    val dialogScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.94f,
        animationSpec = VidoMotion.fluidSpring(),
        label = "unified_update_dialog_scale"
    )

    Dialog(
        onDismissRequest = { /* Mandatory update — cannot dismiss */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = dialogAlpha
                    scaleX = dialogScale
                    scaleY = dialogScale
                }
                .testTag(dialogTestTag)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ActionIconBadge(
                    icon = VidoIcons.Rounded.SystemUpdate,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    containerColor = MaterialTheme.colorScheme.primary
                )

                Spacer(Modifier.height(16.dp))

                Text(
                    text = when {
                        blockingEngineRestart -> "Update Complete"
                        anyBusy -> "Updating Vido"
                        bothAvailable -> stringResource(R.string.update_unified_title)
                        else -> stringResource(R.string.app_update_dialog_title)
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(10.dp))

                if (showApp && appUpdate != null) {
                    val release = appUpdate.release
                    val versionSummary = remember(appUpdate.currentVersion, release.tagName, release.apkSizeBytes, bothAvailable) {
                        val sizeBytes = release.apkSizeBytes
                        val base = if (sizeBytes != null && sizeBytes > 0L) {
                            "v${appUpdate.currentVersion} → ${release.tagName} · ${MediaUtils.formatBytes(sizeBytes)}"
                        } else {
                            "v${appUpdate.currentVersion} → ${release.tagName}"
                        }
                        if (bothAvailable) "$base · + Engine" else base
                    }
                    MonoBadge(text = versionSummary)
                } else {
                    MonoBadge(text = stringResource(R.string.update_unified_engine_badge))
                }

                // Only show status/progress/error content when not in clean idle state
                val hasActiveFeedback = engineUpdating ||
                    blockingEngineRestart ||
                    (showApp && appInstallState !is AppUpdateInstallState.Idle) ||
                    (!showApp && engineError != null)

                if (hasActiveFeedback) {
                    Spacer(Modifier.height(16.dp))
                    when {
                        engineUpdating && engineUpdateState is UpdateCheckResult.Updating -> {
                            MinimalIndeterminateProgress(label = engineUpdateState.stage)
                        }
                        blockingEngineRestart -> {
                            Text(
                                text = "Tap below to restart Vido.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                        showApp && appInstallState !is AppUpdateInstallState.Idle -> {
                            AppUpdateFeedbackSection(
                                installState = appInstallState,
                                canInstallUnknownApps = canInstallUnknownApps,
                                installError = appInstallError
                            )
                        }
                        engineError != null -> {
                            MinimalErrorBanner(message = engineError)
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))

                // Single primary action button for all update types
                if (showApp && appUpdate != null) {
                    val release = appUpdate.release
                    val hasDirectApk = !release.apkDownloadUrl.isNullOrBlank()
                    val isFailure = appInstallState is AppUpdateInstallState.Failed ||
                        appInstallState is AppUpdateInstallState.VerificationFailed

                    when {
                        engineUpdating -> {
                            Button(
                                onClick = {},
                                enabled = false,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("app_update_download_button")
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text("Updating engine…")
                            }
                        }

                        appInstallState is AppUpdateInstallState.Verified -> {
                            val openReleaseAction = if (appInstallError != null && onOpenReleasePage != null) {
                                onOpenReleasePage
                            } else {
                                null
                            }
                            Button(
                                enabled = true,
                                onClick = {
                                    if (openReleaseAction != null) openReleaseAction()
                                    else onInstallVerifiedApk(appInstallState.apkFilePath)
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("app_update_install_verified_button")
                            ) {
                                Text(
                                    when {
                                        openReleaseAction != null -> stringResource(R.string.app_update_open_release_page)
                                        canInstallUnknownApps -> stringResource(R.string.app_update_install_verified)
                                        else -> stringResource(R.string.app_update_allow_install_button)
                                    }
                                )
                            }
                            if (openReleaseAction != null && onContinueAnyway != null) {
                                Spacer(Modifier.height(6.dp))
                                TextButton(
                                    onClick = onContinueAnyway,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("app_update_continue_anyway_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.app_update_continue_anyway),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        appInstallState is AppUpdateInstallState.Downloading ||
                            appInstallState is AppUpdateInstallState.Verifying -> {
                            Button(
                                onClick = {},
                                enabled = false,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    if (appInstallState is AppUpdateInstallState.Verifying) "Verifying…" else "Downloading…"
                                )
                            }
                        }

                        else -> {
                            Button(
                                enabled = true,
                                onClick = { onUpdateApp(release) },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("app_update_download_button")
                            ) {
                                Text(
                                    when {
                                        isFailure -> stringResource(R.string.app_update_retry)
                                        bothAvailable -> stringResource(R.string.update_unified_all_action)
                                        hasDirectApk -> stringResource(R.string.app_update_now)
                                        else -> stringResource(R.string.app_update_open_release_page)
                                    }
                                )
                            }
                        }
                    }
                } else if (showEngine) {
                    var allowManualRestart by remember(engineUpdated) { mutableStateOf(false) }
                    if (engineUpdated) {
                        LaunchedEffect(engineUpdated) {
                            kotlinx.coroutines.delay(1500L)
                            allowManualRestart = true
                        }
                    }
                    val engineButtonEnabled = !engineUpdating && (!engineUpdated || allowManualRestart)
                    Button(
                        enabled = engineButtonEnabled,
                        onClick = {
                            if (engineUpdated && onRestartApp != null) {
                                onRestartApp()
                            } else if (engineUpdated) {
                                onUpdateEngine()
                            } else {
                                onUpdateEngine()
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("unified_update_button")
                    ) {
                        when {
                            engineUpdated && allowManualRestart -> {
                                Text("Restart Now")
                            }
                            engineUpdating || engineUpdated -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(if (engineUpdated) "Restarting…" else "Updating…")
                            }
                            else -> {
                                Text(
                                    if (engineError != null) stringResource(R.string.app_update_retry)
                                    else stringResource(R.string.app_update_now)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimalIndeterminateProgress(label: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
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
}

@Composable
private fun MinimalErrorBanner(message: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        )
    }
}

@Composable
private fun AppUpdateFeedbackSection(
    installState: AppUpdateInstallState,
    canInstallUnknownApps: Boolean,
    installError: String?
) {
    when (installState) {
        AppUpdateInstallState.Idle -> Unit

        is AppUpdateInstallState.Downloading -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("app_update_downloading_card"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Downloading update…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (installState.progressPercent > 0) "${installState.progressPercent}%"
                        else MediaUtils.formatBytes(installState.downloadedBytes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (installState.totalBytes != null && installState.totalBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { (installState.progressPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }
        }

        is AppUpdateInstallState.Verifying -> {
            Row(
                modifier = Modifier
                    .padding(vertical = 2.dp)
                    .testTag("app_update_verifying_card"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp
                )
                Text(
                    text = "Verifying download…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        is AppUpdateInstallState.Verified -> {
            if (installError != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("app_update_install_error_card")
                ) {
                    Text(
                        text = installError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                }
            } else {
                Row(
                    modifier = Modifier.testTag("app_update_verified_card"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Verified",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Verified · Ready to install",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (!canInstallUnknownApps) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_update_unknown_apps_hint")
                    ) {
                        Text(
                            text = stringResource(R.string.app_update_unknown_apps_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }

        is AppUpdateInstallState.VerificationFailed -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("app_update_verify_failed_card")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = "Verification failed",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Verification failed",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    Text(
                        text = installState.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        is AppUpdateInstallState.Failed -> {
            MinimalErrorBanner(message = installState.message)
        }
    }
}
