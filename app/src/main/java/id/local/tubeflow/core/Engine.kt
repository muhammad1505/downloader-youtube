package id.local.tubeflow.core

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.ffmpeg.FFmpeg
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object Engine {
 private val lock = Mutex()
 private data class Execution(val thread: Thread, val controlFile: File, val token: String)
 private val activeThreads=java.util.concurrent.ConcurrentHashMap<String,Execution>()
 private lateinit var processDirectory: File
 private lateinit var extractorCache: File
 private lateinit var bytecodeDirectory: File
 private val bytecodeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
 @Volatile private var bytecodeAttemptedFor: String? = null
 private val searchCache = SearchCache()
 private val streamCache = StreamTargetCache()
 private const val BYTECODE_PREPARE_ID = "engine-bytecode-prepare"
 fun isRunning(id: String) = activeThreads[id]?.thread?.isAlive == true
 suspend fun initialize(context: Context) = lock.withLock {
  withContext(Dispatchers.IO) {
   try {
    Lyrics.initialize(File(context.cacheDir, "lyrics-responses"), File(context.noBackupFilesDir, "lyrics-cooldown.json"))
    installBundledEngine(context)
    YoutubeDL.getInstance().init(context)
    FFmpeg.getInstance().init(context)
    scheduleBytecodePreparation(context)
   } catch (cancelled: CancellationException) {
    throw cancelled
   } catch (failure: LinkageError) {
    AppLog.error(LogCategory.ENGINE, "Mesin download gagal disiapkan.", failure)
    throw IllegalStateException("Mesin download gagal disiapkan. Pasang pembaruan aplikasi lalu coba lagi.", failure)
   } catch (failure: Exception) {
    AppLog.error(LogCategory.ENGINE, "Mesin download gagal disiapkan.", failure)
    throw failure
   }
  }
 }
 @Volatile private var assetInstalled = false
 fun isBusy(): Boolean = activeThreads.values.any { it.thread.isAlive }
 suspend fun activateStoredEngine(context: Context) {
  if (!::processDirectory.isInitialized) {
   processDirectory = File(context.noBackupFilesDir, "engine-processes").apply { mkdirs() }
  }
  if (!::extractorCache.isInitialized) {
   extractorCache = File(context.cacheDir, "extractor-cache").apply { mkdirs() }
  }
  if (!::bytecodeDirectory.isInitialized) {
   bytecodeDirectory = File(context.cacheDir, "engine-bytecode").apply { mkdirs() }
  }
  installBootstrap(context)
  installThreadsPlugin(context)
  lock.withLock {
   check(activeThreads.values.none { it.thread.isAlive }) { "Mesin media sedang dipakai." }
   withContext(Dispatchers.IO) {
    EngineUpdater.invalidateInstalledCache()
    val target = engineTarget(context)
    val previous = File(target.parentFile, "yt-dlp.previous")
    previous.delete()
    if (target.isFile) runCatching { EngineUpdater.atomicReplace(target, previous) }
    try {
     installEngineFile(context, force = true)
     verifyEngineCompatibility()
     previous.delete()
    } catch (error: Throwable) {
     runCatching {
      if (previous.isFile) EngineUpdater.atomicReplace(previous, target) else target.delete()
     }
     previous.delete()
     if (error is CancellationException) throw error
     throw IllegalStateException(
      "Mesin media baru gagal uji kompatibilitas; mesin sebelumnya dipakai kembali.",
      error,
     )
    }
   }
  }
  scheduleBytecodePreparation(context)
 }

 /** Siapkan bytecode engine sekali setelah install/update tanpa menahan pencarian; proses lain memakai zip dulu. */
 private fun scheduleBytecodePreparation(context: Context) {
  if (!::bytecodeDirectory.isInitialized) return
  val digest = runCatching { EngineUpdater.installed(context).sha256 }.getOrNull() ?: return
  if (File(File(bytecodeDirectory, digest), ".ready").isFile) return
  if (bytecodeAttemptedFor == digest) return
  bytecodeAttemptedFor = digest
  bytecodeScope.launch {
   try {
    prepareBytecode(context)
    AppLog.info(LogCategory.ENGINE, "Bytecode mesin disiapkan untuk start berikutnya.")
   } catch (cancelled: CancellationException) {
    throw cancelled
   } catch (failure: Exception) {
    AppLog.warn(LogCategory.ENGINE, "Penyiapan bytecode mesin gagal; engine tetap memakai zip.")
   }
  }
 }
 private suspend fun prepareBytecode(context: Context) {
  val request = YoutubeDLRequest("https://www.youtube.com/watch?v=BaW_jenozKc")
   .addOption("--ignore-config").addOption("--no-colors")
   .addOption("--tubeflow-prepare-bytecode")
  execute(request, BYTECODE_PREPARE_ID, tracked = false)
 }
 /**
  * Uji ringan setelah aktivasi: semua flag --tubeflow-* dipasang lalu --version dijalankan.
  * Fungsi internal yt-dlp yang dipatch bootstrap yang hilang atau berubah membuat perintah gagal,
  * sehingga engine baru ditolak sebelum dipakai pengguna.
  */
 private suspend fun verifyEngineCompatibility() {
  val request = YoutubeDLRequest("https://www.youtube.com/watch?v=BaW_jenozKc")
   .addOption("--ignore-config").addOption("--no-colors")
   .addOption("--tubeflow-compress-cover")
   .addOption("--tubeflow-mix-snapshot")
   .addOption("--tubeflow-validate-resume")
   .addOption("--tubeflow-optional-audio")
   .addOption("--version")
  val output = execute(request, "engine-compat-${System.nanoTime()}", null)
  check(output.isNotBlank()) { "Mesin media tidak melaporkan versi." }
 }
 private fun installBundledEngine(context: Context) {
  if(assetInstalled) return
  installEngineFile(context, force = false)
  installBootstrap(context)
  installThreadsPlugin(context)
  extractorCache=File(context.cacheDir, "extractor-cache").apply { mkdirs() }
  bytecodeDirectory=File(context.cacheDir, "engine-bytecode").apply { mkdirs() }
  CacheBudget.trim(extractorCache, CacheBudget.EXTRACTOR_CACHE_BYTES)
  processDirectory=File(context.noBackupFilesDir,"engine-processes").apply { mkdirs() }
  processDirectory.listFiles()?.forEach { record ->
   val token=record.name.removeSuffix(".json")
   if(record.extension == "json" && token.matches(Regex("[a-f0-9]{32}"))) signalOwned(record,token)
   record.delete()
  }
  // File cookie sementara hanya hidup selama satu perintah mesin; sisa dari proses yang
  // dihentikan sistem dibersihkan saat mesin pertama kali disiapkan di proses ini.
  cleanupStaleCookies(context)
  assetInstalled=true
 }
 private fun cleanupStaleCookies(context: Context) {
  val prefixes = listOf("tubeflow-youtube-cookies-", "tubeflow-cookies-")
  context.cacheDir.listFiles()?.forEach { file ->
   if (file.isFile && file.name.endsWith(".txt") && prefixes.any { file.name.startsWith(it) }) file.delete()
  }
 }
 private fun engineTarget(context: Context)=File(context.noBackupFilesDir,"youtubedl-android/yt-dlp/yt-dlp-original")
 private fun installEngineFile(context: Context, force: Boolean) {
  if(assetInstalled && !force) return
  val chosen=EngineUpdater.installed(context)
  val target=engineTarget(context)
  target.parentFile!!.mkdirs()
  if(force || !target.isFile || EngineUpdater.sha256(target) != chosen.sha256) {
   val temporary=File(target.parentFile,"yt-dlp.tmp")
   try {
    val source=chosen.file
    if (source == null) context.assets.open("yt-dlp").use { input -> java.io.FileOutputStream(temporary).use { output -> input.copyTo(output); output.fd.sync() } }
    else source.inputStream().use { input -> java.io.FileOutputStream(temporary).use { output -> input.copyTo(output); output.fd.sync() } }
    require(EngineUpdater.sha256(temporary)==chosen.sha256) { "Verifikasi mesin media gagal." }
    EngineUpdater.atomicReplace(temporary,target)
   } finally { temporary.delete() }
  }
 }
 private fun installThreadsPlugin(context: Context) {
  val root = File(engineTarget(context).parentFile, "plugins/threads-plugin")
  val entry = File(root, "yt_dlp_plugins/extractor/threads.py")
  if (entry.isFile && EngineUpdater.sha256(entry) == THREADS_PLUGIN_SHA256) return
  entry.parentFile!!.mkdirs()
  val temporary = File(entry.parentFile, "threads.py.tmp")
  try {
   context.assets.open("yt_dlp_plugins/extractor/threads.py").use { input ->
    java.io.FileOutputStream(temporary).use { output -> input.copyTo(output); output.fd.sync() }
   }
   require(EngineUpdater.sha256(temporary) == THREADS_PLUGIN_SHA256) { "Verifikasi extractor Threads gagal." }
   EngineUpdater.atomicReplace(temporary, entry)
  } finally { temporary.delete() }
 }
 private const val THREADS_PLUGIN_SHA256 = "c28e410b69a0c2377c8530b36f6dca4b973484855b42e281846b97b3305b28ba"
 private fun addThreadsPlugin(context: Context, url: String, request: YoutubeDLRequest) {
  if (!ThreadsUrls.isSupportedUrl(url)) return
  val pluginContainer = File(engineTarget(context).parentFile, "plugins")
  request.addOption("--plugin-dirs", pluginContainer.absolutePath)
 }
 private fun installBootstrap(context: Context) {
  val entry=File(engineTarget(context).parentFile,"yt-dlp")
  val bootstrap=context.assets.open("engine-bootstrap.py").use { it.readBytes() }
  if(!entry.isFile || !entry.readBytes().contentEquals(bootstrap)) {
   val temporary=File(entry.parentFile,"bootstrap.tmp")
   try { java.io.FileOutputStream(temporary).use { it.write(bootstrap); it.fd.sync() }; android.system.Os.rename(temporary.absolutePath,entry.absolutePath) }
   finally { temporary.delete() }
  }
 }
 fun cancel(id: String) {
  activeThreads[id]?.let {
   AppLog.debug(LogCategory.ENGINE, "Permintaan penghentian proses mesin dikirim.")
   cancelExecution(it)
  }
 }
 private fun signalOwned(controlFile: File, token: String) {
  runCatching {
   val record=JSONObject(controlFile.readText())
   val identity=ProcessIdentity(record.getInt("pid"),record.getInt("pgid"),record.getInt("sid"),record.getString("startTimeTicks"),record.getInt("uid"),record.getString("token"))
   val pid=identity.pid
   val stat=File("/proc/$pid/stat").readText()
   require(identity.isOwned(stat,android.system.Os.stat("/proc/$pid").st_uid,android.os.Process.myUid(),token,android.os.Process.myPid()))
   android.system.Os.kill(-pid,android.system.OsConstants.SIGKILL)
  }
 }
 private fun cancelExecution(execution: Execution) {
  signalOwned(execution.controlFile,execution.token)
  YoutubeDL.getInstance().destroyProcessById(execution.token)
 }
 private suspend fun execute(request: YoutubeDLRequest, id: String, cookieFile: File? = null, tracked: Boolean = true, callback: ((Float,Long,String)->Unit)? = null): String {
  var executionThread: Thread? = null
  val token=java.util.UUID.randomUUID().toString().replace("-", "")
  val controlFile=File(processDirectory,"$token.json")
  request.addOption("--cache-dir", extractorCache.absolutePath)
  if (::bytecodeDirectory.isInitialized) request.addOption("--tubeflow-bytecode-dir", bytecodeDirectory.absolutePath)
  request.addCommands(listOf("--tubeflow-process-file",controlFile.absolutePath,"--tubeflow-process-token",token))
  var execution: Execution? = null
  try {
   // File cookie hanya dibuat untuk host Bstation; cookie Bstation tidak boleh terkirim ke platform lain.
   if (cookieFile != null) request.addOption("--cookies", cookieFile.absolutePath)
   return suspendCancellableCoroutine { continuation ->
  val thread = Thread {
   try {
    if (continuation.isActive) {
     val output = YoutubeDL.getInstance().execute(request,token,callback).out
     if(continuation.isActive) continuation.resumeWith(Result.success(output))
    }
   } catch(error: Exception) {
    AppLog.error(LogCategory.ENGINE, "Perintah mesin gagal dijalankan.", error)
    if(continuation.isActive) continuation.resumeWith(Result.failure(error))
   }
   finally { execution?.let { activeThreads.remove(id,it) }; controlFile.delete(); File(controlFile.path+".tmp").delete() }
  }
  executionThread=thread
  val activeExecution=Execution(thread,controlFile,token)
  execution=activeExecution
  if (tracked) activeThreads[id]=activeExecution
  continuation.invokeOnCancellation {
   Thread { while(thread.isAlive) { cancelExecution(activeExecution); Thread.sleep(100) } }.apply { isDaemon=true }.start()
  }
  thread.start()
  } } finally {
   cookieFile?.delete()
   if (!currentCoroutineContext().isActive) withContext(NonCancellable + Dispatchers.IO) {
    execution?.let(::cancelExecution)
    executionThread?.join(5000)
   }
  }
 }
 /** File cookie sementara hanya untuk URL Bstation; null membuat engine memakai jalur tanpa login. */
 private fun cookieFile(context: Context, url: String): File? {
  val host = runCatching { java.net.URI(url.trim()).host }.getOrNull()?.lowercase() ?: return null
  if (BstationUrls.isHost(host)) return BstationAuth.cookieFile(context)
  val youtube = host == "youtu.be" || host == "youtube.com" || host.endsWith(".youtube.com") ||
      host == "google.com" || host.endsWith(".google.com")
  if (youtube) return YouTubeAuth.cookieFile(context)
  return null
 }
 private fun inspectionCache(context: Context) = InspectionCache(File(context.cacheDir, "inspection-cache"))
 private suspend fun dumpInfo(context: Context, url: String, id: String, onPhase: (String) -> Unit = {}): JSONObject {
  // JSON mentah inspeksi pertama dipakai ulang untuk unduhan dan pemilihan subtitle "asli" agar
  // mesin tidak dipanggil dua kali lagi untuk tautan yang sama. Setelah cache kedaluwarsa,
  // mesin dijalankan ulang sehingga metadata dan daftar subtitle tetap segar.
  val cache = inspectionCache(context)
  withContext(Dispatchers.IO) { cache.readDump(url) }?.let { return it }
  onPhase(InspectionPhase.PREPARING_ENGINE)
  initialize(context)
  onPhase(InspectionPhase.FETCHING_METADATA)
  // `--write-subs` diminta walau tidak ada yang ditulis (mode --skip-download): extractor yang membaca
  // subtitle lewat extract_subtitles() — BiliIntl/Bstation, antara lain — hanya mengisi daftar subtitle
  // di JSON dump bila subtitle diminta. Tanpa flag ini Bstation selalu tampak "tanpa subtitle".
  // Flag ini hanya dibutuhkan extractor yang mengisi daftar subtitle lewat extract_subtitles()
  // (Bstation/BiliIntl). YouTube sudah membawa daftar subtitle di JSON, jadi dilewati untuk YouTube.
  val host = runCatching { java.net.URI(url.trim()).host?.lowercase() }.getOrNull().orEmpty()
  val writeSubs = BstationUrls.isHost(host) || host == "bilibili.com" || host.endsWith(".bilibili.com")
  fun freshRequest(extractorArgs: String? = null): YoutubeDLRequest {
   val request = YoutubeDLRequest(url.trim()).addOption("--ignore-config").addOption("--no-colors").addOption("--no-playlist").addOption("--skip-download").addOption("--dump-single-json").addOption("--socket-timeout", 15)
   if (writeSubs) request.addOption("--write-subs")
   addThreadsPlugin(context, url, request)
   if (extractorArgs != null) request.addOption("--extractor-args", extractorArgs)
   return request
  }
  val cookies = cookieFile(context, url)
  val hasYouTubeSession = cookies != null || (YouTubeInspection.isYouTubeUrl(url) && YouTubeAuth.isSignedIn(context))
  val json = if (YouTubeInspection.shouldTryFastPath(url, hasYouTubeSession)) {
   // Tanpa login, klien visionos tidak perlu memecahkan JavaScript. Saat login jalur ini tidak
   // berlaku karena sesi YouTube membutuhkan klien standar dengan cookie.
   val fast = try {
    JSONObject(execute(freshRequest(YouTubeInspection.FAST_PATH_ARGUMENT), id, null))
   } catch (cancelled: CancellationException) {
    throw cancelled
   } catch (failure: Exception) {
    AppLog.info(LogCategory.ENGINE, "Jalur cepat visionos gagal; mengulang dengan klien standar.")
    null
   }
   if (fast != null && YouTubeInspection.isCompleteDump(fast)) {
    fast
   } else {
    if (fast != null) AppLog.info(LogCategory.ENGINE, "Hasil visionos tidak lengkap; mengulang dengan klien standar.")
    // Request baru tanpa opsi visionos, bukan memakai ulang request yang gagal.
    JSONObject(execute(freshRequest(), id, cookies))
   }
  } else {
   JSONObject(execute(freshRequest(), id, cookies))
  }
  withContext(Dispatchers.IO) { cache.writeDump(url, json) }
  return json
 }
 suspend fun inspect(context: Context, url: String, id: String, onPhase: (String) -> Unit = {}): VideoMetadata {
  // Season bukan satu video; pipeline unduhan memakai satu nama keluaran sehingga tidak boleh
  // menerima daftar episode. Tolak dengan pesan yang menjelaskan sebelum menyentuh engine.
  require(!BstationUrls.isSeasonOnly(url)) { BstationUrls.SEASON_AS_VIDEO }
  require(Selection.validUrl(url)) { "Gunakan tautan video dari platform yang didukung." }
  val json = dumpInfo(context, url, id, onPhase)
  // yt-dlp menyerahkan siaran langsung ke FFmpeg, sedangkan FFmpeg slim tidak punya jaringan
  // maupun demuxer HLS; tolak lebih awal dengan pesan yang jelas.
  require(!SourceMetadata.isLive(json)) { SourceMetadata.LIVE_UNSUPPORTED }
  val langs = SourceMetadata.subtitleLangs(json).take(8)
  val parsed = SourceMetadata.parse(json, url.trim()).copy(subtitleLangs = langs)
  if (parsed.uploader.isNotBlank()) return parsed
  // Info dict BiliIntl tidak memuat uploader maupun durasi. Judul seri dipakai sebagai kredit
  // sumber; durasi tidak dikarang — UI menyembunyikan durasi yang belum diketahui.
  val seasonId = BstationUrls.seasonIdOfEpisode(url) ?: return parsed
  val series = BstationSeason.seriesTitle(context, seasonId)
  return if (series.isBlank()) parsed else parsed.copy(uploader = series)
 }
 suspend fun inspectPlaylist(context: Context, url: String, id: String, onPhase: (String) -> Unit = {}): PlaylistMetadata {
  // Season Bstation memakai katalog API-nya sendiri; sisanya tetap jalur playlist YouTube.
  BstationUrls.canonicalSeason(url)?.let { return BstationSeason.inspect(context, it, onPhase) }
  require(Selection.validPlaylistUrl(url)) { "Gunakan tautan playlist YouTube yang valid." }
  onPhase(InspectionPhase.PREPARING_ENGINE)
  initialize(context)
  onPhase(InspectionPhase.FETCHING_PLAYLIST)
  // yt-dlp memuat ulang playlist DENGAN video yang sudah dihapus/privat secara bawaan; entri itu
  // lalu gagal di tahap PREPARING ("Video unavailable"). Matikan perilaku tersebut agar hanya
  // video yang benar-benar tersedia yang tampil di pemilih dan masuk antrean.
  val request = YoutubeDLRequest(url.trim()).addOption("--ignore-config").addOption("--no-colors").addOption("--yes-playlist").addOption("--flat-playlist").addOption("--skip-download").addOption("--dump-single-json").addOption("--playlist-end", 500).addOption("--socket-timeout", 20)
   .addOption("--compat-options", "no-youtube-unavailable-videos")
  if (Selection.isMix(url)) request.addOption("--tubeflow-mix-snapshot")
  val json = JSONObject(execute(request,id))
  onPhase(InspectionPhase.READING_ENTRIES)
  val array = json.optJSONArray("entries") ?: JSONArray()
  val entryChannels = mutableListOf<String>()
  val entries = (0 until array.length()).mapNotNull { index ->
   val entry = array.optJSONObject(index) ?: return@mapNotNull null
   val videoId = entry.optString("id")
   if (videoId.isBlank()) return@mapNotNull null
   entryChannels += entry.optString("channel").ifBlank { entry.optString("uploader") }
   PlaylistEntry(videoId, entry.optString("title", "Video").ifBlank { "Video" }, entry.optLong("duration"), "https://www.youtube.com/watch?v=$videoId", entry.optString("uploader").ifBlank { entry.optString("channel") }, entry.optString("artist").takeUnless { it == "null" }.orEmpty(), entry.optString("track").takeUnless { it == "null" }.orEmpty(), SourceMetadata.parse(entry, "https://www.youtube.com/watch?v=$videoId").thumbnail)
  }
  // Channel kreator dipertahankan untuk auto-folder Mix — judul Mix YouTube sering tidak terpecah
  // oleh heuristik segmen (satu kalimat panjang tanpa " - "), sedangkan channel artisnya jelas.
  val channel = Selection.pickChannel(
   json.optString("channel").ifBlank { null } ?: json.optString("uploader").ifBlank { null },
   entryChannels,
  )
  return PlaylistMetadata(json.optString("title", "Playlist").ifBlank { "Playlist" }, url.trim(), entries, channel)
 }
 /**
  * Pencarian ke platform yang diminta: YouTube, YouTube Music, SoundCloud, atau Bilibili.
  * Hanya metadata ringkas (`--flat-playlist`): unduhan tetap memakai URL video yang dipilih pengguna.
  */
 suspend fun search(context: Context, query: String, id: String, limit: Int = 5, platform: SearchPlatform = SearchPlatform.YOUTUBE, onPhase: (String) -> Unit = {}): List<VideoMetadata> {
  val trimmed = PlatformSearch.keyword(query)
  require(trimmed.isNotEmpty()) { "Kata kunci pencarian kosong." }
  val target = PlatformSearch.target(platform, trimmed, limit)
  searchCache.get(target)?.let { return it }
  val started = android.os.SystemClock.elapsedRealtime()
  // YouTube dan YouTube Music dicari lewat NewPipe dulu, tanpa menyalakan Python.
  if (platform == SearchPlatform.YOUTUBE || platform == SearchPlatform.YOUTUBE_MUSIC) {
   onPhase(InspectionPhase.SEARCHING)
   NewPipeStream.search(trimmed, platform, limit)?.let { found ->
    AppLog.info(LogCategory.ENGINE, "Pencarian NewPipe selesai dalam ${android.os.SystemClock.elapsedRealtime() - started} ms.")
    searchCache.put(target, found)
    return found
   }
  }
  onPhase(InspectionPhase.PREPARING_ENGINE)
  initialize(context)
  onPhase(InspectionPhase.SEARCHING)
  val request = YoutubeDLRequest(target).addOption("--ignore-config").addOption("--no-colors")
   .addOption("--flat-playlist").addOption("--skip-download").addOption("--dump-single-json").addOption("--socket-timeout", 20)
  val entries = JSONObject(execute(request,id)).optJSONArray("entries")
  val results = if (entries == null) emptyList() else (0 until entries.length()).mapNotNull { index ->
   val entry = entries.optJSONObject(index) ?: return@mapNotNull null
   val url = PlatformSearch.resultUrl(platform, entry.optString("webpage_url").ifBlank { entry.optString("url") }, entry.optString("id")) ?: return@mapNotNull null
   SourceMetadata.parse(entry, url)
  }
  AppLog.info(LogCategory.ENGINE, "Pencarian yt-dlp selesai dalam ${android.os.SystemClock.elapsedRealtime() - started} ms.")
  searchCache.put(target, results)
  return results
 }
 /**
  * Tautan video rekomendasi berikutnya untuk pemutaran berurutan satu video dari pencarian.
  * Daftar rekomendasi NewPipe dipakai lebih dulu; bila tidak tersedia (mis. video Made for Kids
  * yang diputar lewat klien IOS_PRODUCER), judul video dipakai untuk mencari video lain. Hanya
  * jalur cepat NewPipe yang dipakai agar tidak memulai proses Python di sela pemutaran; null
  * berarti pemutar berhenti seperti biasa.
  */
 suspend fun recommendedNext(url: String, title: String, played: Set<String>): StreamTarget? {
  val trimmed = url.trim()
  if (!NewPipeStream.supports(trimmed)) return null
  val excluded = played + trimmed
  val related = try {
   NewPipeStream.related(trimmed)
  } catch (cancelled: CancellationException) {
   throw cancelled
  } catch (_: Exception) {
   null
  }
  val candidates = StreamRecommendation.pick(related.orEmpty(), excluded)
  val fallback = if (candidates.isEmpty() && title.isNotBlank()) {
   val found = try {
    NewPipeStream.search(title, SearchPlatform.YOUTUBE, 10)
   } catch (cancelled: CancellationException) {
    throw cancelled
   } catch (_: Exception) {
    null
   }
   StreamRecommendation.pick(found.orEmpty(), excluded)
  } else {
   emptyList()
  }
  for (candidate in (candidates + fallback).take(StreamRecommendation.MAX_CANDIDATES)) {
   val fast = try {
    NewPipeStream.resolve(candidate.url)
   } catch (cancelled: CancellationException) {
    throw cancelled
   } catch (_: Exception) {
    null
   }
   if (fast == null) continue
   val target = fast.copy(
    title = fast.title.ifBlank { candidate.title }.ifBlank { "Video" },
    durationMs = if (fast.durationMs > 0L) fast.durationMs else candidate.durationSeconds.coerceAtLeast(0L) * 1000L,
   )
   streamCache.put(candidate.url.trim(), target)
   AppLog.info(LogCategory.PLAYER, "Rekomendasi berikutnya dipilih: ${target.title}.")
   return target
  }
  AppLog.info(LogCategory.PLAYER, "Rekomendasi berikutnya tidak tersedia.")
  return null
 }
 /**
  * Tautan media untuk diputar langsung. Jalur cepat NewPipeExtractor (Java, tanpa proses Python)
  * dicoba lebih dulu untuk platform yang didukung; bila gagal, platform lain, atau tautan butuh
  * cookie login, jalur yt-dlp yang sudah ada dipakai sebagai cadangan. Pemutaran memakai sesi
  * pemutar sementara dan tidak menyentuh antrean unduhan maupun katalog.
  */
 suspend fun streamTarget(context: Context, url: String, id: String, bypassCache: Boolean = false, titleHint: String = "", durationHintMs: Long = 0L, qualityHeight: Int = 0): StreamTarget {
  require(Selection.validUrl(url)) { "Gunakan tautan video dari platform yang didukung." }
  val trimmed = url.trim()
  if (!bypassCache) streamCache.get(trimmed)?.let { return it.selectQuality(qualityHeight) }
  // Jalur cepat Java: tidak perlu menyalakan proses Python untuk platform yang didukung.
  val fast = NewPipeStream.resolve(trimmed)
  if (fast != null) {
   val target = fast.copy(
    title = fast.title.ifBlank { titleHint }.ifBlank { "Video" },
    durationMs = if (fast.durationMs > 0L) fast.durationMs else durationHintMs.coerceAtLeast(0L),
   )
   streamCache.put(trimmed, target)
   return target.selectQuality(qualityHeight)
  }
  initialize(context)
  val cookies = cookieFile(context, url)
  val hasYouTubeSession = cookies != null || (YouTubeInspection.isYouTubeUrl(url) && YouTubeAuth.isSignedIn(context))
  fun freshRequest(extractorArgs: String? = null): YoutubeDLRequest {
   val request = YoutubeDLRequest(trimmed).addOption("--ignore-config").addOption("--no-colors")
    .addOption("--no-playlist").addOption("--skip-download").addOption("--dump-single-json")
    // Pilih format terbaik lalu batasi ke 720p dengan H.264/AAC agar dekoder perangkat (mis.
    // Realme 3) tidak gagal pada AV1/Opus. proto mendahulukan HTTPS, HLS hanya bila perlu.
    .addOption("-f", "bv*+ba/b").addOption("-S", "proto,res:720,vcodec:h264,acodec:aac").addOption("--socket-timeout", 15)
   addThreadsPlugin(context, url, request)
   if (extractorArgs != null) request.addOption("--extractor-args", extractorArgs)
   return request
  }
  val json = if (YouTubeInspection.shouldTryFastPath(url, hasYouTubeSession)) {
   val fast = try {
    JSONObject(execute(freshRequest(YouTubeInspection.FAST_PATH_ARGUMENT), id, null))
   } catch (cancelled: CancellationException) {
    throw cancelled
   } catch (failure: Exception) {
    AppLog.info(LogCategory.ENGINE, "Jalur cepat visionos untuk pemutaran gagal; mengulang dengan klien standar.")
    null
   }
   if (fast != null && YouTubeInspection.isCompleteStreamDump(fast)) fast else {
    if (fast != null) AppLog.info(LogCategory.ENGINE, "Hasil visionos untuk pemutaran tidak lengkap; mengulang dengan klien standar.")
    JSONObject(execute(freshRequest(), id, cookies))
   }
  } else {
   JSONObject(execute(freshRequest(), id, cookies))
  }
  val title = json.optString("title").ifBlank { "Video" }
  val durationMs = (json.optDouble("duration", 0.0) * 1000).toLong().coerceAtLeast(0L)
  val topHeaders = streamHeaders(json)
  val subtitles = StreamSubtitles.fromYtDlpJson(json)
  val direct = json.optString("url")
  if (direct.startsWith("https://")) {
   val target = StreamTarget(direct, topHeaders, title, durationMs, sourceUrl = trimmed, subtitles = subtitles)
   streamCache.put(trimmed, target)
   return target
  }
  // Format gabungan diwakili `requested_formats`: satu video, satu audio.
  val parts = json.optJSONArray("requested_formats")?.let { list ->
   (0 until list.length()).mapNotNull { list.optJSONObject(it) }
  }.orEmpty()
  fun urlOf(entry: JSONObject?): String = entry?.optString("url")?.takeIf { it.startsWith("https://") }.orEmpty()
  val video = parts.firstOrNull { it.optString("vcodec") != "none" && urlOf(it).isNotEmpty() }
  val audio = parts.firstOrNull {
   it.optString("vcodec") == "none" && it.optString("acodec") != "none" && urlOf(it).isNotEmpty()
  }
  if (video != null && audio != null) {
   val target = StreamTarget(
    url = urlOf(video),
    headers = topHeaders + streamHeaders(video),
    title = title,
    durationMs = durationMs,
    audioUrl = urlOf(audio),
    audioHeaders = topHeaders + streamHeaders(audio),
    sourceUrl = trimmed,
    subtitles = subtitles,
   )
   streamCache.put(trimmed, target)
   return target
  }
  error("Sumber ini tidak menyediakan tautan streaming langsung.")
 }
 /** Header HTTP dari objek JSON yt-dlp; kosong bila sumber tidak memintanya. */
 private fun streamHeaders(json: JSONObject?): Map<String, String> = buildMap {
  json?.optJSONObject("http_headers")?.let { values ->
   values.keys().forEach { key ->
    val value = values.optString(key)
    if (value.isNotBlank()) put(key, value)
   }
  }
 }
 suspend fun download(context: Context, job: DownloadJob, directory: File, skipSubtitles: Boolean = false, callback: (DownloadProgress)->Unit, resumeNotice: (String)->Unit = {}, processingNotice: (String)->Unit = {}): File {
  initialize(context)
  val options = DownloadOptions(job.url,job.mode,job.format,job.quality,job.bitrate,job.subtitles,job.embedSubs,job.thumbnail,job.embedThumb)
  Selection.validate(options)
 val request = YoutubeDLRequest(job.url).addOption("--ignore-config").addOption("--no-colors").addOption("--no-playlist") // retries mengikuti default yt-dlp (10) — nilai 3 lama membuat jaringan sedikit goyang langsung menggagalkan job (P1 resume).
 addThreadsPlugin(context, job.url, request)
 request.addOption("--newline").addOption("--socket-timeout",30).addOption("--retries",10).addOption("--fragment-retries",10).addOption("-f",Selection.selector(options)).addOption("-o",File(directory,"media.%(ext)s").absolutePath)
 request.addOption("--progress")
 request.addCommands(listOf("--progress-template", DownloadProgress.DOWNLOAD_TEMPLATE, "--progress-template", DownloadProgress.PROCESS_TEMPLATE))
 // Explicit meta_* also suppresses yt-dlp's uploader fallback and original track-title precedence.
 if (job.mode == MediaMode.AUDIO && job.autoTag) {
  request.addOption("--add-metadata")
  request.addCommands(MetadataTags.arguments(job.songIdentity()))
 }
 request.addOption("--continue").addOption("--tubeflow-validate-resume")
 if (job.mode == MediaMode.AUDIO) request.addOption("--tubeflow-optional-audio")
 val embedCover = job.embedThumb && Selection.coverSupported(job.mode, job.format)
 if (job.mode == MediaMode.AUDIO) {
   request.addOption("-x").addOption("--audio-format",Selection.audioTargetFormat(job.format, job.bitrate))
   if (job.bitrate > 0 && job.format !in setOf("flac","wav","vorbis")) request.addOption("--audio-quality","${job.bitrate}K")
  } else if (job.format != "auto") request.addOption("--merge-output-format",job.format).addOption("--remux-video",job.format)
  if (job.subtitles.isNotEmpty() && !skipSubtitles) {
   // "asli" = bahasa asli video; kode aslinya (mis. "en-orig") diresolve per video biar bukan terjemahan mesin.
   var subLangs = job.subtitles
   if (subLangs == "asli") subLangs = SourceMetadata.originalSubtitleLang(
     dumpInfo(context, job.url, job.id), java.util.Locale.getDefault().language,
    ) ?: ""
   if (subLangs.isNotEmpty()) {
    request.addOption("--write-subs").addOption("--write-auto-subs").addCommands(listOf("--sub-langs",subLangs)).addOption("--sub-format","srt/best")
    if (job.embedSubs) request.addOption("--embed-subs")
   }
  }
 // Source previews use CoverCache separately. Download/embed artwork only when this job requests it.
 if (job.thumbnail || job.embedThumb) request.addOption("--write-thumbnail").addOption("--convert-thumbnails", "jpg").addOption("--tubeflow-compress-cover")
 if (embedCover || (job.embedThumb && job.mode == MediaMode.VIDEO)) request.addOption("--embed-thumbnail")
  val manifest=File(directory,"result.txt")
  request.addCommands(listOf("--print-to-file","after_move:filepath",manifest.absolutePath))
  execute(request,job.id,cookieFile(context,job.url)) { _, _, line ->
   if (line.contains("[tubeflow-resume]")) resumeNotice(line.substringAfter("[tubeflow-resume]").trim())
   if (line.contains("[tubeflow-processing]")) processingNotice(line.substringAfter("[tubeflow-processing]").trim())
   DownloadProgress.parse(line)?.let(callback)
  }
  val sidecarExtensions = setOf("srt","vtt","ass","lrc","ttml","srv1","srv2","srv3","jpg","jpeg","png","webp","gif")
  val output=File(manifest.readLines().filter { line -> line.isNotBlank() && line.substringAfterLast('.').lowercase() !in sidecarExtensions }.lastOrNull() ?: error("Hasil unduhan tidak ditemukan.")).canonicalFile
  require(output.parentFile == directory.canonicalFile && output.isFile && output.name.startsWith("media.")) { "Jalur hasil unduhan tidak valid." }
  return output
 }
}
