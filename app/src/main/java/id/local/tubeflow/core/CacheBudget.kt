package id.local.tubeflow.core

import java.io.File

/** Evict private cache entries, preserving the current result and files still being written. */
object CacheBudget {
    const val EXTRACTOR_CACHE_BYTES = 32L * 1024 * 1024

    /** Hapus berkas paling lama secara rekursif sampai total ukuran [directory] <= [maxBytes]. */
    fun trim(directory: File, maxBytes: Long): Long {
        if (!directory.isDirectory || maxBytes < 0) return 0L
        val files = directory.walkTopDown()
            .filter { it.isFile }
            .mapNotNull { file -> runCatching { Triple(file, file.length(), file.lastModified()) }.getOrNull() }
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

    @Synchronized fun prune(directory: File, bytesLimit: Long, entriesLimit: Int = Int.MAX_VALUE, keep: Set<File> = emptySet()): Long {
        require(bytesLimit >= 0 && entriesLimit > 0)
        val files = directory.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") }?.sortedBy(File::lastModified).orEmpty()
        var total = files.sumOf(File::length); var count = files.size
        for (file in files) if ((total > bytesLimit || count > entriesLimit) && file !in keep) {
            val size = file.length()
            if (file.delete()) { total -= size; count-- }
        }
        // A process can die before its atomic cache rename. Never delete a recent writer's temporary.
        directory.listFiles()?.filter { it.isFile && it.name.endsWith(".tmp") && System.currentTimeMillis() - it.lastModified() > 86400000L }?.forEach(File::delete)
        return total
    }
}
