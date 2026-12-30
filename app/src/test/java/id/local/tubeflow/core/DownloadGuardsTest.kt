package id.local.tubeflow.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadGuardsTest {
    @Test fun transientErrorsRetryOnlyWithinBudget() {
        listOf("network", "dns", "rate_limit", "provider").forEach {
            assertTrue(DownloadGuards.shouldAutoRetry(it, 0))
            assertFalse(DownloadGuards.shouldAutoRetry(it, DownloadGuards.MAX_AUTO_RETRIES))
        }
    }

    @Test fun permanentErrorsNeverRetry() {
        listOf("access", "storage", "permission", "unknown").forEach {
            assertFalse(DownloadGuards.shouldAutoRetry(it, 0))
        }
    }

    @Test fun spaceFloorIsInclusive() {
        assertTrue(DownloadGuards.hasEnoughSpace(DownloadGuards.MIN_FREE_BYTES))
        assertFalse(DownloadGuards.hasEnoughSpace(DownloadGuards.MIN_FREE_BYTES - 1))
    }
}
