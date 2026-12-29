package io.github.juniorsir.vido.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import io.github.juniorsir.vido.R
import io.github.juniorsir.vido.core.model.RemoteAnnouncementConfig
import io.github.juniorsir.vido.core.model.RemoteSocial
import io.github.juniorsir.vido.core.model.RemoteSponsor
import io.github.juniorsir.vido.core.model.RemoteUrlValidator
import java.util.Locale

@Composable
fun MaintenanceModeDialog(
    message: String,
    isChecking: Boolean = false,
    onRetry: () -> Unit
) {
    val displayMessage = message.trim().ifEmpty {
        stringResource(R.string.maintenance_default_message)
    }

    Dialog(
        onDismissRequest = { /* Maintenance mode cannot be dismissed */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("maintenance_mode_dialog")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ActionIconBadge(
                    icon = Icons.Rounded.Warning,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    containerColor = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.maintenance_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = displayMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = onRetry,
                    enabled = !isChecking,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("maintenance_retry_button")
                ) {
                    Text(
                        if (isChecking) stringResource(R.string.maintenance_checking)
                        else stringResource(R.string.app_update_retry)
                    )
                }
            }
        }
    }
}

@Composable
fun AnnouncementBanner(
    announcement: RemoteAnnouncementConfig,
    onOpenUrl: (String) -> Unit,
    onDismiss: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val severity = announcement.severity.lowercase(Locale.ROOT)
    val isWarningOrError = severity == "warning" || severity == "error" || severity == "critical"
    val containerColor = when (severity) {
        "error", "critical" -> MaterialTheme.colorScheme.errorContainer
        "warning" -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.94f)
    }
    val contentColor = when (severity) {
        "error", "critical" -> MaterialTheme.colorScheme.onErrorContainer
        "warning" -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val subColor = when (severity) {
        "error", "critical" -> MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
        "warning" -> MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val safeCtaUrl = remember(announcement.ctaUrl) { RemoteUrlValidator.safeExternalUrl(announcement.ctaUrl) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("remote_announcement_banner")
    ) {
        Column(
            modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = if (announcement.dismissible) 4.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (isWarningOrError) Icons.Rounded.Warning else Icons.Rounded.Info,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (announcement.title.isNotBlank()) {
                        Text(
                            text = announcement.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = contentColor
                        )
                    }
                    if (announcement.message.isNotBlank()) {
                        Text(
                            text = announcement.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = subColor
                        )
                    }
                }
                if (announcement.dismissible) {
                    IconButton(
                        onClick = { onDismiss(announcement.id) },
                        modifier = Modifier.testTag("remote_announcement_dismiss")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss announcement",
                            tint = subColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            if (safeCtaUrl != null && announcement.ctaLabel.isNotBlank()) {
                TextButton(
                    onClick = { onOpenUrl(safeCtaUrl) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .padding(start = 20.dp)
                        .testTag("remote_announcement_cta")
                ) {
                    Text(
                        text = announcement.ctaLabel,
                        color = contentColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
fun SponsorsCard(
    sponsors: List<RemoteSponsor>,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = remember(sponsors) {
        sponsors
            .filter { it.name.isNotBlank() }
            .sortedBy { it.sortOrder }
    }
    if (visible.isEmpty()) return

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("sponsors_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.settings_sponsors_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
            )
            visible.forEachIndexed { index, sponsor ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
                SponsorRow(sponsor = sponsor, onOpenUrl = onOpenUrl)
            }
        }
    }
}

@Composable
private fun SponsorRow(
    sponsor: RemoteSponsor,
    onOpenUrl: (String) -> Unit
) {
    val safeCtaUrl = remember(sponsor.ctaUrl) { RemoteUrlValidator.safeExternalUrl(sponsor.ctaUrl) }
    val safeLogoUrl = remember(sponsor.logoUrl) { RemoteUrlValidator.safeHttpsUrl(sponsor.logoUrl) }
    val safeBannerUrl = remember(sponsor.bannerUrl) { RemoteUrlValidator.safeHttpsUrl(sponsor.bannerUrl) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (safeCtaUrl != null) {
                    Modifier.clickable { onOpenUrl(safeCtaUrl) }
                } else {
                    Modifier
                }
            )
            .padding(16.dp)
            .testTag("sponsor_item_${sponsor.id}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (safeBannerUrl != null) {
            AsyncImage(
                model = safeBannerUrl,
                contentDescription = sponsor.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2.6f)
                    .clip(RoundedCornerShape(12.dp))
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (safeLogoUrl != null) {
                AsyncImage(
                    model = safeLogoUrl,
                    contentDescription = sponsor.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = sponsor.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (sponsor.tier.isNotBlank()) {
                        MonoBadge(text = sponsor.tier.replaceFirstChar { it.titlecase(Locale.ROOT) })
                    }
                }
                if (sponsor.tagline.isNotBlank()) {
                    Text(
                        text = sponsor.tagline,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (safeCtaUrl != null) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = sponsor.ctaLabel.ifBlank { sponsor.name },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun SocialsCard(
    socials: List<RemoteSocial>,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = remember(socials) {
        socials
            .filter { it.label.isNotBlank() && RemoteUrlValidator.safeExternalUrl(it.url) != null }
            .sortedBy { it.sortOrder }
    }
    if (visible.isEmpty()) return

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_socials_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.settings_socials_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
            )
            visible.forEachIndexed { index, social ->
                val safeUrl = RemoteUrlValidator.safeExternalUrl(social.url) ?: return@forEachIndexed
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable { onOpenUrl(safeUrl) }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("social_item_${social.platform.lowercase(Locale.ROOT)}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = social.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (social.handle.isNotBlank()) {
                            Text(
                                text = social.handle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = social.label,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
