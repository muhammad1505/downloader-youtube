package id.local.tubeflow.core

/**
 * Tautan media yang benar-benar dapat dibuka pemutar untuk pratinjau streaming, beserta header
 * HTTP yang diminta sumbernya (mis. Referer/User-Agent). Tidak ada berkas yang ditulis ke disk.
 */
data class StreamTarget(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val title: String = "Video",
    val durationMs: Long = 0L,
)

/** Status pemutaran langsung dari layar pencarian. */
data class StreamState(
    val busy: Boolean = false,
    val target: StreamTarget? = null,
    val error: String? = null,
)
