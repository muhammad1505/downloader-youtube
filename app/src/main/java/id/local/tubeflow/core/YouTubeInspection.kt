package id.local.tubeflow.core

import org.json.JSONObject

/**
 * Aturan jalur cepat detail YouTube tanpa login.
 *
 * Klien default yt-dlp untuk YouTube tanpa sesi memakai `tv_samsung`, `visionos`, dan `web`;
 * dua di antaranya memerlukan pemecahan JavaScript. `visionos` tidak memerlukannya sehingga
 * inspeksi bisa selesai lebih cepat. Jalur ini hanya dicoba tanpa cookie login.
 */
object YouTubeInspection {
    const val FAST_PATH_ARGUMENT = "youtube:player_client=visionos"

    fun isYouTubeUrl(url: String): Boolean = Selection.videoId(url) != null

    fun shouldTryFastPath(url: String, hasCookies: Boolean): Boolean =
        !hasCookies && isYouTubeUrl(url)

    /**
     * Hasil `visionos` hanya dipakai bila metadata penting tetap lengkap: judul, daftar format
     * video beresolusi dan audio, serta kunci `subtitles` dan `automatic_captions`. Hasil yang
     * tidak lengkap diulang dengan klien standar agar daftar resolusi dan subtitle tidak hilang.
     */
    fun isCompleteDump(json: JSONObject): Boolean {
        if (json.optString("title").isBlank()) return false
        if (json.optJSONObject("subtitles") == null) return false
        if (json.optJSONObject("automatic_captions") == null) return false
        val formats = json.optJSONArray("formats") ?: return false
        var hasVideo = false
        var hasAudio = false
        for (index in 0 until formats.length()) {
            val format = formats.optJSONObject(index) ?: continue
            val vcodec = format.optString("vcodec", "none")
            val acodec = format.optString("acodec", "none")
            if (vcodec != "none" && vcodec.isNotBlank() && format.optInt("height", 0) > 0) hasVideo = true
            if (acodec != "none" && acodec.isNotBlank()) hasAudio = true
        }
        return hasVideo && hasAudio
    }

    /**
     * Hasil `visionos` hanya dipakai untuk pemutaran bila JSON memuat judul dan tautan HTTPS
     * langsung atau pasangan video+audio HTTPS di `requested_formats`.
     */
    fun isCompleteStreamDump(json: JSONObject): Boolean {
        if (json.optString("title").isBlank()) return false
        if (json.optString("url").startsWith("https://")) return true
        val parts = json.optJSONArray("requested_formats") ?: return false
        var hasVideo = false
        var hasAudio = false
        for (index in 0 until parts.length()) {
            val part = parts.optJSONObject(index) ?: continue
            if (!part.optString("url").startsWith("https://")) continue
            val vcodec = part.optString("vcodec", "none")
            val acodec = part.optString("acodec", "none")
            if (vcodec != "none" && vcodec.isNotBlank()) hasVideo = true
            if (vcodec == "none" && acodec != "none" && acodec.isNotBlank()) hasAudio = true
        }
        return hasVideo && hasAudio
    }
}
