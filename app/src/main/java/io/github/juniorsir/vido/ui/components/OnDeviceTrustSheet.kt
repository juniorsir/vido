package io.github.juniorsir.vido.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.juniorsir.vido.core.model.EngineState
import io.github.juniorsir.vido.core.util.MediaUtils
import io.github.juniorsir.vido.ui.theme.VidoMotion

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnDeviceTrustSheet(
    engineState: EngineState,
    pythonCacheBytes: Long,
    ffmpegCacheBytes: Long,
    activeDownloadCount: Int,
    onFreeFfmpeg: () -> Unit,
    onFreeAllRuntime: () -> Unit,
    onDismiss: () -> Unit,
    autoFreeFfmpeg: Boolean = false,
    onAutoFreeFfmpegChange: (Boolean) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val primaryAbi = (engineState.supportedAbis.firstOrNull()
        ?: Build.SUPPORTED_ABIS.firstOrNull()
        ?: "device").uppercase()
    val totalUnpackedBytes = pythonCacheBytes + ffmpegCacheBytes

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        contentWindowInsets = { WindowInsets.navigationBars }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("on_device_trust_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "100% On-Device Processing",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "No Vido server, proxy, or external computer sees your links, cookies, or saved files.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("on_device_sheet_close")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Card 1: On-Demand Local Modules
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "On-Demand Local Modules",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        MonoBadge(text = primaryAbi)
                    }

                    Text(
                        text = "Heavy tools stay compressed at 0 B after install and unpack locally only when your task actually needs them.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Module 1: Link Extractor
                    LocalModuleStatusRow(
                        title = "Link Extractor (yt-dlp · Python · JS)",
                        statusLabel = if (pythonCacheBytes > 0L) {
                            "Active · ${MediaUtils.formatBytes(pythonCacheBytes)}"
                        } else {
                            "Sleeping · 0 B"
                        },
                        isActive = pythonCacheBytes > 0L,
                        description = "Unpacks on your first link inspection or download. Bundled yt-dlp ${engineState.ytDlp.version ?: "engine"}."
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Module 2: Media Merger & Converter
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LocalModuleStatusRow(
                            title = "Media Merger & Tools (FFmpeg · FFprobe)",
                            statusLabel = if (ffmpegCacheBytes > 0L) {
                                "Active · ${MediaUtils.formatBytes(ffmpegCacheBytes)}"
                            } else {
                                "Not unpacked · 0 B"
                            },
                            isActive = ffmpegCacheBytes > 0L,
                            description = "Stays unextracted until you merge HD streams, convert audio, embed cover art/tags, or use Media Tools."
                        )

                        AnimatedVisibility(
                            visible = ffmpegCacheBytes > 0L,
                            enter = VidoMotion.smoothExpand(),
                            exit = VidoMotion.smoothCollapse()
                        ) {
                            OutlinedButton(
                                onClick = onFreeFfmpeg,
                                enabled = activeDownloadCount == 0,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("free_ffmpeg_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.size(8.dp))
                                Text("Free FFmpeg (${MediaUtils.formatBytes(ffmpegCacheBytes)})")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Auto-free FFmpeg after jobs",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Reclaims FFmpeg storage automatically when idle",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = autoFreeFfmpeg,
                                onCheckedChange = onAutoFreeFfmpegChange,
                                modifier = Modifier.testTag("sheet_auto_free_ffmpeg_switch")
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = totalUnpackedBytes > 0L,
                        enter = VidoMotion.smoothExpand(),
                        exit = VidoMotion.smoothCollapse()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            TextButton(
                                onClick = onFreeAllRuntime,
                                enabled = activeDownloadCount == 0,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("free_all_runtime_button")
                            ) {
                                Text("Reset all unpacked modules to 0 B (${MediaUtils.formatBytes(totalUnpackedBytes)})")
                            }
                            if (activeDownloadCount > 0) {
                                Text(
                                    text = "Pause or finish active downloads before freeing local modules.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Card 2: Zero-Server Network Ledger
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Where Connections Go",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    LedgerPointRow(
                        title = "Direct HTTPS to your link only",
                        detail = "Your device talks directly to the media site you paste. No developer server or relay sits in between."
                    )
                    LedgerPointRow(
                        title = "Public GitHub Releases only for updates",
                        detail = "Checks api.github.com only for yt-dlp updates or your configured GitHub repo. App updates from GitHub Releases are SHA-256 verified before install."
                    )
                    LedgerPointRow(
                        title = "No remote binary downloads or analytics",
                        detail = "Zero trackers, telemetry, or server uploads. All tools stay inside this signed app for Android security."
                    )
                    LedgerPointRow(
                        title = "Private backup-excluded cookie storage",
                        detail = "Optional cookies.txt entries stay inside Android private storage and are excluded from device backups."
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalModuleStatusRow(
    title: String,
    statusLabel: String,
    isActive: Boolean,
    description: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            MonoBadge(
                text = statusLabel,
                containerColor = if (isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = if (isActive) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun LedgerPointRow(
    title: String,
    detail: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
