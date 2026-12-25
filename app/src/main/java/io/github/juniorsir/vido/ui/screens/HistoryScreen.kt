package io.github.juniorsir.vido.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import io.github.juniorsir.vido.ui.theme.VidoIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.juniorsir.vido.R
import io.github.juniorsir.vido.core.model.MediaKind
import io.github.juniorsir.vido.core.util.MediaUtils
import io.github.juniorsir.vido.data.local.DownloadTaskEntity
import io.github.juniorsir.vido.ui.components.EmptyStateCard
import io.github.juniorsir.vido.ui.components.MonoBadge
import io.github.juniorsir.vido.ui.components.SectionHeader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.font.FontWeight
import io.github.juniorsir.vido.core.util.HistoryStatsCalculator
import io.github.juniorsir.vido.core.util.HistoryStatsSnapshot
import io.github.juniorsir.vido.ui.theme.VidoMotion
import io.github.juniorsir.vido.ui.theme.VidoStaggeredReveal

@Composable
fun HistoryScreen(
    items: List<DownloadTaskEntity>,
    onDelete: (DownloadTaskEntity, Boolean) -> Unit,
    onClearCompleted: () -> Unit,
    onGoHome: () -> Unit,
    modifier: Modifier = Modifier,
    activeQueue: List<DownloadTaskEntity> = emptyList(),
    runtimeCacheBytes: Long = 0L
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var filterTab by remember { mutableIntStateOf(0) } // 0=All, 1=Video, 2=Audio
    var pendingDelete by remember { mutableStateOf<DownloadTaskEntity?>(null) }

    val stats = remember(items, activeQueue, runtimeCacheBytes) {
        HistoryStatsCalculator.compute(
            historyItems = items,
            activeQueue = activeQueue,
            runtimeCacheBytes = runtimeCacheBytes
        )
    }

    val filtered = remember(items, searchQuery, filterTab) {
        val needle = searchQuery.trim().lowercase()
        items.filter { task ->
            val matchesFilter = when (filterTab) {
                1 -> task.mediaKind != MediaKind.AUDIO_ONLY && !MediaUtils.isAudioExtension(task.outputContainer)
                2 -> task.mediaKind == MediaKind.AUDIO_ONLY || MediaUtils.isAudioExtension(task.outputContainer)
                else -> true
            }
            val matchesQuery = needle.isEmpty() ||
                task.title.lowercase().contains(needle) ||
                task.outputFileName.lowercase().contains(needle)
            matchesFilter && matchesQuery
        }
    }

    pendingDelete?.let { task ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Remove Download") },
            text = { Text("Delete only the history record, or also delete the saved file from storage?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDelete(task, true)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) { Text("Delete File + Record") }
            },
            dismissButton = {
                TextButton(onClick = {
                    onDelete(task, false)
                    pendingDelete = null
                }) { Text("Record Only") }
            }
        )
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .testTag("history_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionHeader(
                    title = "History",
                    subtitle = if (items.isEmpty()) null else "${items.size} saved",
                    trailing = {
                        if (items.isNotEmpty()) {
                            TextButton(onClick = onClearCompleted, modifier = Modifier.testTag("clear_history_button")) {
                                Text("Clear")
                            }
                        }
                    }
                )
            }

            if (items.isNotEmpty() || stats.liveSpeedBytesPerSec > 0L) {
                item(key = "history_stats_card") {
                    HistoryStatsCard(stats = stats)
                }
            }

            if (items.isNotEmpty()) {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search saved media...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.primary) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.testTag("history_search_clear")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear search",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("history_search_input")
                    )
                }
                item {
                    val chipColors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = filterTab == 0, onClick = { filterTab = 0 }, colors = chipColors, border = null, label = { Text("All") })
                        FilterChip(selected = filterTab == 1, onClick = { filterTab = 1 }, colors = chipColors, border = null, label = { Text("Video") })
                        FilterChip(selected = filterTab == 2, onClick = { filterTab = 2 }, colors = chipColors, border = null, label = { Text("Audio") })
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "empty_history") {
                    VidoStaggeredReveal(index = 0, modifier = Modifier.animateItem()) {
                        EmptyStateCard(
                            illustrationRes = R.drawable.img_empty_history_mono_1798147495589,
                            lottieRes = R.raw.lottie_vido_empty_history,
                            title = stringResource(R.string.empty_history_title),
                            body = stringResource(R.string.empty_history_body),
                            action = {
                                Button(onClick = onGoHome, shape = RoundedCornerShape(14.dp)) {
                                    Text("Download Media")
                                }
                            }
                        )
                    }
                }
            } else {
                items(filtered, key = { it.id }, contentType = { "history_item" }) { task ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = VidoMotion.fluidTween(VidoMotion.DURATION_MEDIUM),
                                fadeOutSpec = VidoMotion.fluidTween(VidoMotion.DURATION_SHORT),
                                placementSpec = VidoMotion.fluidSpring()
                            )
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (!task.thumbnailUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = task.thumbnailUrl,
                                        contentDescription = task.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(width = 76.dp, height = 52.dp).clip(RoundedCornerShape(10.dp))
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = task.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Saved",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        MonoBadge(text = task.outputContainer.uppercase())
                                        MonoBadge(text = MediaUtils.formatBytes(task.finalSizeBytes ?: task.totalBytes))
                                    }
                                    if (!task.outputDisplayPath.isNullOrBlank()) {
                                        Text(
                                            text = task.outputDisplayPath,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!task.outputUri.isNullOrBlank()) {
                                    IconButton(onClick = {
                                        runCatching {
                                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                                setDataAndType(Uri.parse(task.outputUri), MediaUtils.mimeTypeForExtension(task.outputContainer))
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(intent)
                                        }
                                    }) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.action_open))
                                    }
                                    IconButton(onClick = {
                                        runCatching {
                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                type = MediaUtils.mimeTypeForExtension(task.outputContainer)
                                                putExtra(Intent.EXTRA_STREAM, Uri.parse(task.outputUri))
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(intent, task.title))
                                        }
                                    }) {
                                        Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.action_share))
                                    }
                                }
                                IconButton(onClick = { pendingDelete = task }) {
                                    Icon(
                                        VidoIcons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.action_delete),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun HistoryStatsCard(stats: HistoryStatsSnapshot) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_stats_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatMetricColumn(
                    label = "Saved",
                    value = stats.totalSavedFiles.toString(),
                    caption = "${stats.videoCount} video · ${stats.audioCount} audio",
                    modifier = Modifier.weight(1f)
                )
                StatMetricColumn(
                    label = "Media Size",
                    value = MediaUtils.formatBytes(stats.totalStorageBytes),
                    caption = if (stats.runtimeCacheBytes > 0L) {
                        "+ ${MediaUtils.formatBytes(stats.runtimeCacheBytes)} cache"
                    } else {
                        "Avg ${MediaUtils.formatBytes(stats.averageFileBytes)}"
                    },
                    modifier = Modifier.weight(1f)
                )
                StatMetricColumn(
                    label = if (stats.liveSpeedBytesPerSec > 0L) "Live Speed" else "Top Format",
                    value = if (stats.liveSpeedBytesPerSec > 0L) {
                        MediaUtils.formatSpeed(stats.liveSpeedBytesPerSec)
                    } else {
                        stats.topFormats.firstOrNull()?.label ?: "—"
                    },
                    caption = if (stats.liveSpeedBytesPerSec > 0L) {
                        "${stats.activeDownloadingCount} active"
                    } else {
                        stats.topFormats.firstOrNull()?.let { "${it.count} files" } ?: "No files"
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            if (stats.topFormats.isNotEmpty() && stats.totalSavedFiles > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val segmentAlphas = listOf(1.0f, 0.65f, 0.4f, 0.22f)
                        stats.topFormats.forEachIndexed { idx, fmt ->
                            val frac = (fmt.count.toFloat() / stats.totalSavedFiles.coerceAtLeast(1))
                                .coerceAtLeast(0.04f)
                            Box(
                                modifier = Modifier
                                    .weight(frac)
                                    .height(6.dp)
                                    .background(
                                        MaterialTheme.colorScheme.primary.copy(
                                            alpha = segmentAlphas.getOrElse(idx) { 0.2f }
                                        )
                                    )
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        stats.topFormats.forEach { fmt ->
                            MonoBadge(text = "${fmt.label} · ${fmt.count}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMetricColumn(
    label: String,
    value: String,
    caption: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = caption,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
