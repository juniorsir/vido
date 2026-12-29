package io.github.juniorsir.vido.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import java.net.URI
import java.util.Locale

@Serializable
data class RemoteConfigPayload(
    @SerialName("schema_version") val schemaVersion: Int = 1,
    @SerialName("updated_at") val updatedAt: String = "",
    val app: RemoteAppConfig = RemoteAppConfig(),
    val ytdlp: RemoteYtDlpConfig = RemoteYtDlpConfig(),
    val announcement: RemoteAnnouncementConfig = RemoteAnnouncementConfig(),
    val sponsors: List<RemoteSponsor> = emptyList(),
    val socials: List<RemoteSocial> = emptyList(),
    val flags: RemoteFlagsConfig = RemoteFlagsConfig(),
    val extra: JsonObject? = null
)

@Serializable
data class RemoteAppConfig(
    @SerialName("latest_version") val latestVersion: String = "",
    @SerialName("version_name") val versionName: String = "",
    @SerialName("min_supported_version") val minSupportedVersion: String = "",
    @SerialName("force_update") val forceUpdate: Boolean = false,
    @SerialName("release_title") val releaseTitle: String = "",
    @SerialName("release_notes") val releaseNotes: String = "",
    @SerialName("release_page_url") val releasePageUrl: String = "",
    @SerialName("checksum_url") val checksumUrl: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val assets: List<RemoteAppAsset> = emptyList()
)

@Serializable
data class RemoteAppAsset(
    val name: String = "",
    @SerialName("download_url") val downloadUrl: String = "",
    @SerialName("size_bytes") val sizeBytes: Long? = null,
    val sha256: String? = null
)

@Serializable
data class RemoteYtDlpConfig(
    @SerialName("latest_version") val latestVersion: String = "",
    @SerialName("release_page_url") val releasePageUrl: String = "",
    @SerialName("download_url") val downloadUrl: String = "",
    @SerialName("sha256_url") val sha256Url: String = "",
    @SerialName("force_update") val forceUpdate: Boolean = false,
    @SerialName("synced_at") val syncedAt: String = ""
)

@Serializable
data class RemoteAnnouncementConfig(
    val enabled: Boolean = false,
    val id: String = "",
    val title: String = "",
    val message: String = "",
    val severity: String = "info",
    @SerialName("cta_label") val ctaLabel: String = "",
    @SerialName("cta_url") val ctaUrl: String = "",
    val dismissible: Boolean = true
) {
    val isDisplayable: Boolean
        get() = enabled && (title.isNotBlank() || message.isNotBlank())
}

enum class SponsorCardKind {
    VIDEO,
    BANNER,
    PROFILE,
    COMPACT
}

@Serializable
data class RemoteSponsor(
    val id: Long = 0L,
    val name: String = "",
    val tagline: String = "",
    @SerialName("logo_url") val logoUrl: String = "",
    @SerialName("banner_url") val bannerUrl: String = "",
    @SerialName("cta_label") val ctaLabel: String = "Learn more",
    @SerialName("cta_url") val ctaUrl: String = "",
    val tier: String = "partner",
    @SerialName("sort_order") val sortOrder: Int = 0,
    val type: String = "",
    @SerialName("video_url") val videoUrl: String = "",
    val handle: String = "",
    @SerialName("followers_label") val followersLabel: String = "",
    @SerialName("promo_code") val promoCode: String = "",
    val badge: String = ""
) {
    fun resolvedKind(): SponsorCardKind {
        val explicit = type.trim().lowercase(Locale.ROOT)
        return when (explicit) {
            "video" -> if (RemoteUrlValidator.safeHttpsUrl(videoUrl) != null) SponsorCardKind.VIDEO
                else if (RemoteUrlValidator.safeHttpsUrl(bannerUrl) != null) SponsorCardKind.BANNER
                else SponsorCardKind.COMPACT
            "banner" -> SponsorCardKind.BANNER
            "profile", "creator" -> SponsorCardKind.PROFILE
            "compact", "link" -> SponsorCardKind.COMPACT
            else -> when {
                RemoteUrlValidator.safeHttpsUrl(videoUrl) != null -> SponsorCardKind.VIDEO
                RemoteUrlValidator.safeHttpsUrl(bannerUrl) != null -> SponsorCardKind.BANNER
                handle.isNotBlank() || followersLabel.isNotBlank() -> SponsorCardKind.PROFILE
                else -> SponsorCardKind.COMPACT
            }
        }
    }

    val displayBadge: String
        get() = badge.trim().ifBlank { tier.trim().replaceFirstChar { it.titlecase(Locale.ROOT) } }
}

@Serializable
data class RemoteSocial(
    val id: Long = 0L,
    val platform: String = "",
    val label: String = "",
    val url: String = "",
    val handle: String = "",
    @SerialName("sort_order") val sortOrder: Int = 0
)

@Serializable
data class RemoteFlagsConfig(
    @SerialName("maintenance_mode") val maintenanceMode: Boolean = false,
    @SerialName("maintenance_message") val maintenanceMessage: String = "",
    @SerialName("sponsor_section_enabled") val sponsorSectionEnabled: Boolean = true,
    @SerialName("socials_section_enabled") val socialsSectionEnabled: Boolean = true,
    @SerialName("recommended_poll_interval_minutes") val recommendedPollIntervalMinutes: Int = 360
)

sealed interface RemoteConfigFetchResult {
    data class Success(
        val config: RemoteConfigPayload,
        val etag: String?,
        val notModified: Boolean
    ) : RemoteConfigFetchResult

    data class Failed(
        val message: String,
        val cachedConfig: RemoteConfigPayload? = null
    ) : RemoteConfigFetchResult
}

object RemoteUrlValidator {
    fun safeHttpsUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "https") return null
        if (uri.host.isNullOrBlank()) return null
        return trimmed
    }

    fun safeExternalUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "https" && scheme != "http") return null
        if (uri.host.isNullOrBlank()) return null
        return trimmed
    }
}
