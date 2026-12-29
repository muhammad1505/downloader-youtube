package id.local.tubeflow.core

import com.grack.nanojson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NewPipeIosProducerTest {
    private fun parse(raw: String) = JsonParser.object().from(raw)

    @Test fun iosProducerChooses720pH264AndAacAudio() {
        val json = parse(
            """
            {"playabilityStatus":{"status":"OK"},
             "videoDetails":{"title":"Lagu Anak","lengthSeconds":"95"},
             "streamingData":{"adaptiveFormats":[
               {"mimeType":"video/mp4; codecs=\"avc1.640028\"","url":"https://rr1.googlevideo.com/videoplayback?itag=137","height":1080,"bitrate":3500000},
               {"mimeType":"video/mp4; codecs=\"avc1.4D401F\"","url":"https://rr1.googlevideo.com/videoplayback?itag=136","height":720,"bitrate":1200000},
               {"mimeType":"audio/mp4; codecs=\"mp4a.40.5\"","url":"https://rr1.googlevideo.com/videoplayback?itag=139","bitrate":50000},
               {"mimeType":"audio/mp4; codecs=\"mp4a.40.2\"","url":"https://rr1.googlevideo.com/videoplayback?itag=140","bitrate":130000}
             ]}}
            """.trimIndent(),
        )
        val target = NewPipeStream.iosProducerTarget(json, "https://www.youtube.com/watch?v=abc")
        assertNotNull(target)
        val resolved = target!!
        assertEquals("https://rr1.googlevideo.com/videoplayback?itag=136", resolved.url)
        assertEquals("https://rr1.googlevideo.com/videoplayback?itag=140", resolved.audioUrl)
        assertEquals("Lagu Anak", resolved.title)
        assertEquals(95_000L, resolved.durationMs)
        assertEquals("https://www.youtube.com/watch?v=abc", resolved.sourceUrl)
    }

    @Test fun iosProducerRejectsUnplayableStatus() {
        val json = parse(
            """{"playabilityStatus":{"status":"UNPLAYABLE"},"streamingData":{"adaptiveFormats":[]}}""",
        )
        assertNull(NewPipeStream.iosProducerTarget(json, "https://www.youtube.com/watch?v=abc"))
    }

    @Test fun iosProducerUsesHlsForLiveStream() {
        val json = parse(
            """
            {"playabilityStatus":{"status":"OK"},
             "videoDetails":{"title":"Live","isLiveContent":true},
             "streamingData":{"hlsManifestUrl":"https://manifest.googlevideo.com/api/manifest/hls_variant/x"}}
            """.trimIndent(),
        )
        val target = NewPipeStream.iosProducerTarget(json, "https://www.youtube.com/watch?v=live")
        assertNotNull(target)
        assertEquals("https://manifest.googlevideo.com/api/manifest/hls_variant/x", target!!.url)
    }
}
