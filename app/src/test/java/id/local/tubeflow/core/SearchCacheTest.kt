package id.local.tubeflow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchCacheTest {
    private fun video(id: String) = VideoMetadata(
        title = "Video $id",
        uploader = "Kanal",
        durationSeconds = 120,
        thumbnail = "",
        url = "https://www.youtube.com/watch?v=$id",
    )

    @Test fun returnsCachedResultsWithinTtlAndExpiresAfterTtl() {
        var now = 1_000L
        val cache = SearchCache(ttlMs = 5_000L, clock = { now })
        val results = listOf(video("dQw4w9WgXcQ"))
        cache.put("ytsearch5:lagu", results)
        now += 4_999L
        assertEquals(results, cache.get("ytsearch5:lagu"))
        now += 2L
        assertNull(cache.get("ytsearch5:lagu"))
    }

    @Test fun keysSeparatePlatformQueryAndLimit() {
        val cache = SearchCache(clock = { 0L })
        val results = listOf(video("dQw4w9WgXcQ"))
        cache.put(PlatformSearch.target(SearchPlatform.YOUTUBE, "lagu", 5), results)
        assertEquals(results, cache.get(PlatformSearch.target(SearchPlatform.YOUTUBE, "lagu", 5)))
        assertNull(cache.get(PlatformSearch.target(SearchPlatform.SOUNDCLOUD, "lagu", 5)))
        assertNull(cache.get(PlatformSearch.target(SearchPlatform.YOUTUBE, "lagu", 10)))
    }

    @Test fun prunesOldestEntryBeyondLimitAndClearEmpties() {
        val cache = SearchCache(clock = { 0L }, maxEntries = 2)
        cache.put("a", listOf(video("11111111111")))
        cache.put("b", listOf(video("22222222222")))
        assertEquals(1, cache.get("a")?.size)
        cache.put("c", listOf(video("33333333333")))
        assertNull(cache.get("b"))
        assertEquals(1, cache.get("a")?.size)
        assertEquals(1, cache.get("c")?.size)
        cache.clear()
        assertNull(cache.get("a"))
    }
}
