package io.github.juniorsir.vido.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import io.github.juniorsir.vido.ui.theme.VidoIcons
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.juniorsir.vido.R
import io.github.juniorsir.vido.core.model.AppPreferences
import io.github.juniorsir.vido.core.model.FfmpegCapabilities
import io.github.juniorsir.vido.core.model.FormatOption
import io.github.juniorsir.vido.core.model.MediaKind
import io.github.juniorsir.vido.core.model.MediaMetadata
import io.github.juniorsir.vido.core.model.SponsorBlockCategory
import io.github.juniorsir.vido.core.util.FormatCurator
import io.github.juniorsir.vido.core.util.MediaUtils
import io.github.juniorsir.vido.ui.components.MonoBadge
import io.github.juniorsir.vido.ui.theme.VidoMotion

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AllFormatsScreen(
    metadata: MediaMetadata?,
    preferences: AppPreferences,
    capabilities: FfmpegCapabilities,
    onBack: () -> Unit,
    onEnqueueSingle: (
        metadata: MediaMetadata,
        mediaKind: MediaKind,
        videoFormat: FormatOption?,
        audioFormat: FormatOption?,
        outputContainer: String,
        filenameBase: String,
        downloadSubtitles: Boolean,
        subtitleLang: String?,
        embedMetadata: Boolean,
        embedThumbnail: Boolean,
        preferStreamCopy: Boolean,
        sponsorBlockCategories: Set<SponsorBlockCategory>
    ) -> Unit,
    onGoToQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    if (metadata == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("No media inspected yet", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onBack) { Text("Back") }
        }
        return
    }

    val combined = metadata.combinedFormats
    val videoOnly = metadata.videoOnlyFormats
    val audioOnly = metadata.audioOnlyFormats

    var selectedTab by remember(metadata.id) {
        mutableIntStateOf(
            when {
                videoOnly.isNotEmpty() -> 0
                combined.isNotEmpty() -> 1
                else -> 2
            }
        )
    }
    var selectedVideo by remember(metadata.id) {
        mutableStateOf(videoOnly.firstOrNull() ?: combined.firstOrNull())
    }
    var selectedCombined by remember(metadata.id) {
        mutableStateOf(combined.firstOrNull())
    }
    var selectedAudio by remember(metadata.id) {
        mutableStateOf(audioOnly.firstOrNull())
    }

    var videoContainer by remember(metadata.id) { mutableStateOf(preferences.defaultVideoContainer) }
    var audioContainer by remember(metadata.id) { mutableStateOf(preferences.defaultAudioFormat) }
    var embedMetadata by remember(metadata.id) { mutableStateOf(preferences.embedMetadata) }
    var embedThumbnail by remember(metadata.id) { mutableStateOf(preferences.embedThumbnail) }
    var preferStreamCopy by remember(metadata.id) { mutableStateOf(preferences.preferStreamCopy) }
    var sbEnabled by remember(metadata.id) { mutableStateOf(preferences.sponsorBlockEnabled) }
    var sbCategories by remember(metadata.id) { mutableStateOf(preferences.sponsorBlockCategories) }
    var downloadSubs by remember(metadata.id) { mutableStateOf(false) }
    var selectedSubLang by remember(metadata.id) {
        mutableStateOf(
            metadata.subtitles.firstOrNull { it.langCode == preferences.defaultSubtitleLang }?.langCode
                ?: metadata.subtitles.firstOrNull()?.langCode
        )
    }

    val activeResolution = when (selectedTab) {
        0 -> selectedVideo?.qualityLabel
        1 -> selectedCombined?.qualityLabel
        else -> "audio"
    }
    var filenameBase by remember(metadata.id) {
        mutableStateOf(
            MediaUtils.formatOutputFilename(
                template = preferences.filenameTemplate,
                title = metadata.title,
                uploader = metadata.uploader,
                resolution = activeResolution,
                ext = if (selectedTab == 2) audioContainer else videoContainer
            )
        )
    }

    val videoContainers = remember(capabilities.muxers) {
        buildList {
            if (capabilities.supportsMp4 || capabilities.muxers.isEmpty()) add("mp4")
            if (capabilities.supportsMkv || capabilities.muxers.isEmpty()) add("mkv")
            if (capabilities.supportsWebm || capabilities.muxers.isEmpty()) add("webm")
        }.ifEmpty { listOf("mp4", "mkv") }
    }

    val audioContainers = remember(capabilities.encoders, capabilities.muxers) {
        buildList {
            if (capabilities.supportsM4a || capabilities.encoders.isEmpty()) add("m4a")
            if (capabilities.supportsMp3 || capabilities.encoders.isEmpty()) add("mp3")
            if (capabilities.supportsOpus || capabilities.encoders.isEmpty()) add("opus")
            if (capabilities.supportsFlac || capabilities.encoders.isEmpty()) add("flac")
            if (capabilities.supportsWav || capabilities.encoders.isEmpty()) add("wav")
            if (capabilities.supportsAac) add("aac")
        }.distinct().ifEmpty { listOf("m4a", "mp3") }
    }

    val estimatedBytes = remember(selectedTab, selectedVideo, selectedCombined, selectedAudio, metadata.durationSeconds) {
        when (selectedTab) {
            0 -> FormatCurator.estimateTotalBytes(selectedVideo, selectedAudio, metadata.durationSeconds)
            1 -> FormatCurator.estimateFormatBytes(selectedCombined, metadata.durationSeconds)
            else -> FormatCurator.estimateFormatBytes(selectedAudio, metadata.durationSeconds)
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("all_formats_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "All Formats",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                MonoBadge(text = "${metadata.formats.size} total")
                Spacer(Modifier.width(8.dp))
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    PrimaryTabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.clip(RoundedCornerShape(14.dp))
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("Video (${videoOnly.size})", maxLines = 1) },
                            icon = { Icon(VidoIcons.Rounded.Videocam, null, Modifier.size(18.dp)) }
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { Text("Combined (${combined.size})", maxLines = 1) },
                            icon = { Icon(Icons.Rounded.CheckCircle, null, Modifier.size(18.dp)) }
                        )
                        Tab(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            text = { Text("Audio (${audioOnly.size})", maxLines = 1) },
                            icon = { Icon(VidoIcons.Rounded.Audiotrack, null, Modifier.size(18.dp)) }
                        )
                    }
                }

                when (selectedTab) {
                    0 -> {
                        if (videoOnly.isEmpty()) {
                            item {
                                Text(
                                    "No separate video-only streams returned.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(videoOnly, key = { "vo_${it.formatId}" }) { fmt ->
                                RawFormatRowCard(
                                    format = fmt,
                                    selected = selectedVideo?.formatId == fmt.formatId,
                                    onClick = { selectedVideo = fmt }
                                )
                            }
                        }
                        if (audioOnly.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(4.dp))
                                Text("Paired Audio Track", style = MaterialTheme.typography.titleSmall)
                            }
                            items(audioOnly, key = { "pair_${it.formatId}" }) { fmt ->
                                RawFormatRowCard(
                                    format = fmt,
                                    selected = selectedAudio?.formatId == fmt.formatId,
                                    onClick = { selectedAudio = fmt }
                                )
                            }
                        }
                    }
                    1 -> {
                        if (combined.isEmpty()) {
                            item {
                                Text(
                                    "No pre-muxed combined streams returned.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(combined, key = { "cb_${it.formatId}" }) { fmt ->
                                RawFormatRowCard(
                                    format = fmt,
                                    selected = selectedCombined?.formatId == fmt.formatId,
                                    onClick = { selectedCombined = fmt }
                                )
                            }
                        }
                    }
                    else -> {
                        if (audioOnly.isEmpty()) {
                            item {
                                Text(
                                    "No audio-only streams returned.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(audioOnly, key = { "ao_${it.formatId}" }) { fmt ->
                                RawFormatRowCard(
                                    format = fmt,
                                    selected = selectedAudio?.formatId == fmt.formatId,
                                    onClick = { selectedAudio = fmt }
                                )
                            }
                        }
                    }
                }

                // Output container & advanced options
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Output Options", style = MaterialTheme.typography.titleMedium)

                            val containerList = if (selectedTab == 2) audioContainers else videoContainers
                            val activeContainer = if (selectedTab == 2) audioContainer else videoContainer
                            val chipColors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(containerList) { ext ->
                                    FilterChip(
                                        selected = activeContainer == ext,
                                        colors = chipColors,
                                        border = null,
                                        onClick = {
                                            if (selectedTab == 2) audioContainer = ext else videoContainer = ext
                                        },
                                        label = { Text(ext.uppercase()) }
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = filenameBase,
                                onValueChange = { filenameBase = it },
                                label = { Text("Output filename") },
                                suffix = { Text(".${if (selectedTab == 2) audioContainer else videoContainer}") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("filename_input")
                            )

                            AdvancedOptionToggleRow("Prefer stream copy (no re-encode)", preferStreamCopy) {
                                preferStreamCopy = it
                            }
                            AdvancedOptionToggleRow("Embed metadata tags", embedMetadata) { embedMetadata = it }
                            AdvancedOptionToggleRow("Embed thumbnail artwork", embedThumbnail) { embedThumbnail = it }
                            AdvancedOptionToggleRow(
                                label = "Skip sponsor & video segments",
                                checked = sbEnabled,
                                switchTestTag = "all_formats_sponsorblock_switch"
                            ) { sbEnabled = it }

                            AnimatedVisibility(
                                visible = sbEnabled,
                                enter = VidoMotion.smoothExpand(),
                                exit = VidoMotion.smoothCollapse()
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SponsorBlockCategory.entries.forEach { category ->
                                        FilterChip(
                                            selected = category in sbCategories,
                                            colors = chipColors,
                                            border = null,
                                            onClick = {
                                                sbCategories = if (category in sbCategories) {
                                                    sbCategories - category
                                                } else {
                                                    sbCategories + category
                                                }
                                            },
                                            label = { Text(category.label) },
                                            modifier = Modifier.testTag("all_formats_sb_chip_${category.cliKey}")
                                        )
                                    }
                                }
                            }

                            if (metadata.subtitles.isNotEmpty()) {
                                AdvancedOptionToggleRow(
                                    "Download subtitles (${metadata.subtitles.size})",
                                    downloadSubs
                                ) { downloadSubs = it }
                                if (downloadSubs) {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(metadata.subtitles.take(10)) { sub ->
                                            FilterChip(
                                                selected = selectedSubLang == sub.langCode,
                                                colors = chipColors,
                                                border = null,
                                                onClick = { selectedSubLang = sub.langCode },
                                                leadingIcon = { Icon(VidoIcons.Rounded.Subtitles, null, Modifier.size(16.dp)) },
                                                label = { Text(sub.label) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Surface(
                tonalElevation = 0.dp,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Estimated Size",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = MediaUtils.formatBytes(estimatedBytes),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            val kind = when (selectedTab) {
                                0 -> MediaKind.VIDEO_ONLY
                                1 -> MediaKind.COMBINED
                                else -> MediaKind.AUDIO_ONLY
                            }
                            onEnqueueSingle(
                                metadata,
                                kind,
                                if (selectedTab == 1) selectedCombined else selectedVideo,
                                selectedAudio,
                                if (selectedTab == 2) audioContainer else videoContainer,
                                filenameBase,
                                downloadSubs,
                                selectedSubLang,
                                embedMetadata,
                                embedThumbnail,
                                preferStreamCopy,
                                if (sbEnabled) sbCategories else emptySet()
                            )
                            onGoToQueue()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("all_formats_download_button")
                    ) {
                        Icon(VidoIcons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_download))
                    }
                }
            }
        }
    }
}

@Composable
private fun RawFormatRowCard(
    format: FormatOption,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RadioButton(selected = selected, onClick = onClick)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(format.qualityLabel, style = MaterialTheme.typography.titleSmall)
                    MonoBadge(text = format.ext.uppercase())
                    if (!format.language.isNullOrBlank()) MonoBadge(text = format.language.uppercase())
                }
                Text(
                    text = "${format.codecSummary} · id=${format.formatId}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = MediaUtils.formatBytes(format.fileSizeBytes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun AdvancedOptionToggleRow(
    label: String,
    checked: Boolean,
    switchTestTag: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (switchTestTag != null) Modifier.testTag(switchTestTag) else Modifier
        )
    }
}
