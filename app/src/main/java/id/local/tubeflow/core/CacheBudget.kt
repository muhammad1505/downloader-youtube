package id.local.tubeflow.core

import java.io.File

/**
 * Batas ukuran folder cache mesin. Cache preprocessed player yt-dlp mempercepat ekstraksi
 * YouTube, tetapi tanpa batas ukurannya bisa tumbuh; folder dipangkas dari berkas tertua.
 */
object CacheBudget {
    const val EXTRACTOR_CACHE_BYTES = 32L * 1024 * 1024

    /** Hapus berkas paling lama sampai total ukuran [directory] tidak melebihi [maxBytes]. */
    fun trim(directory: File, maxBytes: Long): Long {
        if (!directory.isDirectory || maxBytes < 0) return 0L
        val files = directory.walkTopDown()
            .filter { it.isFile }
            .mapNotNull { file ->
                runCatching { Triple(file, file.length(), file.lastModified()) }.getOrNull()
            }
            .sortedBy { it.third }
        var total = files.sumOf { it.second }
        var removed = 0L
        for ((file, size, _) in files) {
            if (total <= maxBytes) break
            if (runCatching { file.delete() }.getOrDefault(false) || !file.exists()) {
                total -= size
                removed += size
            }
        }
        return removed
    }
}
