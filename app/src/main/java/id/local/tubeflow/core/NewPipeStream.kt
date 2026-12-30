package id.local.tubeflow.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.InnertubeClientRequestInfo
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.SubtitlesStream
import org.schabi.newpipe.extractor.stream.VideoStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale

/**
 * Jalur putar cepat memakai NewPipeExtractor (Java) tanpa menyalakan mesin yt-dlp.
 *
 * Hanya YouTube dan YouTube Music yang dicoba di sini. Platform lain tetap memakai jalur yt-dlp
 * yang sudah teruji (termasuk SoundCloud yang di NewPipeExtractor berupa stream HLS, bukan HTTP
 * progresif). Kasus yang gagal (video berusia 18+, butuh login, atau ekstraktor berubah)
 * mengembalikan null agar [Engine.streamTarget] memakai jalur yt-dlp dengan cookie yang sudah ada.
 * Unduhan tidak pernah memakai kelas ini.
 */
object NewPipeStream {
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:153.0) Gecko/20100101 Firefox/153.0"
    private const val IOS_PRODUCER_UA =
        "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
    private const val IOS_PRODUCER_PLAYER_URL =
        "https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false&t="

    private val hosts = setOf(
        "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "youtu.be",
    )

    @Volatile
    private var initialized = false

    private data class RelatedEntry(val items: List<VideoMetadata>, val storedAt: Long)
    private const val RELATED_TTL_MS = 5 * 60 * 1000L
    private val relatedLock = Any()
    private val relatedCache = LinkedHashMap<String, RelatedEntry>(8, 0.75f, true)

    fun supports(url: String): Boolean {
        val host = runCatching { URI(url.trim()).host?.lowercase(Locale.ROOT) }.getOrNull() ?: return false
        return host in hosts
    }

    private fun ensureInitialized() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            // Android melaporkan bahasa Indonesia sebagai "in", yang tidak dikenal YouTube.
            NewPipe.init(HttpDownloader, Localization("id", "ID"))
            initialized = true
        }
    }

    suspend fun resolve(url: String): StreamTarget? {
        val trimmed = url.trim()
        if (!supports(trimmed)) return null
        return withContext(Dispatchers.IO) {
            try {
                ensureInitialized()
                val info = try {
                    StreamInfo.getInfo(trimmed)
                } catch (failure: ContentNotAvailableException) {
                    // Klien visionOS di NewPipeExtractor v0.27.2 menolak video "Made for Kids"
                    // dengan UNPLAYABLE. Klien IOS_PRODUCER masih menyajikan video itu.
                    if (failure.javaClass == ContentNotAvailableException::class.java &&
                        failure.message.orEmpty().contains("UNPLAYABLE", ignoreCase = true)
                    ) {
                        AppLog.info(LogCategory.ENGINE, "NewPipe visionOS menolak video; mencoba klien IOS_PRODUCER.")
                        return@withContext resolveIosProducer(trimmed)
                    }
                    throw failure
                }
                val related = info.relatedItems.filterIsInstance<StreamInfoItem>()
                    .mapNotNull { it.relatedMetadata() }
                if (related.isNotEmpty()) cacheRelated(trimmed, related)
                val live = info.streamType == StreamType.LIVE_STREAM ||
                    info.streamType == StreamType.AUDIO_LIVE_STREAM
                val videos = info.videoStreams.mapNotNull { it.option(false) }
                val videoOnly = info.videoOnlyStreams.mapNotNull { it.option(true) }
                val audios = info.audioStreams.mapNotNull { it.audioOption() }
                val plan = StreamRules.choose(
                    videos = videos,
                    videoOnly = videoOnly,
                    audios = audios,
                    hlsUrl = info.hlsUrl.orEmpty(),
                    live = live,
                ) ?: run {
                    AppLog.info(LogCategory.ENGINE, "NewPipe tidak menemukan tautan yang bisa diputar; memakai mesin standar.")
                    return@withContext null
                }
                val qualities = StreamRules.qualities(videos, videoOnly, audios, live)
                val subtitles = info.subtitles.mapNotNull { it.videoSubtitle() }
                val directHeight = (plan as? StreamPlan.Direct)?.video?.height ?: 0
                val title = info.name.orEmpty()
                val durationMs = info.duration.coerceAtLeast(0L) * 1000L
                val headers = mapOf("User-Agent" to USER_AGENT)
                when (plan) {
                    is StreamPlan.Hls -> StreamTarget(
                        url = plan.url,
                        headers = headers,
                        title = title,
                        durationMs = durationMs,
                        sourceUrl = trimmed,
                        subtitles = subtitles,
                    )
                    is StreamPlan.Direct -> StreamTarget(
                        url = plan.video.url,
                        headers = headers,
                        title = title,
                        durationMs = durationMs,
                        audioUrl = plan.audio?.url,
                        audioHeaders = if (plan.audio != null) headers else emptyMap(),
                        sourceUrl = trimmed,
                        qualities = qualities,
                        qualityHeight = directHeight,
                        autoHeight = directHeight,
                        subtitles = subtitles,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                AppLog.info(
                    LogCategory.ENGINE,
                    "Jalur cepat NewPipe gagal (${failure.javaClass.simpleName}: ${failure.message.orEmpty().take(120)}); memakai mesin standar.",
                )
                null
            } catch (failure: LinkageError) {
                AppLog.warn(LogCategory.ENGINE, "Pustaka NewPipe gagal dimuat; memakai mesin standar.")
                null
            }
        }
    }

    /**
     * Pencarian YouTube/YouTube Music tanpa proses Python. Null (gagal atau kosong) membuat
     * pemanggil memakai pencarian yt-dlp seperti sebelumnya.
     */
    suspend fun search(query: String, platform: SearchPlatform, limit: Int): List<VideoMetadata>? {
        val filter = when (platform) {
            SearchPlatform.YOUTUBE -> "videos"
            SearchPlatform.YOUTUBE_MUSIC -> "music_songs"
            else -> return null
        }
        return withContext(Dispatchers.IO) {
            try {
                ensureInitialized()
                val extractor = ServiceList.YouTube.getSearchExtractor(query, listOf(filter), "")
                extractor.fetchPage()
                extractor.initialPage.items
                    .filterIsInstance<StreamInfoItem>()
                    .mapNotNull { item -> item.metadata(platform) }
                    .take(limit)
                    .ifEmpty { null }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                AppLog.info(
                    LogCategory.ENGINE,
                    "Pencarian NewPipe gagal (${failure.javaClass.simpleName}: ${failure.message.orEmpty().take(120)}); memakai mesin standar.",
                )
                null
            } catch (failure: LinkageError) {
                AppLog.warn(LogCategory.ENGINE, "Pustaka NewPipe gagal dimuat; memakai mesin standar.")
                null
            }
        }
    }

    /**
     * Playlist dan Mix untuk layar Cari. [search] sengaja tidak diubah karena juga dipakai
     * pencocokan Spotify dan rekomendasi yang hanya boleh menerima video. Filter "all" membawa Mix,
     * filter "playlists" melengkapi playlist. Gagal = daftar kosong; hasil video tetap tampil.
     */
    suspend fun searchCollections(query: String, platform: SearchPlatform): List<SearchCollection> {
        val filters = when (platform) {
            SearchPlatform.YOUTUBE -> listOf("all", "playlists")
            SearchPlatform.YOUTUBE_MUSIC -> listOf("music_playlists")
            else -> return emptyList()
        }
        return coroutineScope {
            val found = filters.map { filter -> async(Dispatchers.IO) { collectionPage(query, filter) } }
            PlatformSearch.collections(found.awaitAll().flatten())
        }
    }

    private fun collectionPage(query: String, filter: String): List<SearchCollection> = try {
        ensureInitialized()
        val extractor = ServiceList.YouTube.getSearchExtractor(query, listOf(filter), "")
        extractor.fetchPage()
        extractor.initialPage.items
            .filterIsInstance<PlaylistInfoItem>()
            .mapNotNull { item -> item.collection() }
    } catch (failure: Exception) {
        AppLog.info(
            LogCategory.ENGINE,
            "Pencarian playlist gagal (${failure.javaClass.simpleName}: ${failure.message.orEmpty().take(120)}).",
        )
        emptyList()
    } catch (failure: LinkageError) {
        AppLog.warn(LogCategory.ENGINE, "Pustaka NewPipe gagal dimuat; playlist tidak ditampilkan.")
        emptyList()
    }

    private fun PlaylistInfoItem.collection(): SearchCollection? {
        val link = url.orEmpty()
        if (!Selection.validPlaylistUrl(link)) return null
        val image = thumbnails.filter { it.height >= 180 }.minByOrNull { it.height }
            ?: thumbnails.maxByOrNull { it.height }
        return SearchCollection(
            title = name.orEmpty().ifBlank { "Playlist" },
            url = link,
            uploader = uploaderName.orEmpty(),
            thumbnail = image?.url.orEmpty(),
            itemCount = streamCount,
            // RDCLAK = playlist kurasi YouTube Music dengan isi tetap, bukan radio Mix.
            mix = Selection.isMix(link) && Selection.listParam(link)?.startsWith("RDCLAK") != true,
        )
    }

    /**
     * Ambil stream lewat klien IOS_PRODUCER ketika klien visionOS menolak video (status
     * UNPLAYABLE, umumnya video "Made for Kids"). Klien ini tidak butuh PoToken maupun JS player
     * dan hanya memberi H.264 hingga 1080p serta audio AAC dengan tautan HTTPS langsung.
     */
    private fun resolveIosProducer(url: String): StreamTarget? {
        val videoId = Selection.videoId(url) ?: return null
        return try {
            val localization = Localization("id", "ID")
            val country = ContentCountry("ID")
            val client = InnertubeClientRequestInfo.ofVisionOsClient()
            client.clientInfo.clientName = "IOS_PRODUCER"
            client.clientInfo.clientVersion = "0.147.945"
            client.clientInfo.clientId = "92"
            client.clientInfo.clientScreen = "WATCH"
            client.deviceInfo.deviceMake = "Apple"
            client.deviceInfo.deviceModel = "iPhone16,2"
            client.deviceInfo.osName = "iPhone"
            client.deviceInfo.osVersion = "18.3.2.22D82"
            client.deviceInfo.androidSdkVersion = -1
            val headers = mapOf(
                "User-Agent" to listOf(IOS_PRODUCER_UA),
                "X-Goog-Api-Format-Version" to listOf("2"),
            )
            val visitorData = YoutubeParsingHelper.getVisitorDataFromInnertube(
                client, localization, country, headers, YoutubeParsingHelper.YOUTUBEI_V1_URL, null, false,
            )
            val cpn = YoutubeParsingHelper.generateContentPlaybackNonce()
            val body = iosProducerBody(visitorData, videoId, cpn)
            val playerUrl = IOS_PRODUCER_PLAYER_URL +
                YoutubeParsingHelper.generateTParameter() + "&id=" + videoId
            val response = NewPipe.getDownloader().postWithContentTypeJson(playerUrl, headers, body, localization)
            val json = JSONObject(YoutubeParsingHelper.getValidJsonResponseBody(response))
            val target = iosProducerTarget(json, url)
            if (target == null) {
                AppLog.info(LogCategory.ENGINE, "Klien IOS_PRODUCER tidak menemukan tautan; memakai mesin standar.")
            } else {
                AppLog.info(LogCategory.ENGINE, "Jalur cepat NewPipe memakai klien IOS_PRODUCER.")
            }
            target
        } catch (failure: Exception) {
            AppLog.info(
                LogCategory.ENGINE,
                "Klien IOS_PRODUCER gagal (${failure.javaClass.simpleName}: ${failure.message.orEmpty().take(120)}); memakai mesin standar.",
            )
            null
        } catch (failure: LinkageError) {
            AppLog.warn(LogCategory.ENGINE, "Pustaka NewPipe gagal dimuat; memakai mesin standar.")
            null
        }
    }

    private fun iosProducerBody(visitorData: String, videoId: String, cpn: String): ByteArray {
        val client = JSONObject()
            .put("clientName", "IOS_PRODUCER")
            .put("clientVersion", "0.147.945")
            .put("clientScreen", "WATCH")
            .put("platform", "MOBILE")
            .put("visitorData", visitorData)
            .put("deviceMake", "Apple")
            .put("deviceModel", "iPhone16,2")
            .put("osName", "iPhone")
            .put("osVersion", "18.3.2.22D82")
            .put("hl", "id-ID")
            .put("gl", "ID")
            .put("utcOffsetMinutes", 0)
        val context = JSONObject()
            .put("client", client)
            .put("request", JSONObject().put("internalExperimentFlags", JSONArray()).put("useSsl", true))
            .put("user", JSONObject().put("lockedSafetyMode", false))
        return JSONObject()
            .put("context", context)
            .put("videoId", videoId)
            .put("cpn", cpn)
            .put("contentCheckOk", true)
            .put("racyCheckOk", true)
            .toString()
            .toByteArray(Charsets.UTF_8)
    }

    /** Memetakan respons player IOS_PRODUCER ke [StreamTarget] dengan aturan [StreamRules]. */
    internal fun iosProducerTarget(json: JSONObject, sourceUrl: String): StreamTarget? {
        val playability = json.optJSONObject("playabilityStatus") ?: return null
        if (!playability.optString("status").equals("OK", ignoreCase = true)) return null
        val details = json.optJSONObject("videoDetails")
        val streaming = json.optJSONObject("streamingData") ?: return null
        val videos = mutableListOf<StreamOption>()
        val videoOnly = mutableListOf<StreamOption>()
        val audios = mutableListOf<StreamOption>()
        streaming.optJSONArray("formats")?.let { formats ->
            for (index in 0 until formats.length()) {
                val item = formats.optJSONObject(index) ?: continue
                val option = item.streamOption(videoOnly = false) ?: continue
                if (option.height > 0) videos += option else audios += option
            }
        }
        streaming.optJSONArray("adaptiveFormats")?.let { formats ->
            for (index in 0 until formats.length()) {
                val item = formats.optJSONObject(index) ?: continue
                val option = item.streamOption(videoOnly = true) ?: continue
                if (item.optString("mimeType").startsWith("video/")) videoOnly += option else audios += option
            }
        }
        val hlsUrl = streaming.optString("hlsManifestUrl")
        val live = details?.optBoolean("isLiveContent", false) == true
        val plan = StreamRules.choose(videos, videoOnly, audios, hlsUrl, live) ?: return null
        val qualities = StreamRules.qualities(videos, videoOnly, audios, live)
        val subtitles = StreamSubtitles.fromPlayerJson(json)
        val directHeight = (plan as? StreamPlan.Direct)?.video?.height ?: 0
        val title = details?.optString("title").orEmpty()
        val durationSeconds = details?.optString("lengthSeconds").orEmpty().toLongOrNull()
            ?: details?.optLong("lengthSeconds", 0L) ?: 0L
        val durationMs = durationSeconds.coerceAtLeast(0L) * 1000L
        val headers = mapOf("User-Agent" to USER_AGENT)
        return when (plan) {
            is StreamPlan.Hls -> StreamTarget(
                url = plan.url,
                headers = headers,
                title = title,
                durationMs = durationMs,
                sourceUrl = sourceUrl,
                subtitles = subtitles,
            )
            is StreamPlan.Direct -> StreamTarget(
                url = plan.video.url,
                headers = headers,
                title = title,
                durationMs = durationMs,
                audioUrl = plan.audio?.url,
                audioHeaders = if (plan.audio != null) headers else emptyMap(),
                sourceUrl = sourceUrl,
                qualities = qualities,
                qualityHeight = directHeight,
                autoHeight = directHeight,
                subtitles = subtitles,
            )
        }
    }

    private fun JSONObject.streamOption(videoOnly: Boolean): StreamOption? {
        val mime = optString("mimeType")
        val url = optString("url")
        if (!url.startsWith("https://")) return null
        val container = mime.substringBefore(';').substringAfter('/', "").trim()
        val codec = codecOf(mime)
        val bitrate = optInt("bitrate", 0).let { if (it > 0) it else optInt("averageBitrate", 0) } / 1000
        return if (mime.startsWith("video/")) {
            val height = optInt("height", 0).let {
                if (it > 0) it else StreamRules.parseHeight(optString("qualityLabel"))
            }
            StreamOption(
                url = url,
                container = container,
                codec = codec,
                height = height,
                bitrateKbps = bitrate,
                videoOnly = videoOnly,
            )
        } else if (mime.startsWith("audio/")) {
            StreamOption(
                url = url,
                container = container,
                codec = codec,
                bitrateKbps = bitrate,
                originalAudio = true,
            )
        } else {
            null
        }
    }

    private fun codecOf(mimeType: String): String {
        val marker = "codecs=\""
        val start = mimeType.indexOf(marker)
        if (start < 0) return ""
        val valueStart = start + marker.length
        val end = mimeType.indexOf('"', valueStart)
        return if (end > valueStart) mimeType.substring(valueStart, end) else ""
    }

    /**
     * Rekomendasi video untuk [url] (YouTube/YouTube Music). Daftar dari [resolve] dipakai ulang
     * selama 5 menit agar ekstraktor tidak dipanggil dua kali. Null bila tidak ada daftar video.
     */
    suspend fun related(url: String): List<VideoMetadata>? {
        val trimmed = url.trim()
        if (!supports(trimmed)) return null
        cachedRelated(trimmed)?.let { return it.takeIf { items -> items.isNotEmpty() } }
        return withContext(Dispatchers.IO) {
            try {
                ensureInitialized()
                val info = StreamInfo.getInfo(trimmed)
                val items = info.relatedItems.filterIsInstance<StreamInfoItem>()
                    .mapNotNull { it.relatedMetadata() }
                if (items.isEmpty()) {
                    null
                } else {
                    cacheRelated(trimmed, items)
                    items
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                AppLog.info(
                    LogCategory.ENGINE,
                    "Rekomendasi NewPipe gagal (${failure.javaClass.simpleName}: ${failure.message.orEmpty().take(120)}).",
                )
                null
            } catch (failure: LinkageError) {
                null
            }
        }
    }

    private fun cacheRelated(url: String, items: List<VideoMetadata>) {
        synchronized(relatedLock) {
            relatedCache[url] = RelatedEntry(items, System.currentTimeMillis())
            while (relatedCache.size > 8) {
                val eldest = relatedCache.entries.iterator().next()
                relatedCache.remove(eldest.key)
            }
        }
    }

    private fun cachedRelated(url: String): List<VideoMetadata>? {
        synchronized(relatedLock) {
            val entry = relatedCache[url] ?: return null
            if (System.currentTimeMillis() - entry.storedAt > RELATED_TTL_MS) {
                relatedCache.remove(url)
                return null
            }
            return entry.items
        }
    }

    private fun StreamInfoItem.relatedMetadata(): VideoMetadata? {
        val platform = if (url.orEmpty().contains("music.youtube.com")) {
            SearchPlatform.YOUTUBE_MUSIC
        } else {
            SearchPlatform.YOUTUBE
        }
        return metadata(platform)
    }

    private fun StreamInfoItem.metadata(platform: SearchPlatform): VideoMetadata? {
        val link = PlatformSearch.resultUrl(platform, url.orEmpty(), "") ?: return null
        val channel = uploaderName.orEmpty()
        // Gambar terkecil yang masih tajam untuk daftar, supaya hemat data dan memori.
        val image = thumbnails.filter { it.height >= 180 }.minByOrNull { it.height }
            ?: thumbnails.maxByOrNull { it.height }
        return VideoMetadata(
            title = name.orEmpty().ifBlank { "Video" },
            uploader = channel,
            durationSeconds = duration.coerceAtLeast(0L),
            thumbnail = image?.url.orEmpty(),
            url = link,
            creator = channel,
            platformId = SourcePlatforms.fromUrl(link).id,
            sourceId = Selection.videoId(link).orEmpty(),
            extractor = "Youtube",
        )
    }

    /** Hanya stream HTTP progresif yang punya URL; manifest HLS/DASH ditangani terpisah. */
    private fun VideoStream.option(videoOnly: Boolean): StreamOption? {
        if (deliveryMethod != DeliveryMethod.PROGRESSIVE_HTTP || !isUrl) return null
        return StreamOption(
            url = content,
            container = format?.suffix.orEmpty(),
            codec = codec.orEmpty(),
            height = StreamRules.parseHeight(resolution),
            videoOnly = videoOnly,
        )
    }

    private fun AudioStream.audioOption(): StreamOption? {
        if (deliveryMethod != DeliveryMethod.PROGRESSIVE_HTTP || !isUrl) return null
        return StreamOption(
            url = content,
            container = format?.suffix.orEmpty(),
            codec = codec.orEmpty(),
            bitrateKbps = averageBitrate.coerceAtLeast(0),
            originalAudio = audioTrackType == null || audioTrackType == AudioTrackType.ORIGINAL,
        )
    }

    /** Mengubah track subtitle NewPipe menjadi pilihan WebVTT untuk pemutar. */
    private fun SubtitlesStream.videoSubtitle(): VideoSubtitle? {
        if (!isUrl) return null
        return StreamSubtitles.fromTrack(
            url = content,
            language = languageTag,
            name = name,
            autoGenerated = isAutoGenerated,
        )
    }

    private object HttpDownloader : Downloader() {
        override fun execute(request: Request): Response {
            val connection = URL(request.url()).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = request.httpMethod()
                connection.instanceFollowRedirects = true
                connection.connectTimeout = 8_000
                connection.readTimeout = 12_000
                connection.setRequestProperty("User-Agent", USER_AGENT)
                request.headers().forEach { (name, values) ->
                    if (name.isNotBlank()) {
                        connection.setRequestProperty(name, values.joinToString(", "))
                    }
                }
                if (request.httpMethod().equals("POST", ignoreCase = true)) {
                    val data = request.dataToSend() ?: ByteArray(0)
                    connection.doOutput = true
                    connection.setFixedLengthStreamingMode(data.size)
                    connection.outputStream.use { it.write(data) }
                }
                val code = connection.responseCode
                val message = connection.responseMessage.orEmpty()
                val latestUrl = connection.url?.toString() ?: request.url()
                val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val headers = buildMap<String, List<String>> {
                    connection.headerFields.forEach { (name, values) ->
                        if (name != null) put(name, values?.toList().orEmpty())
                    }
                }
                if (code == 429) throw ReCaptchaException("ReCaptcha challenge requested", request.url())
                return Response(code, message, headers, body, latestUrl)
            } finally {
                connection.disconnect()
            }
        }
    }
}
