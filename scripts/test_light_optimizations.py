"""Guard the lightweight stability and performance fixes (items 14-17)."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'app/src/main/java/id/local/tubeflow'


def read(relative: str) -> str:
    return (JAVA / relative).read_text(encoding='utf-8')


class LightOptimizationsTest(unittest.TestCase):
    def test_root_ui_no_longer_reads_playback_position_directly(self):
        source = read('ui/TubeFlowApp.kt')
        self.assertNotIn('val playback by player.state.collectAsStateWithLifecycle()', source)
        self.assertIn('derivedStateOf { playbackState.value.track }', source)
        self.assertIn('MiniPlayerHost(playbackState', source)
        self.assertIn('FullPlayerHost(playbackState', source)

    def test_stale_cookie_files_are_cleaned_on_engine_start(self):
        source = read('core/Engine.kt')
        self.assertIn('cleanupStaleCookies(context)', source)
        self.assertIn('tubeflow-youtube-cookies-', source)
        self.assertIn('tubeflow-cookies-', source)

    def test_new_downloads_wait_for_running_karaoke(self):
        worker = read('core/DownloadWorker.kt')
        karaoke = read('core/KaraokeWorker.kt')
        self.assertIn('awaitKaraoke()', worker)
        self.assertIn('KaraokeWorker.processing', worker)
        self.assertIn('processing = true', karaoke)
        self.assertIn('processing = false', karaoke)

    def test_login_sessions_load_off_main_thread(self):
        source = read('MainActivity.kt')
        self.assertIn('lifecycleScope.launch(Dispatchers.IO)', source)
        self.assertNotIn('BstationAuth.load(this)', source)
        self.assertNotIn('YouTubeAuth.load(this)', source)


    def test_queue_queries_and_slot_signal_are_lightweight(self):
        dao = read('core/Models.kt')
        view_model = read('core/DownloadViewModel.kt')
        worker = read('core/DownloadWorker.kt')
        gradle = (ROOT / 'app/build.gradle.kts').read_text(encoding='utf-8')
        self.assertIn('fun observeCompleted()', dao)
        self.assertIn('fun observeMissingPlatform()', dao)
        self.assertIn('suspend fun pending()', dao)
        self.assertIn('dao.pending()', view_model)
        self.assertIn('slotWaiters', worker)
        self.assertIn('CompletableDeferred<Unit>', worker)
        self.assertIn('dex { useLegacyPackaging = false }', gradle)


if __name__ == '__main__':
    unittest.main()
