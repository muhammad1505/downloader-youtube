"""Guard item 29: detail YouTube tanpa login memakai jalur cepat visionos dengan fallback."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'app/src/main/java/id/local/tubeflow'
TESTS = ROOT / 'app/src/test/java/id/local/tubeflow'


def read(base: Path, relative: str) -> str:
    return (base / relative).read_text(encoding='utf-8')


class YouTubeVisionosInspectionTest(unittest.TestCase):
    def test_fast_path_and_completeness_helper(self):
        source = read(JAVA, 'core/YouTubeInspection.kt')
        self.assertIn('FAST_PATH_ARGUMENT = "youtube:player_client=visionos"', source)
        self.assertIn('fun shouldTryFastPath(url: String, hasCookies: Boolean)', source)
        self.assertIn('!hasCookies && isYouTubeUrl(url)', source)
        self.assertIn('fun isCompleteDump(json: JSONObject)', source)
        self.assertIn('optJSONObject("subtitles")', source)
        self.assertIn('optJSONObject("automatic_captions")', source)
        self.assertIn('optJSONArray("formats")', source)
        self.assertIn('format.optInt("height", 0) > 0', source)

    def test_dump_info_tries_visionos_then_fresh_standard_request(self):
        source = read(JAVA, 'core/Engine.kt')
        dump = source[source.index('private suspend fun dumpInfo'):source.index('suspend fun inspect(')]
        self.assertIn('YouTubeInspection.shouldTryFastPath(url, hasYouTubeSession)', dump)
        self.assertIn('freshRequest(YouTubeInspection.FAST_PATH_ARGUMENT)', dump)
        self.assertIn('freshRequest()', dump)
        self.assertIn('YouTubeInspection.isCompleteDump(fast)', dump)
        self.assertIn('request.addOption("--extractor-args", extractorArgs)', dump)
        self.assertIn('catch (cancelled: CancellationException)', dump)
        self.assertLess(dump.index('freshRequest(YouTubeInspection.FAST_PATH_ARGUMENT)'), dump.index('freshRequest()'))
        self.assertLess(dump.index('cache.readDump(url)'), dump.index('freshRequest('))
        self.assertLess(dump.index('freshRequest()'), dump.index('cache.writeDump(url, json)'))

    def test_visionos_skipped_when_logged_in(self):
        source = read(JAVA, 'core/Engine.kt')
        dump = source[source.index('private suspend fun dumpInfo'):source.index('suspend fun inspect(')]
        self.assertIn('val cookies = cookieFile(context, url)', dump)
        self.assertIn('YouTubeAuth.isSignedIn(context)', dump)
        self.assertIn('execute(freshRequest(), id, cookies)', dump)

    def test_kotlin_regression_covers_completeness_fallback(self):
        source = read(TESTS, 'core/YouTubeInspectionTest.kt')
        self.assertIn('shouldTryFastPath(url, hasCookies = true)', source)
        self.assertIn('isCompleteDump(dump(formats = null))', source)
        self.assertIn('isCompleteDump(dump(subtitles = null))', source)
        self.assertIn('meta.resolutions.map { it.height }', source)
        self.assertIn('SourceMetadata.subtitleLangs(json)', source)


if __name__ == '__main__':
    unittest.main()
