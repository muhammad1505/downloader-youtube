package id.local.tubeflow.core

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateTrustTest {
    private val installed = ApkIdentity("id.local.tubeflow", 130, setOf("a"))

    @Test fun acceptsNewerApkWithSameSigner() {
        assertNull(UpdateTrust.rejection(installed, installed.copy(versionCode = 131)))
        assertNull(UpdateTrust.rejection(installed, installed.copy(signers = setOf("a", "b"))))
        assertNull(UpdateTrust.rejection(installed, installed.copy(signers = emptySet())))
    }

    @Test fun rejectsUntrustedCandidates() {
        assertNotNull(UpdateTrust.rejection(installed, null))
        assertNotNull(UpdateTrust.rejection(installed, installed.copy(packageName = "x.y")))
        assertNotNull(UpdateTrust.rejection(installed, installed.copy(versionCode = 129)))
        assertNotNull(UpdateTrust.rejection(installed, installed.copy(signers = setOf("z"))))
    }
}
