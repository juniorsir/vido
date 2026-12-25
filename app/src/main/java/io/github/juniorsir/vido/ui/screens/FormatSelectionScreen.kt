package io.github.juniorsir.vido.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.PlayArrow
import io.github.juniorsir.vido.ui.theme.VidoIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.juniorsir.vido.R
import io.github.juniorsir.vido.core.model.AppPreferences
import io.github.juniorsir.vido.core.model.CuratedFormatOption
import io.github.juniorsir.vido.core.model.FormatOption
import io.github.juniorsir.vido.core.model.MediaKind
import io.github.juniorsir.vido.core.model.MediaMetadata
import io.github.juniorsir.vido.core.model.PlaylistEntry
import io.github.juniorsir.vido.core.model.SitePreset
import io.github.juniorsir.vido.core.model.SponsorBlockCategory
import io.github.juniorsir.vido.core.model.StreamPlaybackRequest
import io.github.juniorsir.vido.core.util.FormatCurator
import io.github.juniorsir.vido.core.util.MediaUtils
import io.github.juniorsir.vido.data.local.DownloadTaskEntity
import io.github.juniorsir.vido.ui.components.MonoBadge
import io.github.juniorsir.vido.ui.theme.VidoMotion
import io.github.juniorsir.vido.ui.theme.VidoStaggeredReveal
import io.github.juniorsir.vido.ui.theme.vidoPressScale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FormatSelectionScreen(
    metadata: MediaMetadata?,
    preferences: AppPreferences,
    duplicatePrompt: DownloadTaskEntity?,
    onBack: () -> Unit,
    onPlayPreview: (StreamPlaybackRequest) -> Unit,
    onPlayUnavailable: () -> Unit,
    onOpenAllFormats: () -> Unit,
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
    onEnqueuePlaylist: (entries: List<PlaylistEntry>, audioOnly: Boolean, container: String) -> Unit,
    onConfirmDuplicate: () -> Unit,
    onDismissDuplicate: () -> Unit,
    onGoToQueue: () -> Unit,
    modifier: Modifier = Modifier,
    onSaveSitePreset: (SitePreset) -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current

    if (duplicatePrompt != null) {
        AlertDialog(
            onDismissRequest = onDismissDuplicate,
            title = { Text(stringResource(R.string.error_duplicate_title)) },
            text = { Text(stringResource(R.string.error_duplicate_body)) },
            confirmButton = {
                Button(onClick = {
                    onConfirmDuplicate()
                    onGoToQueue()
                }) { Text("Queue Anyway") }
            },
            dismissButton = {
                TextButton(onClick = onDismissDuplicate) { Text("Cancel") }
            }
        )
    }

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
            OutlinedButton(onClick = onBack) { Text("Back to Home") }
        }
        return
    }

    if (metadata.isPlaylist) {
        PlaylistSelectionContent(
            metadata = metadata,
            preferences = preferences,
            onBack = onBack,
            onEnqueueSelected = { selected, audioOnly, container ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onEnqueuePlaylist(selected, audioOnly, container)
                onGoToQueue()
            },
            modifier = modifier
        )
        return
    }

    val sourceDomain = remember(metadata.sourceUrl) { SitePreset.extractDomain(metadata.sourceUrl) }
    val matchedPreset = remember(metadata.sourceUrl, preferences.sitePresets) {
        SitePreset.matchForUrl(preferences.sitePresets, metadata.sourceUrl)
    }

    val effectiveVideoContainer = matchedPreset?.takeIf { !it.audioOnly }?.container
        ?: preferences.defaultVideoContainer
    val effectiveAudioFormat = matchedPreset?.takeIf { it.audioOnly }?.container
        ?: preferences.defaultAudioFormat

    val catalog = remember(metadata, effectiveVideoContainer, effectiveAudioFormat) {
        FormatCurator.curate(
            metadata = metadata,
            defaultVideoContainer = effectiveVideoContainer,
            defaultAudioFormat = effectiveAudioFormat
        )
    }

    val curatedRows = catalog.allOptions
    var selectedOptionId by remember(metadata.id, matchedPreset) {
        val preferred = when {
            matchedPreset?.audioOnly == true ->
                catalog.bestAudioOption ?: catalog.videoOptions.lastOrNull()
            matchedPreset != null -> {
                val cap = matchedPreset.maxHeight
                if (cap == null) {
                    catalog.videoOptions.lastOrNull() ?: catalog.bestAudioOption
                } else {
                    catalog.videoOptions.lastOrNull { (it.videoFormat?.height ?: Int.MAX_VALUE) <= cap }
                        ?: catalog.videoOptions.firstOrNull()
                        ?: catalog.bestAudioOption
                }
            }
            else -> catalog.videoOptions.lastOrNull { (it.videoFormat?.height ?: 0) <= 720 }
                ?: catalog.videoOptions.lastOrNull()
                ?: catalog.bestAudioOption
        }
        mutableStateOf(preferred?.id)
    }
    val selectedOption = curatedRows.firstOrNull { it.id == selectedOptionId } ?: curatedRows.firstOrNull()
    var sbEnabled by remember(metadata.id) { mutableStateOf(preferences.sponsorBlockEnabled) }
    var sbCategories by remember(metadata.id) { mutableStateOf(preferences.sponsorBlockCategories) }
    var showSbPicker by remember(metadata.id) { mutableStateOf(false) }

    fun triggerPlay() {
        val playback = FormatCurator.resolvePlayback(metadata, selectedOption)
        if (playback != null) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onPlayPreview(playback)
        } else {
            onPlayUnavailable()
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
        ) {
            // Minimal Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("format_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "Select Quality",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                if (!metadata.extractor.isNullOrBlank()) {
                    MonoBadge(text = metadata.extractor)
                    Spacer(Modifier.width(8.dp))
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .testTag("format_selection_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Playable 16:9 Thumbnail Summary Card
                item {
                    VidoStaggeredReveal(index = 0) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column {
                            val thumbInteraction = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .vidoPressScale(thumbInteraction, pressedScale = 0.985f)
                                    .testTag("play_preview_thumbnail")
                                    .clickable(
                                        interactionSource = thumbInteraction,
                                        indication = ripple(),
                                        onClick = ::triggerPlay
                                    )
                            ) {
                                if (!metadata.thumbnailUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = metadata.thumbnailUrl,
                                        contentDescription = metadata.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = VidoIcons.Rounded.Videocam,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .align(Alignment.Center)
                                    )
                                }

                                // Soft dark scrim so the Play button always reads cleanly over any thumbnail
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                                )

                                // Centered solid black circular Play button
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    shadowElevation = 4.dp,
                                    modifier = Modifier
                                        .size(60.dp)
                                        .align(Alignment.Center)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = "Play without downloading",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }

                                // Duration pill at bottom-right
                                if (metadata.durationSeconds != null && metadata.durationSeconds > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(10.dp)
                                    ) {
                                        Text(
                                            text = MediaUtils.formatDuration(metadata.durationSeconds),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = metadata.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = metadata.uploader.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    OutlinedButton(
                                        onClick = ::triggerPlay,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("play_preview_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Play", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                                if (sourceDomain != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (matchedPreset != null) {
                                            MonoBadge(text = "Preset: ${matchedPreset.summaryLabel()}")
                                        } else {
                                            Text(
                                                text = sourceDomain,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        TextButton(
                                            onClick = {
                                                val chosen = selectedOption ?: return@TextButton
                                                onSaveSitePreset(
                                                    SitePreset(
                                                        domain = sourceDomain,
                                                        audioOnly = chosen.isAudioOnly,
                                                        maxHeight = if (chosen.isAudioOnly) null else chosen.videoFormat?.height,
                                                        container = chosen.outputContainer.lowercase(),
                                                        preferStreamCopy = preferences.preferStreamCopy
                                                    )
                                                )
                                            },
                                            modifier = Modifier.testTag("format_save_site_preset_button")
                                        ) {
                                            Text(
                                                text = if (matchedPreset != null) "Update rule" else "Save rule",
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }
                }

                // Clean Deduplicated Video Rows (144p, 240p, 360p, ... ascending)
                if (catalog.videoOptions.isNotEmpty()) {
                    itemsIndexed(catalog.videoOptions, key = { _, it -> it.id }) { idx, option ->
                        VidoStaggeredReveal(index = idx + 1) {
                            CuratedFormatRow(
                                option = option,
                                selected = selectedOption?.id == option.id,
                                onClick = { selectedOptionId = option.id }
                            )
                        }
                    }
                }

                // Single Best Audio Row
                catalog.bestAudioOption?.let { audioOption ->
                    item(key = audioOption.id) {
                        VidoStaggeredReveal(index = catalog.videoOptions.size + 1) {
                            CuratedFormatRow(
                                option = audioOption,
                                selected = selectedOption?.id == audioOption.id,
                                onClick = { selectedOptionId = audioOption.id }
                            )
                        }
                    }
                }

                // More Options button → navigates to dedicated All Formats screen
                item {
                    val moreInteraction = remember { MutableInteractionSource() }
                    VidoStaggeredReveal(index = catalog.videoOptions.size + 2) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .vidoPressScale(moreInteraction, pressedScale = 0.98f)
                            .testTag("more_options_all_formats_button")
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(
                                interactionSource = moreInteraction,
                                indication = ripple(),
                                onClick = onOpenAllFormats
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = VidoIcons.Rounded.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "More options · All formats (${metadata.formats.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    }
                }

                // Per-download SponsorBlock segment skip picker
                item {
                    val activeSbCategories = if (sbEnabled) sbCategories else emptySet()
                    val sbSummary = SponsorBlockCategory.formatSummary(activeSbCategories)
                    val chipColors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (activeSbCategories.isNotEmpty()) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("format_sponsorblock_card")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { showSbPicker = !showSbPicker }
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                                    .testTag("format_sponsorblock_toggle"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = VidoIcons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = if (activeSbCategories.isNotEmpty()) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Skip sponsor & segments",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (activeSbCategories.isEmpty()) {
                                            "SponsorBlock · Off"
                                        } else {
                                            "SponsorBlock · $sbSummary"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = if (showSbPicker) VidoIcons.Rounded.ExpandLess else VidoIcons.Rounded.ExpandMore,
                                    contentDescription = if (showSbPicker) "Collapse segment options" else "Expand segment options",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            AnimatedVisibility(
                                visible = showSbPicker,
                                enter = VidoMotion.smoothExpand(),
                                exit = VidoMotion.smoothCollapse()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Remove SponsorBlock segments",
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Switch(
                                            checked = sbEnabled,
                                            onCheckedChange = { sbEnabled = it },
                                            modifier = Modifier.testTag("format_sponsorblock_switch")
                                        )
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        SponsorBlockCategory.entries.forEach { category ->
                                            FilterChip(
                                                selected = category in sbCategories,
                                                enabled = sbEnabled,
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
                                                modifier = Modifier.testTag("format_sb_chip_${category.cliKey}")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(6.dp)) }
            }

            // Sticky Bottom Download Bar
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
                            text = selectedOption?.let { "${it.label} · ${it.outputContainer.uppercase()}" }
                                ?: "Select format",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = MediaUtils.formatBytes(selectedOption?.estimatedBytes),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Button(
                        enabled = selectedOption != null,
                        onClick = {
                            val chosen = selectedOption ?: return@Button
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            val baseName = MediaUtils.formatOutputFilename(
                                template = preferences.filenameTemplate,
                                title = metadata.title,
                                uploader = metadata.uploader,
                                resolution = if (chosen.isAudioOnly) "audio" else chosen.label,
                                ext = chosen.outputContainer
                            )
                            onEnqueueSingle(
                                metadata,
                                chosen.mediaKind,
                                chosen.videoFormat,
                                chosen.audioFormat,
                                chosen.outputContainer,
                                baseName,
                                false,
                                null,
                                preferences.embedMetadata,
                                preferences.embedThumbnail,
                                matchedPreset?.preferStreamCopy ?: preferences.preferStreamCopy,
                                if (sbEnabled) sbCategories else emptySet()
                            )
                            onGoToQueue()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("start_download_button")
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
private fun CuratedFormatRow(
    option: CuratedFormatOption,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = VidoMotion.fluidTween(VidoMotion.DURATION_SHORT),
        label = "format_row_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = VidoMotion.fluidTween(VidoMotion.DURATION_SHORT),
        label = "format_row_border"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (selected) 1.5.dp else 1.dp,
        animationSpec = VidoMotion.dpSpring(),
        label = "format_row_border_width"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = VidoMotion.fluidTween(VidoMotion.DURATION_SHORT),
        label = "format_row_icon"
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(width = borderWidth, color = borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .vidoPressScale(interactionSource, pressedScale = 0.98f)
            .testTag("curated_format_${option.label.lowercase().replace(" ", "_")}")
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RadioButton(selected = selected, onClick = onClick)
            Icon(
                imageVector = if (option.isAudioOnly) VidoIcons.Rounded.Audiotrack else VidoIcons.Rounded.Videocam,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = option.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = MediaUtils.formatBytes(option.estimatedBytes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun PlaylistSelectionContent(
    metadata: MediaMetadata,
    preferences: AppPreferences,
    onBack: () -> Unit,
    onEnqueueSelected: (List<PlaylistEntry>, Boolean, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedIds by remember(metadata.id) { mutableStateOf(metadata.playlistEntries.map { it.id }.toSet()) }
    var audioOnly by remember(metadata.id) { mutableStateOf(false) }

    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primary,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 680.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        metadata.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${metadata.playlistEntries.size} items",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(VidoIcons.Rounded.PlaylistPlay, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !audioOnly,
                    colors = chipColors,
                    border = null,
                    onClick = { audioOnly = false },
                    label = { Text("Video (${preferences.defaultVideoContainer.uppercase()})") }
                )
                FilterChip(
                    selected = audioOnly,
                    colors = chipColors,
                    border = null,
                    onClick = { audioOnly = true },
                    label = { Text("Audio (${preferences.defaultAudioFormat.uppercase()})") }
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = {
                    selectedIds = if (selectedIds.size == metadata.playlistEntries.size) emptySet()
                    else metadata.playlistEntries.map { it.id }.toSet()
                }) {
                    Text(if (selectedIds.size == metadata.playlistEntries.size) "None" else "All")
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!metadata.thumbnailUrl.isNullOrBlank()) {
                    item(key = "playlist_cover_card") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 112.dp, height = 63.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(
                                        model = metadata.thumbnailUrl,
                                        contentDescription = metadata.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .testTag("playlist_cover_thumbnail")
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = metadata.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${metadata.playlistEntries.size} items · ${selectedIds.size} selected",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                items(metadata.playlistEntries, key = { it.id }) { entry ->
                    val checked = selectedIds.contains(entry.id)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (checked) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (checked) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                selectedIds = if (checked) selectedIds - entry.id else selectedIds + entry.id
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    selectedIds = if (isChecked) selectedIds + entry.id else selectedIds - entry.id
                                }
                            )
                            Box(
                                modifier = Modifier
                                    .size(width = 76.dp, height = 43.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (audioOnly) VidoIcons.Rounded.Audiotrack else VidoIcons.Rounded.Videocam,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                if (!entry.thumbnailUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = entry.thumbnailUrl,
                                        contentDescription = entry.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .testTag("playlist_entry_thumbnail_${entry.id}")
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    entry.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    MediaUtils.formatDuration(entry.durationSeconds),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Button(
                        enabled = selectedIds.isNotEmpty(),
                        onClick = {
                            val chosen = metadata.playlistEntries.filter { it.id in selectedIds }
                            val ext = if (audioOnly) preferences.defaultAudioFormat else preferences.defaultVideoContainer
                            onEnqueueSelected(chosen, audioOnly, ext)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("enqueue_playlist_button")
                    ) {
                        Text("Queue ${selectedIds.size} item(s)")
                    }
                }
            }
        }
    }
}
