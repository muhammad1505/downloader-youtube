package id.local.tubeflow.core

/**
 * Antrean playlist/Mix yang diputar langsung, murni tanpa Android agar dapat diuji di host.
 *
 * Tautan media streaming hanya berlaku sementara, jadi tiap item baru disiapkan saat gilirannya;
 * pemutar selalu memegang satu item sedangkan daftar lengkapnya disimpan di sini.
 */
data class StreamPlaylist(
    val title: String,
    val items: List<PlaylistEntry>,
    val index: Int = 0,
) {
    init {
        require(index in items.indices) { "Posisi playlist di luar daftar." }
    }

    val current: PlaylistEntry get() = items[index]
    val hasPrevious: Boolean get() = index > 0

    /** Posisi berikutnya; [wrap] (ulangi semua) kembali ke awal. Null bila daftar sudah habis. */
    fun nextIndex(wrap: Boolean): Int? = when {
        index < items.lastIndex -> index + 1
        wrap -> 0
        else -> null
    }

    fun at(position: Int): StreamPlaylist = copy(index = position.coerceIn(items.indices))

    /**
     * Pengganti item yang gagal disiapkan, searah langkah terakhir ([step] -1 = mundur). Null bila
     * sudah [MAX_FAILURES] kegagalan beruntun (umumnya jaringan putus) atau tidak ada item lagi.
     */
    fun skipIndex(step: Int, failures: Int, wrap: Boolean): Int? = when {
        failures >= MAX_FAILURES -> null
        step < 0 -> (index - 1).takeIf { it >= 0 }
        else -> nextIndex(wrap)?.takeIf { it != index }
    }

    companion object {
        const val MAX_FAILURES = 3
    }
}
