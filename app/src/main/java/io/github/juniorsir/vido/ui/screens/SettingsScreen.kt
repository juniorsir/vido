package io.github.juniorsir.vido.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Share
import io.github.juniorsir.vido.ui.theme.VidoIcons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import io.github.juniorsir.vido.BuildConfig
import io.github.juniorsir.vido.R
import io.github.juniorsir.vido.core.model.AppPreferences
import io.github.juniorsir.vido.core.model.AppReleaseState
import io.github.juniorsir.vido.core.model.SponsorBlockCategory
import io.github.juniorsir.vido.core.model.StorageMode
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import io.github.juniorsir.vido.core.model.SitePreset
import io.github.juniorsir.vido.core.util.MediaUtils
import io.github.juniorsir.vido.engine.CookieStoreStatus
import io.github.juniorsir.vido.ui.components.ActionIconBadge
import io.github.juniorsir.vido.ui.components.MonoBadge
import io.github.juniorsir.vido.ui.components.SectionHeader
import io.github.juniorsir.vido.ui.components.VidoStepSlider
import io.github.juniorsir.vido.ui.theme.VidoMotion
import io.github.juniorsir.vido.ui.theme.vidoPressScale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    tempCacheBytes: Long,
    engineCacheBytes: Long = 0L,
    onStorageModeChange: (StorageMode) -> Unit,
    onSafFolderPicked: (Uri?) -> Unit,
    onClearTempCache: () -> Unit,
    onClearEngineCache: () -> Unit = {},
    onMaxConcurrentChange: (Int) -> Unit,
    onSpeedLimitChange: (Int) -> Unit,
    onMaxRetriesChange: (Int) -> Unit,
    onDuplicateCheckChange: (Boolean) -> Unit,
    onPreferStreamCopyChange: (Boolean) -> Unit,
    onEmbedMetadataChange: (Boolean) -> Unit,
    onEmbedThumbnailChange: (Boolean) -> Unit,
    onDefaultVideoContainerChange: (String) -> Unit,
    onDefaultAudioFormatChange: (String) -> Unit,
    onFilenameTemplateChange: (String) -> Unit,
    onOpenToolbox: () -> Unit,
    modifier: Modifier = Modifier,
    cookieStatus: CookieStoreStatus = CookieStoreStatus(),
    onOpenYouTubeSignIn: () -> Unit = {},
    onImportCookiesUri: (Uri) -> Unit = {},
    onClearCookies: () -> Unit = {},
    onCookiesEnabledChange: (Boolean) -> Unit = {},
    onOpenTerms: () -> Unit = {},
    onOpenOnDeviceProof: () -> Unit = {},
    appReleaseState: AppReleaseState = AppReleaseState.Idle,
    onSaveGithubRepo: (String) -> Unit = {},
    onAutoCheckAppUpdatesChange: (Boolean) -> Unit = {},
    onCheckAppUpdateNow: (String) -> Unit = {},
    onOpenAppUpdatePrompt: () -> Unit = {},
    onAutoFreeFfmpegChange: (Boolean) -> Unit = {},
    onSponsorBlockEnabledChange: (Boolean) -> Unit = {},
    onToggleSponsorBlockCategory: (SponsorBlockCategory) -> Unit = {},
    onSaveSitePreset: (SitePreset) -> Unit = {},
    onDeleteSitePreset: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var templateDraft by remember(preferences.filenameTemplate) { mutableStateOf(preferences.filenameTemplate) }
    var githubRepoDraft by remember(preferences.githubReleaseRepo) { mutableStateOf(preferences.githubReleaseRepo) }
    var githubFieldWasFocused by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    var showAddPresetDialog by remember { mutableStateOf(false) }

    // Debounce filename template writes so typing doesn't flush DataStore on every keystroke
    LaunchedEffect(templateDraft) {
        if (templateDraft != preferences.filenameTemplate) {
            kotlinx.coroutines.delay(400L)
            onFilenameTemplateChange(templateDraft)
        }
    }

    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            onSafFolderPicked(uri)
        }
    }

    val cookieFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportCookiesUri(uri)
        }
    }

    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primary,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    if (showAddPresetDialog) {
        AddSitePresetDialog(
            defaultVideoContainer = preferences.defaultVideoContainer,
            defaultAudioFormat = preferences.defaultAudioFormat,
            onDismiss = { showAddPresetDialog = false },
            onSave = { preset ->
                onSaveSitePreset(preset)
                showAddPresetDialog = false
            }
        )
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .testTag("settings_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionHeader(title = "Settings")
            }

            // 1. Downloads & Storage
            item {
                SettingsGroupCard(title = "Downloads") {
                    Text(
                        text = if (preferences.storageMode == StorageMode.SAF && preferences.safDisplayName != null) {
                            "Folder: ${preferences.safDisplayName}"
                        } else {
                            "Default folder: Movies/Vido & Music/Vido"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = preferences.storageMode == StorageMode.MEDIASTORE,
                            onClick = { onStorageModeChange(StorageMode.MEDIASTORE) },
                            colors = chipColors,
                            border = null,
                            label = { Text("Default") }
                        )
                        OutlinedButton(
                            onClick = { safLauncher.launch(null) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("choose_saf_folder_button")
                        ) {
                            Icon(VidoIcons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.padding(start = 6.dp))
                            Text("Choose Folder")
                        }
                        if (preferences.safTreeUri != null) {
                            TextButton(onClick = { onSafFolderPicked(null) }) { Text("Reset") }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    VidoStepSlider(
                        label = "Simultaneous downloads",
                        value = preferences.maxConcurrentDownloads,
                        range = 1..4,
                        onValueChange = onMaxConcurrentChange,
                        testTag = "max_concurrent_slider"
                    )

                    SettingSwitchRow("Skip duplicate links", preferences.duplicateCheckEnabled, onDuplicateCheckChange)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Temporary cache", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = MediaUtils.formatBytes(tempCacheBytes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onClearTempCache,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("clear_temp_cache_button")
                        ) {
                            Text("Clean")
                        }
                    }

                    AnimatedVisibility(visible = engineCacheBytes > 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Unpacked engine cache", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${MediaUtils.formatBytes(engineCacheBytes)} · re-unpacks on demand",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = onClearEngineCache,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("clear_engine_cache_button")
                            ) {
                                Text("Free")
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingSwitchRow(
                        label = stringResource(R.string.settings_auto_free_ffmpeg_title),
                        checked = preferences.autoFreeFfmpeg,
                        onCheckedChange = onAutoFreeFfmpegChange,
                        switchTestTag = "settings_auto_free_ffmpeg_switch"
                    )
                    Text(
                        text = stringResource(R.string.settings_auto_free_ffmpeg_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 2. Quality & File Defaults
            item {
                SettingsGroupCard(title = "Quality & Files") {
                    Text("Video format", style = MaterialTheme.typography.bodyMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("mp4", "mkv", "webm").forEach { ext ->
                            FilterChip(
                                selected = preferences.defaultVideoContainer == ext,
                                onClick = { onDefaultVideoContainerChange(ext) },
                                colors = chipColors,
                                border = null,
                                label = { Text(ext.uppercase()) }
                            )
                        }
                    }

                    Text("Audio format", style = MaterialTheme.typography.bodyMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("m4a", "mp3", "opus", "flac", "wav").forEach { ext ->
                            FilterChip(
                                selected = preferences.defaultAudioFormat == ext,
                                onClick = { onDefaultAudioFormatChange(ext) },
                                colors = chipColors,
                                border = null,
                                label = { Text(ext.uppercase()) }
                            )
                        }
                    }

                    SettingSwitchRow("Embed metadata", preferences.embedMetadata, onEmbedMetadataChange)
                    SettingSwitchRow("Embed thumbnail", preferences.embedThumbnail, onEmbedThumbnailChange)

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingSwitchRow(
                        label = stringResource(R.string.settings_sponsorblock_title),
                        checked = preferences.sponsorBlockEnabled,
                        onCheckedChange = onSponsorBlockEnabledChange,
                        switchTestTag = "settings_sponsorblock_switch"
                    )
                    Text(
                        text = stringResource(R.string.settings_sponsorblock_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AnimatedVisibility(
                        visible = preferences.sponsorBlockEnabled,
                        enter = VidoMotion.smoothExpand(),
                        exit = VidoMotion.smoothCollapse()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SponsorBlockCategory.entries.forEach { category ->
                                    FilterChip(
                                        selected = category in preferences.sponsorBlockCategories,
                                        onClick = { onToggleSponsorBlockCategory(category) },
                                        colors = chipColors,
                                        border = null,
                                        label = { Text(category.label) },
                                        modifier = Modifier.testTag("settings_sb_chip_${category.cliKey}")
                                    )
                                }
                            }
                            if (preferences.sponsorBlockCategories.isEmpty()) {
                                Text(
                                    text = "Select at least one category above to skip segments.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showAdvanced = !showAdvanced }
                            .padding(vertical = 6.dp)
                            .testTag("settings_toggle_advanced"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Advanced options",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Icon(
                            imageVector = if (showAdvanced) VidoIcons.Rounded.ExpandLess else VidoIcons.Rounded.ExpandMore,
                            contentDescription = if (showAdvanced) "Collapse advanced options" else "Expand advanced options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(
                        visible = showAdvanced,
                        enter = VidoMotion.smoothExpand(),
                        exit = VidoMotion.smoothCollapse()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = if (preferences.speedLimitKbps == 0) "Speed limit: Unlimited" else "Speed limit: ${preferences.speedLimitKbps} KB/s",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0 to "Unlimited", 512 to "512 KB/s", 2048 to "2 MB/s", 5120 to "5 MB/s", 10240 to "10 MB/s").forEach { (kbps, label) ->
                                    FilterChip(
                                        selected = preferences.speedLimitKbps == kbps,
                                        onClick = { onSpeedLimitChange(kbps) },
                                        colors = chipColors,
                                        border = null,
                                        label = { Text(label) }
                                    )
                                }
                            }

                            VidoStepSlider(
                                label = "Auto retries",
                                value = preferences.maxRetries,
                                range = 0..5,
                                onValueChange = onMaxRetriesChange,
                                testTag = "max_retries_slider"
                            )

                            SettingSwitchRow("Prefer stream copy", preferences.preferStreamCopy, onPreferStreamCopyChange)

                            OutlinedTextField(
                                value = templateDraft,
                                onValueChange = { templateDraft = it },
                                label = { Text("Filename template") },
                                supportingText = { Text("Tokens: {title}, {uploader}, {resolution}, {ext}") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        if (templateDraft != preferences.filenameTemplate) {
                                            onFilenameTemplateChange(templateDraft)
                                        }
                                    }
                                ),
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_filename_template_input")
                            )
                        }
                    }
                }
            }

            // 2b. Per-Site Download Presets
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().testTag("settings_site_presets_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.settings_site_presets_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.settings_site_presets_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = { showAddPresetDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(48.dp).testTag("site_preset_add_button")
                            ) {
                                Text("Add rule")
                            }
                        }

                        if (preferences.sitePresets.isEmpty()) {
                            Text(
                                text = "No domain rules yet. Add one here or tap \"Save rule\" when inspecting a link.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            preferences.sitePresets.forEach { preset ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = preset.domain,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            MonoBadge(text = preset.summaryLabel())
                                        }
                                        IconButton(
                                            onClick = { onDeleteSitePreset(preset.domain) },
                                            modifier = Modifier.testTag("site_preset_delete_${preset.domain}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Delete preset for ${preset.domain}",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Authentication (optional user-provided cookies.txt via SAF)
            item {
                SettingsGroupCard(title = "Authentication") {
                    Text(
                        text = if (cookieStatus.hasCookies) {
                            "Netscape cookies.txt stored privately (${cookieStatus.cookieCount} entries). Excluded from backups and never uploaded."
                        } else {
                            "Optional: import a Netscape-format cookies.txt via Android file picker if YouTube requires verification. Stored privately and excluded from backups."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (cookieStatus.hasCookies) {
                        SettingSwitchRow(
                            label = "Use saved cookies for inspection & downloads",
                            checked = preferences.cookiesEnabled,
                            onCheckedChange = onCookiesEnabledChange
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { cookieFileLauncher.launch(arrayOf("text/*", "application/octet-stream")) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("settings_import_cookies_button")
                        ) {
                            Text("Import cookies.txt")
                        }
                        OutlinedButton(
                            onClick = onOpenYouTubeSignIn,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("settings_youtube_signin_button")
                        ) {
                            Text(if (cookieStatus.hasCookies) "Sign in again" else "Browser sign-in")
                        }
                        if (cookieStatus.hasCookies) {
                            TextButton(
                                onClick = onClearCookies,
                                modifier = Modifier.testTag("settings_clear_cookies_button")
                            ) {
                                Text("Delete cookies")
                            }
                        }
                    }
                }
            }

            // 4. Tools
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SettingsActionRow(
                        icon = Icons.Rounded.Build,
                        title = "Media Tools",
                        subtitle = "Convert files, extract audio & clean tags",
                        onClick = onOpenToolbox,
                        testTag = "settings_open_toolbox"
                    )
                }
            }

            // 5. App Updates (GitHub Releases)
            item {
                SettingsGroupCard(title = stringResource(R.string.settings_app_updates_title)) {
                    val statusLine = when (appReleaseState) {
                        is AppReleaseState.Idle -> "Installed v${BuildConfig.VERSION_NAME}"
                        is AppReleaseState.NotConfigured -> "Installed v${BuildConfig.VERSION_NAME} · Enter owner/repo to check releases"
                        is AppReleaseState.Checking -> stringResource(R.string.settings_app_updates_checking)
                        is AppReleaseState.UpToDate -> "Up to date (v${appReleaseState.currentVersion}, latest ${appReleaseState.latestTag})"
                        is AppReleaseState.UpdateAvailable -> "New release ready: ${appReleaseState.release.tagName} (current v${appReleaseState.currentVersion})"
                        is AppReleaseState.Failed -> appReleaseState.message
                    }
                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = githubRepoDraft,
                        onValueChange = { githubRepoDraft = it },
                        label = { Text(stringResource(R.string.settings_app_updates_repo_label)) },
                        placeholder = { Text(stringResource(R.string.settings_app_updates_repo_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                val trimmed = githubRepoDraft.trim()
                                githubRepoDraft = trimmed
                                onSaveGithubRepo(trimmed)
                            }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { focusState ->
                                if (focusState.isFocused) {
                                    githubFieldWasFocused = true
                                } else if (githubFieldWasFocused) {
                                    githubFieldWasFocused = false
                                    val trimmed = githubRepoDraft.trim()
                                    if (trimmed != preferences.githubReleaseRepo) {
                                        githubRepoDraft = trimmed
                                        onSaveGithubRepo(trimmed)
                                    }
                                }
                            }
                            .testTag("settings_github_repo_input")
                    )

                    SettingSwitchRow(
                        label = stringResource(R.string.settings_app_updates_auto_check),
                        checked = preferences.autoCheckAppUpdates,
                        onCheckedChange = onAutoCheckAppUpdatesChange
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = appReleaseState !is AppReleaseState.Checking,
                            onClick = {
                                onSaveGithubRepo(githubRepoDraft)
                                onCheckAppUpdateNow(githubRepoDraft)
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("settings_check_app_update_button")
                        ) {
                            if (appReleaseState is AppReleaseState.Checking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.padding(start = 8.dp))
                            }
                            Text(stringResource(R.string.settings_app_updates_check_button))
                        }

                        if (appReleaseState is AppReleaseState.UpdateAvailable) {
                            OutlinedButton(
                                onClick = onOpenAppUpdatePrompt,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("settings_install_app_update_button")
                            ) {
                                Text("Update to ${appReleaseState.release.tagName}")
                            }
                        }
                    }
                }
            }

            // 6. About & Legal
            item {
                val shareSubject = stringResource(R.string.settings_share_app_subject)
                val shareText = stringResource(R.string.settings_share_app_text, BuildConfig.VERSION_NAME)
                val shareChooser = stringResource(R.string.settings_share_app_chooser)

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsActionRow(
                            icon = Icons.Rounded.Share,
                            title = stringResource(R.string.settings_share_app_title),
                            subtitle = stringResource(R.string.settings_share_app_subtitle),
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, shareSubject)
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                val chooser = Intent.createChooser(sendIntent, shareChooser).apply {
                                    if (context !is android.app.Activity) {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                }
                                runCatching {
                                    context.startActivity(chooser)
                                }.onFailure {
                                    clipboard.setText(AnnotatedString(shareText))
                                }
                            },
                            testTag = "settings_share_app"
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        SettingsActionRow(
                            icon = Icons.Rounded.Lock,
                            title = stringResource(R.string.settings_on_device_title),
                            subtitle = stringResource(R.string.settings_on_device_subtitle),
                            onClick = onOpenOnDeviceProof,
                            testTag = "settings_on_device_proof"
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        SettingsActionRow(
                            icon = VidoIcons.Rounded.Gavel,
                            title = "Terms & Conditions",
                            subtitle = "Authorized use, privacy & local cookies notice",
                            onClick = onOpenTerms,
                            testTag = "settings_open_terms"
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .vidoPressScale(interactionSource, pressedScale = 0.98f)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
            .padding(16.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ActionIconBadge(icon)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTestTag: String? = null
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddSitePresetDialog(
    defaultVideoContainer: String,
    defaultAudioFormat: String,
    onDismiss: () -> Unit,
    onSave: (SitePreset) -> Unit
) {
    var domainInput by remember { mutableStateOf("") }
    var audioOnly by remember { mutableStateOf(false) }
    var maxHeight by remember { mutableStateOf<Int?>(1080) }
    var container by remember { mutableStateOf(defaultVideoContainer.lowercase().ifBlank { "mp4" }) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val availableContainers = if (audioOnly) SitePreset.audioContainers else SitePreset.videoContainers
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primary,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Site Preset") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = domainInput,
                    onValueChange = {
                        domainInput = it
                        validationError = null
                    },
                    label = { Text("Domain or URL") },
                    placeholder = { Text("youtube.com or soundcloud.com") },
                    singleLine = true,
                    isError = validationError != null,
                    supportingText = validationError?.let { msg -> { Text(msg) } },
                    modifier = Modifier.fillMaxWidth().testTag("site_preset_domain_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !audioOnly,
                        onClick = {
                            audioOnly = false
                            if (container !in SitePreset.videoContainers) {
                                container = defaultVideoContainer.lowercase().takeIf { it in SitePreset.videoContainers } ?: "mp4"
                            }
                        },
                        colors = chipColors,
                        border = null,
                        label = { Text("Video") },
                        modifier = Modifier.testTag("site_preset_mode_video")
                    )
                    FilterChip(
                        selected = audioOnly,
                        onClick = {
                            audioOnly = true
                            if (container !in SitePreset.audioContainers) {
                                container = defaultAudioFormat.lowercase().takeIf { it in SitePreset.audioContainers } ?: "m4a"
                            }
                        },
                        colors = chipColors,
                        border = null,
                        label = { Text("Audio only") },
                        modifier = Modifier.testTag("site_preset_mode_audio")
                    )
                }

                if (!audioOnly) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Max resolution", style = MaterialTheme.typography.labelMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SitePreset.resolutionOptions.forEach { res ->
                                FilterChip(
                                    selected = maxHeight == res,
                                    onClick = { maxHeight = res },
                                    colors = chipColors,
                                    border = null,
                                    label = { Text(res?.let { "${it}p" } ?: "Best") }
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Format", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableContainers.forEach { ext ->
                            FilterChip(
                                selected = container == ext,
                                onClick = { container = ext },
                                colors = chipColors,
                                border = null,
                                label = { Text(ext.uppercase()) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val normalized = SitePreset.normalizeDomain(domainInput)
                    if (normalized == null) {
                        validationError = "Enter a valid domain like youtube.com"
                    } else {
                        onSave(
                            SitePreset(
                                domain = normalized,
                                audioOnly = audioOnly,
                                maxHeight = if (audioOnly) null else maxHeight,
                                container = container
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("site_preset_save_button")
            ) { Text("Save rule") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
