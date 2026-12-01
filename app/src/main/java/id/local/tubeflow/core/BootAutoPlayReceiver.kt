package id.local.tubeflow.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Memulai kembali pemantau headset setelah perangkat menyala. `ACTION_BOOT_COMPLETED` termasuk
 * pengecualian broadcast implicit, jadi receiver di manifest tetap dapat membangunkan proses;
 * pemantauan sendiri baru berjalan setelah [HeadsetWatchService] aktif.
 */
class BootAutoPlayReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        if (SettingsStore.headsetWatchEnabled(context)) HeadsetWatchService.start(context)
    }
}
