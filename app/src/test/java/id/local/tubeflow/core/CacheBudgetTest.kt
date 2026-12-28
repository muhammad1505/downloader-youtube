package id.local.tubeflow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CacheBudgetTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private fun write(folder: java.io.File, name: String, size: Int, ageMs: Long): java.io.File {
        val file = java.io.File(folder, name)
        file.writeBytes(ByteArray(size))
        file.setLastModified(System.currentTimeMillis() - ageMs)
        return file
    }

    @Test
    fun trimsOldestFilesUntilUnderBudget() {
        val folder = temporary.newFolder("cache")
        val old = write(folder, "old.json", 100, ageMs = 3_000)
        val middle = write(folder, "middle.json", 100, ageMs = 2_000)
        val newest = write(folder, "new.json", 100, ageMs = 1_000)

        val removed = CacheBudget.trim(folder, 150)

        assertEquals(200L, removed)
        assertFalse(old.exists())
        assertFalse(middle.exists())
        assertTrue(newest.exists())
    }

    @Test
    fun keepsEverythingWhenAlreadyUnderBudget() {
        val folder = temporary.newFolder("cache-fits")
        val file = write(folder, "only.json", 100, ageMs = 1_000)

        assertEquals(0L, CacheBudget.trim(folder, 1_000))
        assertTrue(file.exists())
    }

    @Test
    fun trimsNestedPlayerCacheFilesAndIgnoresInvalidInput() {
        val folder = temporary.newFolder("cache-nested")
        val section = java.io.File(folder, "challenge-solver").apply { mkdirs() }
        val old = write(section, "player,old.json", 64, ageMs = 5_000)
        val fresh = write(section, "player,new.json", 64, ageMs = 1_000)

        assertTrue(CacheBudget.trim(folder, 64) >= 64L)
        assertFalse(old.exists())
        assertTrue(fresh.exists())
        assertEquals(0L, CacheBudget.trim(java.io.File(folder, "missing"), 10))
        assertEquals(0L, CacheBudget.trim(folder, -1))
    }
}
