package id.local.tubeflow.core

/** Satu pilihan resolusi video dari sumber streaming; [audioUrl] null berarti video sudah bersuara. */
data class StreamVariant(
    val height: Int,
    val url: String,
    val audioUrl: String? = null,
)

/**
 * Tautan media yang benar-benar dapat dibuka pemutar untuk pratinjau streaming, beserta header
 * HTTP yang diminta sumbernya (mis. Referer/User-Agent). Tidak ada berkas yang ditulis ke disk.
 *
 * [audioUrl] diisi ketika sumber hanya menyediakan video dan audio terpisah (umum di YouTube);
 * pemutar menggabungkan keduanya tanpa mengunduh berkas.
 */
data class StreamTarget(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val title: String = "Video",
    val durationMs: Long = 0L,
    val audioUrl: String? = null,
    val audioHeaders: Map<String, String> = emptyMap(),
    /** Halaman asal agar tautan sementara bisa diperbarui saat kedaluwarsa (403/410). */
    val sourceUrl: String? = null,
    /** Semua resolusi video yang tersedia dari sumber; kosong untuk HLS, audio saja, atau yt-dlp. */
    val qualities: List<StreamVariant> = emptyList(),
    /** Tinggi video yang benar-benar dipakai target ini; 0 untuk audio/HLS/tidak diketahui. */
    val qualityHeight: Int = 0,
    /** Tinggi pilihan otomatis (maks. 720p) agar pilihan "Otomatis" bisa ditampilkan. */
    val autoHeight: Int = 0,
    /** Subtitle/CC bawaan sumber streaming, siap dipasang ke pemutar. */
    val subtitles: List<VideoSubtitle> = emptyList(),
) {
    /** Varian untuk tinggi yang diminta; tinggi 0 berarti pilihan otomatis (≤720p). */
    fun variantFor(height: Int): StreamVariant? {
        if (qualities.isEmpty()) return null
        if (height > 0) return qualities.firstOrNull { it.height == height }
        return qualities.firstOrNull { it.height == autoHeight } ?: qualities.maxByOrNull { it.height }
    }

    /** Salinan target dengan tautan video/audio dari pilihan resolusi yang diminta. */
    fun selectQuality(height: Int): StreamTarget {
        val variant = variantFor(height) ?: return this
        return copy(
            url = variant.url,
            audioUrl = variant.audioUrl,
            audioHeaders = if (variant.audioUrl != null) headers else emptyMap(),
            qualityHeight = variant.height,
        )
    }
}

/** Status pemutaran langsung dari layar pencarian. */
data class StreamState(
    val busy: Boolean = false,
    val target: StreamTarget? = null,
    val error: String? = null,
    /** True selama daftar video playlist/Mix sedang dibaca. */
    val loadingPlaylist: Boolean = false,
    /** Daftar playlist/Mix yang sudah siap diserahkan ke pemutar. */
    val playlist: StreamPlaylist? = null,
)
