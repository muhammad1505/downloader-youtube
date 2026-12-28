"""Pemeriksaan Tahap 5 poin 25-28: tombol utama auto-play, audio lain, update, sub-opsi."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parent.parent
CORE = ROOT / "app/src/main/java/id/local/tubeflow/core"
UI = ROOT / "app/src/main/java/id/local/tubeflow/ui"


class AutoPlayMainToggleTest(unittest.TestCase):
    def setUp(self):
        self.store = (CORE / "SettingsStore.kt").read_text(encoding="utf-8")
        self.service = (CORE / "PlaybackService.kt").read_text(encoding="utf-8")

    def test_main_toggle_defaults_on_and_persists(self):
        self.assertIn("var autoPlayHeadset by mutableStateOf(true)", self.store)
        self.assertIn('.getBoolean("autoplay_headset", true)', self.store)
        self.assertIn('putBoolean("autoplay_headset", enabled)', self.store)
        self.assertIn('autoPlayHeadset = prefs.getBoolean("autoplay_headset", true)', self.store)

    def test_request_auto_play_checks_main_toggle_before_starting(self):
        start = self.service.index("fun requestAutoPlay(context: Context)")
        end = self.service.index("private fun showAutoPlayRetry", start)
        body = self.service[start:end]
        self.assertIn("if (!SettingsStore.autoPlayHeadsetEnabled(context))", body)
        self.assertLess(body.index("autoPlayHeadsetEnabled"), body.index("startForegroundService"))

    def test_main_toggle_controls_headset_watch_service(self):
        start = self.store.index("fun setAutoPlayHeadset(context: Context, enabled: Boolean)")
        end = self.store.index("var headsetWatch by mutableStateOf", start)
        body = self.store[start:end]
        self.assertIn("if (!enabled) HeadsetWatchService.stop(context)", body)
        self.assertIn("else if (headsetWatchEnabled(context)) HeadsetWatchService.start(context)", body)
        watch_start = self.store.index("fun setHeadsetWatch(context: Context, enabled: Boolean)")
        watch_end = self.store.index("/** Tahan notifikasi aplikasi lain", watch_start)
        watch = self.store[watch_start:watch_end]
        self.assertIn("enabled && autoPlayHeadsetEnabled(context)", watch)


class AutoPlaySafetyTest(unittest.TestCase):
    def test_resume_for_connected_device_skips_when_other_audio_active(self):
        player = (CORE / "PlayerViewModel.kt").read_text(encoding="utf-8")
        start = player.index("internal suspend fun resumeForConnectedDevice()")
        end = player.index("private suspend fun tryResumeForConnectedDevice", start)
        body = player[start:end]
        self.assertIn("if (otherAudioActive())", body)
        self.assertIn("Auto-play dilewati: audio lain sedang aktif.", body)
        self.assertLess(body.index("otherAudioActive()"), body.index("availableAudio()"))

    def test_boot_receiver_handles_package_replaced(self):
        receiver = (CORE / "BootAutoPlayReceiver.kt").read_text(encoding="utf-8")
        self.assertIn("Intent.ACTION_BOOT_COMPLETED", receiver)
        self.assertIn("Intent.ACTION_MY_PACKAGE_REPLACED", receiver)
        self.assertIn("action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED", receiver)
        self.assertIn("SettingsStore.autoPlayHeadsetEnabled(context) && SettingsStore.headsetWatchEnabled(context)", receiver)

    def test_application_only_starts_watch_when_main_toggle_on(self):
        application = (ROOT / "app/src/main/java/id/local/tubeflow/TubeFlowApplication.kt").read_text(encoding="utf-8")
        self.assertIn("SettingsStore.autoPlayHeadsetEnabled(this) && SettingsStore.headsetWatchEnabled(this)", application)


class AutoPlaySettingsUiTest(unittest.TestCase):
    def test_main_toggle_contains_closed_app_sub_option_and_battery_link(self):
        screen = (UI / "SettingsScreen.kt").read_text(encoding="utf-8")
        start = screen.index('ToggleRow(\n                title = "Auto-play headset & Bluetooth"')
        end = screen.index("HorizontalDivider()", start)
        block = screen[start:end]
        self.assertIn("checked = SettingsStore.autoPlayHeadset", block)
        self.assertIn("SettingsStore.setAutoPlayHeadset(context, it)", block)
        self.assertIn("if (SettingsStore.autoPlayHeadset)", block)
        self.assertIn("checked = SettingsStore.headsetWatch", block)
        self.assertIn("SettingsStore.setHeadsetWatch(context, it)", block)
        self.assertIn('ActionButton(\n                    "Atur baterai & autostart"', block)
        self.assertIn('onSection("battery")', block)


if __name__ == "__main__":
    unittest.main()
