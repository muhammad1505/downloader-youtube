package id.local.tubeflow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SpotifyMatchCacheTest {
    private fun track(id: String) = SpotifyTrack(
        id = id,
        title = "Judul $id",
        artists = "Artis",
        durationSeconds = 200,
        coverUrl = "https://i.scdn.co/image/cover",
        url = "https://open.spotify.com/track/$id",
    )

    private fun collection() = SpotifyCollection(
        id = "4cOdK2wGLETKBW3PvgPWqT",
        kind = SpotifyKind.PLAYLIST,
        title = "Daftar",
        owner = "Pemilik",
        coverUrl = "https://i.scdn.co/image/cover",
        url = "https://open.spotify.com/playlist/4cOdK2wGLETKBW3PvgPWqT",
        tracks = listOf(track("trackone00000000000001"), track("tracktwo00000000000002")),
    )

    private fun candidate() = SpotifyCandidate(
        video = VideoMetadata(
            title = "Artis - Judul",
            uploader = "Artis Official",
            durationSeconds = 201,
            thumbnail = "https://i.ytimg.com/vi/abc/hq.jpg",
            url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            subtitleLangs = listOf("id", "en"),
            resolutions = listOf(VideoResolution(720, 3), VideoResolution(360, 2)),
            platformId = "youtube",
            sourceId = "dQw4w9WgXcQ",
        ),
        score = 91,
        durationDeltaSeconds = 1,
        titleCoverage = 100,
        artistMatch = true,
    )

    @Test
    fun writesAndReadsMatchesAndFailures() {
        val dir = Files.createTempDirectory("spotify-match-cache").toFile()
        try {
            val collection = collection()
            val matches = mapOf(collection.tracks[0].id to candidate())
            val failures = mapOf(collection.tracks[1].id to "Tidak ada kandidat YouTube.")
            Spotify.writeMatchCache(dir, collection, matches, failures)

            val snapshot = Spotify.readMatchCache(dir, collection)
            assertEquals(1, snapshot?.matches?.size)
            val restored = snapshot?.matches?.get(collection.tracks[0].id)
            assertEquals("Artis - Judul", restored?.video?.title)
            assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", restored?.video?.url)
            assertEquals(listOf("id", "en"), restored?.video?.subtitleLangs)
            assertEquals(listOf(VideoResolution(720, 3), VideoResolution(360, 2)), restored?.video?.resolutions)
            assertEquals(91, restored?.score)
            assertEquals(1L, restored?.durationDeltaSeconds)
            assertEquals(100, restored?.titleCoverage)
            assertEquals(true, restored?.artistMatch)
            assertEquals("Tidak ada kandidat YouTube.", snapshot?.failures?.get(collection.tracks[1].id))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun ignoresUnknownTracksAndExpiresOldCache() {
        val dir = Files.createTempDirectory("spotify-match-cache-expired").toFile()
        try {
            val collection = collection()
            Spotify.writeMatchCache(
                dir,
                collection,
                mapOf(
                    collection.tracks[0].id to candidate(),
                    "trackunknown0000000003" to candidate(),
                ),
                emptyMap(),
            )
            val snapshot = Spotify.readMatchCache(dir, collection)
            assertEquals(setOf(collection.tracks[0].id), snapshot?.matches?.keys)

            val file = File(dir, "playlist-${collection.id}-matches.json")
            assertTrue(file.isFile)
            file.setLastModified(System.currentTimeMillis() - 8L * 24 * 60 * 60 * 1000)
            assertNull(Spotify.readMatchCache(dir, collection))
            assertTrue(!file.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun corruptCacheReturnsNull() {
        val dir = Files.createTempDirectory("spotify-match-cache-corrupt").toFile()
        try {
            val collection = collection()
            File(dir, "playlist-${collection.id}-matches.json").writeText("{bukan json")
            assertNull(Spotify.readMatchCache(dir, collection))
        } finally {
            dir.deleteRecursively()
        }
    }
}
