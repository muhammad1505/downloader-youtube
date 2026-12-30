package id.local.tubeflow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformSearchTest {
    @Test
    fun keywordCollapsesWhitespaceAndLimitsLength() {
        assertEquals("coldplay live", PlatformSearch.keyword("  coldplay   live \n"))
        assertEquals(120, PlatformSearch.keyword("a".repeat(500)).length)
    }

    @Test
    fun readyNeedsAtLeastTwoCharacters() {
        assertFalse(PlatformSearch.ready(" "))
        assertFalse(PlatformSearch.ready("a"))
        assertTrue(PlatformSearch.ready("ab"))
    }

    @Test
    fun targetUsesExtractorSearchForEachPlatform() {
        assertEquals("ytsearch10:coldplay live", PlatformSearch.target(SearchPlatform.YOUTUBE, "coldplay live", 10))
        assertEquals("scsearch10:coldplay live", PlatformSearch.target(SearchPlatform.SOUNDCLOUD, "coldplay live", 10))
        assertEquals("bilisearch10:coldplay live", PlatformSearch.target(SearchPlatform.BILIBILI, "coldplay live", 10))
    }

    @Test
    fun targetUsesSearchPageForDailymotionAndPrefixForNicovideo() {
        val dailymotion = PlatformSearch.target(SearchPlatform.DAILYMOTION, "coldplay live")
        assertTrue(dailymotion.startsWith("https://www.dailymotion.com/search/"))
        assertTrue(dailymotion.endsWith("/videos"))
        assertTrue(dailymotion.contains("coldplay+live"))
        assertEquals("nicosearch10:coldplay live", PlatformSearch.target(SearchPlatform.NICONICO, "coldplay live", 10))
    }

    @Test
    fun resultUrlKeepsDailymotionAndNicovideoLinks() {
        assertEquals(
            "https://www.dailymotion.com/video/x8abc12",
            PlatformSearch.resultUrl(SearchPlatform.DAILYMOTION, "https://www.dailymotion.com/video/x8abc12", "x8abc12"),
        )
        assertEquals(
            "https://www.nicovideo.jp/watch/sm9",
            PlatformSearch.resultUrl(SearchPlatform.NICONICO, "https://www.nicovideo.jp/watch/sm9", "sm9"),
        )
    }

    @Test
    fun platformLabelsComeFromSourceRegistry() {
        assertEquals("Dailymotion", SearchPlatform.DAILYMOTION.label)
        assertEquals("NicoNico", SearchPlatform.NICONICO.label)
    }

    @Test
    fun targetEncodesKeywordForYoutubeMusicSearchPage() {
        val target = PlatformSearch.target(SearchPlatform.YOUTUBE_MUSIC, "coldplay live")
        assertTrue(target.startsWith("https://music.youtube.com/search?q="))
        assertTrue(target.contains("coldplay+live"))
    }

    @Test
    fun targetClampsResultLimit() {
        assertEquals("ytsearch1:x", PlatformSearch.target(SearchPlatform.YOUTUBE, "x", 0))
        assertEquals("ytsearch50:x", PlatformSearch.target(SearchPlatform.YOUTUBE, "x", 500))
    }

    @Test
    fun resultUrlDropsYoutubeMusicBrowsePages() {
        assertNull(PlatformSearch.resultUrl(SearchPlatform.YOUTUBE_MUSIC, "https://music.youtube.com/browse/MPREb_zp6OjTwHr4b", "MPREb_zp6OjTwHr4b"))
        assertNull(PlatformSearch.resultUrl(SearchPlatform.YOUTUBE_MUSIC, "https://music.youtube.com/channel/UCw8jIQzB2mdvvo_CVplLxug", "UCw8jIQzB2mdvvo_CVplLxug"))
    }

    @Test
    fun resultUrlKeepsAllowedPlatformLinks() {
        assertEquals(
            "https://soundcloud.com/artist/track",
            PlatformSearch.resultUrl(SearchPlatform.SOUNDCLOUD, "https://soundcloud.com/artist/track", "1"),
        )
        assertEquals(
            "https://music.youtube.com/watch?v=abc123def45",
            PlatformSearch.resultUrl(SearchPlatform.YOUTUBE_MUSIC, "https://music.youtube.com/watch?v=abc123def45", "abc123def45"),
        )
    }

    @Test
    fun resultUrlBuildsWatchLinkFromIdWhenEntryHasNoUrl() {
        assertEquals(
            "https://www.youtube.com/watch?v=abc123def45",
            PlatformSearch.resultUrl(SearchPlatform.YOUTUBE, "", "abc123def45"),
        )
        assertEquals(
            "https://music.youtube.com/watch?v=abc123def45",
            PlatformSearch.resultUrl(SearchPlatform.YOUTUBE_MUSIC, "", "abc123def45"),
        )
    }

    @Test
    fun resultUrlRejectsForeignOrInsecureLinks() {
        assertNull(PlatformSearch.resultUrl(SearchPlatform.YOUTUBE, "https://example.com/watch?v=abc123def45", "abc123def45"))
        assertNull(PlatformSearch.resultUrl(SearchPlatform.SOUNDCLOUD, "http://soundcloud.com/artist/track", ""))
        assertNull(PlatformSearch.resultUrl(SearchPlatform.YOUTUBE, "", "short"))
    }

    @Test fun collectionsPutMixFirstAndDropDuplicatesAndForeignLinks() {
        val playlist = SearchCollection("A", "https://www.youtube.com/playlist?list=PLabcdefgh")
        val mix = SearchCollection("Mix", "https://www.youtube.com/watch?v=abc123def45&list=RDabc123def45", mix = true)
        val duplicate = playlist.copy(title = "A lagi")
        val foreign = SearchCollection("X", "https://example.com/playlist?list=PLabcdefgh")

        assertEquals(listOf(mix, playlist), PlatformSearch.collections(listOf(playlist, foreign, mix, duplicate)))
    }

    @Test fun rowsKeepTopVideoFirstAndSpreadCollections() {
        val videos = (1..4).map { VideoMetadata("v$it", "", 0, "", "https://www.youtube.com/watch?v=video00000$it") }
        val collections = (1..3).map { SearchCollection("p$it", "https://www.youtube.com/playlist?list=PLabcdefg$it") }

        val order = PlatformSearch.rows(videos, collections).map { row ->
            when (row) {
                is SearchRow.Video -> row.video.title
                is SearchRow.Playlist -> row.collection.title
            }
        }

        assertEquals(listOf("v1", "p1", "v2", "v3", "v4", "p2", "p3"), order)
    }
}
