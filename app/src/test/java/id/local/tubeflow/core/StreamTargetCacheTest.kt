package id.local.tubeflow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamTargetCacheTest {
    private fun target(url: String) = StreamTarget(
        url = url,
        title = "Video uji",
        sourceUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
    )

    @Test fun returnsTargetWithinTtlAndExpiresAfterTtl() {
        var now = 10_000L
        val cache = StreamTargetCache(ttlMs = 5_000L, clock = { now })
        val value = target("https://media.example/video")
        cache.put(" https://www.youtube.com/watch?v=dQw4w9WgXcQ ", value)
        now += 5_000L
        assertEquals(value, cache.get("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        now += 1L
        assertNull(cache.get("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
    }

    @Test fun separatesLinksAndKeepsLatestEntryWithinLimit() {
        val cache = StreamTargetCache(clock = { 0L }, maxEntries = 2)
        cache.put("a", target("https://media.example/a"))
        cache.put("b", target("https://media.example/b"))
        assertEquals("https://media.example/a", cache.get("a")?.url)
        cache.put("c", target("https://media.example/c"))
        assertNull(cache.get("b"))
        assertEquals("https://media.example/c", cache.get("c")?.url)
    }
}
