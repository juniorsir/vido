package io.github.juniorsir.vido.ui.components

import androidx.annotation.RawRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import io.github.juniorsir.vido.R
import io.github.juniorsir.vido.ui.theme.BodyFontFamily
import io.github.juniorsir.vido.ui.theme.DisplayFontFamily
import io.github.juniorsir.vido.ui.theme.VidoMotion
import kotlinx.coroutines.delay

@Composable
fun VidoLottieAnimation(
    @RawRes rawRes: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    iterations: Int = LottieConstants.IterateForever,
    speed: Float = 1f
) {
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(rawRes))
    val progress by animateLottieCompositionAsState(
        composition = composition,
        iterations = iterations,
        speed = speed,
        isPlaying = true
    )

    val a11yModifier = if (!contentDescription.isNullOrBlank()) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else {
        modifier
    }

    LottieAnimation(
        composition = composition,
        progress = { progress },
        modifier = a11yModifier
    )
}

/**
 * Animated cold-launch splash screen pairing Vido's sculptural logo mark
 * with a monochrome Lottie pulse ring and staggered typography over a seamless curtain.
 */
@Composable
fun VidoSplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    var revealed by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (visible) {
            revealed = true
            delay(650L)
            onFinished()
        }
    }

    val logoScale by animateFloatAsState(
        targetValue = if (revealed) 1f else 0.90f,
        animationSpec = VidoMotion.fluidSpring(),
        label = "splash_logo_scale"
    )
    val logoAlpha by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = VidoMotion.fluidTween(260),
        label = "splash_logo_alpha"
    )
    val titleAlpha by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = VidoMotion.fluidTween(300),
        label = "splash_title_alpha"
    )
    val titleOffsetY by animateDpAsState(
        targetValue = if (revealed) 0.dp else 10.dp,
        animationSpec = VidoMotion.dpSpring(),
        label = "splash_title_offset"
    )
    val subtitleAlpha by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(
            durationMillis = 320,
            delayMillis = 120,
            easing = VidoMotion.EaseOutFluid
        ),
        label = "splash_subtitle_alpha"
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(VidoMotion.fluidTween(120)),
        exit = fadeOut(VidoMotion.fluidTween(380)) +
            scaleOut(targetScale = 1.03f, animationSpec = VidoMotion.fluidTween(380)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.98f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onFinished
                )
                .padding(32.dp)
                .testTag("vido_splash_overlay"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier.size(136.dp),
                    contentAlignment = Alignment.Center
                ) {
                    VidoLottieAnimation(
                        rawRes = R.raw.lottie_vido_inspecting,
                        contentDescription = null,
                        iterations = LottieConstants.IterateForever,
                        modifier = Modifier.size(136.dp)
                    )
                    val logoShape = RoundedCornerShape(24.dp)
                    Image(
                        painter = painterResource(R.drawable.vido_logo_mark),
                        contentDescription = "Vido logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(88.dp)
                            .graphicsLayer {
                                scaleX = logoScale
                                scaleY = logoScale
                                alpha = logoAlpha
                            }
                            .shadow(
                                elevation = 14.dp,
                                shape = logoShape,
                                ambientColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f),
                                spotColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f)
                            )
                            .clip(logoShape)
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                shape = logoShape
                            )
                    )
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = stringResource(R.string.app_name),
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 44.sp,
                    lineHeight = 48.sp,
                    letterSpacing = (-2.0).sp,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .offset(y = titleOffsetY)
                        .graphicsLayer { alpha = titleAlpha }
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = "Save video & audio cleanly",
                    fontFamily = BodyFontFamily,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer { alpha = subtitleAlpha }
                )
            }
        }
    }
}
