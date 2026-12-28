package id.local.tubeflow.core

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeInspectionTest {
    private fun videoFormat(height: Int) = JSONObject()
        .put("format_id", "v$height")
        .put("vcodec", "vp9")
        .put("acodec", "none")
        .put("height", height)

    private fun audioFormat() = JSONObject()
        .put("format_id", "a")
        .put("vcodec", "none")
        .put("acodec", "opus")

    private fun dump(
        formats: JSONArray? = JSONArray().put(videoFormat(1080)).put(videoFormat(720)).put(audioFormat()),
        subtitles: JSONObject? = JSONObject().put("en", JSONArray()),
        automaticCaptions: JSONObject? = JSONObject().put("id-orig", JSONArray()),
        title: String = "Video uji",
    ): JSONObject = JSONObject().apply {
        put("title", title)
        if (formats != null) put("formats", formats)
        if (subtitles != null) put("subtitles", subtitles)
        if (automaticCaptions != null) put("automatic_captions", automaticCaptions)
    }

    @Test fun detectsOnlyYouTubeVideoUrls() {
        assertTrue(YouTubeInspection.isYouTubeUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(YouTubeInspection.isYouTubeUrl("https://youtu.be/dQw4w9WgXcQ"))
        assertTrue(YouTubeInspection.isYouTubeUrl("https://music.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(YouTubeInspection.isYouTubeUrl("https://www.youtube.com/shorts/dQw4w9WgXcQ"))
        assertFalse(YouTubeInspection.isYouTubeUrl("https://soundcloud.com/artist/track"))
        assertFalse(YouTubeInspection.isYouTubeUrl("https://www.youtube.com/playlist?list=PL123"))
    }

    @Test fun fastPathOnlyRunsWithoutCookiesOnYouTube() {
        val url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        assertTrue(YouTubeInspection.shouldTryFastPath(url, hasCookies = false))
        assertFalse(YouTubeInspection.shouldTryFastPath(url, hasCookies = true))
        assertFalse(YouTubeInspection.shouldTryFastPath("https://soundcloud.com/artist/track", hasCookies = false))
    }

    @Test fun completeVisionosDumpKeepsResolutionsAndSubtitles() {
        val json = dump()
        assertTrue(YouTubeInspection.isCompleteDump(json))
        val meta = SourceMetadata.parse(json, "https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        assertEquals(listOf(1080, 720), meta.resolutions.map { it.height })
        assertEquals(listOf("en", "id"), SourceMetadata.subtitleLangs(json))
    }

    @Test fun incompleteVisionosDumpFallsBackToStandardClient() {
        assertFalse(YouTubeInspection.isCompleteDump(dump(formats = null)))
        assertFalse(YouTubeInspection.isCompleteDump(dump(formats = JSONArray())))
        assertFalse(YouTubeInspection.isCompleteDump(dump(formats = JSONArray().put(audioFormat()))))
        assertFalse(YouTubeInspection.isCompleteDump(
            dump(formats = JSONArray().put(JSONObject().put("vcodec", "vp9").put("acodec", "none").put("width", 1920))),
        ))
        assertFalse(YouTubeInspection.isCompleteDump(dump(subtitles = null)))
        assertFalse(YouTubeInspection.isCompleteDump(dump(automaticCaptions = null)))
        assertFalse(YouTubeInspection.isCompleteDump(dump(title = "   ")))
    }
}
