package id.local.tubeflow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamPlaylistTest {
    private fun playlist(size: Int, index: Int = 0) = StreamPlaylist(
        title = "Mix",
        items = (0 until size).map { PlaylistEntry("id$it", "Lagu $it", 60, "https://www.youtube.com/watch?v=id$it") },
        index = index,
    )

    @Test
    fun nextWalksTheWholeListAndStopsAtTheEnd() {
        assertEquals(1, playlist(3).nextIndex(wrap = false))
        assertEquals(2, playlist(3, 1).nextIndex(wrap = false))
        assertNull(playlist(3, 2).nextIndex(wrap = false))
    }

    @Test
    fun repeatAllReturnsToTheFirstItem() {
        assertEquals(0, playlist(3, 2).nextIndex(wrap = true))
        assertEquals(0, playlist(1).nextIndex(wrap = true))
    }

    @Test
    fun positionIsClampedAndPreviousNeedsAnEarlierItem() {
        assertFalse(playlist(3).hasPrevious)
        assertTrue(playlist(3, 1).hasPrevious)
        assertEquals(2, playlist(3).at(99).index)
        assertEquals(0, playlist(3, 2).at(-1).index)
    }

    @Test
    fun failedItemIsSkippedInTheSameDirection() {
        assertEquals(2, playlist(4, 1).skipIndex(step = 1, failures = 1, wrap = false))
        assertEquals(0, playlist(4, 1).skipIndex(step = -1, failures = 1, wrap = false))
        assertNull(playlist(4, 0).skipIndex(step = -1, failures = 1, wrap = false))
        assertNull(playlist(4, 3).skipIndex(step = 1, failures = 1, wrap = false))
    }

    @Test
    fun repeatedFailuresOrASingleItemStopSkipping() {
        assertNull(playlist(10).skipIndex(step = 1, failures = StreamPlaylist.MAX_FAILURES, wrap = true))
        assertNull(playlist(1).skipIndex(step = 1, failures = 1, wrap = true))
    }
}
