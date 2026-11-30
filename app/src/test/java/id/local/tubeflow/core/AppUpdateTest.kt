package id.local.tubeflow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateTest {
    @Test
    fun normalizeStripsPrefixAndSuffix() {
        assertEquals("1.1.88", AppUpdate.normalize("v1.1.88"))
        assertEquals("1.1.88", AppUpdate.normalize(" 1.1.88 "))
        assertEquals("1.2.0", AppUpdate.normalize("V1.2.0-beta"))
        assertNull(AppUpdate.normalize("rilis terbaru"))
    }

    @Test
    fun compareHandlesDifferentSegmentCounts() {
        assertTrue(AppUpdate.compare("1.1.88", "1.1.87") > 0)
        assertTrue(AppUpdate.compare("1.1.9", "1.1.10") < 0)
        assertEquals(0, AppUpdate.compare("1.2", "1.2.0"))
        assertTrue(AppUpdate.compare("2.0.0", "1.99.99") > 0)
    }

    @Test
    fun isNewerIgnoresUnparsableCandidates() {
        assertTrue(AppUpdate.isNewer("1.1.89", "1.1.88"))
        assertFalse(AppUpdate.isNewer("1.1.88", "1.1.88"))
        assertFalse(AppUpdate.isNewer("", "1.1.88"))
        assertFalse(AppUpdate.isNewer("beta", "1.1.88"))
    }

    @Test
    fun parseReleaseReadsSignedApkAndChecksumAsset() {
        val json = """
            {
              "tag_name": "v1.1.89",
              "draft": false,
              "prerelease": false,
              "body": "Ringkasan\n- Pencarian lebih cepat\n- Perbaikan pemutar",
              "assets": [
                {"name": "TubeFlow-1.1.89-arm64-v8a-release.apk", "browser_download_url": "https://example.com/app.apk", "size": 34998989},
                {"name": "TubeFlow-1.1.89-arm64-v8a-release.apk.sha256", "browser_download_url": "https://example.com/app.apk.sha256"}
              ]
            }
        """.trimIndent()
        val release = AppUpdate.parseRelease(json)
        assertEquals("1.1.89", release?.version)
        assertEquals("https://example.com/app.apk", release?.apkUrl)
        assertEquals(34_998_989L, release?.size ?: 0L)
        assertEquals("https://example.com/app.apk.sha256", release?.checksumUrl)
        assertEquals(listOf("Pencarian lebih cepat", "Perbaikan pemutar"), release?.notes)
    }

    @Test
    fun parseReleaseRejectsDraftPrereleaseAndMissingApk() {
        assertNull(AppUpdate.parseRelease("""{"tag_name":"v1.1.89","draft":true,"assets":[{"name":"a.apk","browser_download_url":"https://example.com/a.apk"}]}"""))
        assertNull(AppUpdate.parseRelease("""{"tag_name":"v1.1.89","prerelease":true,"assets":[{"name":"a.apk","browser_download_url":"https://example.com/a.apk"}]}"""))
        assertNull(AppUpdate.parseRelease("""{"tag_name":"v1.1.89","assets":[{"name":"notes.txt"}]}"""))
        assertNull(AppUpdate.parseRelease("bukan json"))
    }

    @Test
    fun parseReleaseFallsBackToSingleNote() {
        val release = AppUpdate.parseRelease(
            """{"tag_name":"v1.1.89","assets":[{"name":"a.apk","browser_download_url":"https://example.com/a.apk"}]}""",
        )
        assertEquals(1, release?.notes?.size)
        assertEquals("Rilis terbaru sudah tersedia untuk dipasang.", release?.notes?.first())
    }
}
