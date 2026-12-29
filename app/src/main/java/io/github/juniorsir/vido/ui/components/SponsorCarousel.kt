package io.github.juniorsir.vido.ui.components

import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import io.github.juniorsir.vido.R
import io.github.juniorsir.vido.core.model.RemoteSponsor
import io.github.juniorsir.vido.core.model.RemoteUrlValidator
import io.github.juniorsir.vido.core.model.SponsorCardKind
import io.github.juniorsir.vido.ui.theme.VidoIcons
import io.github.juniorsir.vido.ui.theme.VidoMotion
import io.github.juniorsir.vido.ui.theme.vidoPressScale
import kotlinx.coroutines.delay
import kotlin.math.absoluteValue

@Composable
fun SponsorCarousel(
    sponsors: List<RemoteSponsor>,
    onOpenUrl: (String) -> Unit,
    onCopyPromoCode: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val visible = remember(sponsors) {
        sponsors
            .filter { it.name.isNotBlank() }
            .sortedBy { it.sortOrder }
    }
    if (visible.isEmpty()) return

    val pagerState = rememberPagerState(pageCount = { visible.size })
    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleStarted by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    var selectedSponsorForSheet by remember { mutableStateOf<RemoteSponsor?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START || event == Lifecycle.Event.ON_RESUME) {
                isLifecycleStarted = true
            } else if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                isLifecycleStarted = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("sponsor_carousel"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.sponsor_section_label),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.4.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f)
            )
            if (visible.size > 5) {
                AnimatedContent(
                    targetState = pagerState.currentPage + 1,
                    transitionSpec = {
                        val goingForward = targetState > initialState
                        val slideIn = slideInVertically(VidoMotion.fluidOffsetTween(200)) { h ->
                            if (goingForward) h / 2 else -h / 2
                        } + fadeIn(VidoMotion.fluidTween(180))
                        val slideOut = slideOutVertically(VidoMotion.fluidOffsetTween(160)) { h ->
                            if (goingForward) -h / 2 else h / 2
                        } + fadeOut(VidoMotion.fluidTween(140))
                        (slideIn togetherWith slideOut).using(SizeTransform(clip = false))
                    },
                    label = "sponsor_page_ticker",
                    modifier = Modifier.testTag("sponsor_carousel_dots")
                ) { pageNum ->
                    Text(
                        text = "$pageNum / ${visible.size}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.58f)
                    )
                }
            } else if (visible.size > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.testTag("sponsor_carousel_dots")
                ) {
                    repeat(visible.size) { index ->
                        val active = pagerState.currentPage == index
                        val dotWidth by animateDpAsState(
                            targetValue = if (active) 14.dp else 5.dp,
                            animationSpec = VidoMotion.dpSpring(),
                            label = "sponsor_dot_w"
                        )
                        val dotColor by animateColorAsState(
                            targetValue = if (active) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                            animationSpec = VidoMotion.fluidTween(200),
                            label = "sponsor_dot_c"
                        )
                        Box(
                            modifier = Modifier
                                .height(5.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                }
            }
        }

        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(0.dp),
            pageSpacing = 14.dp,
            verticalAlignment = Alignment.Top,
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = VidoMotion.fluidSpring())
        ) { page ->
            val sponsor = visible[page]
            val isActivePage = pagerState.settledPage == page && isLifecycleStarted
            val isSheetOpen = selectedSponsorForSheet != null
            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                .absoluteValue
                .coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val scale = 1f - 0.05f * pageOffset
                        scaleX = scale
                        scaleY = scale
                        alpha = 1f - 0.28f * pageOffset
                    }
            ) {
                when (sponsor.resolvedKind()) {
                    SponsorCardKind.VIDEO -> VideoSponsorCard(
                        sponsor = sponsor,
                        isActivePage = isActivePage,
                        isSheetOpen = isSheetOpen,
                        onOpenUrl = onOpenUrl,
                        onCopyPromoCode = onCopyPromoCode,
                        onKnowMore = { selectedSponsorForSheet = sponsor }
                    )
                    SponsorCardKind.BANNER -> BannerSponsorCard(
                        sponsor = sponsor,
                        onOpenUrl = onOpenUrl,
                        onCopyPromoCode = onCopyPromoCode,
                        onKnowMore = { selectedSponsorForSheet = sponsor }
                    )
                    SponsorCardKind.PROFILE -> ProfileSponsorCard(
                        sponsor = sponsor,
                        onOpenUrl = onOpenUrl,
                        onKnowMore = { selectedSponsorForSheet = sponsor }
                    )
                    SponsorCardKind.COMPACT -> CompactSponsorCard(
                        sponsor = sponsor,
                        onOpenUrl = onOpenUrl,
                        onCopyPromoCode = onCopyPromoCode,
                        onKnowMore = { selectedSponsorForSheet = sponsor }
                    )
                }
            }
        }
    }

    selectedSponsorForSheet?.let { sponsor ->
        SponsorDetailsSheet(
            sponsor = sponsor,
            onOpenUrl = onOpenUrl,
            onCopyPromoCode = onCopyPromoCode,
            onDismiss = { selectedSponsorForSheet = null }
        )
    }
}

@Composable
private fun SponsorCardSurface(
    testTag: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val cardShape = RoundedCornerShape(28.dp)
    val shadowInk = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.07f)
    Surface(
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.58f)),
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 10.dp,
                shape = cardShape,
                ambientColor = shadowInk,
                spotColor = shadowInk
            )
            .testTag(testTag)
    ) {
        content()
    }
}

@Composable
private fun SponsorMediaBackdrop(
    name: String,
    imageUrl: String?,
    modifier: Modifier = Modifier
) {
    var imageLoaded by remember(imageUrl) { mutableStateOf(false) }
    val imageAlpha by animateFloatAsState(
        targetValue = if (imageLoaded) 1f else 0f,
        animationSpec = tween(320),
        label = "sponsor_media_fade"
    )
    val gradStart = MaterialTheme.colorScheme.surfaceContainerHigh
    val gradEnd = MaterialTheme.colorScheme.surfaceContainerHighest
    val accentInk = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)

    Box(
        modifier = modifier.background(
            Brush.linearGradient(colors = listOf(gradStart, gradEnd))
        ),
        contentAlignment = Alignment.Center
    ) {
        if (!imageLoaded) {
            Text(
                text = name.trim().take(2).uppercase(),
                fontWeight = FontWeight.Bold,
                fontSize = 52.sp,
                letterSpacing = (-2).sp,
                color = accentInk
            )
        }
        if (imageUrl != null) {
            AsyncImage(
                model = imageUrl,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                onSuccess = { imageLoaded = true },
                onError = { imageLoaded = false },
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(imageAlpha)
            )
        }
    }
}

@Composable
private fun FloatingProfilePill(
    name: String,
    subtitle: String?,
    imageUrl: String?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val glassFill = MaterialTheme.colorScheme.surfaceContainerLowest
    val pillInteraction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .then(if (onClick != null) Modifier.vidoPressScale(pillInteraction, pressedScale = 0.96f) else Modifier)
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        glassFill.copy(alpha = 0.86f),
                        glassFill.copy(alpha = 0.76f)
                    )
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.52f), CircleShape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = pillInteraction,
                        indication = ripple(),
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
    ) {
        Row(
            modifier = Modifier.padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SponsorAvatar(
                name = name,
                imageUrl = imageUrl,
                size = 28.dp,
                circular = true,
                ringWidth = 1.dp
            )
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassyMediaIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    animateIcon: Boolean = false
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = CircleShape
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(38.dp)
            .vidoPressScale(interaction, pressedScale = 0.88f)
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.24f))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.28f),
                        Color.White.copy(alpha = 0.10f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.56f),
                        Color.White.copy(alpha = 0.18f)
                    )
                ),
                shape = shape
            )
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true, color = Color.White),
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        if (animateIcon) {
            AnimatedContent(
                targetState = icon,
                transitionSpec = {
                    (fadeIn(VidoMotion.fluidTween(160)) + scaleIn(initialScale = 0.72f))
                        .togetherWith(fadeOut(VidoMotion.fluidTween(120)) + scaleOut(targetScale = 0.72f))
                },
                label = "glassy_icon_morph"
            ) { currentIcon ->
                Icon(
                    imageVector = currentIcon,
                    contentDescription = contentDescription,
                    tint = Color.White.copy(alpha = 0.96f),
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color.White.copy(alpha = 0.96f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun MediaFooterBar(
    sponsor: RemoteSponsor,
    safeLogoUrl: String?,
    safeCtaUrl: String?,
    onOpenUrl: (String) -> Unit,
    onKnowMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val nameInteraction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = nameInteraction,
                    indication = null,
                    onClickLabel = stringResource(R.string.sponsor_know_more, sponsor.name),
                    onClick = onKnowMore
                )
                .padding(vertical = 4.dp)
                .testTag("sponsor_info_${sponsor.id}")
        ) {
            SponsorAvatar(
                name = sponsor.name,
                imageUrl = safeLogoUrl,
                size = 28.dp,
                circular = true,
                ringWidth = 1.dp
            )
            Text(
                text = sponsor.name,
                style = MaterialTheme.typography.labelLarge.copy(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.45f),
                        offset = Offset(0f, 1f),
                        blurRadius = 6f
                    )
                ),
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (safeCtaUrl != null) {
            GlassyMediaIconButton(
                icon = OpenExternalIcon,
                contentDescription = sponsor.ctaLabel.ifBlank { sponsor.name },
                onClick = { onOpenUrl(safeCtaUrl) },
                testTag = "sponsor_cta_${sponsor.id}"
            )
        }
    }
}

@Composable
private fun VideoSponsorCard(
    sponsor: RemoteSponsor,
    isActivePage: Boolean,
    isSheetOpen: Boolean,
    onOpenUrl: (String) -> Unit,
    onCopyPromoCode: (String) -> Unit,
    onKnowMore: () -> Unit
) {
    val safeVideoUrl = remember(sponsor.videoUrl) { RemoteUrlValidator.safeHttpsUrl(sponsor.videoUrl) }
    val safePosterUrl = remember(sponsor.bannerUrl, sponsor.logoUrl) {
        RemoteUrlValidator.safeHttpsUrl(sponsor.bannerUrl) ?: RemoteUrlValidator.safeHttpsUrl(sponsor.logoUrl)
    }
    val safeLogoUrl = remember(sponsor.logoUrl) { RemoteUrlValidator.safeHttpsUrl(sponsor.logoUrl) }
    val safeCtaUrl = remember(sponsor.ctaUrl) { RemoteUrlValidator.safeExternalUrl(sponsor.ctaUrl) }

    var isPlaying by remember(sponsor.id) { mutableStateOf(true) }
    var isMuted by remember(sponsor.id) { mutableStateOf(true) }
    var hasPlaybackError by remember(sponsor.id, safeVideoUrl) { mutableStateOf(false) }

    val canPlayVideo = safeVideoUrl != null && !hasPlaybackError

    SponsorCardSurface(testTag = "sponsor_video_card_${sponsor.id}") {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(204.dp)
                .then(
                    if (canPlayVideo) {
                        Modifier
                            .clickable(
                                onClickLabel = stringResource(
                                    if (isPlaying) R.string.sponsor_video_pause else R.string.sponsor_video_play
                                ),
                                onClick = { isPlaying = !isPlaying }
                            )
                            .testTag("sponsor_video_play_toggle_${sponsor.id}")
                    } else {
                        Modifier
                    }
                )
        ) {
            SponsorMediaBackdrop(
                name = sponsor.name,
                imageUrl = safePosterUrl,
                modifier = Modifier.fillMaxSize()
            )

            if (safeVideoUrl != null && !hasPlaybackError && isActivePage) {
                InlineSponsorVideoPlayer(
                    videoUrl = safeVideoUrl,
                    playWhenReady = isPlaying && !isSheetOpen,
                    isMuted = isMuted,
                    onError = { hasPlaybackError = true },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Quiet bottom scrim only — keeps top media completely open
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.72f)
                            )
                        )
                    )
            )

            // Centered subtle Play indicator appears only when user pauses playback
            if (canPlayVideo && !isPlaying && !isSheetOpen) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.44f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // Single glassy mute droplet at top-right (only when video is active)
            if (canPlayVideo) {
                GlassyMediaIconButton(
                    icon = if (isMuted) VolumeOffIcon else VolumeUpIcon,
                    contentDescription = stringResource(
                        if (isMuted) R.string.sponsor_video_unmute else R.string.sponsor_video_mute
                    ),
                    onClick = { isMuted = !isMuted },
                    testTag = "sponsor_video_mute_toggle_${sponsor.id}",
                    animateIcon = true,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                )
            }

            // Clean box-free bottom bar: avatar + name on left, single glassy open icon on right
            MediaFooterBar(
                sponsor = sponsor,
                safeLogoUrl = safeLogoUrl,
                safeCtaUrl = safeCtaUrl,
                onOpenUrl = onOpenUrl,
                onKnowMore = onKnowMore,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun InlineSponsorVideoPlayer(
    videoUrl: String,
    playWhenReady: Boolean,
    isMuted: Boolean,
    onError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isBuffering by remember(videoUrl) { mutableStateOf(true) }
    var firstFrameRendered by remember(videoUrl) { mutableStateOf(false) }

    val videoAlpha by animateFloatAsState(
        targetValue = if (firstFrameRendered) 1f else 0f,
        animationSpec = tween(260),
        label = "sponsor_video_fade"
    )

    val exoPlayer = remember(videoUrl) {
        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(12_000)
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) Vido/1.1.1")
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(4_000, 15_000, 1_000, 2_000)
            .build()
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpDataSourceFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                false
            )
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
                volume = if (isMuted) 0f else 1f
                setMediaItem(MediaItem.fromUri(Uri.parse(videoUrl)))
                this.playWhenReady = playWhenReady
                prepare()
            }
    }

    LaunchedEffect(playWhenReady) {
        exoPlayer.playWhenReady = playWhenReady
    }
    LaunchedEffect(isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
            }

            override fun onRenderedFirstFrame() {
                firstFrameRendered = true
                isBuffering = false
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                onError()
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) view.player = exoPlayer
            },
            modifier = Modifier
                .fillMaxSize()
                .alpha(videoAlpha)
        )
        if (isBuffering && !firstFrameRendered) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(38.dp)
                    .shadow(8.dp, CircleShape)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BannerSponsorCard(
    sponsor: RemoteSponsor,
    onOpenUrl: (String) -> Unit,
    onCopyPromoCode: (String) -> Unit,
    onKnowMore: () -> Unit
) {
    val safeBannerUrl = remember(sponsor.bannerUrl) { RemoteUrlValidator.safeHttpsUrl(sponsor.bannerUrl) }
    val safeLogoUrl = remember(sponsor.logoUrl) { RemoteUrlValidator.safeHttpsUrl(sponsor.logoUrl) }
    val safeCtaUrl = remember(sponsor.ctaUrl) { RemoteUrlValidator.safeExternalUrl(sponsor.ctaUrl) }

    SponsorCardSurface(testTag = "sponsor_banner_card_${sponsor.id}") {
        if (safeBannerUrl != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(196.dp)
            ) {
                SponsorMediaBackdrop(
                    name = sponsor.name,
                    imageUrl = safeBannerUrl,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.Transparent,
                                    1.0f to Color.Black.copy(alpha = 0.72f)
                                )
                            )
                        )
                )

                MediaFooterBar(
                    sponsor = sponsor,
                    safeLogoUrl = safeLogoUrl,
                    safeCtaUrl = safeCtaUrl,
                    onOpenUrl = onOpenUrl,
                    onKnowMore = onKnowMore,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .clickable(
                            onClickLabel = stringResource(R.string.sponsor_know_more, sponsor.name),
                            onClick = onKnowMore
                        )
                        .testTag("sponsor_info_${sponsor.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SponsorAvatar(
                        name = sponsor.name,
                        imageUrl = safeLogoUrl,
                        size = 40.dp,
                        circular = true,
                        ringWidth = 1.dp
                    )
                    Text(
                        text = sponsor.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                SponsorActionRow(
                    sponsor = sponsor,
                    safeCtaUrl = safeCtaUrl,
                    onOpenUrl = onOpenUrl,
                    onCopyPromoCode = onCopyPromoCode
                )
            }
        }
    }
}

@Composable
private fun ProfileSponsorCard(
    sponsor: RemoteSponsor,
    onOpenUrl: (String) -> Unit,
    onKnowMore: () -> Unit
) {
    val safeAvatarUrl = remember(sponsor.logoUrl) { RemoteUrlValidator.safeHttpsUrl(sponsor.logoUrl) }
    val safeCtaUrl = remember(sponsor.ctaUrl) { RemoteUrlValidator.safeExternalUrl(sponsor.ctaUrl) }
    val cardShape = RoundedCornerShape(28.dp)
    val shadowInk = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f)
    var backdropLoaded by remember(safeAvatarUrl) { mutableStateOf(false) }
    val backdropAlpha by animateFloatAsState(
        targetValue = if (backdropLoaded) 0.85f else 0f,
        animationSpec = tween(320),
        label = "profile_backdrop_fade"
    )
    val identityInteraction = remember { MutableInteractionSource() }

    Surface(
        shape = cardShape,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f),
        border = BorderStroke(
            width = 0.75.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.34f),
                    Color.White.copy(alpha = 0.10f)
                )
            )
        ),
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 10.dp,
                shape = cardShape,
                ambientColor = shadowInk,
                spotColor = shadowInk
            )
            .testTag("sponsor_profile_card_${sponsor.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(106.dp)
        ) {
            // Base atmospheric gradient wash (also serves as graceful fallback on API 26–30)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.84f),
                                Color.Black.copy(alpha = 0.92f)
                            )
                        )
                    )
            )

            // Blurred creator avatar backdrop on Android 12+ (API 31+)
            if (safeAvatarUrl != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                AsyncImage(
                    model = safeAvatarUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onSuccess = { backdropLoaded = true },
                    onError = { backdropLoaded = false },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.25f
                            scaleY = 1.25f
                            alpha = backdropAlpha
                        }
                        .blur(
                            radius = 28.dp,
                            edgeTreatment = BlurredEdgeTreatment.Rectangle
                        )
                )
            }

            // Frosted dark gradient scrim + subtle top specular glass sheen
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.44f),
                                Color.Black.copy(alpha = 0.56f)
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.14f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(
                            interactionSource = identityInteraction,
                            indication = null,
                            onClickLabel = stringResource(R.string.sponsor_know_more, sponsor.name),
                            onClick = onKnowMore
                        )
                        .padding(vertical = 6.dp)
                        .testTag("sponsor_info_${sponsor.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SponsorAvatar(
                        name = sponsor.name,
                        imageUrl = safeAvatarUrl,
                        size = 54.dp,
                        circular = true,
                        ringWidth = 2.dp,
                        ringColor = Color.White.copy(alpha = 0.72f),
                        shadowElevation = 6.dp
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = sponsor.name,
                            style = MaterialTheme.typography.titleMedium.copy(
                                shadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.40f),
                                    offset = Offset(0f, 1f),
                                    blurRadius = 6f
                                )
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val hasHandle = sponsor.handle.isNotBlank()
                        val hasFollowers = sponsor.followersLabel.isNotBlank()
                        if (hasHandle || hasFollowers) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (hasHandle) {
                                    Text(
                                        text = sponsor.handle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.80f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                                if (hasFollowers) {
                                    if (hasHandle) {
                                        Text(
                                            text = "·",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.56f)
                                        )
                                    }
                                    Text(
                                        text = sponsor.followersLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.76f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (safeCtaUrl != null) {
                    GlassyMediaIconButton(
                        icon = OpenExternalIcon,
                        contentDescription = sponsor.ctaLabel.ifBlank { sponsor.name },
                        onClick = { onOpenUrl(safeCtaUrl) },
                        testTag = "sponsor_cta_${sponsor.id}"
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactSponsorCard(
    sponsor: RemoteSponsor,
    onOpenUrl: (String) -> Unit,
    onCopyPromoCode: (String) -> Unit,
    onKnowMore: () -> Unit
) {
    val safeLogoUrl = remember(sponsor.logoUrl) { RemoteUrlValidator.safeHttpsUrl(sponsor.logoUrl) }
    val safeCtaUrl = remember(sponsor.ctaUrl) { RemoteUrlValidator.safeExternalUrl(sponsor.ctaUrl) }
    val hasPromo = sponsor.promoCode.isNotBlank()

    SponsorCardSurface(
        testTag = "sponsor_compact_card_${sponsor.id}",
        modifier = if (safeCtaUrl != null && !hasPromo) {
            Modifier.clickable { onOpenUrl(safeCtaUrl) }
        } else {
            Modifier
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(end = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            onClickLabel = stringResource(R.string.sponsor_know_more, sponsor.name),
                            onClick = onKnowMore
                        )
                        .testTag("sponsor_info_${sponsor.id}")
                ) {
                    SponsorAvatar(
                        name = sponsor.name,
                        imageUrl = safeLogoUrl,
                        size = 44.dp,
                        circular = false,
                        ringWidth = 1.dp
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = sponsor.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (sponsor.tagline.isNotBlank()) {
                            Text(
                                text = sponsor.tagline,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (safeCtaUrl != null && !hasPromo) {
                    val primaryTint = MaterialTheme.colorScheme.primary
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        primaryTint.copy(alpha = 0.84f),
                                        primaryTint.copy(alpha = 0.96f)
                                    )
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                            .clickable(onClick = { onOpenUrl(safeCtaUrl) })
                            .testTag("sponsor_cta_${sponsor.id}")
                    ) {
                        Icon(
                            imageVector = OpenExternalIcon,
                            contentDescription = sponsor.ctaLabel.ifBlank { sponsor.name },
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
            if (hasPromo) {
                Box(modifier = Modifier.padding(end = 8.dp)) {
                    SponsorActionRow(
                        sponsor = sponsor,
                        safeCtaUrl = safeCtaUrl,
                        onOpenUrl = onOpenUrl,
                        onCopyPromoCode = onCopyPromoCode
                    )
                }
            }
        }
    }
}

@Composable
private fun SponsorActionRow(
    sponsor: RemoteSponsor,
    safeCtaUrl: String?,
    onOpenUrl: (String) -> Unit,
    onCopyPromoCode: (String) -> Unit,
    floatingOnMedia: Boolean = false
) {
    val promo = sponsor.promoCode.trim()
    if (promo.isEmpty() && safeCtaUrl == null) return

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (promo.isNotEmpty()) {
            PromoCodeChip(
                code = promo,
                sponsorId = sponsor.id,
                onCopy = onCopyPromoCode,
                floatingOnMedia = floatingOnMedia
            )
        }
        Spacer(Modifier.weight(1f))
        if (safeCtaUrl != null) {
            val primaryTint = MaterialTheme.colorScheme.primary
            val glassTop = if (floatingOnMedia) 0.76f else 0.82f
            val glassBottom = if (floatingOnMedia) 0.90f else 0.95f
            val borderColor = if (floatingOnMedia) {
                Color.White.copy(alpha = 0.30f)
            } else {
                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.22f)
            }
            val ctaInteraction = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(38.dp)
                    .vidoPressScale(ctaInteraction, pressedScale = 0.94f)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                primaryTint.copy(alpha = glassTop),
                                primaryTint.copy(alpha = glassBottom)
                            )
                        )
                    )
                    .border(1.dp, borderColor, CircleShape)
                    .clickable(
                        interactionSource = ctaInteraction,
                        indication = ripple(color = MaterialTheme.colorScheme.onPrimary),
                        onClick = { onOpenUrl(safeCtaUrl) }
                    )
                    .testTag("sponsor_cta_${sponsor.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = sponsor.ctaLabel.ifBlank { "Learn more" },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PromoCodeChip(
    code: String,
    sponsorId: Long,
    onCopy: (String) -> Unit,
    floatingOnMedia: Boolean = false
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(code) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800L)
            copied = false
        }
    }

    val glassBase = if (floatingOnMedia) {
        MaterialTheme.colorScheme.surfaceContainerLowest
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val glassBorder = if (floatingOnMedia) {
        Color.White.copy(alpha = 0.50f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.56f)
    }

    val promoInteraction = remember { MutableInteractionSource() }
    val animatedBorder by animateColorAsState(
        targetValue = if (copied) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else glassBorder,
        animationSpec = VidoMotion.fluidTween(200),
        label = "promo_border_color"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(38.dp)
            .vidoPressScale(promoInteraction, pressedScale = 0.94f)
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(
                    colors = if (floatingOnMedia) {
                        listOf(glassBase.copy(alpha = 0.84f), glassBase.copy(alpha = 0.72f))
                    } else {
                        listOf(glassBase.copy(alpha = 0.92f), glassBase.copy(alpha = 0.78f))
                    }
                )
            )
            .border(1.dp, animatedBorder, CircleShape)
            .clickable(
                interactionSource = promoInteraction,
                indication = ripple()
            ) {
                clipboard.setText(AnnotatedString(code))
                copied = true
                onCopy(code)
            }
            .testTag("sponsor_promo_$sponsorId")
    ) {
        AnimatedContent(
            targetState = copied,
            transitionSpec = {
                (fadeIn(VidoMotion.fluidTween(180)) + scaleIn(initialScale = 0.88f))
                    .togetherWith(fadeOut(VidoMotion.fluidTween(130)) + scaleOut(targetScale = 0.88f))
                    .using(SizeTransform(clip = false))
            },
            label = "promo_copied_morph"
        ) { isCopied ->
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (isCopied) Icons.Rounded.Check else SponsorCopyIcon,
                    contentDescription = if (isCopied) "Copied" else "Copy code",
                    tint = if (isCopied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (isCopied) "Copied" else code,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.3.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
internal fun SponsorAvatar(
    name: String,
    imageUrl: String?,
    size: Dp,
    circular: Boolean,
    ringWidth: Dp = 0.dp,
    ringColor: Color? = null,
    shadowElevation: Dp = 0.dp
) {
    val shape = if (circular) CircleShape else RoundedCornerShape(14.dp)
    val shadowInk = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f)
    val resolvedRingColor = ringColor ?: MaterialTheme.colorScheme.surfaceContainerLowest
    Box(
        modifier = Modifier
            .size(size)
            .then(
                if (shadowElevation > 0.dp) {
                    Modifier.shadow(
                        elevation = shadowElevation,
                        shape = shape,
                        ambientColor = shadowInk,
                        spotColor = shadowInk
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(
                if (ringWidth > 0.dp) {
                    Modifier.border(
                        width = ringWidth,
                        color = resolvedRingColor,
                        shape = shape
                    )
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        if (imageUrl != null) {
            AsyncImage(
                model = imageUrl,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = name.trim().take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private val VolumeUpIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "VolumeUp",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(3f, 9f)
            verticalLineToRelative(6f)
            horizontalLineToRelative(4f)
            lineToRelative(5f, 5f)
            verticalLineTo(4f)
            lineTo(7f, 9f)
            horizontalLineTo(3f)
            close()
            moveTo(16.5f, 12f)
            curveToRelative(0f, -1.77f, -1.02f, -3.29f, -2.5f, -4.03f)
            verticalLineToRelative(8.05f)
            curveToRelative(1.48f, -0.73f, 2.5f, -2.25f, 2.5f, -4.02f)
            close()
            moveTo(14f, 3.23f)
            verticalLineToRelative(2.06f)
            curveToRelative(2.89f, 0.86f, 5f, 3.54f, 5f, 6.71f)
            reflectiveCurveToRelative(-2.11f, 5.85f, -5f, 6.71f)
            verticalLineToRelative(2.06f)
            curveToRelative(4.01f, -0.91f, 7f, -4.49f, 7f, -8.77f)
            reflectiveCurveToRelative(-2.99f, -7.86f, -7f, -8.77f)
            close()
        }
    }.build()
}

private val VolumeOffIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "VolumeOff",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(16.5f, 12f)
            curveToRelative(0f, -1.77f, -1.02f, -3.29f, -2.5f, -4.03f)
            verticalLineToRelative(2.21f)
            lineToRelative(2.45f, 2.45f)
            curveToRelative(0.03f, -0.2f, 0.05f, -0.41f, 0.05f, -0.63f)
            close()
            moveTo(19f, 12f)
            curveToRelative(0f, 0.94f, -0.2f, 1.82f, -0.54f, 2.64f)
            lineToRelative(1.51f, 1.51f)
            curveTo(20.63f, 14.91f, 21f, 13.5f, 21f, 12f)
            curveToRelative(0f, -4.28f, -2.99f, -7.86f, -7f, -8.77f)
            verticalLineToRelative(2.06f)
            curveToRelative(2.89f, 0.86f, 5f, 3.54f, 5f, 6.71f)
            close()
            moveTo(4.27f, 3f)
            lineTo(3f, 4.27f)
            lineTo(7.73f, 9f)
            horizontalLineTo(3f)
            verticalLineToRelative(6f)
            horizontalLineToRelative(4f)
            lineToRelative(5f, 5f)
            verticalLineToRelative(-6.73f)
            lineToRelative(4.25f, 4.25f)
            curveToRelative(-0.67f, 0.52f, -1.42f, 0.93f, -2.25f, 1.18f)
            verticalLineToRelative(2.06f)
            curveToRelative(1.38f, -0.31f, 2.63f, -0.95f, 3.69f, -1.81f)
            lineTo(19.73f, 21f)
            lineTo(21f, 19.73f)
            lineToRelative(-9f, -9f)
            lineTo(4.27f, 3f)
            close()
            moveTo(12f, 4f)
            lineTo(9.91f, 6.09f)
            lineTo(12f, 8.18f)
            verticalLineTo(4f)
            close()
        }
    }.build()
}

internal val SponsorCopyIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "CopyCode",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(16f, 1f)
            horizontalLineTo(4f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(14f)
            horizontalLineToRelative(2f)
            verticalLineTo(3f)
            horizontalLineToRelative(12f)
            verticalLineTo(1f)
            close()
            moveTo(19f, 5f)
            horizontalLineTo(8f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(14f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(11f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(7f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            close()
            moveTo(19f, 21f)
            horizontalLineTo(8f)
            verticalLineTo(7f)
            horizontalLineToRelative(11f)
            verticalLineToRelative(14f)
            close()
        }
    }.build()
}

private val OpenExternalIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "OpenExternal",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(19f, 19f)
            horizontalLineTo(5f)
            verticalLineTo(5f)
            horizontalLineToRelative(7f)
            verticalLineTo(3f)
            horizontalLineTo(5f)
            curveToRelative(-1.11f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(14f)
            curveToRelative(0f, 1.1f, 0.89f, 2f, 2f, 2f)
            horizontalLineToRelative(14f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineToRelative(-7f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(7f)
            close()
            moveTo(14f, 3f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(3.59f)
            lineToRelative(-9.83f, 9.83f)
            lineToRelative(1.41f, 1.41f)
            lineTo(19f, 6.41f)
            verticalLineTo(10f)
            horizontalLineToRelative(2f)
            verticalLineTo(3f)
            horizontalLineToRelative(-7f)
            close()
        }
    }.build()
}
