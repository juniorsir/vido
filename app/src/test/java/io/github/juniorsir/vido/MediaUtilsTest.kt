package io.github.juniorsir.vido

import io.github.juniorsir.vido.core.model.FormatOption
import io.github.juniorsir.vido.core.model.MediaKind
import io.github.juniorsir.vido.core.model.MediaMetadata
import io.github.juniorsir.vido.core.util.FormatCurator
import io.github.juniorsir.vido.core.util.MediaUtils
import io.github.juniorsir.vido.core.util.ProgressParser
import io.github.juniorsir.vido.core.util.StreamProgressAccumulator
import io.github.juniorsir.vido.core.util.YtDlpMetadataParser
import io.github.juniorsir.vido.engine.FFmpegManager
import io.github.juniorsir.vido.engine.YtDlpManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaUtilsTest {

    @Test
    fun `validates http and https urls properly`() {
        assertTrue(MediaUtils.isValidHttpUrl("https://example.com/watch?v=123"))
        assertTrue(MediaUtils.isValidHttpUrl("http://media.org/clip.mp4"))
        assertFalse(MediaUtils.isValidHttpUrl("ftp://example.com/file.mp4"))
        assertFalse(MediaUtils.isValidHttpUrl("not a url"))
        assertFalse(MediaUtils.isValidHttpUrl(""))
    }

    @Test
    fun `extracts url from shared plain text`() {
        val text = "Check out this authorized video: https://example.org/videos/42. Thanks!"
        assertEquals("https://example.org/videos/42", MediaUtils.extractUrlFromSharedText(text))
        assertNull(MediaUtils.extractUrlFromSharedText("Just plain text without link"))
    }

    @Test
    fun `redacts sensitive query parameters from logs`() {
        val raw = "https://cdn.example.com/video.mp4?token=SECRET123&sig=ABCDEF&id=9"
        val redacted = MediaUtils.redactUrlForLogs(raw)
        assertFalse(redacted.contains("SECRET123"))
        assertFalse(redacted.contains("ABCDEF"))
        assertTrue(redacted.contains("token=<redacted>"))
        assertTrue(redacted.contains("id=9"))
    }

    @Test
    fun `sanitizes illegal filename characters`() {
        val dirty = "My: Video / Test * <2026>?"
        val clean = MediaUtils.sanitizeFilename(dirty)
        assertFalse(clean.contains("/"))
        assertFalse(clean.contains(":"))
        assertFalse(clean.contains("*"))
        assertFalse(clean.contains("?"))
        assertTrue(clean.isNotBlank())
    }

    @Test
    fun `parses structured yt-dlp progress lines`() {
        val line = "VIDO_PROG|5242880|10485760|NA|1048576.0|5.0|downloading"
        val parsed = ProgressParser.parseLine(line)
        assertNotNull(parsed)
        assertEquals(50f, parsed!!.percentage, 0.1f)
        assertEquals(5242880L, parsed.downloadedBytes)
        assertEquals(10485760L, parsed.totalBytes)
        assertEquals(1048576L, parsed.speedBytesPerSec)
        assertEquals(5L, parsed.etaSeconds)
    }

    @Test
    fun `parses ffmpeg progress timestamp percentage`() {
        val line = "frame=1200 fps=60 size=2048kB time=00:01:00.00 bitrate=280kbits/s"
        val pct = ProgressParser.parseFfmpegProgressPercent(line, 120.0)
        assertNotNull(pct)
        assertEquals(50f, pct!!, 0.1f)
    }

    @Test
    fun `parses single video yt-dlp json metadata and sorts streams`() {
        val sampleJson = """
            {
              "id": "abc123",
              "title": "Sample Creative Commons Film",
              "uploader": "Open Archive",
              "duration": 185,
              "extractor_key": "Generic",
              "webpage_url": "https://example.org/film/abc123",
              "formats": [
                {"format_id": "18", "ext": "mp4", "width": 640, "height": 360, "vcodec": "avc1.42001E", "acodec": "mp4a.40.2", "filesize": 5000000},
                {"format_id": "137", "ext": "mp4", "width": 1920, "height": 1080, "fps": 60, "vcodec": "avc1.640028", "acodec": "none", "filesize": 25000000},
                {"format_id": "251", "ext": "webm", "vcodec": "none", "acodec": "opus", "abr": 160.0, "filesize": 3200000}
              ],
              "subtitles": {
                "en": [{"ext": "srt", "name": "English"}]
              }
            }
        """.trimIndent()

        val meta = YtDlpMetadataParser.parse(sampleJson, "https://example.org/film/abc123")
        assertFalse(meta.isPlaylist)
        assertEquals("Sample Creative Commons Film", meta.title)
        assertEquals(1, meta.combinedFormats.size)
        assertEquals(1, meta.videoOnlyFormats.size)
        assertEquals(1, meta.audioOnlyFormats.size)
        assertEquals("1080p60fps", meta.videoOnlyFormats.first().qualityLabel)
        assertEquals(1, meta.subtitles.size)
    }

    @Test
    fun `parses playlist yt-dlp json metadata`() {
        val playlistJson = """
            {
              "_type": "playlist",
              "id": "pl_1",
              "title": "Authorized Lectures",
              "entries": [
                {"id": "v1", "title": "Lecture 1", "url": "https://example.org/v1", "duration": 600},
                {"id": "v2", "title": "Lecture 2", "url": "https://example.org/v2", "duration": 900}
              ]
            }
        """.trimIndent()
        val meta = YtDlpMetadataParser.parse(playlistJson, "https://example.org/pl_1")
        assertTrue(meta.isPlaylist)
        assertEquals(2, meta.playlistEntries.size)
        assertEquals("Lecture 1", meta.playlistEntries.first().title)
    }

    @Test
    fun `parses ffmpeg encoders and muxers into capability flags`() {
        val encoders = """
             V..... libx264              H.264 encoder
             A..... aac                  AAC encoder
             A..... libmp3lame           MP3 encoder
             A..... libopus              Opus encoder
             A..... flac                 FLAC encoder
             A..... pcm_s16le            PCM 16-bit LE
        """.trimIndent()
        val formats = """
             DE mp4             MP4 format
             DE matroska,webm   Matroska / WebM
             E  ipod            iPod H.264 MP4 (M4A)
        """.trimIndent()
        val caps = FFmpegManager.parseCapabilities("ffmpeg version 7.1", encoders, "", formats)
        assertTrue(caps.supportsMp3)
        assertTrue(caps.supportsAac)
        assertTrue(caps.supportsOpus)
        assertTrue(caps.supportsFlac)
        assertTrue(caps.supportsWav)
        assertTrue(caps.supportsMp4)
        assertTrue(caps.supportsMkv)
        assertTrue(caps.supportsWebm)
        assertTrue(caps.supportsM4a)
    }

    @Test
    fun `skips mhtml storyboards and parses stream urls and headers`() {
        val sampleJson = """
            {
              "id": "stream1",
              "title": "Streamable Demo",
              "webpage_url": "https://example.org/watch/1",
              "formats": [
                {"format_id": "sb0", "ext": "mhtml", "protocol": "mhtml", "url": "https://cdn.example.org/sb.mhtml"},
                {
                  "format_id": "18",
                  "ext": "mp4",
                  "width": 640,
                  "height": 360,
                  "vcodec": "avc1.42001E",
                  "acodec": "mp4a.40.2",
                  "url": "https://cdn.example.org/360.mp4",
                  "http_headers": {"User-Agent": "VidoTest/1.0", "Referer": "https://example.org/"}
                },
                {
                  "format_id": "bad",
                  "ext": "mp4",
                  "width": 1280,
                  "height": 720,
                  "vcodec": "avc1",
                  "acodec": "none",
                  "url": "file:///etc/passwd"
                }
              ]
            }
        """.trimIndent()

        val meta = YtDlpMetadataParser.parse(sampleJson, "https://example.org/watch/1")
        assertEquals(2, meta.formats.size)
        assertTrue(meta.formats.none { it.ext == "mhtml" })
        val f18 = meta.formats.first { it.formatId == "18" }
        assertEquals("https://cdn.example.org/360.mp4", f18.streamUrl)
        assertEquals("VidoTest/1.0", f18.httpHeaders["User-Agent"])
        val fBad = meta.formats.first { it.formatId == "bad" }
        assertNull(fBad.streamUrl)
    }

    @Test
    fun `curates deduplicated ascending resolutions with auto-paired best audio`() {
        val bestAudio = FormatOption(
            formatId = "140", ext = "m4a", resolution = "audio only", width = null, height = null,
            fps = null, vcodec = "none", acodec = "mp4a.40.2", abrKbps = 128.0, vbrKbps = null,
            tbrKbps = 128.0, fileSizeBytes = 2_000_000L, formatNote = "medium", language = "en",
            hasVideo = false, hasAudio = true, dynamicRange = null, protocol = "https",
            streamUrl = "https://cdn.example.org/audio140.m4a"
        )
        val lowAudio = bestAudio.copy(
            formatId = "139", abrKbps = 48.0, tbrKbps = 48.0, fileSizeBytes = 750_000L,
            streamUrl = "https://cdn.example.org/audio139.m4a"
        )
        val v1080Av1 = FormatOption(
            formatId = "399", ext = "mp4", resolution = "1920x1080", width = 1920, height = 1080,
            fps = 30.0, vcodec = "av01.0.08M", acodec = "none", abrKbps = null, vbrKbps = 2500.0,
            tbrKbps = 2500.0, fileSizeBytes = 20_000_000L, formatNote = "1080p", language = null,
            hasVideo = true, hasAudio = false, dynamicRange = "SDR", protocol = "https",
            streamUrl = "https://cdn.example.org/1080_av1.mp4"
        )
        val v1080Avc = v1080Av1.copy(
            formatId = "137", vcodec = "avc1.640028", vbrKbps = 2400.0, fileSizeBytes = 22_000_000L,
            streamUrl = "https://cdn.example.org/1080_avc.mp4"
        )
        val v1080Hdr = v1080Av1.copy(
            formatId = "699", vcodec = "vp09.02", dynamicRange = "HDR10", vbrKbps = 5000.0,
            streamUrl = "https://cdn.example.org/1080_hdr.mp4"
        )
        val v144 = v1080Avc.copy(formatId = "160", width = 256, height = 144, fileSizeBytes = 1_000_000L, streamUrl = "https://cdn.example.org/144.mp4")
        val v240 = v1080Avc.copy(formatId = "133", width = 426, height = 240, fileSizeBytes = 2_000_000L, streamUrl = "https://cdn.example.org/240.mp4")
        val v360Combined = v1080Avc.copy(
            formatId = "18", width = 640, height = 360, acodec = "mp4a.40.2", hasAudio = true,
            fileSizeBytes = 6_000_000L, streamUrl = "https://cdn.example.org/360.mp4"
        )
        val v720 = v1080Avc.copy(formatId = "136", width = 1280, height = 720, fileSizeBytes = 12_000_000L, streamUrl = "https://cdn.example.org/720.mp4")

        val meta = MediaMetadata(
            id = "cur1",
            sourceUrl = "https://example.org/cur1",
            title = "Curated Test",
            uploader = "Creator",
            channelUrl = null,
            durationSeconds = 120,
            thumbnailUrl = "https://cdn.example.org/thumb.jpg",
            extractor = "Generic",
            formats = listOf(v1080Av1, v1080Hdr, v720, v1080Avc, v240, v360Combined, v144, lowAudio, bestAudio)
        )

        val catalog = FormatCurator.curate(meta, defaultVideoContainer = "mp4", defaultAudioFormat = "m4a")
        assertEquals(listOf("144p", "240p", "360p", "720p", "1080p"), catalog.videoOptions.map { it.label })

        // 1080p winner prefers SDR H.264 over AV1 and HDR10
        val win1080 = catalog.videoOptions.last()
        assertEquals("137", win1080.videoFormat?.formatId)
        assertEquals(MediaKind.VIDEO_ONLY, win1080.mediaKind)
        assertEquals("140", win1080.audioFormat?.formatId)
        assertEquals(24_000_000L, win1080.estimatedBytes)

        // Combined 360p does not double-pair audio
        val win360 = catalog.videoOptions.first { it.label == "360p" }
        assertEquals(MediaKind.COMBINED, win360.mediaKind)
        assertNull(win360.audioFormat)
        assertEquals(6_000_000L, win360.estimatedBytes)

        // Strictly one Best Audio row
        assertNotNull(catalog.bestAudioOption)
        assertEquals("Best Audio", catalog.bestAudioOption?.label)
        assertEquals("140", catalog.bestAudioOption?.audioFormat?.formatId)
        assertEquals(6, catalog.allOptions.size)
    }

    @Test
    fun `resolves combined split audio-only hls and empty playback requests`() {
        val combined = FormatOption(
            formatId = "18", ext = "mp4", resolution = "640x360", width = 640, height = 360,
            fps = 30.0, vcodec = "avc1", acodec = "mp4a", abrKbps = null, vbrKbps = null,
            tbrKbps = 600.0, fileSizeBytes = 5_000_000L, formatNote = "360p", language = null,
            hasVideo = true, hasAudio = true, dynamicRange = "SDR", protocol = "https",
            streamUrl = "https://cdn.example.org/360.mp4"
        )
        val videoOnly = combined.copy(
            formatId = "137", width = 1920, height = 1080, acodec = "none", hasAudio = false,
            streamUrl = "https://cdn.example.org/1080.mp4"
        )
        val audioOnly = FormatOption(
            formatId = "140", ext = "m4a", resolution = "audio only", width = null, height = null,
            fps = null, vcodec = "none", acodec = "mp4a", abrKbps = 128.0, vbrKbps = null,
            tbrKbps = 128.0, fileSizeBytes = 1_500_000L, formatNote = "audio", language = "en",
            hasVideo = false, hasAudio = true, dynamicRange = null, protocol = "https",
            streamUrl = "https://cdn.example.org/audio.m4a"
        )
        val hlsOnly = combined.copy(
            formatId = "hls720", width = 1280, height = 720, acodec = "none", hasAudio = false,
            protocol = "m3u8_native", streamUrl = "https://cdn.example.org/master.m3u8"
        )

        val meta = MediaMetadata(
            id = "pb1", sourceUrl = "https://example.org/pb1", title = "Playback Test",
            uploader = "Archive", channelUrl = null, durationSeconds = 90,
            thumbnailUrl = "https://cdn.example.org/thumb.jpg", extractor = "Generic",
            formats = listOf(combined, videoOnly, audioOnly, hlsOnly)
        )
        val catalog = FormatCurator.curate(meta)

        val splitReq = FormatCurator.resolvePlayback(meta, catalog.videoOptions.first { it.label == "1080p" })
        assertNotNull(splitReq)
        assertEquals("https://cdn.example.org/1080.mp4", splitReq?.videoUrl)
        assertEquals("https://cdn.example.org/audio.m4a", splitReq?.audioUrl)
        assertFalse(splitReq!!.isAudioOnly)

        val combinedReq = FormatCurator.resolvePlayback(meta, catalog.videoOptions.first { it.label == "360p" })
        assertEquals("https://cdn.example.org/360.mp4", combinedReq?.videoUrl)
        assertNull(combinedReq?.audioUrl)

        val hlsReq = FormatCurator.resolvePlayback(meta, catalog.videoOptions.first { it.label == "720p" })
        assertTrue(hlsReq!!.isHls)
        assertNull(hlsReq.audioUrl)

        val audioReq = FormatCurator.resolvePlayback(meta, catalog.bestAudioOption)
        assertTrue(audioReq!!.isAudioOnly)
        assertNull(audioReq.videoUrl)
        assertEquals("https://cdn.example.org/audio.m4a", audioReq.audioUrl)

        val emptyMeta = meta.copy(formats = listOf(combined.copy(streamUrl = null)))
        assertNull(FormatCurator.resolvePlayback(emptyMeta, null))
    }

    @Test
    fun `creates fallback audio extraction row when no audio-only format exists`() {
        val combined = FormatOption(
            formatId = "18", ext = "mp4", resolution = "640x360", width = 640, height = 360,
            fps = 30.0, vcodec = "avc1", acodec = "mp4a", abrKbps = 96.0, vbrKbps = null,
            tbrKbps = 600.0, fileSizeBytes = 5_000_000L, formatNote = "360p", language = null,
            hasVideo = true, hasAudio = true, dynamicRange = "SDR", protocol = "https",
            streamUrl = "https://cdn.example.org/360.mp4"
        )
        val meta = MediaMetadata(
            id = "fb1", sourceUrl = "https://example.org/fb1", title = "Combined Only",
            uploader = null, channelUrl = null, durationSeconds = 60,
            thumbnailUrl = null, extractor = "Generic", formats = listOf(combined)
        )
        val catalog = FormatCurator.curate(meta, defaultAudioFormat = "mp3")
        assertNotNull(catalog.bestAudioOption)
        assertEquals("Best Audio", catalog.bestAudioOption?.label)
        assertTrue(catalog.bestAudioOption?.subtitle?.contains("extracted") == true)
        assertEquals("mp3", catalog.bestAudioOption?.outputContainer)
    }

    @Test
    fun `parses playlist thumbnails normalizing protocol-relative urls and applying youtube fallback`() {
        val playlistJson = """
            {
              "_type": "playlist",
              "id": "RD12345",
              "title": "Mix Demo",
              "extractor_key": "YoutubeTab",
              "entries": [
                {
                  "id": "dQw4w9WgXcQ",
                  "title": "Protocol Relative Thumb",
                  "url": "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                  "duration": 212,
                  "thumbnails": [
                    {"url": "//i.ytimg.com/vi/dQw4w9WgXcQ/default.jpg", "width": 120, "height": 90},
                    {"url": "//i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", "width": 480, "height": 360}
                  ]
                },
                {
                  "id": "abcDEF_1234",
                  "title": "Missing Thumb Fallback",
                  "url": "https://www.youtube.com/watch?v=abcDEF_1234",
                  "duration": 180
                },
                {
                  "id": "gen1",
                  "title": "Dimensionless Thumbs Last Wins",
                  "url": "https://example.org/watch/1",
                  "duration": 90,
                  "thumbnails": [
                    {"url": "https://example.org/low.jpg"},
                    {"url": "https://example.org/high.jpg"}
                  ]
                }
              ]
            }
        """.trimIndent()

        val meta = YtDlpMetadataParser.parse(playlistJson, "https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=RD12345")
        assertTrue(meta.isPlaylist)
        assertEquals(3, meta.playlistEntries.size)
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", meta.playlistEntries[0].thumbnailUrl)
        assertEquals("https://i.ytimg.com/vi/abcDEF_1234/hqdefault.jpg", meta.playlistEntries[1].thumbnailUrl)
        assertEquals("https://example.org/high.jpg", meta.playlistEntries[2].thumbnailUrl)
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", meta.thumbnailUrl)
    }

    @Test
    fun `validates extracts and curates instagram reel url`() {
        val reelUrl = "https://www.instagram.com/reel/DhP0Y5zAQGR/?dmpr=NWE0bm1jYjFlc2Nx"
        val sharedText = "Watch this reel -$reelUrl"

        assertTrue(MediaUtils.isValidHttpUrl(reelUrl))
        assertEquals(reelUrl, MediaUtils.extractUrlFromSharedText(sharedText))
        assertEquals(reelUrl, MediaUtils.redactUrlForLogs(reelUrl))

        val sampleJson = """
            {
              "id": "DhP0Y5zAQGR",
              "title": "Instagram Reel",
              "uploader": "creator",
              "duration": 24,
              "extractor_key": "Instagram",
              "webpage_url": "$reelUrl",
              "thumbnail": "https://cdn.example.org/reel_thumb.jpg",
              "formats": [
                {
                  "format_id": "1",
                  "ext": "mp4",
                  "width": 720,
                  "height": 1280,
                  "vcodec": "avc1.4D401F",
                  "acodec": "mp4a.40.2",
                  "url": "https://cdn.example.org/reel_720.mp4"
                },
                {
                  "format_id": "2",
                  "ext": "mp4",
                  "width": 1080,
                  "height": 1920,
                  "vcodec": "avc1.640028",
                  "acodec": "none",
                  "url": "https://cdn.example.org/reel_1080.mp4"
                },
                {
                  "format_id": "3",
                  "ext": "m4a",
                  "vcodec": "none",
                  "acodec": "mp4a.40.2",
                  "abr": 128.0,
                  "url": "https://cdn.example.org/reel_audio.m4a"
                }
              ]
            }
        """.trimIndent()

        val meta = YtDlpMetadataParser.parse(sampleJson, reelUrl)
        assertFalse(meta.isPlaylist)
        assertEquals("Instagram", meta.extractor)
        assertEquals(reelUrl, meta.sourceUrl)
        assertEquals("https://cdn.example.org/reel_thumb.jpg", meta.thumbnailUrl)

        val catalog = FormatCurator.curate(meta)
        assertEquals(2, catalog.videoOptions.size)
        assertNotNull(catalog.bestAudioOption)

        val playback = FormatCurator.resolvePlayback(meta, catalog.videoOptions.first())
        assertNotNull(playback)
        assertEquals("https://cdn.example.org/reel_720.mp4", playback?.videoUrl)
    }

    @Test
    fun `extracts shared urls from html entities zero width spaces and fallback candidates`() {
        val htmlCandidate = """<a href="https://example.org/watch?v=1&amp;list=PL9">Watch</a>"""
        assertEquals(
            "https://example.org/watch?v=1&list=PL9",
            MediaUtils.extractUrlFromSharedText(htmlCandidate)
        )

        val messyText = "\u200BCheck this out:\uFEFF https://youtu.be/dQw4w9WgXcQ:!"
        assertEquals(
            "https://youtu.be/dQw4w9WgXcQ",
            MediaUtils.extractUrlFromSharedText(messyText)
        )

        val fallback = MediaUtils.extractSharedUrl(
            listOf(
                null,
                "   ",
                "content://io.github.juniorsir.vido.provider/share/123",
                "Shared video title",
                "https://www.example.com/media/99?a=1&amp;b=2"
            )
        )
        assertEquals("https://www.example.com/media/99?a=1&b=2", fallback)
        assertNull(MediaUtils.extractSharedUrl(listOf("content://foo/bar", "no url here")))
    }

    @Test
    fun `parses bundled yt-dlp version string without extraction`() {
        val versionPy = """
            # Autogenerated
            __version__ = '2025.11.12'
            CHANNEL = 'stable'
        """.trimIndent()
        assertEquals("2025.11.12", YtDlpManager.parseYtDlpVersion(versionPy))
        assertNull(YtDlpManager.parseYtDlpVersion("CHANNEL = 'stable'"))
    }

    @Test
    fun `parses optional filename stream key including pipe characters`() {
        val line = "VIDO_PROG|1000|2000|NA|500.0|2.0|downloading|/tmp/my|clip.f137.mp4"
        val parsed = ProgressParser.parseLine(line)
        assertNotNull(parsed)
        assertEquals("/tmp/my|clip.f137.mp4", parsed!!.streamKey)
        assertEquals(50f, parsed.percentage, 0.1f)
    }

    @Test
    fun `stream progress accumulator sums video and audio sizes instead of resetting to audio only`() {
        val acc = StreamProgressAccumulator(initialEstimatedTotal = null)

        val videoMid = acc.aggregate(
            ProgressParser.parseLine("VIDO_PROG|50000000|100000000|NA|10000000|5|downloading|/tmp/clip.f137.mp4")!!
        )
        assertEquals(50_000_000L, videoMid.downloadedBytes)
        assertEquals(100_000_000L, videoMid.totalBytes)
        assertEquals(50f, videoMid.percentage, 0.1f)

        val videoDone = acc.aggregate(
            ProgressParser.parseLine("VIDO_PROG|100000000|100000000|NA|0|0|finished|/tmp/clip.f137.mp4")!!
        )
        assertEquals(100_000_000L, videoDone.downloadedBytes)
        assertEquals(100_000_000L, videoDone.totalBytes)

        val audioMid = acc.aggregate(
            ProgressParser.parseLine("VIDO_PROG|1000000|3000000|NA|500000|4|downloading|/tmp/clip.f251.webm")!!
        )
        assertEquals(101_000_000L, audioMid.downloadedBytes)
        assertEquals(103_000_000L, audioMid.totalBytes)
        assertTrue(audioMid.percentage in 97f..99f)

        // Retrying or re-emitting the same audio filename must not double count.
        val audioDone = acc.aggregate(
            ProgressParser.parseLine("VIDO_PROG|3000000|3000000|NA|0|0|finished|/tmp/clip.f251.webm")!!
        )
        assertEquals(103_000_000L, audioDone.downloadedBytes)
        assertEquals(103_000_000L, audioDone.totalBytes)
        assertEquals(100f, audioDone.percentage, 0.1f)

        // Merging must preserve combined bytes instead of resetting to 0 / null.
        val merging = acc.aggregate(ProgressParser.parseLine("[Merger] Merging formats into \"clip.mp4\"")!!)
        assertEquals("merging", merging.stageHint)
        assertEquals(103_000_000L, merging.downloadedBytes)
        assertEquals(103_000_000L, merging.totalBytes)
    }

    @Test
    fun `stream progress accumulator handles anonymous sequential streams without filename`() {
        val acc = StreamProgressAccumulator(initialEstimatedTotal = 24_000_000L)

        val v = acc.aggregate(ProgressParser.parseLine("VIDO_PROG|20000000|20000000|NA|0|0|finished")!!)
        assertEquals(20_000_000L, v.downloadedBytes)
        assertEquals(24_000_000L, v.totalBytes)

        val a = acc.aggregate(ProgressParser.parseLine("VIDO_PROG|2000000|4000000|NA|1000000|2|downloading")!!)
        assertEquals(22_000_000L, a.downloadedBytes)
        assertEquals(24_000_000L, a.totalBytes)
    }

    @Test
    fun `format curator never shows audio-only size for video with unknown size and estimates from bitrate`() {
        val videoUnknownNoBitrate = FormatOption(
            formatId = "v1", ext = "mp4", resolution = "1920x1080", width = 1920, height = 1080,
            fps = 30.0, vcodec = "avc1", acodec = null, abrKbps = null, vbrKbps = null,
            tbrKbps = null, fileSizeBytes = null, formatNote = "1080p", language = null,
            hasVideo = true, hasAudio = false, dynamicRange = "SDR", protocol = "m3u8"
        )
        val audioKnown = FormatOption(
            formatId = "a1", ext = "m4a", resolution = "audio only", width = null, height = null,
            fps = null, vcodec = null, acodec = "mp4a", abrKbps = 128.0, vbrKbps = null,
            tbrKbps = 128.0, fileSizeBytes = 2_000_000L, formatNote = "medium", language = null,
            hasVideo = false, hasAudio = true, dynamicRange = null, protocol = "https"
        )

        // Missing video size with no bitrate must return null, NOT 2 MB (audio only).
        assertNull(FormatCurator.estimateTotalBytes(videoUnknownNoBitrate, audioKnown, durationSeconds = 120L))

        // Audio-only selection returns audio size.
        assertEquals(2_000_000L, FormatCurator.estimateTotalBytes(null, audioKnown, durationSeconds = 120L))

        // Video with missing filesize but known bitrate estimates video + audio accurately.
        val videoWithBitrate = videoUnknownNoBitrate.copy(vbrKbps = 2000.0)
        // 2000 kbps * 120s / 8 = 30,000,000 bytes + 2,000,000 bytes audio = 32,000,000 bytes.
        assertEquals(32_000_000L, FormatCurator.estimateTotalBytes(videoWithBitrate, audioKnown, durationSeconds = 120L))
    }
}
