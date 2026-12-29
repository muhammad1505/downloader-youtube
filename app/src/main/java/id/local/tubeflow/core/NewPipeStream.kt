package id.local.tubeflow.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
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

    private val hosts = setOf(
        "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "youtu.be",
    )

    @Volatile
    private var initialized = false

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
                val info = StreamInfo.getInfo(trimmed)
                val live = info.streamType == StreamType.LIVE_STREAM ||
                    info.streamType == StreamType.AUDIO_LIVE_STREAM
                val plan = StreamRules.choose(
                    videos = info.videoStreams.mapNotNull { it.option(false) },
                    videoOnly = info.videoOnlyStreams.mapNotNull { it.option(true) },
                    audios = info.audioStreams.mapNotNull { it.audioOption() },
                    hlsUrl = info.hlsUrl.orEmpty(),
                    live = live,
                ) ?: run {
                    AppLog.info(LogCategory.ENGINE, "NewPipe tidak menemukan tautan yang bisa diputar; memakai mesin standar.")
                    return@withContext null
                }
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
                    )
                    is StreamPlan.Direct -> StreamTarget(
                        url = plan.video.url,
                        headers = headers,
                        title = title,
                        durationMs = durationMs,
                        audioUrl = plan.audio?.url,
                        audioHeaders = if (plan.audio != null) headers else emptyMap(),
                        sourceUrl = trimmed,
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
