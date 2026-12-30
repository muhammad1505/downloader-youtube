package id.local.tubeflow.core

/** Identitas APK yang menentukan boleh tidaknya ia diteruskan ke pemasang. */
data class ApkIdentity(val packageName: String, val versionCode: Long, val signers: Set<String>)

object UpdateTrust {
    /** Alasan penolakan, atau null bila kandidat boleh dipasang. */
    fun rejection(installed: ApkIdentity, candidate: ApkIdentity?): String? = when {
        candidate == null -> "Berkas pembaruan bukan APK yang valid."
        candidate.packageName != installed.packageName -> "APK pembaruan milik aplikasi lain."
        candidate.versionCode < installed.versionCode -> "APK pembaruan lebih lama dari versi terpasang."
        // Sertifikat yang tidak terbaca dibiarkan: pemasang Android tetap menolak tanda tangan berbeda.
        installed.signers.isNotEmpty() && candidate.signers.isNotEmpty() &&
            installed.signers.none { it in candidate.signers } -> "Tanda tangan APK pembaruan berbeda."
        else -> null
    }
}
