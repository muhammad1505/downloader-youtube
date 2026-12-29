"""Guard item 35: autoplay rekomendasi berikutnya untuk putar sekarang satu video."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "app/src/main/java/id/local/tubeflow"
TESTS = ROOT / "app/src/test/java/id/local/tubeflow"


def read(base: Path, relative: str) -> str:
    return (base / relative).read_text(encoding="utf-8")


class StreamRecommendationTest(unittest.TestCase):
    def test_newpipe_exposes_cached_related_videos(self):
        resolver = read(JAVA, "core/NewPipeStream.kt")
        self.assertIn("suspend fun related(url: String): List<VideoMetadata>?", resolver)
        self.assertIn("info.relatedItems.filterIsInstance<StreamInfoItem>()", resolver)
        self.assertIn("cacheRelated(trimmed, related)", resolver)
        self.assertIn("private fun cachedRelated(url: String)", resolver)
        self.assertIn("private fun StreamInfoItem.relatedMetadata()", resolver)
        self.assertIn("const val RELATED_TTL_MS = 5 * 60 * 1000L", resolver)

    def test_engine_recommends_next_without_starting_python(self):
        engine = read(JAVA, "core/Engine.kt")
        block = engine[engine.index("suspend fun recommendedNext("):engine.index("suspend fun streamTarget(")]
        self.assertIn("NewPipeStream.related(trimmed)", block)
        self.assertIn("StreamRecommendation.pick(related.orEmpty(), excluded)", block)
        self.assertIn("NewPipeStream.search(title, SearchPlatform.YOUTUBE, 10)", block)
        self.assertIn("NewPipeStream.resolve(candidate.url)", block)
        self.assertIn("streamCache.put(candidate.url.trim(), target)", block)
        self.assertIn("Rekomendasi berikutnya tidak tersedia.", block)
        self.assertNotIn("initialize(context)", block)
        self.assertNotIn("execute(", block)

    def test_player_prefetches_and_advances_only_when_repeat_is_off(self):
        player = read(JAVA, "core/VideoPlayerViewModel.kt")
        self.assertIn("import kotlinx.coroutines.CancellationException", player)
        self.assertIn("if (playbackState == Player.STATE_ENDED) maybeAutoplayNext()", player)
        self.assertIn("private fun scheduleNextRecommendation(entry: VideoEntry)", player)
        self.assertIn("Engine.recommendedNext(source, title, exclude)", player)
        self.assertIn("private fun maybeAutoplayNext()", player)
        self.assertIn("if (current.repeat != VideoRepeat.OFF || current.entries.size != 1) return", player)
        self.assertIn("private fun startRecommended(target: StreamTarget)", player)
        self.assertIn("_state.value.entry?.let(::scheduleNextRecommendation)", player)
        close = player[player.index("private fun closeInternal("):player.index("private fun scheduleNextRecommendation(")]
        self.assertIn("autoplayJob?.cancel()", close)
        self.assertIn("playedStreamUrls.clear()", close)

    def test_recommendation_picker_has_regressions(self):
        picker = read(JAVA, "core/StreamRecommendation.kt")
        self.assertIn("object StreamRecommendation", picker)
        self.assertIn("const val MAX_CANDIDATES = 8", picker)
        self.assertIn("fun pick(", picker)
        self.assertIn("Selection.validUrl(url)", picker)
        self.assertIn("Selection.videoId(url)", picker)
        kotlin = read(TESTS, "core/StreamRecommendationTest.kt")
        self.assertIn("class StreamRecommendationTest", kotlin)
        self.assertIn("pickSkipsAlreadyPlayedAcrossHostsAndKeepsOrder", kotlin)


if __name__ == "__main__":
    unittest.main()
