package id.local.tubeflow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamRulesTest {
    private fun video(
        url: String,
        height: Int,
        codec: String = "avc1.4d401f",
        container: String = "mp4",
    ) = StreamOption(url = url, container = container, codec = codec, height = height)

    private fun audio(
        url: String,
        codec: String = "mp4a.40.2",
        container: String = "m4a",
        bitrateKbps: Int = 128,
        originalAudio: Boolean = true,
    ) = StreamOption(
        url = url,
        container = container,
        codec = codec,
        bitrateKbps = bitrateKbps,
        originalAudio = originalAudio,
    )

    @Test fun parseHeightReadsResolutionLabels() {
        assertEquals(720, StreamRules.parseHeight("720p"))
        assertEquals(720, StreamRules.parseHeight("720p60"))
        assertEquals(1080, StreamRules.parseHeight("1080p"))
        assertEquals(0, StreamRules.parseHeight(""))
    }

    @Test fun dashPairPrefersAacOriginalTrackWithin720p() {
        val plan = StreamRules.choose(
            videos = listOf(video("https://media/muxed-360", 360)),
            videoOnly = listOf(
                video("https://media/video-1080", 1080),
                video("https://media/video-720", 720),
                video("https://media/video-480", 480),
            ),
            audios = listOf(
                audio("https://media/opus-160", codec = "opus", container = "webm", bitrateKbps = 160),
                audio("https://media/aac-128", bitrateKbps = 128),
                audio("https://media/aac-dub-256", bitrateKbps = 256, originalAudio = false),
            ),
            hlsUrl = "",
            live = false,
        ) as StreamPlan.Direct
        assertEquals("https://media/video-720", plan.video.url)
        assertEquals("https://media/aac-128", plan.audio?.url)
    }

    @Test fun muxedStreamWinsWhenItsResolutionIsHigherThanDashVideo() {
        val plan = StreamRules.choose(
            videos = listOf(video("https://media/muxed-720", 720)),
            videoOnly = listOf(video("https://media/video-480", 480)),
            audios = listOf(audio("https://media/aac-128")),
            hlsUrl = "",
            live = false,
        ) as StreamPlan.Direct
        assertEquals("https://media/muxed-720", plan.video.url)
        assertNull(plan.audio)
    }

    @Test fun prefersH264AtSameHeightAndIgnoresNonHttpsLinks() {
        val plan = StreamRules.choose(
            videos = emptyList(),
            videoOnly = listOf(
                video("http://media/video-720", 720),
                video("https://media/vp9-720", 720, codec = "vp9", container = "webm"),
                video("https://media/avc-720", 720),
            ),
            audios = listOf(audio("http://media/aac-128"), audio("https://media/aac-128")),
            hlsUrl = "",
            live = false,
        ) as StreamPlan.Direct
        assertEquals("https://media/avc-720", plan.video.url)
        assertEquals("https://media/aac-128", plan.audio?.url)
    }

    @Test fun audioOnlySourceUsesBestBitrate() {
        val plan = StreamRules.choose(
            videos = emptyList(),
            videoOnly = emptyList(),
            audios = listOf(
                audio("https://media/mp3-128", codec = "mp3", container = "mp3", bitrateKbps = 128),
                audio("https://media/mp3-320", codec = "mp3", container = "mp3", bitrateKbps = 320),
            ),
            hlsUrl = "",
            live = false,
        ) as StreamPlan.Direct
        assertEquals("https://media/mp3-320", plan.video.url)
        assertNull(plan.audio)
    }

    @Test fun liveStreamUsesHttpsHlsOnly() {
        val direct = listOf(video("https://media/muxed-360", 360))
        val hls = StreamRules.choose(
            videos = direct,
            videoOnly = emptyList(),
            audios = emptyList(),
            hlsUrl = "https://media/live.m3u8",
            live = true,
        ) as StreamPlan.Hls
        assertEquals("https://media/live.m3u8", hls.url)
        assertNull(
            StreamRules.choose(
                videos = direct,
                videoOnly = emptyList(),
                audios = emptyList(),
                hlsUrl = "http://media/live.m3u8",
                live = true,
            )
        )
    }

    @Test fun qualitiesListAllSelectableHeightsAndPreferDashPair() {
        val qualities = StreamRules.qualities(
            videos = listOf(video("https://media/muxed-360", 360)),
            videoOnly = listOf(
                video("https://media/video-2160-vp9", 2160, codec = "vp9", container = "webm"),
                video("https://media/video-1080-vp9", 1080, codec = "vp9", container = "webm"),
                video("https://media/video-1080-avc", 1080),
                video("https://media/video-720", 720),
            ),
            audios = listOf(
                audio("https://media/aac-128"),
                audio("https://media/opus-160", codec = "opus", container = "webm", bitrateKbps = 160),
            ),
            live = false,
        )
        assertEquals(listOf(2160, 1080, 720, 360), qualities.map { it.height })
        val q1080 = qualities.first { it.height == 1080 }
        assertEquals("https://media/video-1080-avc", q1080.url)
        assertEquals("https://media/aac-128", q1080.audioUrl)
        val q360 = qualities.first { it.height == 360 }
        assertEquals("https://media/muxed-360", q360.url)
        assertNull(q360.audioUrl)
    }

    @Test fun liveAndAudioOnlySourcesHaveNoResolutionChoices() {
        val muxed = listOf(video("https://media/muxed-360", 360))
        assertTrue(StreamRules.qualities(muxed, emptyList(), emptyList(), live = true).isEmpty())
        assertTrue(
            StreamRules.qualities(emptyList(), emptyList(), listOf(audio("https://media/aac-128")), live = false).isEmpty()
        )
    }

    @Test fun targetSelectQualityKeepsAutoAt720AndSwitchesTo1080() {
        val target = StreamTarget(
            url = "https://media/video-720",
            headers = mapOf("User-Agent" to "TubeFlow"),
            audioUrl = "https://media/aac-128",
            audioHeaders = mapOf("User-Agent" to "TubeFlow"),
            qualities = listOf(
                StreamVariant(1080, "https://media/video-1080", "https://media/aac-128"),
                StreamVariant(720, "https://media/video-720", "https://media/aac-128"),
                StreamVariant(360, "https://media/muxed-360", null),
            ),
            qualityHeight = 720,
            autoHeight = 720,
        )
        assertEquals("https://media/video-720", target.selectQuality(0).url)
        assertEquals(720, target.selectQuality(0).qualityHeight)
        val hd = target.selectQuality(1080)
        assertEquals("https://media/video-1080", hd.url)
        assertEquals("https://media/aac-128", hd.audioUrl)
        assertEquals(1080, hd.qualityHeight)
        assertEquals("https://media/video-1080", target.copy(url = hd.url, qualityHeight = 1080).selectQuality(0).url)
        val sd = target.selectQuality(360)
        assertEquals("https://media/muxed-360", sd.url)
        assertNull(sd.audioUrl)
        assertTrue(sd.audioHeaders.isEmpty())
        assertEquals(target, target.selectQuality(9999))
    }

    @Test fun hlsIsLastFallbackWhenNoDirectHttpsStreamExists() {
        val hls = StreamRules.choose(
            videos = emptyList(),
            videoOnly = emptyList(),
            audios = emptyList(),
            hlsUrl = "https://media/fallback.m3u8",
            live = false,
        ) as StreamPlan.Hls
        assertEquals("https://media/fallback.m3u8", hls.url)
        val overCap = StreamRules.choose(
            videos = listOf(video("https://media/muxed-1080", 1080)),
            videoOnly = emptyList(),
            audios = listOf(audio("https://media/aac-128")),
            hlsUrl = "https://media/fallback.m3u8",
            live = false,
        ) as StreamPlan.Hls
        assertEquals("https://media/fallback.m3u8", overCap.url)
        assertTrue(
            StreamRules.choose(emptyList(), emptyList(), emptyList(), "http://media/fallback.m3u8", false) == null
        )
    }
}
