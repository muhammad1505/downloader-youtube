package id.local.tubeflow.core

/** Aturan murni untuk percobaan ulang otomatis dan pemeriksaan ruang sebelum mengunduh. */
object DownloadGuards {
    const val MAX_AUTO_RETRIES = 3

    /** Batas bawah, bukan perkiraan ukuran: unduhan besar masih bisa habis ruang di tengah jalan. */
    const val MIN_FREE_BYTES = 200L * 1024 * 1024

    private val transientCategories = setOf("network", "dns", "rate_limit", "provider")

    fun shouldAutoRetry(category: String, retriesUsed: Int): Boolean =
        category in transientCategories && retriesUsed < MAX_AUTO_RETRIES

    fun hasEnoughSpace(availableBytes: Long): Boolean = availableBytes >= MIN_FREE_BYTES
}
