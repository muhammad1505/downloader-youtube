package id.local.tubeflow.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.content.ContextCompat
import id.local.tubeflow.R

/**
 * Foreground service ringan yang menjaga proses tetap hidup agar headset **kabel** terdeteksi.
 *
 * Sejak Android 8, `ACTION_HEADSET_PLUG` tidak lagi dikirim ke receiver di manifest (tidak termasuk
 * pengecualian broadcast implicit), sehingga auto-play hanya bekerja bila proses masih berjalan.
 * Service ini mempertahankan proses dan [HeadsetAutoPlayMonitor]; pemutaran tetap dijalankan
 * [PlaybackService] lewat engine yang sama. Tanpa wake lock dan tanpa pemindaian, jadi konsumsi
 * daya mengikuti notifikasi senyap yang tampil.
 */
class HeadsetWatchService : Service() {
    companion object {
        private const val CHANNEL_ID = "headset_watch"
        private const val NOTIFICATION_ID = 44

        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(
                    context.applicationContext,
                    Intent(context.applicationContext, HeadsetWatchService::class.java),
                )
            }
        }

        fun stop(context: Context) {
            runCatching { context.applicationContext.stopService(Intent(context.applicationContext, HeadsetWatchService::class.java)) }
        }
    }

    override fun onCreate() {
        super.onCreate()
        runCatching { HeadsetAutoPlayMonitor.start(this) }
            .onFailure { android.util.Log.w("TubeFlow-autoload", "monitor gagal dipasang: ${it.javaClass.simpleName}") }
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Auto-play headset", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Menjaga TubeFlow siap memutar musik saat headset tersambung."
                setShowBadge(false)
            },
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val open = AppIntents.pending(this, AppDestination.PLAYER)
        startForeground(
            NOTIFICATION_ID,
            Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_playback)
                .setContentTitle("Auto-play headset siap")
                .setContentText("Musik diputar otomatis saat headset tersambung.")
                .setContentIntent(open)
                .setOngoing(true)
                .build(),
        )
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
