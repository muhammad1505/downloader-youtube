package id.local.tubeflow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaScanPolicyTest {
    private val root = "Download/TubeFlow"

    @Test
    fun fullReadAndSuccessfulQueriesConfirmRootAndObservedSubfolders() {
        val confirmed = MediaScanPolicy.scannedStoreFolders(
            fullRead = true,
            queriesOk = true,
            defaultFolder = root,
            observed = setOf("$root/Album"),
        )

        assertEquals(setOf(root, "$root/Album"), confirmed)
    }

    @Test
    fun fullReadConfirmsEmptyDefaultFolder() {
        val confirmed = MediaScanPolicy.scannedStoreFolders(
            fullRead = true,
            queriesOk = true,
            defaultFolder = root,
            observed = emptySet(),
        )

        assertEquals(setOf(root), confirmed)
    }

    @Test
    fun partialPermissionOrFailedQueryLeavesFolderUnconfirmed() {
        val observed = setOf("$root/Album")
        assertTrue(MediaScanPolicy.scannedStoreFolders(false, true, root, observed).isEmpty())
        assertTrue(MediaScanPolicy.scannedStoreFolders(true, false, root, observed).isEmpty())
    }
}
