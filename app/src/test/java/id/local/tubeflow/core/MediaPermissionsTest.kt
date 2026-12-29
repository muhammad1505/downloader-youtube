package id.local.tubeflow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaPermissionsTest {

    @Test
    fun api34RequestsSelectedVisualAccessAlongsideVideo() {
        val requested = MediaPermissions.requested(34).toList()

        assertTrue(MediaPermissions.VISUAL_USER_SELECTED in requested)
        assertTrue(android.Manifest.permission.READ_MEDIA_VIDEO in requested)
        assertTrue(android.Manifest.permission.READ_MEDIA_AUDIO in requested)
    }

    @Test
    fun api33KeepsTheOlderTwoPermissionRequest() {
        val requested = MediaPermissions.requested(33).toList()

        assertFalse(MediaPermissions.VISUAL_USER_SELECTED in requested)
        assertEquals(2, requested.size)
    }

    @Test
    fun legacyApiStillRequestsClassicStoragePermission() {
        val requested = MediaPermissions.requested(29).toList()

        assertTrue(android.Manifest.permission.READ_EXTERNAL_STORAGE in requested)
        assertTrue(android.Manifest.permission.WRITE_EXTERNAL_STORAGE in requested)
    }

    @Test
    fun partialAccessOnlyWhenVideoIsDeniedAndSelectionIsGranted() {
        assertEquals(MediaPermissions.VisualAccess.PARTIAL, MediaPermissions.visualAccess(34, videoGranted = false, selectedGranted = true))
        assertEquals(MediaPermissions.VisualAccess.FULL, MediaPermissions.visualAccess(34, videoGranted = true, selectedGranted = true))
        assertEquals(MediaPermissions.VisualAccess.NONE, MediaPermissions.visualAccess(34, videoGranted = false, selectedGranted = false))
        assertEquals(MediaPermissions.VisualAccess.FULL, MediaPermissions.visualAccess(33, videoGranted = true, selectedGranted = true))
    }

    @Test
    fun audioCollectionRequiresAudioPermissionFromAndroid13() {
        assertTrue(MediaPermissions.canQueryAudio(33, audioGranted = true, legacyReadGranted = false))
        assertTrue(MediaPermissions.canQueryAudio(34, audioGranted = true, legacyReadGranted = false))
        assertFalse(MediaPermissions.canQueryAudio(33, audioGranted = false, legacyReadGranted = true))
        assertTrue(MediaPermissions.canQueryAudio(32, audioGranted = false, legacyReadGranted = true))
        assertFalse(MediaPermissions.canQueryAudio(29, audioGranted = false, legacyReadGranted = false))
    }

    @Test
    fun videoCollectionAllowsSelectedAccessOnlyOnAndroid14() {
        assertTrue(MediaPermissions.canQueryVideo(34, videoGranted = false, selectedGranted = true, legacyReadGranted = false))
        assertTrue(MediaPermissions.canQueryVideo(34, videoGranted = true, selectedGranted = false, legacyReadGranted = false))
        assertFalse(MediaPermissions.canQueryVideo(33, videoGranted = false, selectedGranted = true, legacyReadGranted = false))
        assertTrue(MediaPermissions.canQueryVideo(33, videoGranted = true, selectedGranted = false, legacyReadGranted = false))
        assertTrue(MediaPermissions.canQueryVideo(29, videoGranted = false, selectedGranted = false, legacyReadGranted = true))
        assertFalse(MediaPermissions.canQueryVideo(32, videoGranted = false, selectedGranted = false, legacyReadGranted = false))
    }

    @Test
    fun fullVideoReadRejectsPartialVisualAccessOnAndroid14() {
        assertTrue(MediaPermissions.canReadAllVideo(34, videoGranted = true, legacyReadGranted = false))
        assertFalse(MediaPermissions.canReadAllVideo(34, videoGranted = false, legacyReadGranted = true))
        assertTrue(MediaPermissions.canReadAllVideo(33, videoGranted = true, legacyReadGranted = false))
        assertTrue(MediaPermissions.canReadAllVideo(32, videoGranted = false, legacyReadGranted = true))
        assertFalse(MediaPermissions.canReadAllVideo(29, videoGranted = false, legacyReadGranted = false))
    }

    @Test
    fun fullMediaReadRequiresBothGrantsFromAndroid13AndLegacyBelow() {
        assertTrue(MediaPermissions.canReadAllMedia(34, audioGranted = true, videoGranted = true, legacyReadGranted = false))
        assertFalse(MediaPermissions.canReadAllMedia(34, audioGranted = true, videoGranted = false, legacyReadGranted = true))
        assertFalse(MediaPermissions.canReadAllMedia(33, audioGranted = false, videoGranted = true, legacyReadGranted = false))
        assertTrue(MediaPermissions.canReadAllMedia(32, audioGranted = false, videoGranted = false, legacyReadGranted = true))
        assertFalse(MediaPermissions.canReadAllMedia(29, audioGranted = false, videoGranted = false, legacyReadGranted = false))
    }
}
