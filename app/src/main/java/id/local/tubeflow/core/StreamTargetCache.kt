package id.local.tubeflow.core

/**
 * Cache singkat tautan streaming per URL selama beberapa menit.
 *
 * Tautan media sementara tetap segar dalam jendela pendek; permintaan ulang untuk tautan yang
 * sama tidak perlu memanggil mesin lagi. Penyelarasan tautan kedaluwarsa memakai jalur tanpa cache.
 */
class StreamTargetCache(
    private val ttlMs: Long = MAX_AGE_MS,
    private val clock: () -> Long = System::currentTimeMillis,
    private val maxEntries: Int = 16,
) {
    private data class Entry(val target: StreamTarget, val storedAt: Long)

    private val entries = LinkedHashMap<String, Entry>(16, 0.75f, true)

    @Synchronized
    fun get(url: String): StreamTarget? {
        val key = url.trim()
        val entry = entries[key] ?: return null
        if (clock() - entry.storedAt > ttlMs) {
            entries.remove(key)
            return null
        }
        return entry.target
    }

    @Synchronized
    fun put(url: String, target: StreamTarget) {
        entries[url.trim()] = Entry(target, clock())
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
