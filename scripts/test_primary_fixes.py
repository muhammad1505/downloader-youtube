"""Guard the main bug fixes: live rejection, update checksum, remote stall handling."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'app/src/main/java/id/local/tubeflow'


def read(relative: str) -> str:
    return (JAVA / relative).read_text(encoding='utf-8')


class PrimaryFixesTest(unittest.TestCase):
    def test_inspection_rejects_live_streams_before_engine_download(self):
        engine = read('core/Engine.kt')
        self.assertIn('require(!SourceMetadata.isLive(json))', engine)
        metadata = read('core/SourceMetadata.kt')
        self.assertIn('is_live', metadata)
        self.assertIn('is_upcoming', metadata)

    def test_updater_requires_checksum_and_checks_cancellation(self):
        update = read('core/AppUpdate.kt')
        self.assertIn('Checksum pembaruan tidak dapat diambil', update)
        self.assertNotIn('Rilis tanpa berkas checksum', update)
        self.assertIn('ensureActive()', update)
        self.assertIn('!actual.equals(expected', update)

    def test_remote_sources_do_not_trigger_decoder_stall_reopen(self):
        view_model = read('core/VideoPlayerViewModel.kt')
        playback = read('core/VideoPlayback.kt')
        self.assertIn('NETWORK_STALL_TIMEOUT_MS', playback)
        self.assertIn('shouldReportNetworkStall', playback)
        self.assertIn('remote: Boolean = false', playback)
        self.assertIn('if (remote)', view_model)
        self.assertIn('Jaringan lambat atau terputus', view_model)


    def test_streaming_supports_hls_and_safe_format_selector(self):
        gradle = (ROOT / 'app/build.gradle.kts').read_text(encoding='utf-8')
        self.assertIn('media3-exoplayer-hls', gradle)
        engine = read('core/Engine.kt')
        self.assertIn('"proto,res:720,vcodec:h264,acodec:aac"', engine)
        self.assertIn('"bv*+ba/b"', engine)

    def test_expired_stream_links_refresh_and_remote_resume_is_rejected(self):
        stream = read('core/StreamTarget.kt')
        view_model = read('core/VideoPlayerViewModel.kt')
        resume = read('core/VideoResumeStore.kt')
        playback = read('core/VideoPlayback.kt')
        self.assertIn('val sourceUrl: String? = null', stream)
        self.assertIn('isExpiredLink', view_model)
        self.assertIn('Engine.streamTarget(', view_model)
        self.assertIn('VideoPlayback.canRefreshStreamLink(linkRefreshCount)', view_model)
        self.assertIn('private fun refreshStreamLink(', view_model)
        self.assertIn('fun canRefreshStreamLink(', playback)
        self.assertIn('VideoPlayback.isRemote(uri)', resume)

    def test_manual_retry_fetches_a_fresh_stream_link(self):
        view_model = read('core/VideoPlayerViewModel.kt')
        retry = view_model[view_model.index('    fun retry() {'):view_model.index('    fun useSoftwareDecoder()')]
        self.assertIn('linkRefreshCount = 0', retry)
        self.assertIn('refreshStreamLink(entry, index, target,', retry)
        self.assertLess(retry.index('refreshStreamLink(entry, index, target,'), retry.index('needsDecoderRestart'))


if __name__ == '__main__':
    unittest.main()
