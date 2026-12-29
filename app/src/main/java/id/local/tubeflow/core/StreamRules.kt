package id.local.tubeflow.core

/**
 * Satu kandidat stream hasil ekstraksi yang sudah dinormalkan. `height` 0 berarti sumber tidak
 * melaporkan resolusi (mis. format audio saja).
 */
data class StreamOption(
    val url: String,
    val container: String = "",
    val codec: String = "",
    val height: Int = 0,
    val bitrateKbps: Int = 0,
    val videoOnly: Boolean = false,
    val originalAudio: Boolean = true,
)

/** Rencana pemutaran: sepasang video+audio langsung, satu tautan langsung, atau manifest HLS. */
sealed interface StreamPlan {
    data class Direct(val video: StreamOption, val audio: StreamOption? = null) : StreamPlan
    data class Hls(val url: String) : StreamPlan
}

/**
 * Aturan streaming lanjutan untuk "Putar sekarang".
 *
 * Urutan aturan:
 * 1. Siaran langsung diputar lewat HLS bila tersedia; tanpa HLS, pemanggil memakai yt-dlp.
 * 2. Batas mutu 720p. Untuk mutu yang sama, video H.264/MP4 didahulukan lalu codec lain;
 *    audio AAC/M4A didahulukan di atas MP3 dan Opus, dengan track audio asli di atas dub.
 * 3. Pasangan video-only + audio terpisah (DASH) dipakai bila resolusinya sama atau lebih tinggi
 *    dari stream progresif (video+audio satu berkas); stream progresif dipakai bila lebih tinggi
 *    atau pasangan tidak lengkap.
 * 4. Sumber audio saja (SoundCloud/Bandcamp) memakai satu tautan audio terbaik.
 * 5. Hanya tautan HTTPS yang dipakai; bila tidak ada tautan langsung yang layak, HLS menjadi
 *    cadangan terakhir. Null berarti pemanggil harus memakai jalur yt-dlp.
 */
object StreamRules {
    /** Batas pilihan otomatis agar hemat data dan aman untuk dekoder perangkat lama. */
    const val MAX_HEIGHT = 720
    /** Batas atas pilihan manual resolusi yang ditawarkan ke pengguna. */
    const val MAX_SELECTABLE_HEIGHT = 2160

    private val heightPattern = Regex("""(\d{2,4})p""", RegexOption.IGNORE_CASE)

    fun parseHeight(resolution: String): Int =
        heightPattern.find(resolution)?.groupValues?.get(1)?.toIntOrNull() ?: 0

    private fun isHttps(option: StreamOption): Boolean = option.url.startsWith("https://")

    private fun isH264(option: StreamOption): Boolean {
        val codec = option.codec.lowercase()
        return codec.startsWith("avc") || codec.startsWith("h264") || codec.contains("avc1")
    }

    private fun isAac(option: StreamOption): Boolean {
        val codec = option.codec.lowercase()
        val container = option.container.lowercase()
        return codec.startsWith("mp4a") || codec.startsWith("aac") || container == "m4a"
    }

    private fun isMp3(option: StreamOption): Boolean {
        val codec = option.codec.lowercase()
        return codec.startsWith("mp3") || option.container.lowercase() == "mp3"
    }

    private fun videoScore(option: StreamOption): Int = when {
        isH264(option) -> 3
        option.container.equals("mp4", ignoreCase = true) -> 2
        else -> 1
    }

    private fun audioScore(option: StreamOption): Int = when {
        isAac(option) -> 3
        isMp3(option) -> 2
        else -> 1
    }

    fun choose(
        videos: List<StreamOption>,
        videoOnly: List<StreamOption>,
        audios: List<StreamOption>,
        hlsUrl: String,
        live: Boolean,
    ): StreamPlan? {
        val hls = hlsUrl.trim().takeIf { it.startsWith("https://") }
        if (live) return hls?.let { StreamPlan.Hls(it) }

        val audio = bestAudio(audios.filter(::isHttps))
        val video = bestVideo(videoOnly.filter { isHttps(it) && it.height in 1..MAX_HEIGHT })
        val muxed = bestVideo(videos.filter { isHttps(it) && it.height in 1..MAX_HEIGHT })
        if (video != null && audio != null && (muxed == null || video.height >= muxed.height)) {
            return StreamPlan.Direct(video, audio)
        }
        if (muxed != null) return StreamPlan.Direct(muxed, null)
        if (video != null && audio != null) return StreamPlan.Direct(video, audio)
        if (audio != null && videos.isEmpty() && videoOnly.isEmpty()) {
            return StreamPlan.Direct(audio, null)
        }
        return hls?.let { StreamPlan.Hls(it) }
    }

    /**
     * Semua pilihan resolusi video yang bisa dipilih manual, urut dari tertinggi. Satu tinggi
     * memakai pasangan DASH (video + audio terbaik) bila lengkap, atau stream progresif bila
     * tidak. Siaran langsung dan sumber audio saja tidak punya pilihan resolusi.
     */
    fun qualities(
        videos: List<StreamOption>,
        videoOnly: List<StreamOption>,
        audios: List<StreamOption>,
        live: Boolean,
    ): List<StreamVariant> {
        if (live) return emptyList()
        val audio = bestAudio(audios.filter(::isHttps))
        val heights = (videos + videoOnly)
            .filter { isHttps(it) && it.height in 1..MAX_SELECTABLE_HEIGHT }
            .map { it.height }
            .distinct()
            .sortedDescending()
        return heights.mapNotNull { height ->
            val dash = bestVideo(videoOnly.filter { isHttps(it) && it.height == height })
            val muxed = bestVideo(videos.filter { isHttps(it) && it.height == height })
            when {
                dash != null && audio != null -> StreamVariant(height, dash.url, audio.url)
                muxed != null -> StreamVariant(height, muxed.url, null)
                else -> null
            }
        }
    }

    private fun bestVideo(options: List<StreamOption>): StreamOption? =
        options.sortedWith(
            compareByDescending<StreamOption> { it.height }
                .thenByDescending { videoScore(it) }
                .thenByDescending { it.bitrateKbps }
        ).firstOrNull()

    private fun bestAudio(options: List<StreamOption>): StreamOption? {
        if (options.isEmpty()) return null
        val original = options.filter { it.originalAudio }.ifEmpty { options }
        return original.sortedWith(
            compareByDescending<StreamOption> { audioScore(it) }
                .thenByDescending { it.bitrateKbps }
        ).firstOrNull()
    }
}
