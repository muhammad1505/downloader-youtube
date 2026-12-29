"""Guard item 34: jalur putar cepat NewPipeExtractor dan tap hasil pencarian langsung memutar."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "app/src/main/java/id/local/tubeflow"
TESTS = ROOT / "app/src/test/java/id/local/tubeflow"
ASSETS = ROOT / "app/src/main/assets"


def read(base: Path, relative: str) -> str:
    return (base / relative).read_text(encoding="utf-8")


class NewPipeStreamTest(unittest.TestCase):
    def test_dependency_desugaring_and_jitpack_are_pinned(self):
        gradle = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
        self.assertIn('com.github.teamnewpipe:NewPipeExtractor:v0.27.2', gradle)
        self.assertIn('exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib")', gradle)
        self.assertIn("isCoreLibraryDesugaringEnabled = true", gradle)
        self.assertIn('coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")', gradle)
        settings = (ROOT / "settings.gradle.kts").read_text(encoding="utf-8")
        self.assertIn('url = uri("https://jitpack.io")', settings)
        self.assertIn('includeGroup("com.github.teamnewpipe")', settings)
        self.assertIn('includeGroup("com.github.TeamNewPipe")', settings)

    def test_release_keeps_rhino_and_protobuf_rules(self):
        proguard = (ROOT / "app/proguard-rules.pro").read_text(encoding="utf-8")
        self.assertIn("-keep class org.mozilla.javascript.** { *; }", proguard)
        self.assertIn("-keep class org.mozilla.classfile.ClassFileWriter", proguard)
        self.assertIn("-dontwarn org.mozilla.javascript.tools.**", proguard)
        self.assertIn("com.google.protobuf.GeneratedMessageLite", proguard)
        # Seluruh ekstraktor NewPipe dipertahankan agar nama kelas, metode, dan galat tidak diubah R8.
        self.assertIn("-keep class org.schabi.newpipe.extractor.** { *; }", proguard)
        self.assertIn("-keep class com.grack.nanojson.** { *; }", proguard)

    def test_extractor_is_only_used_for_supported_platforms(self):
        resolver = read(JAVA, "core/NewPipeStream.kt")
        self.assertIn('"youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "youtu.be"', resolver)
        self.assertNotIn('"soundcloud.com"', resolver)
        self.assertNotIn('"bandcamp.com"', resolver)
        self.assertIn("fun supports(url: String): Boolean", resolver)
        self.assertIn("StreamInfo.getInfo(trimmed)", resolver)
        self.assertIn("StreamRules.choose(", resolver)
        self.assertIn("DeliveryMethod.PROGRESSIVE_HTTP", resolver)
        self.assertIn("AudioTrackType.ORIGINAL", resolver)
        self.assertIn("NewPipe.init(HttpDownloader", resolver)
        self.assertIn("HttpURLConnection", resolver)
        self.assertIn("ReCaptchaException", resolver)
        self.assertIn("catch (cancelled: CancellationException)", resolver)

    def test_streaming_rules_cover_quality_codec_live_and_https(self):
        rules = read(JAVA, "core/StreamRules.kt")
        self.assertIn("const val MAX_HEIGHT = 720", rules)
        self.assertIn("fun parseHeight(resolution: String): Int", rules)
        self.assertIn("StreamPlan.Direct", rules)
        self.assertIn("StreamPlan.Hls", rules)
        self.assertIn("if (live) return hls?.let { StreamPlan.Hls(it) }", rules)
        self.assertIn("isH264", rules)
        self.assertIn("isAac", rules)
        self.assertIn("originalAudio", rules)
        self.assertIn("startsWith(\"https://\")", rules)
        kotlin = read(TESTS, "core/StreamRulesTest.kt")
        self.assertIn("class StreamRulesTest", kotlin)
        self.assertIn("dashPairPrefersAacOriginalTrackWithin720p", kotlin)
        self.assertIn("liveStreamUsesHttpsHlsOnly", kotlin)

    def test_engine_tries_newpipe_first_with_hints_and_ytdlp_fallback(self):
        engine = read(JAVA, "core/Engine.kt")
        stream = engine[engine.index("suspend fun streamTarget("):engine.index("private fun streamHeaders(")]
        self.assertIn("val fast = NewPipeStream.resolve(trimmed)", stream)
        self.assertLess(stream.index("NewPipeStream.resolve(trimmed)"), stream.index("initialize(context)"))
        self.assertIn("titleHint", stream)
        self.assertIn("durationHintMs", stream)
        self.assertIn("YouTubeInspection.FAST_PATH_ARGUMENT", stream)
        view_model = read(JAVA, "core/DownloadViewModel.kt")
        self.assertIn("titleHint=result.title", view_model)
        self.assertIn("durationHintMs=result.durationSeconds.coerceAtLeast(0L)*1000L", view_model)

    def test_search_row_tap_plays_but_menu_keeps_download_and_format(self):
        screen = read(JAVA, "ui/SearchScreen.kt")
        self.assertIn(".clickable { onPlay(result) }", screen)
        self.assertNotIn(".clickable { onPick(result.url) }", screen)
        menu = screen[screen.index("DropdownMenu(expanded = menuOpen"):]
        self.assertIn("onPlay(result)", menu)
        self.assertIn("onDownload(result, MediaMode.VIDEO)", menu)
        self.assertIn("onDownload(result, MediaMode.AUDIO)", menu)
        self.assertIn("onPick(result.url)", menu)
        self.assertIn("Ketuk hasil untuk memutar langsung", screen)
        app = read(JAVA, "ui/TubeFlowApp.kt")
        self.assertIn("hasil yang diketuk langsung diputar lewat jalur streaming", app)

    def test_youtube_search_uses_newpipe_before_ytdlp(self):
        resolver = read(JAVA, "core/NewPipeStream.kt")
        self.assertIn('Localization("id", "ID")', resolver)
        self.assertIn("suspend fun search(query: String, platform: SearchPlatform, limit: Int): List<VideoMetadata>?", resolver)
        self.assertIn('ServiceList.YouTube.getSearchExtractor(query, listOf(filter), "")', resolver)
        self.assertIn('SearchPlatform.YOUTUBE -> "videos"', resolver)
        self.assertIn('SearchPlatform.YOUTUBE_MUSIC -> "music_songs"', resolver)
        engine = read(JAVA, "core/Engine.kt")
        search = engine[engine.index("suspend fun search("):engine.index("suspend fun streamTarget(")]
        self.assertIn("NewPipeStream.search(trimmed, platform, limit)", search)
        self.assertLess(search.index("NewPipeStream.search(trimmed, platform, limit)"), search.index("initialize(context)"))
        self.assertIn("searchCache.put(target, results)", search)

    def test_newpipe_falls_back_to_ios_producer_on_unplayable(self):
        resolver = read(JAVA, "core/NewPipeStream.kt")
        self.assertIn("ContentNotAvailableException", resolver)
        self.assertIn("resolveIosProducer", resolver)
        self.assertIn('client.clientInfo.clientName = "IOS_PRODUCER"', resolver)
        self.assertIn("getVisitorDataFromInnertube", resolver)
        self.assertIn("private fun iosProducerBody(", resolver)
        self.assertIn("internal fun iosProducerTarget(json: JSONObject, sourceUrl: String): StreamTarget?", resolver)
        self.assertIn("com.google.ios.youtubeproducer/0.147.945", resolver)
        kotlin = read(TESTS, "core/NewPipeIosProducerTest.kt")
        self.assertIn("class NewPipeIosProducerTest", kotlin)

    def test_newpipe_notice_and_license_are_bundled(self):
        notice = read(ASSETS, "notices/NEWPIPE_EXTRACTOR_NOTICE.txt")
        self.assertIn("NewPipeExtractor v0.27.2", notice)
        self.assertIn("GNU General Public License v3.0", notice)
        license_text = read(ASSETS, "notices/NEWPIPE_EXTRACTOR_GPLv3.txt")
        self.assertIn("GNU GENERAL PUBLIC LICENSE", license_text)


if __name__ == "__main__":
    unittest.main()
