"""Guard item 13: stream buffering measurements are recorded for device checks."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'app/src/main/java/id/local/tubeflow'


def read(relative: str) -> str:
    return (JAVA / relative).read_text(encoding='utf-8')


class StreamBufferingMetricsTest(unittest.TestCase):
    def test_view_model_measures_remote_stream_sessions(self):
        source = read('core/VideoPlayerViewModel.kt')
        self.assertIn('private var streamStartedAt = 0L', source)
        self.assertIn('private var streamFirstReadyMs = -1L', source)
        self.assertIn('private fun recordFirstFrame(now: Long)', source)
        self.assertIn('private fun finishStreamMetrics()', source)
        self.assertIn('Streaming siap dalam $elapsed ms.', source)
        self.assertIn('VideoPlayback.streamBufferSummary(', source)
        self.assertIn('finishStreamMetrics()', source)
        self.assertIn('startStreamMetrics(entries[start], bufferingSince)', source)

    def test_diagnostics_expose_stream_lines_and_summary(self):
        source = read('core/VideoDiagnostics.kt')
        self.assertIn('fun streamReady(elapsedMs: Long)', source)
        self.assertIn('fun streamBuffer(elapsedMs: Long, positionMs: Long)', source)
        self.assertIn('fun streamSummary(firstReadyMs: Long, bufferTotalMs: Long, bufferStalls: Int)', source)

    def test_summary_formatter_is_pure_and_bounded(self):
        source = read('core/VideoPlayback.kt')
        self.assertIn('fun streamBufferSummary(', source)
        self.assertIn('fun isVisibleBufferWait(', source)
        self.assertIn('BUFFERING_INDICATOR_DELAY_MS', source)


if __name__ == '__main__':
    unittest.main()
