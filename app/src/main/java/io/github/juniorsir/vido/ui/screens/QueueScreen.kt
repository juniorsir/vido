package io.github.juniorsir.vido.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import io.github.juniorsir.vido.ui.theme.VidoIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.juniorsir.vido.R
import io.github.juniorsir.vido.core.model.DownloadStatus
import io.github.juniorsir.vido.core.util.MediaUtils
import io.github.juniorsir.vido.data.local.DownloadTaskEntity
import io.github.juniorsir.vido.engine.YtDlpManager
import io.github.juniorsir.vido.ui.components.EmptyStateCard
import io.github.juniorsir.vido.ui.components.MonoBadge
import io.github.juniorsir.vido.ui.components.SectionHeader
import io.github.juniorsir.vido.ui.theme.LocalVidoStatusColors
import io.github.juniorsir.vido.ui.theme.VidoMotion
import io.github.juniorsir.vido.ui.theme.VidoStaggeredReveal

@Composable
fun QueueScreen(
    tasks: List<DownloadTaskEntity>,
    onPause: (String) -> Unit,
    onResumeOrRetry: (String) -> Unit,
    onCancel: (String) -> Unit,
    onGoHome: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenAuthSettings: () -> Unit = {},
    onBuildTechnicalReport: () -> String = { "" }
) {
    val clipboard = LocalClipboardManager.current
    var showTechnicalDetails by remember { mutableStateOf(false) }
    var technicalReportText by remember { mutableStateOf("") }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                val activeCount = tasks.count { it.status.isActive }
                SectionHeader(
                    title = "Queue",
                    subtitle = if (tasks.isEmpty()) null else "$activeCount active · ${tasks.size} total"
                )
            }

            if (tasks.isEmpty()) {
                item(key = "empty_queue") {
                    VidoStaggeredReveal(index = 0, modifier = Modifier.animateItem()) {
                        EmptyStateCard(
                            illustrationRes = R.drawable.img_empty_queue_mono_1798147495544,
                            lottieRes = R.raw.lottie_vido_empty_queue,
                            title = stringResource(R.string.empty_queue_title),
                            body = stringResource(R.string.empty_queue_body),
                            action = {
                                Button(
                                    onClick = onGoHome,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("empty_queue_go_home")
                                ) {
                                    Text("Add URL")
                                }
                            }
                        )
                    }
                }
            } else {
                items(tasks, key = { it.id }, contentType = { "queue_task" }) { task ->
                    QueueTaskCard(
                        task = task,
                        onPause = { onPause(task.id) },
                        onResumeOrRetry = { onResumeOrRetry(task.id) },
                        onCancel = { onCancel(task.id) },
                        onOpenAuthSettings = onOpenAuthSettings,
                        onShowTechnicalDetails = {
                            val report = onBuildTechnicalReport()
                            technicalReportText = buildString {
                                if (!task.errorMessage.isNullOrBlank()) {
                                    appendLine("Task error: ${task.errorMessage}")
                                    appendLine()
                                }
                                append(report)
                            }.trim()
                            showTechnicalDetails = true
                        },
                        modifier = Modifier.animateItem(
                            fadeInSpec = VidoMotion.fluidTween(VidoMotion.DURATION_MEDIUM),
                            fadeOutSpec = VidoMotion.fluidTween(VidoMotion.DURATION_SHORT),
                            placementSpec = VidoMotion.fluidSpring()
                        )
                    )
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showTechnicalDetails) {
        AlertDialog(
            onDismissRequest = { showTechnicalDetails = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            title = {
                Text(
                    text = "Technical details",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = technicalReportText.ifBlank { "No diagnostic log entries recorded yet." },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showTechnicalDetails = false },
                    modifier = Modifier.testTag("queue_tech_details_close")
                ) {
                    Text("Close")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(technicalReportText))
                        showTechnicalDetails = false
                    },
                    modifier = Modifier.testTag("queue_tech_details_copy")
                ) {
                    Text("Copy")
                }
            }
        )
    }
}

@Composable
private fun QueueTaskCard(
    task: DownloadTaskEntity,
    onPause: () -> Unit,
    onResumeOrRetry: () -> Unit,
    onCancel: () -> Unit,
    onOpenAuthSettings: () -> Unit,
    onShowTechnicalDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalVidoStatusColors.current
    val stageColor = when (task.status) {
        DownloadStatus.DOWNLOADING, DownloadStatus.FETCHING -> MaterialTheme.colorScheme.primary
        DownloadStatus.MERGING, DownloadStatus.CONVERTING, DownloadStatus.PUBLISHING -> statusColors.merging
        DownloadStatus.PAUSED -> statusColors.paused
        DownloadStatus.FAILED -> MaterialTheme.colorScheme.error
        DownloadStatus.COMPLETED -> statusColors.success
        else -> statusColors.warning
    }

    val safePercent = if (task.progressPercent.isFinite()) task.progressPercent else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = (safePercent / 100f).coerceIn(0f, 1f),
        animationSpec = VidoMotion.fluidTween(VidoMotion.DURATION_LONG),
        label = "queue_progress"
    )

    val isFailed = task.status == DownloadStatus.FAILED
    val isVerificationError = isFailed && YtDlpManager.isYouTubeBotCheckError(task.errorMessage)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("queue_item_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!task.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = task.thumbnailUrl,
                        contentDescription = task.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 76.dp, height = 52.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AnimatedContent(
                            targetState = task.status,
                            transitionSpec = {
                                fadeIn(VidoMotion.fluidTween(200))
                                    .togetherWith(fadeOut(VidoMotion.fluidTween(180)))
                            },
                            label = "queue_status_badge"
                        ) { status ->
                            val (badgeBg, badgeFg, badgeBorder) = when (status) {
                                DownloadStatus.COMPLETED, DownloadStatus.DOWNLOADING, DownloadStatus.FETCHING ->
                                    Triple(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary, null)
                                DownloadStatus.FAILED ->
                                    Triple(MaterialTheme.colorScheme.surfaceContainerLowest, MaterialTheme.colorScheme.onBackground, BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground))
                                else ->
                                    Triple(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface, null)
                            }
                            MonoBadge(
                                text = status.name,
                                containerColor = badgeBg,
                                contentColor = badgeFg,
                                border = badgeBorder
                            )
                        }
                        MonoBadge(text = "${task.qualityLabel} · ${task.outputContainer.uppercase()}")
                        if (task.status.isActive) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onSurface,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            if (isFailed) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            ) {
                                Icon(
                                    imageVector = VidoIcons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (isVerificationError) "Verification required" else "Download failed",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = task.errorMessage?.takeIf { it.isNotBlank() }
                                        ?: "Download could not be completed.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (isVerificationError) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onResumeOrRetry,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("retry_task_button")
                                ) {
                                    Text("Retry")
                                }
                                OutlinedButton(
                                    onClick = onOpenAuthSettings,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("queue_auth_settings_button")
                                ) {
                                    Text("Auth settings", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = onShowTechnicalDetails,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("queue_technical_details_button")
                                ) {
                                    Text(
                                        text = "Technical details",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(
                                    onClick = onCancel,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("cancel_task_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_cancel),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = onResumeOrRetry,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("retry_task_button")
                                ) {
                                    Text(stringResource(R.string.action_retry))
                                }
                                TextButton(
                                    onClick = onShowTechnicalDetails,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("queue_technical_details_button")
                                ) {
                                    Text(
                                        text = "Details",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = onCancel,
                                    modifier = Modifier.testTag("cancel_task_button")
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_cancel))
                                }
                            }
                        }
                    }
                }
            } else {
                if (task.status == DownloadStatus.MERGING || task.status == DownloadStatus.CONVERTING || task.status == DownloadStatus.PUBLISHING) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = stageColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        gapSize = 0.dp
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = stageColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        gapSize = 0.dp,
                        drawStopIndicator = {}
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val bytesLine = "${MediaUtils.formatBytes(task.downloadedBytes)} / ${MediaUtils.formatBytes(task.totalBytes)}"
                        Text(
                            text = "${safePercent.toInt()}% · $bytesLine",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val speedLine = if (task.status.isActive) {
                            "${MediaUtils.formatSpeed(task.speedBytesPerSec)} · ETA ${MediaUtils.formatEta(task.etaSeconds)}"
                        } else {
                            task.errorMessage ?: task.codecSummary
                        }
                        Text(
                            text = speedLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when (task.status) {
                            DownloadStatus.DOWNLOADING, DownloadStatus.FETCHING -> {
                                IconButton(onClick = onPause, modifier = Modifier.testTag("pause_task_button")) {
                                    Icon(VidoIcons.Rounded.Pause, contentDescription = stringResource(R.string.action_pause))
                                }
                            }
                            DownloadStatus.PAUSED -> {
                                IconButton(onClick = onResumeOrRetry, modifier = Modifier.testTag("resume_task_button")) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.action_resume))
                                }
                            }
                            else -> Unit
                        }
                        IconButton(onClick = onCancel, modifier = Modifier.testTag("cancel_task_button")) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_cancel))
                        }
                    }
                }
            }
        }
    }
}
