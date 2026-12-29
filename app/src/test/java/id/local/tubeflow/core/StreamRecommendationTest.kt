package id.local.tubeflow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamRecommendationTest {
    private fun video(id: String, title: String = id) =
        VideoMetadata(title, "Channel", 60, "", "https://www.youtube.com/watch?v=$id")

    @Test fun pickSkipsAlreadyPlayedAcrossHostsAndKeepsOrder() {
        val candidates = listOf(
            video("aaaaaaaaaaa", "Sudah diputar"),
            video("bbbbbbbbbbb", "Pertama"),
            VideoMetadata("Duplikat", "Channel", 60, "", "https://youtu.be/bbbbbbbbbbb"),
            video("ccccccccccc", "Kedua"),
        )
        val played = setOf("https://music.youtube.com/watch?v=aaaaaaaaaaa")
        val picked = StreamRecommendation.pick(candidates, played)
        assertEquals(listOf("Pertama", "Kedua"), picked.map { it.title })
    }

    @Test fun pickDropsUnsafeLinksAndHonorsLimit() {
        val candidates = listOf(
            VideoMetadata("Tidak aman", "Channel", 60, "", "http://www.youtube.com/watch?v=aaaaaaaaaaa"),
            VideoMetadata("Host asing", "Channel", 60, "", "https://example.com/watch?v=bbbbbbbbbbb"),
            video("ccccccccccc"),
            video("ddddddddddd"),
            video("eeeeeeeeeee"),
        )
        val picked = StreamRecommendation.pick(candidates, emptySet(), limit = 2)
        assertEquals(listOf("ccccccccccc", "ddddddddddd"), picked.map { it.title })
    }

    @Test fun pickStopsWhenEverythingWasPlayed() {
        val played = setOf("https://www.youtube.com/watch?v=aaaaaaaaaaa")
        assertTrue(StreamRecommendation.pick(listOf(video("aaaaaaaaaaa")), played).isEmpty())
    }
}
