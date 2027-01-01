package com.usic.player

import com.metrolist.innertubex.extraction.ExtractedStream
import com.metrolist.innertubex.sabr.SabrBootstrap
import com.metrolist.innertubex.sabr.SabrFormatId
import com.usic.player.audio.addMergedRange
import com.usic.player.data.MusicApi
import com.usic.player.data.ytm.InnerTubeXStreams
import com.usic.player.data.ytm.ResolvedStream
import com.usic.player.data.ytm.SabrStreamHandle
import com.usic.player.data.ytm.StreamTransport
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamResolutionSupportTest {

    private fun stream(
        audioUrl: String = "https://rr1---sn.googlevideo.com/videoplayback",
        mimeType: String? = "audio/mp4",
        requireBoundedRange: Boolean = false,
        rangeChunkSizeBytes: Long = 0L,
        useRangeChunks: Boolean = false,
        sabrBootstrap: SabrBootstrap? = null,
    ): ExtractedStream = ExtractedStream(
        videoId = "dQw4w9WgXcQ",
        audioUrl = audioUrl,
        headers = emptyMap(),
        loudnessDb = null,
        expiresAt = null,
        contentLengthBytes = 4_000_000L,
        itag = 140,
        mimeType = mimeType,
        codecs = "mp4a.40.2",
        bitrate = 128_000,
        sampleRate = 44_100,
        clientName = "ANDROID_VR",
        profileId = "ANDROID_VR",
        requireBoundedRange = requireBoundedRange,
        rangeChunkSizeBytes = rangeChunkSizeBytes,
        useRangeChunks = useRangeChunks,
        sabrBootstrap = sabrBootstrap,
    )

    private fun sabrBootstrap(): SabrBootstrap {
        val format = SabrFormatId(itag = 140, lastModified = 0L)
        return SabrBootstrap(
            videoId = "dQw4w9WgXcQ",
            serverAbrStreamingUrl = "https://rr1---sn.googlevideo.com/videoplayback/abr",
            videoPlaybackUstreamerConfig = ByteArray(0),
            clientName = 28,
            clientVersion = "1.0",
            audioFormat = format,
            discardVideoFormat = SabrFormatId(itag = 0),
            discardVideoHeight = 0,
            durationMs = 213_000L,
            contentLengthBytes = 4_000_000L,
            mimeType = "audio/mp4",
        )
    }

    @Test
    fun mapsExtractedStreamsToTransportInPriorityOrder() {
        assertEquals(StreamTransport.PROGRESSIVE, InnerTubeXStreams.transportFor(stream()))
        assertEquals(
            StreamTransport.BOUNDED_RANGE,
            InnerTubeXStreams.transportFor(stream(requireBoundedRange = true, rangeChunkSizeBytes = 1_048_576L)),
        )
        assertEquals(
            StreamTransport.BOUNDED_RANGE,
            InnerTubeXStreams.transportFor(stream(useRangeChunks = true)),
        )
        assertEquals(
            StreamTransport.HLS,
            InnerTubeXStreams.transportFor(
                stream(
                    audioUrl = "https://rr1---sn.googlevideo.com/playlist.m3u8",
                    mimeType = "application/x-mpegURL",
                ),
            ),
        )
        assertEquals(
            StreamTransport.HLS,
            InnerTubeXStreams.transportFor(
                stream(
                    audioUrl = "https://rr1---sn.googlevideo.com/playlist.m3u8",
                    mimeType = "application/vnd.apple.mpegurl",
                    requireBoundedRange = true,
                    rangeChunkSizeBytes = 1_048_576L,
                ),
            ),
        )
        assertEquals(
            StreamTransport.SABR,
            InnerTubeXStreams.transportFor(
                stream(
                    audioUrl = "",
                    mimeType = "audio/mp4",
                    requireBoundedRange = true,
                    rangeChunkSizeBytes = 1_048_576L,
                    sabrBootstrap = sabrBootstrap(),
                ),
            ),
        )
    }

    @Test
    fun requestsAllSupportedAudioCapabilitiesWithoutVideo() {
        val hints = InnerTubeXStreams.HINTS
        assertFalse(hints.wantVideo)
        assertTrue(hints.allowHls)
        assertTrue(hints.allowSabr)
        assertTrue(hints.allowBoundedRange)
        assertTrue(hints.allowProgressive)
        assertFalse(hints.allowWebmVideo)
    }

    @Test
    fun qualityLabelsIncludeTransport() {
        assertEquals("YTM 128kbps", InnerTubeXStreams.qualityLabel(StreamTransport.PROGRESSIVE, 128_000))
        assertEquals("YTM Range 128kbps", InnerTubeXStreams.qualityLabel(StreamTransport.BOUNDED_RANGE, 128_000))
        assertEquals("YTM HLS", InnerTubeXStreams.qualityLabel(StreamTransport.HLS, 128_000))
        assertEquals("YTM SABR 128kbps", InnerTubeXStreams.qualityLabel(StreamTransport.SABR, 128_000))
    }

    @Test
    fun resolvedStreamDefaultsAndRedaction() {
        val stream = ResolvedStream(
            videoId = "dQw4w9WgXcQ",
            audioUrl = "https://rr1---sn.googlevideo.com/videoplayback?secret=value",
            mimeType = "audio/mp4",
            bitrateBps = 128_000,
            durationMs = 213_000L,
            expiresAtMs = 0L,
            clientUsed = "ANDROID_VR",
            qualityLabel = "YTM 128kbps",
        )
        assertEquals(StreamTransport.PROGRESSIVE, stream.transport)
        assertEquals("", stream.profileId)
        assertNull(stream.sabr)
        assertFalse(stream.toString().contains("googlevideo"))
        assertFalse(stream.toString().contains("secret"))

        val sabrHandle = SabrStreamHandle(sabrBootstrap(), tokenSupplier = null) { _, _ -> emptyFlow() }
        assertFalse(sabrHandle.toString().contains("googlevideo"))
    }

    @Test
    fun parsesDurationFormats() {
        assertEquals(30_000L, MusicApi.parseDurationMs("30000"))
        assertEquals(200_000L, MusicApi.parseDurationMs("3:20"))
        assertEquals(3_723_000L, MusicApi.parseDurationMs("1:02:03"))
        assertEquals(3_723_000L, MusicApi.parseDurationMs(" 1:02:03 "))
        assertNull(MusicApi.parseDurationMs(null))
        assertNull(MusicApi.parseDurationMs(""))
        assertNull(MusicApi.parseDurationMs("0"))
        assertNull(MusicApi.parseDurationMs("abc"))
        assertNull(MusicApi.parseDurationMs("1:2:3:4"))
        assertNull(MusicApi.parseDurationMs("0:00"))
    }

    @Test
    fun mergesAdjacentAndOverlappingByteRanges() {
        val ranges = mutableListOf<LongRange>()
        ranges.addMergedRange(10L..19L)
        ranges.addMergedRange(30L..39L)
        ranges.addMergedRange(20L..29L) // adjacent to both, merges all
        assertEquals(listOf(10L..39L), ranges)

        ranges.addMergedRange(50L..59L)
        ranges.addMergedRange(45L..54L)
        assertEquals(listOf(10L..39L, 45L..59L), ranges)

        ranges.addMergedRange(LongRange.EMPTY)
        assertEquals(listOf(10L..39L, 45L..59L), ranges)
    }

    @Test
    fun classifiesNetworkThrowablesAndRedactsUrls() {
        assertTrue(InnerTubeXStreams.isNetworkThrowable(java.io.IOException("reset")))
        assertTrue(InnerTubeXStreams.isNetworkThrowable(java.net.SocketTimeoutException("timeout")))
        assertTrue(InnerTubeXStreams.isNetworkThrowable(RuntimeException("wrapped", java.io.IOException("offline"))))
        assertFalse(InnerTubeXStreams.isNetworkThrowable(IllegalStateException("missing content negotiation")))
        assertFalse(InnerTubeXStreams.isNetworkThrowable(null))

        val redacted = InnerTubeXStreams.redactUrlsAndSecrets(
            "failed fetching https://rr1---sn.googlevideo.com/videoplayback?sig=secret&expire=123 timeout",
        )
        assertFalse(redacted.contains("googlevideo"))
        assertFalse(redacted.contains("secret"))
        assertTrue(redacted.contains("[url]"))
    }
}
