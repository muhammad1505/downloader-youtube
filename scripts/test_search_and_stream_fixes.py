"""Guard items 32-33: clear search button, search cache, and fast cached streaming."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "app/src/main/java/id/local/tubeflow"
TESTS = ROOT / "app/src/test/java/id/local/tubeflow"


def read(base: Path, relative: str) -> str:
    return (base / relative).read_text(encoding="utf-8")


class SearchAndStreamFixesTest(unittest.TestCase):
    def test_search_field_has_clear_button_and_stays_editable_while_busy(self):
        source = read(JAVA, "ui/SearchScreen.kt")
        field = source[source.index("OutlinedTextField("):source.index("ScrollRow {")]
        self.assertNotIn("enabled = !state.busy", field[:field.index("trailingIcon")])
        self.assertIn("if (keyword.isNotEmpty()) IconButton(onClick = { keyword = \"\" })", field)
        self.assertIn('Icon(Icons.Outlined.Close, "Hapus teks")', field)
        self.assertIn("TextButton(", field)
        self.assertIn("enabled = !state.busy && PlatformSearch.ready(keyword)", field)
        self.assertIn('Text("Cari")', field)

    def test_search_results_are_cached_briefly_before_starting_engine(self):
        engine = read(JAVA, "core/Engine.kt")
        search = engine[engine.index("suspend fun search("):engine.index("suspend fun streamTarget(")]
        self.assertIn("val target = PlatformSearch.target(platform, trimmed, limit)", search)
        self.assertIn("searchCache.get(target)?.let { return it }", search)
        self.assertIn("searchCache.put(target, results)", search)
        self.assertLess(search.index("searchCache.get(target)"), search.index("initialize(context)"))
        self.assertLess(search.index("searchCache.get(target)"), search.index("execute(request"))
        self.assertLess(search.index("execute(request"), search.index("searchCache.put(target, results)"))
        cache = read(JAVA, "core/SearchCache.kt")
        self.assertIn("const val MAX_AGE_MS = 5 * 60 * 1000L", cache)
        self.assertIn("maxEntries", cache)

    def test_stream_uses_fast_resolver_then_visionos_fallback_and_cache(self):
        engine = read(JAVA, "core/Engine.kt")
        stream = engine[engine.index("suspend fun streamTarget("):engine.index("private fun streamHeaders(")]
        self.assertIn("bypassCache: Boolean = false", stream)
        self.assertIn("titleHint: String = \"\"", stream)
        self.assertIn("durationHintMs: Long = 0L", stream)
        self.assertIn("if (!bypassCache) streamCache.get(trimmed)?.let { return it.selectQuality(qualityHeight) }", stream)
        self.assertIn("val fast = NewPipeStream.resolve(trimmed)", stream)
        self.assertLess(stream.index("streamCache.get(trimmed)"), stream.index("NewPipeStream.resolve(trimmed)"))
        self.assertLess(stream.index("NewPipeStream.resolve(trimmed)"), stream.index("initialize(context)"))
        self.assertIn("YouTubeInspection.shouldTryFastPath(url, hasYouTubeSession)", stream)
        self.assertIn("freshRequest(YouTubeInspection.FAST_PATH_ARGUMENT)", stream)
        self.assertIn("YouTubeInspection.isCompleteStreamDump(fast)", stream)
        self.assertIn("freshRequest()", stream)
        self.assertLess(stream.index("FAST_PATH_ARGUMENT"), stream.index("freshRequest(), id, cookies"))
        self.assertIn('addOption("-f", "bv*+ba/b")', stream)
        self.assertIn('.addOption("-S", "proto,res:720,vcodec:h264,acodec:aac")', stream)
        self.assertIn('request.addOption("--extractor-args", extractorArgs)', stream)
        self.assertIn("streamCache.put(trimmed, target)", stream)
        self.assertEqual(3, stream.count("streamCache.put(trimmed, target)"))
        refresh = read(JAVA, "core/VideoPlayerViewModel.kt")
        self.assertIn("bypassCache = true", refresh)

    def test_stream_cache_and_completeness_have_regressions(self):
        cache = read(JAVA, "core/StreamTargetCache.kt")
        self.assertIn("const val MAX_AGE_MS = 5 * 60 * 1000L", cache)
        self.assertIn("class StreamTargetCache(", cache)
        inspection = read(JAVA, "core/YouTubeInspection.kt")
        self.assertIn("fun isCompleteStreamDump(json: JSONObject)", inspection)
        self.assertIn('optJSONArray("requested_formats")', inspection)
        kotlin = read(TESTS, "core/YouTubeInspectionTest.kt")
        self.assertIn("completeStreamDumpNeedsDirectOrVideoAudioHttpsLinks", kotlin)
        self.assertIn("StreamTargetCache", read(TESTS, "core/StreamTargetCacheTest.kt"))
        self.assertIn("SearchCache", read(TESTS, "core/SearchCacheTest.kt"))


if __name__ == "__main__":
    unittest.main()
