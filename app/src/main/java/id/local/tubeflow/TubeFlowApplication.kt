package id.local.tubeflow

import android.app.Application
import id.local.tubeflow.core.AppLog
import id.local.tubeflow.core.HeadsetAutoPlayMonitor
import id.local.tubeflow.core.HeadsetWatchService
import id.local.tubeflow.core.SettingsStore
import kotlinx.coroutines.launch

/** Titik awal log aplikasi dan penangkap crash sebelum Activity atau worker mana pun berjalan. */
class TubeFlowApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Diagnostik tidak boleh menggagalkan startup; kegagalan penyiapan log tetap ke logcat.
        runCatching { AppLog.initialize(this) }
            .onFailure { android.util.Log.e("TubeFlow", "Log aplikasi gagal disiapkan.", it) }
        runCatching { AppLog.installCrashHandler() }
            .onFailure { android.util.Log.e("TubeFlow", "Penangkap crash gagal dipasang.", it) }
        // Pemantau sambungan audio harus hidup selama proses, bukan selama Activity: sebelumnya
        // auto-play headset kabel berhenti begitu UI ditutup meski proses masih berjalan.
        runCatching { HeadsetAutoPlayMonitor.start(this) }
            .onFailure { android.util.Log.e("TubeFlow", "Pemantau headset gagal dipasang.", it) }
        // Android tidak mengirim ACTION_HEADSET_PLUG ke aplikasi yang prosesnya sudah mati, jadi
        // pemantau hanya hidup bila proses dipertahankan lewat service senyap ini.
        runCatching {
            if (SettingsStore.autoPlayHeadsetEnabled(this) && SettingsStore.headsetWatchEnabled(this)) {
                HeadsetWatchService.start(this)
            }
        }
            .onFailure { android.util.Log.e("TubeFlow", "Pemantau headset latar gagal dinyalakan.", it) }
        // Pemanasan mesin: Python + yt-dlp butuh beberapa detik saat pertama kali dipakai.
        // Menyiapkannya di latar belakang setelah UI tampil membuat inspeksi tautan pertama
        // tidak lagi menunggu inisialisasi penuh.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            kotlinx.coroutines.delay(1_200)
            runCatching { id.local.tubeflow.core.Engine.initialize(this@TubeFlowApplication) }
                .onFailure { android.util.Log.w("TubeFlow", "Pemanasan mesin gagal.", it) }
        }
    }
}
