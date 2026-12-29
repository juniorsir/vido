package io.github.juniorsir.vido.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import io.github.juniorsir.vido.ui.theme.VidoIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.juniorsir.vido.R
import io.github.juniorsir.vido.core.model.RemoteAnnouncementConfig
import io.github.juniorsir.vido.core.model.RemoteSocial
import io.github.juniorsir.vido.core.model.RemoteSponsor
import io.github.juniorsir.vido.core.util.MediaUtils
import io.github.juniorsir.vido.data.local.DownloadTaskEntity
import io.github.juniorsir.vido.ui.components.AnnouncementBanner
import io.github.juniorsir.vido.ui.components.HomeSocialsBar
import io.github.juniorsir.vido.ui.components.MonoBadge
import io.github.juniorsir.vido.ui.components.SponsorCarousel
import io.github.juniorsir.vido.ui.components.VidoLottieAnimation
import io.github.juniorsir.vido.ui.state.ExtractionUiState
import io.github.juniorsir.vido.ui.theme.BodyFontFamily
import io.github.juniorsir.vido.ui.theme.DisplayFontFamily
import io.github.juniorsir.vido.ui.theme.VidoMotion
import io.github.juniorsir.vido.ui.theme.VidoShimmerBlock
import io.github.juniorsir.vido.ui.theme.VidoStaggeredReveal
import io.github.juniorsir.vido.ui.theme.vidoPressScale

@Composable
fun HomeScreen(
    urlInput: String,
    extractionState: ExtractionUiState,
    onUrlChange: (String) -> Unit,
    onAnalyzeClick: (String?) -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier,
    activeCount: Int = 0,
    recentItems: List<DownloadTaskEntity> = emptyList(),
    onOpenQueue: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onRetryUrl: (String) -> Unit = { onAnalyzeClick(it) },
    onOpenAuthSettings: () -> Unit = {},
    onBuildTechnicalReport: () -> String = { "" },
    @Suppress("UNUSED_PARAMETER") onSignInYouTube: (String) -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onImportCookiesForUrl: (Uri, String) -> Unit = { _, _ -> },
    onOpenOnDeviceProof: () -> Unit = {},
    announcement: RemoteAnnouncementConfig? = null,
    sponsors: List<RemoteSponsor> = emptyList(),
    socials: List<RemoteSocial> = emptyList(),
    onOpenExternalUrl: (String) -> Unit = {},
    onCopyPromoCode: (String) -> Unit = {},
    onDismissAnnouncement: (String) -> Unit = {}
) {
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var clipboardUrl by remember { mutableStateOf<String?>(null) }
    var showTechnicalDetails by remember { mutableStateOf(false) }
    var technicalReportText by remember { mutableStateOf("") }

    val lifecycleOwner = LocalLifecycleOwner.current
    val currentUrlInput by rememberUpdatedState(urlInput)

    fun refreshClipboardSuggestion() {
        val clipText = clipboard.getText()?.text
        val candidate = MediaUtils.extractUrlFromSharedText(clipText)
        clipboardUrl = if (candidate != null && candidate != currentUrlInput) candidate else null
    }

    LaunchedEffect(Unit) {
        refreshClipboardSuggestion()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshClipboardSuggestion()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val isLoading = extractionState is ExtractionUiState.Loading
    val hasError = extractionState is ExtractionUiState.Error
    val isKeyboardOpen = WindowInsets.ime.getBottom(density) > 0
    val hasLiveContent = activeCount > 0 || recentItems.isNotEmpty() || isLoading || hasError

    val softShadow = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
    val deepShadow = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f)

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val computedIdleTopSpace = when {
            hasLiveContent -> 28.dp
            sponsors.isNotEmpty() -> (maxHeight * 0.14f).coerceIn(if (socials.isNotEmpty()) 80.dp else 44.dp, 114.dp)
            else -> (maxHeight * 0.22f).coerceIn(if (socials.isNotEmpty()) 80.dp else 56.dp, 180.dp)
        }
        var lastIdleTopSpace by remember { mutableStateOf(computedIdleTopSpace) }
        LaunchedEffect(isKeyboardOpen, computedIdleTopSpace) {
            if (!isKeyboardOpen) {
                lastIdleTopSpace = computedIdleTopSpace
            }
        }
        val targetTopSpace = if (isKeyboardOpen) {
            lastIdleTopSpace.coerceAtMost(96.dp)
        } else {
            computedIdleTopSpace
        }
        val opticalTopSpace by animateDpAsState(
            targetValue = targetTopSpace,
            animationSpec = VidoMotion.fluidTween(320),
            label = "home_top_space"
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = opticalTopSpace,
                bottom = if (isKeyboardOpen) 28.dp else 136.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Editorial Monochrome Brand Lockup
            item {
                VidoStaggeredReveal(index = 0) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        horizontalAlignment = if (hasLiveContent) Alignment.Start else Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val compactLockup = hasLiveContent
                            val logoSize = if (compactLockup) 34.dp else 44.dp
                            val logoShape = RoundedCornerShape(if (compactLockup) 10.dp else 13.dp)
                            Image(
                                painter = painterResource(R.drawable.vido_logo_mark),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(logoSize)
                                    .shadow(
                                        elevation = 8.dp,
                                        shape = logoShape,
                                        ambientColor = softShadow,
                                        spotColor = softShadow
                                    )
                                    .clip(logoShape)
                                    .border(
                                        width = 1.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                        shape = logoShape
                                    )
                            )
                            Text(
                                text = stringResource(R.string.app_name),
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (hasLiveContent) 34.sp else 48.sp,
                                lineHeight = if (hasLiveContent) 38.sp else 52.sp,
                                letterSpacing = (-2.0).sp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Text(
                            text = "Paste a link to save",
                            fontFamily = BodyFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 14.sp,
                            letterSpacing = 0.1.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = if (hasLiveContent) TextAlign.Start else TextAlign.Center
                        )
                        val trustInteraction = remember { MutableInteractionSource() }
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f),
                            border = BorderStroke(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
                            ),
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .minimumInteractiveComponentSize()
                                .vidoPressScale(trustInteraction, pressedScale = 0.96f)
                                .clip(RoundedCornerShape(100.dp))
                                .clickable(
                                    interactionSource = trustInteraction,
                                    indication = ripple()
                                ) {
                                    onOpenOnDeviceProof()
                                }
                                .testTag("on_device_trust_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = stringResource(R.string.on_device_pill_label),
                                    fontFamily = BodyFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Remote Config Announcement Banner (shown only when enabled & not dismissed)
            if (announcement != null && announcement.isDisplayable) {
                item(key = "remote_announcement_${announcement.id}") {
                    AnnouncementBanner(
                        announcement = announcement,
                        onOpenUrl = onOpenExternalUrl,
                        onDismiss = onDismissAnnouncement
                    )
                }
            }

            // Modern Borderless Floating Command Pill
            item {
                VidoStaggeredReveal(index = 1) {
                    val inputInteraction = remember { MutableInteractionSource() }
                    val isFocused by inputInteraction.collectIsFocusedAsState()
                    val pillShape = RoundedCornerShape(34.dp)
                    val submitInteraction = remember { MutableInteractionSource() }
                    val pasteInteraction = remember { MutableInteractionSource() }
                    val clearInteraction = remember { MutableInteractionSource() }

                    val pillElevation by animateDpAsState(
                        targetValue = if (isFocused) 26.dp else 16.dp,
                        animationSpec = VidoMotion.dpSpring(),
                        label = "input_pill_elevation"
                    )
                    val pillBorderColor by animateColorAsState(
                        targetValue = if (isFocused) {
                            MaterialTheme.colorScheme.onBackground.copy(alpha = 0.22f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
                        },
                        animationSpec = VidoMotion.fluidTween(200),
                        label = "input_pill_border"
                    )

                    Surface(
                        shape = pillShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.96f),
                        border = BorderStroke(
                            width = 1.dp,
                            color = pillBorderColor
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(
                                elevation = pillElevation,
                                shape = pillShape,
                                ambientColor = if (isFocused) deepShadow else softShadow,
                                spotColor = if (isFocused) deepShadow else softShadow
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = VidoIcons.Rounded.Link,
                                contentDescription = null,
                                tint = if (isFocused || urlInput.isNotEmpty()) {
                                    MaterialTheme.colorScheme.onBackground
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                },
                                modifier = Modifier.size(20.dp)
                            )

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (urlInput.isEmpty()) {
                                    Text(
                                        text = "Paste a link…",
                                        fontFamily = BodyFontFamily,
                                        fontSize = 16.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = urlInput,
                                    onValueChange = {
                                        onUrlChange(it)
                                        onClearError()
                                    },
                                    singleLine = true,
                                    interactionSource = inputInteraction,
                                    textStyle = TextStyle(
                                        fontFamily = BodyFontFamily,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = MaterialTheme.colorScheme.onBackground
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Uri,
                                        imeAction = ImeAction.Go
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onGo = { onAnalyzeClick(null) }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("url_input_field")
                                )
                            }

                            val showSend = urlInput.isNotBlank() || isLoading

                            // Compact clear button appears smoothly only when text is entered
                            AnimatedVisibility(
                                visible = urlInput.isNotEmpty() && !isLoading,
                                enter = fadeIn(VidoMotion.fluidTween(180)) + scaleIn(initialScale = 0.8f),
                                exit = fadeOut(VidoMotion.fluidTween(130)) + scaleOut(targetScale = 0.8f)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(34.dp)
                                        .vidoPressScale(clearInteraction, pressedScale = 0.9f)
                                        .clip(CircleShape)
                                        .clickable(
                                            interactionSource = clearInteraction,
                                            indication = ripple(bounded = false, radius = 20.dp)
                                        ) {
                                            onUrlChange("")
                                            onClearError()
                                        }
                                        .testTag("clear_url_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear URL",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            // Unified animated action slot: Paste pill when idle, solid-black Send circle when URL/text entered
                            AnimatedContent(
                                targetState = showSend,
                                transitionSpec = {
                                    (fadeIn(VidoMotion.fluidTween(220)) +
                                        scaleIn(initialScale = 0.80f, animationSpec = VidoMotion.pressSpring()) +
                                        slideInVertically(VidoMotion.fluidOffsetTween(200)) { if (targetState) it / 4 else -it / 4 })
                                        .togetherWith(
                                            fadeOut(VidoMotion.fluidTween(140)) +
                                                scaleOut(targetScale = 0.80f) +
                                                slideOutVertically(VidoMotion.fluidOffsetTween(140)) { if (targetState) -it / 4 else it / 4 }
                                        )
                                        .using(SizeTransform(clip = false))
                                },
                                label = "input_paste_to_send"
                            ) { hasInput ->
                                if (!hasInput) {
                                    Surface(
                                        shape = RoundedCornerShape(24.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .vidoPressScale(pasteInteraction, pressedScale = 0.94f)
                                            .clip(RoundedCornerShape(24.dp))
                                            .clickable(
                                                interactionSource = pasteInteraction,
                                                indication = ripple()
                                            ) {
                                                val clip = clipboard.getText()?.text
                                                val extracted = MediaUtils.extractUrlFromSharedText(clip) ?: clip.orEmpty()
                                                if (extracted.isNotBlank()) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onUrlChange(extracted)
                                                    onClearError()
                                                }
                                            }
                                            .testTag("paste_url_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = VidoIcons.Rounded.ContentPaste,
                                                contentDescription = stringResource(R.string.action_paste),
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.action_paste),
                                                fontFamily = BodyFontFamily,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                } else {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .vidoPressScale(submitInteraction, pressedScale = 0.92f)
                                            .clip(CircleShape)
                                            .clickable(
                                                enabled = !isLoading,
                                                interactionSource = submitInteraction,
                                                indication = ripple(color = MaterialTheme.colorScheme.onPrimary)
                                            ) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onAnalyzeClick(null)
                                            }
                                            .testTag("inspect_formats_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            AnimatedContent(
                                                targetState = isLoading,
                                                transitionSpec = {
                                                    fadeIn(VidoMotion.fluidTween(180))
                                                        .togetherWith(fadeOut(VidoMotion.fluidTween(150)))
                                                },
                                                label = "submit_arrow_state"
                                            ) { loading ->
                                                if (loading) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(18.dp),
                                                        strokeWidth = 2.dp,
                                                        color = MaterialTheme.colorScheme.onPrimary
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = VidoIcons.Rounded.ArrowUpward,
                                                        contentDescription = stringResource(R.string.action_analyze),
                                                        tint = MaterialTheme.colorScheme.onPrimary,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Smart One-Tap Clipboard Pill (only emitted when a valid URL is on the clipboard so no phantom gap appears)
            if (clipboardUrl != null && urlInput.isBlank()) {
                item(key = "home_clipboard_suggestion") {
                    val detected = clipboardUrl ?: return@item
                    val clipInteraction = remember { MutableInteractionSource() }
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .vidoPressScale(clipInteraction, pressedScale = 0.98f)
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(
                                interactionSource = clipInteraction,
                                indication = ripple()
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUrlChange(detected)
                                clipboardUrl = null
                                onAnalyzeClick(detected)
                            }
                            .testTag("clipboard_suggestion_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Copied link",
                                fontFamily = BodyFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = MediaUtils.redactUrlForLogs(detected),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Inspect copied link",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier
                                        .padding(6.dp)
                                        .size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Clean Monochrome Error / Verification Card
            if (hasError) {
                item(key = "home_error_card") {
                    val err = extractionState as? ExtractionUiState.Error ?: return@item
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(
                                elevation = 12.dp,
                                shape = RoundedCornerShape(24.dp),
                                ambientColor = softShadow,
                                spotColor = softShadow
                            )
                            .testTag("home_error_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                ) {
                                    Icon(
                                        imageVector = VidoIcons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = if (err.needsCookies) "Verification required" else "Unable to inspect link",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = if (err.needsCookies) {
                                            "YouTube requires additional verification before we can retrieve this video's formats."
                                        } else {
                                            err.message
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (err.needsCookies) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onRetryUrl(err.url) },
                                        shape = RoundedCornerShape(16.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("error_retry_button")
                                    ) {
                                        Text("Retry")
                                    }
                                    OutlinedButton(
                                        onClick = onOpenAuthSettings,
                                        shape = RoundedCornerShape(16.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("error_auth_settings_button")
                                    ) {
                                        Text("Authentication settings")
                                    }
                                    TextButton(
                                        onClick = {
                                            technicalReportText = onBuildTechnicalReport()
                                                .ifBlank { "Error: ${err.message}" }
                                            showTechnicalDetails = true
                                        },
                                        modifier = Modifier
                                            .align(Alignment.CenterHorizontally)
                                            .height(48.dp)
                                            .testTag("error_technical_details_button")
                                    ) {
                                        Text(
                                            text = "Technical details",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Button(
                                        onClick = { onRetryUrl(err.url.ifBlank { urlInput }) },
                                        shape = RoundedCornerShape(16.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("error_retry_button")
                                    ) {
                                        Text("Retry")
                                    }
                                    TextButton(
                                        onClick = {
                                            technicalReportText = onBuildTechnicalReport()
                                                .ifBlank { "Error: ${err.message}" }
                                            showTechnicalDetails = true
                                        },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("error_technical_details_button")
                                    ) {
                                        Text(
                                            text = "Technical details",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Smooth monochrome shimmer preview card while inspecting URL
            if (isLoading) {
                item(key = "home_loading_shimmer") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("inspect_loading_shimmer")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                VidoLottieAnimation(
                                    rawRes = R.raw.lottie_vido_inspecting,
                                    contentDescription = "Inspecting link",
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = "Inspecting available formats...",
                                    fontFamily = BodyFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            VidoShimmerBlock(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f),
                                shape = RoundedCornerShape(16.dp)
                            )
                            VidoShimmerBlock(
                                modifier = Modifier
                                    .fillMaxWidth(0.76f)
                                    .height(16.dp),
                                shape = RoundedCornerShape(8.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                VidoShimmerBlock(
                                    modifier = Modifier
                                        .width(72.dp)
                                        .height(28.dp),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                VidoShimmerBlock(
                                    modifier = Modifier
                                        .width(84.dp)
                                        .height(28.dp),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                VidoShimmerBlock(
                                    modifier = Modifier
                                        .width(64.dp)
                                        .height(28.dp),
                                    shape = RoundedCornerShape(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Live Queue shortcut (only shown when downloads are active)
            if (activeCount > 0) {
                item(key = "home_active_queue_banner") {
                    val queueInteraction = remember { MutableInteractionSource() }
                    VidoStaggeredReveal(index = 2) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .vidoPressScale(queueInteraction, pressedScale = 0.98f)
                                .clip(RoundedCornerShape(22.dp))
                                .clickable(
                                    interactionSource = queueInteraction,
                                    indication = ripple(color = MaterialTheme.colorScheme.onPrimary),
                                    onClick = onOpenQueue
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.onPrimary)
                                )
                                Text(
                                    text = "$activeCount ${if (activeCount == 1) "download" else "downloads"} active",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Open queue",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Recent saved items (real history only — hidden when empty)
            if (recentItems.isNotEmpty() && !isKeyboardOpen) {
                item(key = "home_recent_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, start = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Recent",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        TextButton(onClick = onOpenHistory) {
                            Text(
                                text = "See all",
                                fontFamily = BodyFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                items(recentItems.take(2), key = { "home_recent_${it.id}" }) { item ->
                    val itemInteraction = remember { MutableInteractionSource() }
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .vidoPressScale(itemInteraction, pressedScale = 0.98f)
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(
                                interactionSource = itemInteraction,
                                indication = ripple(),
                                onClick = onOpenHistory
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 72.dp, height = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!item.thumbnailUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = item.thumbnailUrl,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = VidoIcons.Rounded.Videocam,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                MonoBadge(text = item.outputContainer.uppercase())
                            }
                        }
                    }
                }
            }

            // Remote Config Sponsor Carousel (hidden only when empty/disabled)
            if (sponsors.isNotEmpty()) {
                item(key = "home_sponsors") {
                    VidoStaggeredReveal(
                        index = 2,
                        modifier = Modifier
                            .animateItem(
                                fadeInSpec = VidoMotion.fluidTween(260),
                                placementSpec = VidoMotion.fluidSpring(),
                                fadeOutSpec = VidoMotion.fluidTween(180)
                            )
                            .padding(top = 12.dp)
                    ) {
                        SponsorCarousel(
                            sponsors = sponsors,
                            onOpenUrl = onOpenExternalUrl,
                            onCopyPromoCode = onCopyPromoCode
                        )
                    }
                }
            }

            // Whisper-quiet permission note
            item(key = "home_permission_note") {
                VidoStaggeredReveal(
                    index = 3,
                    modifier = Modifier.animateItem(
                        fadeInSpec = VidoMotion.fluidTween(260),
                        placementSpec = VidoMotion.fluidSpring(),
                        fadeOutSpec = VidoMotion.fluidTween(180)
                    )
                ) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.home_authorized_notice_short),
                        fontFamily = BodyFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = socials.isNotEmpty(),
            enter = fadeIn(VidoMotion.fluidTween(220)) + scaleIn(initialScale = 0.92f),
            exit = fadeOut(VidoMotion.fluidTween(150)) + scaleOut(targetScale = 0.92f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 20.dp)
        ) {
            HomeSocialsBar(
                socials = socials,
                onOpenUrl = onOpenExternalUrl
            )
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
                        text = technicalReportText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showTechnicalDetails = false },
                    modifier = Modifier.testTag("tech_details_close")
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
                    modifier = Modifier.testTag("tech_details_copy")
                ) {
                    Text("Copy")
                }
            }
        )
    }
}
