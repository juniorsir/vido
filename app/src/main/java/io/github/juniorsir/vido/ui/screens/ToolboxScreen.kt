package io.github.juniorsir.vido.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import io.github.juniorsir.vido.ui.theme.VidoIcons
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.juniorsir.vido.R
import io.github.juniorsir.vido.core.model.EngineState
import io.github.juniorsir.vido.core.util.MediaUtils
import io.github.juniorsir.vido.ui.components.ActionIconBadge
import io.github.juniorsir.vido.ui.components.MonoBadge
import io.github.juniorsir.vido.ui.state.ToolboxUiState
import io.github.juniorsir.vido.ui.theme.LocalVidoStatusColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolboxScreen(
    uiState: ToolboxUiState,
    engineState: EngineState,
    onBack: () -> Unit,
    onImportUri: (Uri) -> Unit,
    onExtractAudio: (String) -> Unit,
    onRemux: (String) -> Unit,
    onStripMetadata: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val statusColors = LocalVidoStatusColors.current
    val caps = engineState.capabilities

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let(onImportUri) }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onImportUri) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 760.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("toolbox_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Media Tools", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Convert, extract audio & clean tags",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {

            // Zero-permission media selection card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = uiState.selectedDisplayName ?: "No local media selected",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!uiState.statusMessage.isNullOrBlank()) {
                            Text(
                                text = uiState.statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("toolbox_pick_video")
                            ) {
                                Icon(VidoIcons.Rounded.VideoLibrary, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Video Picker")
                            }
                            OutlinedButton(
                                onClick = { openDocLauncher.launch(arrayOf("video/*", "audio/*")) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("toolbox_open_doc")
                            ) {
                                Icon(VidoIcons.Rounded.FolderOpen, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Audio / File")
                            }
                        }

                        if (uiState.isProbing || uiState.isProcessing) {
                            Spacer(Modifier.height(4.dp))
                            if (uiState.isProcessing && uiState.progressPercent > 0f) {
                                LinearProgressIndicator(
                                    progress = { (uiState.progressPercent / 100f).coerceIn(0f, 1f) },
                                    color = statusColors.merging,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp))
                                )
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = statusColors.merging)
                                    Text("Processing...", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }

                        AnimatedVisibility(visible = !uiState.errorMessage.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground)
                            ) {
                                Text(
                                    text = uiState.errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        AnimatedVisibility(visible = !uiState.lastOutputPath.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Saved: ${uiState.lastOutputPath}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (!uiState.lastOutputUri.isNullOrBlank()) {
                                        OutlinedButton(onClick = {
                                            runCatching {
                                                val ext = uiState.lastOutputExt
                                                    ?: uiState.lastOutputPath?.substringAfterLast('.', "").orEmpty()
                                                val mimeType = if (ext.isNotBlank()) {
                                                    MediaUtils.mimeTypeForExtension(ext)
                                                } else {
                                                    "*/*"
                                                }
                                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                                    setDataAndType(Uri.parse(uiState.lastOutputUri), mimeType)
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(intent)
                                            }
                                        }) {
                                            Icon(Icons.Rounded.PlayArrow, null, Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.action_open))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // FFprobe Metadata Output Card
            uiState.probeInfo?.let { probe ->
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("FFprobe Stream Report", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                MonoBadge(text = probe.formatName.uppercase())
                                MonoBadge(text = MediaUtils.formatDuration(probe.durationSeconds?.toLong()))
                                MonoBadge(text = MediaUtils.formatBytes(probe.sizeBytes))
                            }
                            probe.streams.forEach { stream ->
                                val detail = buildString {
                                    append("Stream #${stream.index} · ${stream.codecType.uppercase()} (${stream.codecName})")
                                    if (stream.width != null && stream.height != null) append(" · ${stream.width}x${stream.height}")
                                    if (!stream.sampleRate.isNullOrBlank()) append(" · ${stream.sampleRate} Hz")
                                    if (stream.channels != null) append(" · ${stream.channels}ch")
                                    if (!stream.language.isNullOrBlank()) append(" · ${stream.language}")
                                }
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Extract Audio Card
            item {
                val actionsEnabled = uiState.selectedFile != null && !uiState.isProcessing
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ActionIconBadge(VidoIcons.Rounded.Audiotrack, MaterialTheme.colorScheme.primary)
                            Column {
                                Text("Extract Audio", style = MaterialTheme.typography.titleMedium)
                                Text("Save audio track from a selected video", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val targets = listOf(
                                "m4a" to (caps.supportsAac || caps.encoders.isEmpty()),
                                "mp3" to (caps.supportsMp3 || caps.encoders.isEmpty()),
                                "opus" to (caps.supportsOpus || caps.encoders.isEmpty()),
                                "flac" to (caps.supportsFlac || caps.encoders.isEmpty()),
                                "wav" to (caps.supportsWav || caps.encoders.isEmpty())
                            )
                            targets.forEach { (fmt, supported) ->
                                OutlinedButton(
                                    enabled = actionsEnabled && supported,
                                    onClick = { onExtractAudio(fmt) },
                                    shape = RoundedCornerShape(12.dp)
                                ) { Text(fmt.uppercase()) }
                            }
                        }
                    }
                }
            }

            // Remux Stream Copy Card
            item {
                val actionsEnabled = uiState.selectedFile != null && !uiState.isProcessing
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ActionIconBadge(VidoIcons.Rounded.SwapHoriz, MaterialTheme.colorScheme.tertiary)
                            Column {
                                Text("Change Container", style = MaterialTheme.typography.titleMedium)
                                Text("Switch format without losing quality", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("mp4" to (caps.supportsMp4 || caps.muxers.isEmpty()), "mkv" to (caps.supportsMkv || caps.muxers.isEmpty()), "webm" to (caps.supportsWebm || caps.muxers.isEmpty())).forEach { (fmt, ok) ->
                                OutlinedButton(
                                    enabled = actionsEnabled && ok,
                                    onClick = { onRemux(fmt) },
                                    shape = RoundedCornerShape(12.dp)
                                ) { Text(fmt.uppercase()) }
                            }
                        }
                    }
                }
            }

            // Metadata Clean Card
            item {
                val actionsEnabled = uiState.selectedFile != null && !uiState.isProcessing
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                            ActionIconBadge(VidoIcons.Rounded.CleaningServices, statusColors.warning)
                            Column {
                                Text("Clean Tags", style = MaterialTheme.typography.titleMedium)
                                Text("Remove embedded file metadata", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        OutlinedButton(
                            enabled = actionsEnabled,
                            onClick = onStripMetadata,
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Run") }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
        }
    }
}
