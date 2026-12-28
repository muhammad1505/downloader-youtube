package id.local.tubeflow.core

/**
 * Cache singkat hasil pencarian per target platform/kata kunci/batas.
 *
 * Pencarian ulang dengan kata kunci yang sama dalam beberapa menit tidak perlu menyalakan mesin
 * lagi. Entri dibatasi jumlahnya dan kedaluwarsa agar hasil lama tidak menumpuk di memori.
 */
class SearchCache(
    private val ttlMs: Long = MAX_AGE_MS,
    private val clock: () -> Long = System::currentTimeMillis,
    private val maxEntries: Int = 32,
) {
    private data class Entry(val results: List<VideoMetadata>, val storedAt: Long)

    private val entries = LinkedHashMap<String, Entry>(16, 0.75f, true)

    @Synchronized
    fun get(target: String): List<VideoMetadata>? {
        val entry = entries[target] ?: return null
        if (clock() - entry.storedAt > ttlMs) {
            entries.remove(target)
            return null
        }
        return entry.results
    }

    @Synchronized
    fun put(target: String, results: List<VideoMetadata>) {
        entries[target] = Entry(results, clock())
        while (entries.size > maxEntries) {
            val eldest = entries.entries.iterator().next()
            entries.remove(eldest.key)
        }
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }

    companion object {
        const val MAX_AGE_MS = 5 * 60 * 1000L
    }
}
