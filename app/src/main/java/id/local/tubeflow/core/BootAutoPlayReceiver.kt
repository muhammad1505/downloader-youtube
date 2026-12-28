package id.local.tubeflow.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Memulai kembali pemantau headset setelah perangkat menyala atau aplikasi selesai di-update.
 * `ACTION_BOOT_COMPLETED` dan `ACTION_MY_PACKAGE_REPLACED` termasuk pengecualian broadcast yang
 * dapat membangunkan proses, sehingga receiver di manifest tetap menerimanya; pemantauan sendiri
 * baru berjalan setelah [HeadsetWatchService] aktif.
 */
class BootAutoPlayReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (SettingsStore.autoPlayHeadsetEnabled(context) && SettingsStore.headsetWatchEnabled(context)) {
            HeadsetWatchService.start(context)
        }
    }
}
