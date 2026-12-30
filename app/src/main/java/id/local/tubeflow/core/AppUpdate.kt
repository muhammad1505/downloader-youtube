package id.local.tubeflow.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import id.local.tubeflow.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Satu rilis yang dipublikasikan di GitHub, siap dipasang lewat updater dalam aplikasi. */
data class AppRelease(
    val version: String,
    val notes: List<String>,
    val apkUrl: String,
    val size: Long,
    val checksumUrl: String?,
)

/**
 * Pemeriksa pembaruan versi aplikasi.
 *
 * Sumber kebenaran adalah halaman rilis repositori ini: workflow rilis melampirkan APK bertanda
 * tangan beserta berkas `.apk.sha256`, jadi pembaruan yang dipasang adalah artefak yang sama
 * dengan yang diunggah CI, bukan salinan pihak ketiga. Perbandingan versi bebas dari kelas
 * Android supaya batas-batasnya bisa diuji host, sedangkan jaringan dan pemasangan tetap di sini.
 */
object AppUpdate {
    const val RELEASES_PAGE = "https://github.com/muhammad1505/downloader-youtube/releases/latest"
    private const val API = "https://api.github.com/repos/muhammad1505/downloader-youtube/releases/latest"
    private const val PREFS = "app-update"
    private const val KEY_LAST_CHECK = "last-check"
    private const val CHECK_INTERVAL_MS = 12 * 60 * 60 * 1000L
    private const val BUFFER = 64 * 1024

    /** `"v1.1.88"` dan `"1.1.88"` sama-sama menjadi `"1.1.88"`; null bila tidak terbaca. */
    fun normalize(raw: String): String? =
        Regex("^(\\d+(?:\\.\\d+)*)").find(raw.trim().removePrefix("v").removePrefix("V"))?.value

    fun parts(raw: String): List<Int> =
        normalize(raw)?.split('.')?.mapNotNull { part -> part.toIntOrNull() }.orEmpty()

    /** Negatif bila [left] lebih lama, 0 bila sama, positif bila lebih baru. */
    fun compare(left: String, right: String): Int {
        val leftParts = parts(left)
        val rightParts = parts(right)
        for (index in 0 until maxOf(leftParts.size, rightParts.size)) {
            val difference = (leftParts.getOrNull(index) ?: 0) - (rightParts.getOrNull(index) ?: 0)
            if (difference != 0) return difference
        }
        return 0
    }

    fun isNewer(candidate: String, current: String = BuildConfig.VERSION_NAME): Boolean =
        parts(candidate).isNotEmpty() && compare(candidate, current) > 0

    /** Membaca satu rilis GitHub; null bila draf, pratinjau, atau tanpa APK. */
    fun parseRelease(json: String): AppRelease? {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
        if (root.optBoolean("draft") || root.optBoolean("prerelease")) return null
        val version = normalize(root.optString("tag_name")) ?: return null
        val assets = root.optJSONArray("assets") ?: JSONArray()
        var apkUrl: String? = null
        var size = 0L
        var checksumUrl: String? = null
        for (index in 0 until assets.length()) {
            val asset = assets.optJSONObject(index) ?: continue
            val name = asset.optString("name")
            when {
                name.endsWith(".apk", ignoreCase = true) && apkUrl == null -> {
                    apkUrl = asset.optString("browser_download_url")
                    size = asset.optLong("size")
                }
                name.endsWith(".apk.sha256", ignoreCase = true) && checksumUrl == null ->
                    checksumUrl = asset.optString("browser_download_url")
            }
        }
        val download = apkUrl?.takeIf { it.isNotBlank() } ?: return null
        return AppRelease(version, notes(root.optString("body")), download, size,
            checksumUrl?.takeIf { it.isNotBlank() })
    }

    /** Hanya baris poin rilis yang berguna di dialog; rilis tanpa catatan tetap diberi satu kalimat. */
    private fun notes(body: String): List<String> = body.lineSequence()
        .map { it.trim() }
        .filter { it.startsWith("- ") || it.startsWith("* ") }
        .map { it.drop(2).trim() }
        .filter { it.isNotBlank() }
        .take(10)
        .toList()
        .ifEmpty { listOf("Rilis terbaru sudah tersedia untuk dipasang.") }

    suspend fun check(): AppRelease? = withContext(Dispatchers.IO) {
        val connection = open(API, accept = "application/vnd.github+json")
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                AppLog.info(LogCategory.UPDATE, "Pemeriksaan pembaruan dijawab HTTP ${connection.responseCode}.")
                return@withContext null
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            parseRelease(body)?.takeIf { isNewer(it.version) }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.info(LogCategory.UPDATE, "Pemeriksaan pembaruan gagal: ${error.message ?: error.javaClass.simpleName}")
            null
        } finally {
            connection.disconnect()
        }
    }

    /** Pemeriksaan otomatis di latar belakang paling sering dua kali sehari. */
    fun shouldCheck(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val last = prefs.getLong(KEY_LAST_CHECK, 0L)
        return System.currentTimeMillis() - last >= CHECK_INTERVAL_MS
    }

    fun markChecked(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
    }

    /**
     * Mengunduh APK ke cache dan memverifikasi SHA-256 terhadap berkas `.apk.sha256` rilis.
     * Unduhan sebagian tidak pernah dipakai ulang, dan hanya satu APK disimpan agar pemasang
     * tidak membuka versi lama.
     */
    suspend fun download(context: Context, update: AppRelease, onProgress: (Long, Long) -> Unit): File =
        withContext(Dispatchers.IO) {
            val directory = File(context.cacheDir, "updates").apply { mkdirs() }
            val target = File(directory, "TubeFlow-${update.version}.apk")
            directory.listFiles()?.forEach { stale -> if (stale.isFile && stale != target) stale.delete() }
            // Checksum wajib: tanpa hash yang terverifikasi, APK yang diunduh tidak boleh dipasang.
            val expected = fetchChecksum(update)
                ?: throw IOException("Checksum pembaruan tidak dapat diambil; pemasangan dibatalkan.")
            if (target.isFile && target.length() > 0L && sha256(target) == expected) {
                onProgress(target.length(), target.length())
                verifyApk(context, target)
                return@withContext target
            }
            target.delete()
            val partial = File(directory, "update.part")
            partial.delete()
            val connection = open(update.apkUrl, accept = "application/octet-stream")
            try {
                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    throw IOException("Server menolak unduhan (HTTP ${connection.responseCode}).")
                }
                val total = connection.contentLengthLong.takeIf { it > 0 } ?: update.size
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                var lastReport = 0L
                partial.outputStream().use { output ->
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(BUFFER)
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastReport >= 150L) {
                                lastReport = now
                                onProgress(downloaded, total)
                            }
                        }
                    }
                }
                onProgress(downloaded, total)
                if (downloaded <= 0L) throw IOException("Unduhan kosong.")
                if (update.size > 0L && downloaded != update.size) {
                    throw IOException("Ukuran APK tidak sesuai ($downloaded dari ${update.size} byte).")
                }
                val actual = digest.digest().toHex()
                if (!actual.equals(expected, ignoreCase = true)) {
                    throw IOException("Checksum APK tidak cocok; unduhan dibatalkan.")
                }
            } finally {
                connection.disconnect()
            }
            if (!partial.renameTo(target)) {
                partial.delete()
                throw IOException("Gagal menyimpan berkas pembaruan.")
            }
            verifyApk(context, target)
            target
        }

    /** Checksum berasal dari rilis yang sama dengan APK, jadi identitas APK diperiksa terpisah. */
    private fun verifyApk(context: Context, apk: File) {
        val packages = context.packageManager
        val flags = android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
        @Suppress("DEPRECATION")
        val installed = identity(packages.getPackageInfo(context.packageName, flags))
            ?: throw IOException("Identitas aplikasi terpasang tidak dapat dibaca.")
        @Suppress("DEPRECATION")
        val candidate = identity(packages.getPackageArchiveInfo(apk.path, flags))
        UpdateTrust.rejection(installed, candidate)?.let { reason ->
            apk.delete()
            throw IOException(reason)
        }
    }

    private fun identity(info: android.content.pm.PackageInfo?): ApkIdentity? {
        info ?: return null
        val signing = info.signingInfo
        val certificates = if (signing?.hasMultipleSigners() == true) {
            signing.apkContentsSigners
        } else {
            signing?.signingCertificateHistory
        }
        return ApkIdentity(
            info.packageName,
            info.longVersionCode,
            certificates?.map { it.toCharsString() }?.toSet().orEmpty(),
        )
    }

    private fun fetchChecksum(update: AppRelease): String? {
        val url = update.checksumUrl ?: return null
        val connection = open(url, accept = "text/plain")
        return try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            connection.inputStream.bufferedReader().use { it.readText() }
                .lineSequence()
                .firstOrNull { it.contains(".apk") }
                ?.trim()
                ?.substringBefore(' ')
                ?.takeIf { hash -> hash.length == 64 }
        } catch (error: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().toHex()
    }

    private fun open(url: String, accept: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", accept)
            setRequestProperty("User-Agent", "TubeFlow/${BuildConfig.VERSION_NAME}")
        }

    private fun ByteArray.toHex(): String = joinToString(separator = "") { byte -> "%02x".format(byte) }

    /** Android 8+ meminta izin "pasang aplikasi tak dikenal" sekali per aplikasi. */
    fun canInstall(context: Context): Boolean =
        runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(true)

    fun openInstallPermission(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    /** Membuka lembar konfirmasi pemasang Android; tidak ada pemasangan senyap tanpa device owner. */
    fun install(context: Context, apk: File): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
