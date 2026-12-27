package id.local.tubeflow.core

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
)

/** Status pemutaran langsung dari layar pencarian. */
data class StreamState(
    val busy: Boolean = false,
    val target: StreamTarget? = null,
    val error: String? = null,
)
