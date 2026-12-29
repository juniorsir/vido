package io.github.juniorsir.vido.core.util

import io.github.juniorsir.vido.core.model.CuratedFormatCatalog
import io.github.juniorsir.vido.core.model.CuratedFormatOption
import io.github.juniorsir.vido.core.model.FormatOption
import io.github.juniorsir.vido.core.model.MediaKind
import io.github.juniorsir.vido.core.model.MediaMetadata
import io.github.juniorsir.vido.core.model.StreamPlaybackRequest

/**
 * Deduplicates raw yt-dlp format lists into a clean, user-friendly catalog:
 * - Strictly ONE best option per unique video height (e.g. 144p, 240p, 360p, 480p, 720p, 1080p...)
 * - Video-only winners automatically pair with the single best audio track
 * - Strictly ONE Best Audio option
 */
object FormatCurator {

    fun curate(
        metadata: MediaMetadata,
        defaultVideoContainer: String = "mp4",
        defaultAudioFormat: String = "m4a"
    ): CuratedFormatCatalog {
        val bestAudio = selectBestAudio(metadata.audioOnlyFormats)

        val videoCandidates = metadata.formats.filter { it.hasVideo && (it.height ?: 0) > 0 }
        val videoRows = videoCandidates
            .groupBy { it.height!! }
            .toSortedMap() // Ascending: 144p, 240p, 360p, 480p, 720p, 1080p...
            .map { (height, group) ->
                val winner = selectBestVideoForHeight(group)
                val isCombined = winner.hasAudio
                val pairedAudio = if (isCombined) null else bestAudio
                val mediaKind = if (isCombined) MediaKind.COMBINED else MediaKind.VIDEO_ONLY
                val estimatedBytes = estimateTotalBytes(winner, pairedAudio, metadata.durationSeconds)

                val detailParts = buildList {
                    add(defaultVideoContainer.uppercase())
                    if (winner.fps != null && winner.fps > 30.0) {
                        add("${winner.fps.toInt()}fps")
                    }
                    if (!winner.dynamicRange.isNullOrBlank() && !winner.dynamicRange.equals("SDR", ignoreCase = true)) {
                        add(winner.dynamicRange)
                    }
                }

                CuratedFormatOption(
                    id = "video_${height}p_${winner.formatId}",
                    label = "${height}p",
                    subtitle = detailParts.joinToString(" · "),
                    mediaKind = mediaKind,
                    videoFormat = winner,
                    audioFormat = pairedAudio,
                    outputContainer = defaultVideoContainer.lowercase(),
                    estimatedBytes = estimatedBytes,
                    isAudioOnly = false
                )
            }

        val fallbackCombinedForAudio = if (bestAudio == null) {
            metadata.combinedFormats.maxByOrNull { it.abrKbps ?: it.tbrKbps ?: 0.0 }
        } else {
            null
        }

        val audioOption = when {
            bestAudio != null -> {
                val kbps = bestAudio.abrKbps?.toInt()?.takeIf { it > 0 }
                val sub = buildList {
                    add(defaultAudioFormat.uppercase())
                    if (kbps != null) add("$kbps kbps")
                }.joinToString(" · ")
                CuratedFormatOption(
                    id = "audio_best_${bestAudio.formatId}",
                    label = "Best Audio",
                    subtitle = sub,
                    mediaKind = MediaKind.AUDIO_ONLY,
                    videoFormat = null,
                    audioFormat = bestAudio,
                    outputContainer = defaultAudioFormat.lowercase(),
                    estimatedBytes = estimateFormatBytes(bestAudio, metadata.durationSeconds),
                    isAudioOnly = true
                )
            }
            fallbackCombinedForAudio != null -> {
                CuratedFormatOption(
                    id = "audio_extract_${fallbackCombinedForAudio.formatId}",
                    label = "Best Audio",
                    subtitle = "${defaultAudioFormat.uppercase()} · extracted",
                    mediaKind = MediaKind.AUDIO_ONLY,
                    videoFormat = null,
                    audioFormat = fallbackCombinedForAudio,
                    outputContainer = defaultAudioFormat.lowercase(),
                    estimatedBytes = null,
                    isAudioOnly = true
                )
            }
            else -> null
        }

        return CuratedFormatCatalog(
            videoOptions = videoRows,
            bestAudioOption = audioOption,
            bestAudioFormat = bestAudio
        )
    }

    /**
     * Resolves an in-app stream playback source for Media3 ExoPlayer without downloading.
     */
    fun resolvePlayback(
        metadata: MediaMetadata,
        selectedOption: CuratedFormatOption? = null
    ): StreamPlaybackRequest? {
        if (selectedOption != null) {
            if (selectedOption.isAudioOnly) {
                val audio = selectedOption.audioFormat
                val url = audio?.streamUrl
                if (url != null) {
                    return StreamPlaybackRequest(
                        title = metadata.title,
                        uploader = metadata.uploader,
                        thumbnailUrl = metadata.thumbnailUrl,
                        qualityLabel = selectedOption.label,
                        videoUrl = null,
                        audioUrl = url,
                        headers = audio.httpHeaders,
                        isHls = isHlsFormat(audio, url),
                        isAudioOnly = true
                    )
                }
            } else {
                val video = selectedOption.videoFormat
                val audio = selectedOption.audioFormat
                val videoUrl = video?.streamUrl
                if (video != null && videoUrl != null) {
                    val isVideoHls = isHlsFormat(video, videoUrl)
                    val audioUrl = if (video.hasAudio || isVideoHls) null else audio?.streamUrl
                    return StreamPlaybackRequest(
                        title = metadata.title,
                        uploader = metadata.uploader,
                        thumbnailUrl = metadata.thumbnailUrl,
                        qualityLabel = selectedOption.label,
                        videoUrl = videoUrl,
                        audioUrl = audioUrl,
                        headers = video.httpHeaders.ifEmpty { audio?.httpHeaders.orEmpty() },
                        isHls = isVideoHls,
                        isAudioOnly = false
                    )
                }
            }
        }

        // Fallback: prefer best playable combined stream (single HTTP request, fastest start)
        val playableCombined = metadata.combinedFormats.firstOrNull { !it.streamUrl.isNullOrBlank() }
        if (playableCombined?.streamUrl != null) {
            return StreamPlaybackRequest(
                title = metadata.title,
                uploader = metadata.uploader,
                thumbnailUrl = metadata.thumbnailUrl,
                qualityLabel = playableCombined.qualityLabel,
                videoUrl = playableCombined.streamUrl,
                audioUrl = null,
                headers = playableCombined.httpHeaders,
                isHls = isHlsFormat(playableCombined, playableCombined.streamUrl),
                isAudioOnly = false
            )
        }

        // Fallback: best playable video + best playable audio merged live in ExoPlayer
        val playableVideo = metadata.videoOnlyFormats.firstOrNull { !it.streamUrl.isNullOrBlank() }
        val playableAudio = metadata.audioOnlyFormats.firstOrNull { !it.streamUrl.isNullOrBlank() }
        if (playableVideo?.streamUrl != null) {
            val isHls = isHlsFormat(playableVideo, playableVideo.streamUrl)
            return StreamPlaybackRequest(
                title = metadata.title,
                uploader = metadata.uploader,
                thumbnailUrl = metadata.thumbnailUrl,
                qualityLabel = playableVideo.qualityLabel,
                videoUrl = playableVideo.streamUrl,
                audioUrl = if (isHls) null else playableAudio?.streamUrl,
                headers = playableVideo.httpHeaders.ifEmpty { playableAudio?.httpHeaders.orEmpty() },
                isHls = isHls,
                isAudioOnly = false
            )
        }

        // Fallback: audio-only stream
        if (playableAudio?.streamUrl != null) {
            return StreamPlaybackRequest(
                title = metadata.title,
                uploader = metadata.uploader,
                thumbnailUrl = metadata.thumbnailUrl,
                qualityLabel = playableAudio.qualityLabel,
                videoUrl = null,
                audioUrl = playableAudio.streamUrl,
                headers = playableAudio.httpHeaders,
                isHls = isHlsFormat(playableAudio, playableAudio.streamUrl),
                isAudioOnly = true
            )
        }

        return null
    }

    private fun selectBestVideoForHeight(candidates: List<FormatOption>): FormatOption {
        return candidates.maxWith(
            compareBy<FormatOption>(
                // Prefer direct HTTP/HLS streamUrl availability for instant playback
                { if (!it.streamUrl.isNullOrBlank()) 1 else 0 },
                // Prefer widely compatible SDR unless bucket is HDR-only
                { if (it.dynamicRange.isNullOrBlank() || it.dynamicRange.equals("SDR", ignoreCase = true)) 1 else 0 },
                // Prefer widely compatible H.264/MP4 when codecs tie on resolution
                { videoCodecCompatScore(it) },
                // Prefer combined slightly if quality matches
                { if (it.hasAudio) 1 else 0 },
                // Higher frame rate wins
                { it.fps ?: 0.0 },
                // Higher bitrate wins
                { it.vbrKbps ?: it.tbrKbps ?: 0.0 },
                // Fallback to larger known file size
                { it.fileSizeBytes ?: 0L }
            )
        )
    }

    private fun selectBestAudio(audioCandidates: List<FormatOption>): FormatOption? {
        if (audioCandidates.isEmpty()) return null
        return audioCandidates.maxWith(
            compareBy<FormatOption>(
                { if (!it.streamUrl.isNullOrBlank()) 1 else 0 },
                // Prefer highest audio bitrate rounded to nearest 16kbps bucket so tiny jitter doesn't pick exotic formats
                { ((it.abrKbps ?: it.tbrKbps ?: 0.0) / 16.0).toInt() },
                { audioCodecCompatScore(it) },
                { it.abrKbps ?: it.tbrKbps ?: 0.0 },
                { it.fileSizeBytes ?: 0L }
            )
        )
    }

    private fun videoCodecCompatScore(fmt: FormatOption): Int {
        val codec = fmt.vcodec.orEmpty().lowercase()
        return when {
            codec.startsWith("avc1") || codec.startsWith("h264") -> 3
            fmt.ext.equals("mp4", ignoreCase = true) -> 2
            codec.startsWith("vp9") || codec.startsWith("vp09") -> 2
            codec.startsWith("av01") -> 1
            else -> 0
        }
    }

    private fun audioCodecCompatScore(fmt: FormatOption): Int {
        val codec = fmt.acodec.orEmpty().lowercase()
        return when {
            fmt.ext.equals("m4a", ignoreCase = true) || codec.startsWith("mp4a") -> 3
            codec.startsWith("opus") || fmt.ext.equals("webm", ignoreCase = true) -> 2
            codec.startsWith("mp3") || fmt.ext.equals("mp3", ignoreCase = true) -> 2
            else -> 1
        }
    }

    fun estimateFormatBytes(format: FormatOption?, durationSeconds: Long?): Long? {
        if (format == null) return null
        format.fileSizeBytes?.takeIf { it > 0L }?.let { return it }
        if (durationSeconds == null || durationSeconds <= 0L) return null
        val kbps = when {
            format.hasVideo && !format.hasAudio -> format.vbrKbps?.takeIf { it > 0.0 }
                ?: format.tbrKbps?.takeIf { it > 0.0 }
            !format.hasVideo && format.hasAudio -> format.abrKbps?.takeIf { it > 0.0 }
                ?: format.tbrKbps?.takeIf { it > 0.0 }
            else -> format.tbrKbps?.takeIf { it > 0.0 }
                ?: run {
                    val v = format.vbrKbps?.takeIf { it > 0.0 } ?: 0.0
                    val a = format.abrKbps?.takeIf { it > 0.0 } ?: 0.0
                    (v + a).takeIf { it > 0.0 }
                }
        } ?: return null
        return ((kbps * 1000.0 / 8.0) * durationSeconds.toDouble()).toLong().takeIf { it > 0L }
    }

    fun estimateTotalBytes(
        video: FormatOption?,
        audio: FormatOption?,
        durationSeconds: Long? = null
    ): Long? {
        val v = estimateFormatBytes(video, durationSeconds)
        val a = estimateFormatBytes(audio, durationSeconds)
        return when {
            video == null -> a
            v != null && a != null -> v + a
            v != null -> v
            // Never report only the paired audio size as the total size of a video download.
            else -> null
        }
    }

    private fun isHlsFormat(fmt: FormatOption, url: String): Boolean {
        val proto = fmt.protocol.orEmpty().lowercase()
        return proto.contains("m3u8") || url.contains(".m3u8", ignoreCase = true)
    }
}
