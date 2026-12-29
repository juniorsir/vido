package io.github.juniorsir.vido.core.util

import io.github.juniorsir.vido.core.model.FormatOption
import io.github.juniorsir.vido.core.model.MediaMetadata
import io.github.juniorsir.vido.core.model.PlaylistEntry
import io.github.juniorsir.vido.core.model.SubtitleOption
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.net.URI
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

object MediaUtils {

    private val urlRegex = Regex("""https?://[^\s<>"'\]\)]+""", RegexOption.IGNORE_CASE)
    private val illegalFilenameChars = Regex("""[\\/:*?"<>|\x00-\x1F]""")
    private val sensitiveQueryKeys = setOf(
        "token", "auth", "signature", "sig", "key", "api_key", "apikey",
        "access_token", "session", "cookie", "password", "secret", "expires", "policy"
    )

    fun isValidHttpUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun extractUrlFromSharedText(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val sanitized = raw
            .replace("\u200B", "")
            .replace("\uFEFF", "")
            .replace("&amp;", "&", ignoreCase = true)
        val match = urlRegex.find(sanitized)?.value ?: return null
        val cleaned = match.trimEnd('.', ',', ';', '!', '?', ':')
        return cleaned.takeIf { isValidHttpUrl(it) }
    }

    fun extractSharedUrl(candidates: Iterable<String?>): String? {
        for (candidate in candidates) {
            val extracted = extractUrlFromSharedText(candidate)
            if (extracted != null) return extracted
        }
        return null
    }

    fun redactUrlForLogs(raw: String): String {
        return try {
            val uri = URI(raw.trim())
            val query = uri.rawQuery
            if (query.isNullOrBlank()) return raw.trim()
            val redactedParams = query.split("&").joinToString("&") { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) {
                    pair
                } else {
                    val key = pair.substring(0, idx)
                    if (key.lowercase(Locale.ROOT) in sensitiveQueryKeys) {
                        "$key=<redacted>"
                    } else {
                        pair
                    }
                }
            }
            val basePath = uri.rawPath ?: ""
            "${uri.scheme}://${uri.authority}$basePath?$redactedParams"
        } catch (_: Exception) {
            urlRegex.replace(raw) { "<url>" }
        }
    }

    fun redactLogLine(line: String): String {
        return urlRegex.replace(line) { match -> redactUrlForLogs(match.value) }
            .replace(Regex("""(Authorization:\s*)(\S+(?:\s+\S+)?)""", RegexOption.IGNORE_CASE), "$1<redacted>")
            .replace(Regex("""(Bearer\s+)(\S+)""", RegexOption.IGNORE_CASE), "$1<redacted>")
            .replace(Regex("""((?:Set-)?Cookie:\s*)(.+)""", RegexOption.IGNORE_CASE), "$1<redacted>")
            .replace(
                Regex(
                    """\b((?:__Secure-[13]P(?:SAPISID|APISID|SID|SIDTS|SIDCC)|SAPISID|APISID|HSID|SSID|SID|SIDCC|LOGIN_INFO|VISITOR_INFO1_LIVE|po_token)\s*=\s*)([^\s;&,"']+)""",
                    RegexOption.IGNORE_CASE
                ),
                "$1<redacted>"
            )
    }

    fun sanitizeFilename(name: String, maxLength: Int = 110): String {
        val stripped = illegalFilenameChars.replace(name, "_")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('.', ' ', '_')
        val fallback = if (stripped.isEmpty()) "vido_media" else stripped
        return if (fallback.length > maxLength) fallback.substring(0, maxLength).trimEnd('.', ' ', '_') else fallback
    }

    fun formatOutputFilename(
        template: String,
        title: String,
        uploader: String?,
        resolution: String?,
        ext: String
    ): String {
        val resolved = template
            .replace("{title}", title)
            .replace("{uploader}", uploader ?: "unknown")
            .replace("{resolution}", resolution ?: "best")
            .replace("{ext}", ext)
        return sanitizeFilename(resolved)
    }

    fun formatBytes(bytes: Long?): String {
        if (bytes == null || bytes < 0) return "Unknown size"
        if (bytes < 1024) return "$bytes B"
        val exp = (ln(bytes.toDouble()) / ln(1024.0)).toInt().coerceIn(1, 6)
        val unit = "KMGTPE"[exp - 1]
        val value = bytes / 1024.0.pow(exp.toDouble())
        return String.format(Locale.US, "%.1f %sB", value, unit)
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0) return "--"
        return "${formatBytes(bytesPerSec)}/s"
    }

    fun formatDuration(seconds: Long?): String {
        if (seconds == null || seconds < 0) return "--:--"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
    }

    fun formatEta(seconds: Long?): String {
        if (seconds == null || seconds < 0) return "--"
        if (seconds < 60) return "${seconds}s"
        val m = seconds / 60
        val s = seconds % 60
        if (m < 60) return "${m}m ${s}s"
        val h = m / 60
        return "${h}h ${m % 60}m"
    }

    fun mimeTypeForExtension(ext: String): String {
        return when (ext.lowercase(Locale.ROOT)) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "aac" -> "audio/aac"
            "opus" -> "audio/opus"
            "ogg" -> "audio/ogg"
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            "srt" -> "application/x-subrip"
            "vtt" -> "text/vtt"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "application/octet-stream"
        }
    }

    fun isAudioExtension(ext: String): Boolean {
        return ext.lowercase(Locale.ROOT) in setOf("mp3", "m4a", "aac", "opus", "ogg", "flac", "wav")
    }
}

data class StructuredProgressUpdate(
    val percentage: Float,
    val downloadedBytes: Long,
    val totalBytes: Long?,
    val speedBytesPerSec: Long,
    val etaSeconds: Long?,
    val stageHint: String? = null,
    val streamKey: String? = null
)

object ProgressParser {
    // Format emitted by yt-dlp via:
    // --progress-template "VIDO_PROG|%(progress.downloaded_bytes)s|%(progress.total_bytes)s|%(progress.total_bytes_estimate)s|%(progress.speed)s|%(progress.eta)s|%(progress.status)s|%(progress.filename)s"
    const val TEMPLATE =
        "VIDO_PROG|%(progress.downloaded_bytes)s|%(progress.total_bytes)s|%(progress.total_bytes_estimate)s|%(progress.speed)s|%(progress.eta)s|%(progress.status)s|%(progress.filename)s"

    private val fallbackPercentRegex = Regex("""\[download]\s+(\d+(?:\.\d+)?)%""")
    private val ffmpegTimeRegex = Regex("""time=(\d{2}):(\d{2}):(\d{2}\.\d+)""")

    fun parseLine(line: String): StructuredProgressUpdate? {
        val trimmed = line.trim()
        if (trimmed.startsWith("VIDO_PROG|")) {
            val parts = trimmed.split("|")
            if (parts.size >= 7) {
                val downloaded = parseLongSafe(parts[1]) ?: 0L
                val totalExact = parseLongSafe(parts[2])
                val totalEstimate = parseLongSafe(parts[3])
                val total = totalExact?.takeIf { it > 0L } ?: totalEstimate?.takeIf { it > 0L }
                val speed = parseDoubleSafe(parts[4])?.toLong() ?: 0L
                val eta = parseDoubleSafe(parts[5])?.toLong()
                val status = parts[6].lowercase(Locale.ROOT)
                val streamKey = if (parts.size >= 8) {
                    parts.drop(7).joinToString("|").trim()
                        .takeIf { it.isNotBlank() && it != "NA" && it != "None" }
                } else {
                    null
                }
                val pct = when {
                    status == "finished" -> 100f
                    total != null && total > 0 -> ((downloaded.toDouble() / total.toDouble()) * 100.0).toFloat().coerceIn(0f, 100f)
                    else -> 0f
                }
                return StructuredProgressUpdate(
                    percentage = pct,
                    downloadedBytes = downloaded,
                    totalBytes = total,
                    speedBytesPerSec = speed,
                    etaSeconds = eta,
                    stageHint = status,
                    streamKey = streamKey
                )
            }
        }

        if (trimmed.contains("[Merger]") || trimmed.contains("Merging formats")) {
            return StructuredProgressUpdate(100f, 0L, null, 0L, null, "merging")
        }
        if (trimmed.contains("[ExtractAudio]") || trimmed.contains("[VideoConvertor]") || trimmed.contains("[VideoRemuxer]")) {
            return StructuredProgressUpdate(100f, 0L, null, 0L, null, "converting")
        }

        val fallback = fallbackPercentRegex.find(trimmed)
        if (fallback != null) {
            val pct = fallback.groupValues[1].toFloatOrNull()?.coerceIn(0f, 100f) ?: return null
            return StructuredProgressUpdate(pct, 0L, null, 0L, null, "downloading")
        }

        return null
    }

    fun parseFfmpegProgressPercent(line: String, totalDurationSeconds: Double?): Float? {
        if (totalDurationSeconds == null || totalDurationSeconds <= 0.0) return null
        val match = ffmpegTimeRegex.find(line) ?: return null
        val h = match.groupValues[1].toDoubleOrNull() ?: 0.0
        val m = match.groupValues[2].toDoubleOrNull() ?: 0.0
        val s = match.groupValues[3].toDoubleOrNull() ?: 0.0
        val elapsed = h * 3600.0 + m * 60.0 + s
        return ((elapsed / totalDurationSeconds) * 100.0).toFloat().coerceIn(0f, 100f)
    }

    private fun parseLongSafe(raw: String): Long? {
        if (raw.isBlank() || raw == "NA" || raw == "None") return null
        return raw.toLongOrNull() ?: raw.toDoubleOrNull()?.toLong()
    }

    private fun parseDoubleSafe(raw: String): Double? {
        if (raw.isBlank() || raw == "NA" || raw == "None") return null
        return raw.toDoubleOrNull()
    }
}

/**
 * Aggregates sequential yt-dlp stream progress updates (e.g. separate video + audio tracks)
 * so UI and notification counters always show the combined downloaded and total bytes instead of
 * resetting to only the audio track size after the video track completes.
 */
class StreamProgressAccumulator(
    initialEstimatedTotal: Long? = null
) {
    private data class StreamEntry(
        var downloadedBytes: Long = 0L,
        var totalBytes: Long? = null,
        var finished: Boolean = false
    ) {
        fun effectiveTotal(): Long = maxOf(totalBytes ?: 0L, downloadedBytes)
    }

    private val lock = Any()
    private val streams = LinkedHashMap<String, StreamEntry>()
    private val initialTotal = initialEstimatedTotal?.takeIf { it > 0L }
    private var anonymousIndex = 0
    private var currentAnonymousKey: String? = null
    private var lastAggregatedDownloaded = 0L
    private var lastAggregatedTotal: Long? = initialTotal
    private var lastPercent = 0f

    fun aggregate(update: StructuredProgressUpdate): StructuredProgressUpdate = synchronized(lock) {
        if (update.stageHint == "merging" || update.stageHint == "converting") {
            val preservedTotal = lastAggregatedDownloaded.takeIf { it > 0L } ?: lastAggregatedTotal
            return@synchronized update.copy(
                percentage = 100f,
                downloadedBytes = lastAggregatedDownloaded,
                totalBytes = preservedTotal
            )
        }

        // Fallback percent-only lines have no byte counts; preserve accumulated bytes.
        if (update.downloadedBytes <= 0L && update.totalBytes == null) {
            val pct = if (streams.size <= 1) update.percentage else maxOf(lastPercent, update.percentage)
            lastPercent = pct
            return@synchronized update.copy(
                percentage = pct,
                downloadedBytes = lastAggregatedDownloaded,
                totalBytes = lastAggregatedTotal
            )
        }

        val key = resolveStreamKey(update)
        val entry = streams.getOrPut(key) { StreamEntry() }
        val reportedTotal = update.totalBytes?.takeIf { it > 0L }
        entry.downloadedBytes = maxOf(entry.downloadedBytes, update.downloadedBytes)
        if (reportedTotal != null) {
            entry.totalBytes = maxOf(entry.totalBytes ?: 0L, reportedTotal)
        }
        if (update.stageHint == "finished") {
            entry.finished = true
            entry.totalBytes = maxOf(entry.totalBytes ?: 0L, entry.downloadedBytes).takeIf { it > 0L }
            if (entry.totalBytes != null && entry.downloadedBytes < entry.totalBytes!!) {
                entry.downloadedBytes = entry.totalBytes!!
            }
        }

        val sumDownloaded = streams.values.sumOf { it.downloadedBytes }
        val sumEffectiveTotal = streams.values.sumOf { it.effectiveTotal() }
        val total = maxOf(sumEffectiveTotal, initialTotal ?: 0L).takeIf { it > 0L }
        val pct = if (total != null && total > 0L) {
            ((sumDownloaded.toDouble() / total.toDouble()) * 100.0).toFloat().coerceIn(0f, 100f)
        } else {
            update.percentage
        }

        lastAggregatedDownloaded = sumDownloaded
        lastAggregatedTotal = total
        lastPercent = pct

        update.copy(
            percentage = pct,
            downloadedBytes = sumDownloaded,
            totalBytes = total
        )
    }

    private fun resolveStreamKey(update: StructuredProgressUpdate): String {
        val explicit = update.streamKey?.takeIf { it.isNotBlank() }
        if (explicit != null) {
            return explicit
        }
        val currentKey = currentAnonymousKey
        val current = currentKey?.let { streams[it] }
        val shouldAdvance = current == null ||
            (current.finished && update.stageHint != "finished") ||
            (update.downloadedBytes < current.downloadedBytes / 2L &&
                update.totalBytes != null &&
                update.totalBytes != current.totalBytes)
        if (shouldAdvance) {
            val nextKey = "stream_${anonymousIndex++}"
            currentAnonymousKey = nextKey
            return nextKey
        }
        return currentKey
    }
}

object YtDlpMetadataParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parse(rawJson: String, fallbackUrl: String): MediaMetadata {
        val root = json.parseToJsonElement(rawJson.trim()).jsonObject
        val type = root["_type"]?.jsonPrimitive?.contentOrNull
        val isPlaylist = type == "playlist" || root["entries"] is JsonArray

        if (isPlaylist) {
            val entriesArray = root["entries"]?.jsonArray ?: JsonArray(emptyList())
            val extractorKey = root["extractor_key"]?.jsonPrimitive?.contentOrNull
            val entries = entriesArray.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val url = obj["webpage_url"]?.jsonPrimitive?.contentOrNull
                    ?: obj["url"]?.jsonPrimitive?.contentOrNull
                    ?: return@mapNotNull null
                val thumb = extractBestThumbnail(obj)
                    ?: youtubeThumbnailFallback(id, url, extractorKey)
                PlaylistEntry(
                    id = id,
                    title = obj["title"]?.jsonPrimitive?.contentOrNull ?: "Untitled item",
                    url = url,
                    durationSeconds = obj["duration"]?.jsonPrimitive?.doubleOrNull?.toLong(),
                    uploader = obj["uploader"]?.jsonPrimitive?.contentOrNull,
                    thumbnailUrl = thumb
                )
            }
            return MediaMetadata(
                id = root["id"]?.jsonPrimitive?.contentOrNull ?: "playlist_${fallbackUrl.hashCode()}",
                sourceUrl = root["webpage_url"]?.jsonPrimitive?.contentOrNull ?: fallbackUrl,
                title = root["title"]?.jsonPrimitive?.contentOrNull ?: "Playlist",
                uploader = root["uploader"]?.jsonPrimitive?.contentOrNull,
                channelUrl = root["uploader_url"]?.jsonPrimitive?.contentOrNull,
                durationSeconds = null,
                thumbnailUrl = entries.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl
                    ?: extractBestThumbnail(root),
                extractor = extractorKey,
                isPlaylist = true,
                playlistCount = root["playlist_count"]?.jsonPrimitive?.intOrNull ?: entries.size,
                playlistEntries = entries
            )
        }

        val formats = parseFormats(root["formats"]?.jsonArray)
        val subtitles = parseSubtitles(root)
        val title = root["title"]?.jsonPrimitive?.contentOrNull ?: "Untitled Media"

        return MediaMetadata(
            id = root["id"]?.jsonPrimitive?.contentOrNull ?: "media_${fallbackUrl.hashCode()}",
            sourceUrl = root["webpage_url"]?.jsonPrimitive?.contentOrNull ?: fallbackUrl,
            title = title,
            uploader = root["uploader"]?.jsonPrimitive?.contentOrNull ?: root["channel"]?.jsonPrimitive?.contentOrNull,
            channelUrl = root["uploader_url"]?.jsonPrimitive?.contentOrNull,
            durationSeconds = root["duration"]?.jsonPrimitive?.doubleOrNull?.toLong(),
            thumbnailUrl = extractBestThumbnail(root),
            extractor = root["extractor_key"]?.jsonPrimitive?.contentOrNull ?: root["extractor"]?.jsonPrimitive?.contentOrNull,
            isPlaylist = false,
            formats = formats,
            subtitles = subtitles,
            viewCount = root["view_count"]?.jsonPrimitive?.longOrNull,
            uploadDate = root["upload_date"]?.jsonPrimitive?.contentOrNull
        )
    }

    private fun parseFormats(array: JsonArray?): List<FormatOption> {
        if (array == null) return emptyList()
        return array.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val formatId = obj["format_id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val ext = obj["ext"]?.jsonPrimitive?.contentOrNull ?: "mp4"
            if (ext.equals("mhtml", ignoreCase = true)) return@mapNotNull null
            val vcodec = obj["vcodec"]?.jsonPrimitive?.contentOrNull
            val acodec = obj["acodec"]?.jsonPrimitive?.contentOrNull
            val width = obj["width"]?.jsonPrimitive?.intOrNull
            val height = obj["height"]?.jsonPrimitive?.intOrNull
            val hasVideo = (!vcodec.isNullOrBlank() && vcodec != "none") || (height != null && height > 0)
            val hasAudio = (!acodec.isNullOrBlank() && acodec != "none") || (obj["abr"]?.jsonPrimitive?.doubleOrNull ?: 0.0) > 0.0
            if (!hasVideo && !hasAudio) return@mapNotNull null

            val fileSize = obj["filesize"]?.jsonPrimitive?.longOrNull?.takeIf { it > 0L }
                ?: obj["filesize_approx"]?.jsonPrimitive?.longOrNull?.takeIf { it > 0L }

            val streamUrl = obj["url"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { MediaUtils.isValidHttpUrl(it) }

            val headersObj = obj["http_headers"] as? JsonObject
            val headers = headersObj?.entries?.mapNotNull { (k, v) ->
                val value = v.jsonPrimitive.contentOrNull?.takeIf { it.isNotBlank() }
                if (value != null) k to value else null
            }?.toMap().orEmpty()

            FormatOption(
                formatId = formatId,
                ext = ext,
                resolution = obj["resolution"]?.jsonPrimitive?.contentOrNull ?: if (width != null && height != null) "${width}x$height" else null,
                width = width,
                height = height,
                fps = obj["fps"]?.jsonPrimitive?.doubleOrNull,
                vcodec = vcodec?.takeUnless { it == "none" },
                acodec = acodec?.takeUnless { it == "none" },
                abrKbps = obj["abr"]?.jsonPrimitive?.doubleOrNull,
                vbrKbps = obj["vbr"]?.jsonPrimitive?.doubleOrNull,
                tbrKbps = obj["tbr"]?.jsonPrimitive?.doubleOrNull,
                fileSizeBytes = fileSize,
                formatNote = obj["format_note"]?.jsonPrimitive?.contentOrNull,
                language = obj["language"]?.jsonPrimitive?.contentOrNull,
                hasVideo = hasVideo,
                hasAudio = hasAudio,
                dynamicRange = obj["dynamic_range"]?.jsonPrimitive?.contentOrNull,
                protocol = obj["protocol"]?.jsonPrimitive?.contentOrNull,
                streamUrl = streamUrl,
                httpHeaders = headers
            )
        }
    }

    private fun parseSubtitles(root: JsonObject): List<SubtitleOption> {
        val result = mutableListOf<SubtitleOption>()
        fun readMap(key: String, autoGen: Boolean) {
            val map = root[key] as? JsonObject ?: return
            map.entries.forEach { (lang, value) ->
                val list = value as? JsonArray
                val first = list?.firstOrNull() as? JsonObject
                val name = first?.get("name")?.jsonPrimitive?.contentOrNull ?: lang.uppercase(Locale.ROOT)
                val ext = first?.get("ext")?.jsonPrimitive?.contentOrNull ?: "srt"
                result += SubtitleOption(
                    langCode = lang,
                    label = if (autoGen) "$name (Auto)" else name,
                    isAutoGenerated = autoGen,
                    ext = ext
                )
            }
        }
        readMap("subtitles", false)
        readMap("automatic_captions", true)
        return result.distinctBy { "${it.langCode}_${it.isAutoGenerated}" }.sortedWith(compareBy({ it.isAutoGenerated }, { it.label }))
    }

    private val youtubeVideoIdRegex = Regex("""^[A-Za-z0-9_-]{11}$""")

    private fun extractBestThumbnail(obj: JsonObject): String? {
        normalizeThumbnailUrl(obj["thumbnail"]?.jsonPrimitive?.contentOrNull)?.let { return it }
        val thumbs = obj["thumbnails"] as? JsonArray ?: return null
        val candidates = thumbs.mapNotNull { el ->
            val t = el as? JsonObject ?: return@mapNotNull null
            val url = normalizeThumbnailUrl(t["url"]?.jsonPrimitive?.contentOrNull) ?: return@mapNotNull null
            val area = (t["width"]?.jsonPrimitive?.intOrNull ?: 0) * (t["height"]?.jsonPrimitive?.intOrNull ?: 0)
            url to area
        }
        if (candidates.isEmpty()) return null
        val withDims = candidates.filter { it.second > 0 }
        return if (withDims.isNotEmpty()) {
            withDims.maxByOrNull { it.second }?.first
        } else {
            candidates.last().first
        }
    }

    private fun normalizeThumbnailUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val normalized = when {
            trimmed.startsWith("//") -> "https:$trimmed"
            else -> trimmed
        }
        return normalized.takeIf { MediaUtils.isValidHttpUrl(it) }
    }

    private fun youtubeThumbnailFallback(id: String, url: String, extractorKey: String?): String? {
        if (!youtubeVideoIdRegex.matches(id)) return null
        val isYoutube = extractorKey?.contains("youtube", ignoreCase = true) == true ||
            url.contains("youtube.com", ignoreCase = true) ||
            url.contains("youtu.be", ignoreCase = true)
        return if (isYoutube) "https://i.ytimg.com/vi/$id/hqdefault.jpg" else null
    }
}
