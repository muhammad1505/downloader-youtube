package id.local.tubeflow.core

/**
 * Platform yang bisa dicari langsung lewat engine. Hanya extractor yang benar-benar punya jalur
 * pencarian yang dipakai: `ytsearch` (YouTube), halaman pencarian YouTube Music, `scsearch`
 * (SoundCloud), `bilisearch` (Bilibili), halaman pencarian Dailymotion, dan `nicosearch`
 * (NicoNico). Platform tanpa extractor pencarian tetap bisa diunduh lewat tautan.
 *
 * `id` sengaja sama dengan [SourcePlatforms] supaya label dan ikon memakai registry yang sama.
 */
enum class SearchPlatform(val id: String) {
    YOUTUBE("youtube"),
    YOUTUBE_MUSIC("youtube_music"),
    SOUNDCLOUD("soundcloud"),
    BILIBILI("bilibili"),
    DAILYMOTION("dailymotion"),
    NICONICO("nicovideo");

    val label: String get() = SourcePlatforms.fromId(id).label

    companion object {
        fun fromId(id: String): SearchPlatform = entries.firstOrNull { it.id == id } ?: YOUTUBE
    }
}

/** Status layar Cari; hasil hanya metadata, unduhan tetap lewat alur inspeksi tautan yang ada. */
data class PlatformSearchState(
    val platform: SearchPlatform = SearchPlatform.YOUTUBE,
    val query: String = "",
    val results: List<VideoMetadata> = emptyList(),
    val busy: Boolean = false,
    val phase: String? = null,
    val error: String? = null,
    val searched: Boolean = false,
)

object PlatformSearch {
    /** Cukup untuk satu layar hasil tanpa membuat proses engine terlalu lama. */
    const val LIMIT = 20

    private val spaces = Regex("""\s+""")
    private val youtubeId = Regex("[A-Za-z0-9_-]{11}")

    /** Kata kunci dinormalkan sebelum masuk ke mesin: spasi rapat, tanpa newline, maksimal 120 huruf. */
    fun keyword(raw: String): String = raw.replace(spaces, " ").trim().take(120)

    fun ready(raw: String): Boolean = keyword(raw).length >= 2

    /**
     * Target yt-dlp per platform. Pencarian YouTube/SoundCloud/Bilibili memakai prefix `*search`,
     * sedangkan YouTube Music memakai URL halaman pencarian yang dikenali extractornya.
     */
    fun target(platform: SearchPlatform, raw: String, limit: Int = LIMIT): String {
        val keyword = keyword(raw)
        val count = limit.coerceIn(1, 50)
        return when (platform) {
            SearchPlatform.YOUTUBE -> "ytsearch$count:$keyword"
            SearchPlatform.YOUTUBE_MUSIC -> "https://music.youtube.com/search?q=${encode(keyword)}"
            SearchPlatform.SOUNDCLOUD -> "scsearch$count:$keyword"
            SearchPlatform.BILIBILI -> "bilisearch$count:$keyword"
            // Dailymotion tidak punya kunci `xxxsearch`; extractornya membaca halaman /search/<kata>/videos.
            SearchPlatform.DAILYMOTION -> "https://www.dailymotion.com/search/${encode(keyword)}/videos"
            SearchPlatform.NICONICO -> "nicosearch$count:$keyword"
        }
    }

    private fun encode(value: String): String = java.net.URLEncoder.encode(value, "UTF-8")

    /** Hanya halaman tonton yang dapat dianggap video, bukan halaman browse/album/artis. */
    private fun isWatchPage(url: String): Boolean = runCatching {
        java.net.URI(url).path?.trimEnd('/') == "/watch"
    }.getOrDefault(false)

    /**
     * URL hasil yang aman diteruskan ke inspeksi/unduhan. Entri flat-playlist YouTube kadang hanya
     * membawa ID 11 karakter, platform lain membawa URL halaman video. URL divalidasi dengan
     * [Selection.validUrl] agar host di luar allowlist tidak pernah masuk antrean.
     */
    fun resultUrl(platform: SearchPlatform, rawUrl: String, entryId: String): String? {
        val candidate = rawUrl.trim()
        // Pencarian YouTube Music juga mengembalikan halaman album, artis, dan channel. Baris itu
        // bukan video: memutarnya akan membuka trek lain dari daftar tersebut.
        if (platform == SearchPlatform.YOUTUBE_MUSIC &&
            candidate.startsWith("https://") && !isWatchPage(candidate)
        ) return null
        if (candidate.startsWith("https://") && Selection.validUrl(candidate)) return candidate
        // Tautan yang ada tetapi ditolak allowlist tidak boleh diganti diam-diam; hanya entri tanpa
        // tautan yang boleh dibentuk ulang dari ID YouTube.
        if (candidate.isNotEmpty() || !entryId.matches(youtubeId)) return null
        return when (platform) {
            SearchPlatform.YOUTUBE -> "https://www.youtube.com/watch?v=$entryId"
            SearchPlatform.YOUTUBE_MUSIC -> "https://music.youtube.com/watch?v=$entryId"
            else -> null
        }
    }
}
