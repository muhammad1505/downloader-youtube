package id.local.tubeflow.core

/**
 * Memilih kandidat video berikutnya dari daftar rekomendasi agar pemutaran video tunggal bisa
 * berlanjut otomatis tanpa mengulang video yang sudah diputar.
 */
object StreamRecommendation {
    const val MAX_CANDIDATES = 8

    private fun key(url: String): String = Selection.videoId(url) ?: url.trim()

    /**
     * Mengambil kandidat yang aman diputar: tautan valid, bukan video yang sudah diputar
     * (dicocokkan lewat ID video walau host berbeda), dan tanpa duplikat. Urutan rekomendasi
     * dipertahankan sampai [limit] kandidat.
     */
    fun pick(
        candidates: List<VideoMetadata>,
        played: Set<String>,
        limit: Int = MAX_CANDIDATES,
    ): List<VideoMetadata> {
        if (limit <= 0) return emptyList()
        val seen = played.mapTo(mutableSetOf()) { key(it) }
        val picked = mutableListOf<VideoMetadata>()
        for (candidate in candidates) {
            if (picked.size >= limit) break
            val url = candidate.url.trim()
            if (!Selection.validUrl(url)) continue
            val id = key(url)
            if (id.isBlank() || !seen.add(id)) continue
            picked += candidate
        }
        return picked
    }
}
