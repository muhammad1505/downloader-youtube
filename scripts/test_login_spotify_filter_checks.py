"""Pemeriksaan Tahap 5 poin 22-24: peringatan login, simpan hasil cocok Spotify, batas filter."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parent.parent
UI = ROOT / "app/src/main/java/id/local/tubeflow/ui"
CORE = ROOT / "app/src/main/java/id/local/tubeflow/core"


class LoginWarningTest(unittest.TestCase):
    def setUp(self):
        self.source = (UI / "BstationLoginDialog.kt").read_text(encoding="utf-8")

    def test_youtube_login_requires_confirmation_with_risk_warning(self):
        self.assertIn("var confirmed by remember { mutableStateOf(provider != LoginProvider.YOUTUBE) }", self.source)
        self.assertIn("Peringatan risiko akun", self.source)
        self.assertIn("diblokir sementara atau permanen", self.source)
        self.assertIn("akun cadangan", self.source)
        self.assertIn("Saya mengerti, lanjutkan", self.source)
        self.assertIn("Button(onClick = { confirmed = true })", self.source)

    def test_webview_only_loads_after_confirmation(self):
        warning = self.source.index("if (!confirmed)")
        webview = self.source.index("else Column")
        self.assertLess(warning, webview)
        self.assertIn("LaunchedEffect(confirmed)", self.source)
        self.assertIn("if (!confirmed) return@LaunchedEffect", self.source)
        self.assertIn("if (!confirmed) onDismiss()", self.source)


class SpotifyMatchPersistenceTest(unittest.TestCase):
    def test_cache_helpers_are_defined(self):
        spotify = (CORE / "Spotify.kt").read_text(encoding="utf-8")
        self.assertIn("fun readMatchCache(directory: File, collection: SpotifyCollection", spotify)
        self.assertIn("fun writeMatchCache(directory: File, collection: SpotifyCollection", spotify)
        self.assertIn('-matches.json', spotify)
        self.assertIn("fun videoToJson", spotify)
        self.assertIn("fun videoFromJson", spotify)

    def test_collection_loads_cached_matches_and_saves_each_track(self):
        view_model = (CORE / "DownloadViewModel.kt").read_text(encoding="utf-8")
        inspect = view_model[view_model.index("fun inspectSpotifyCollection"):view_model.index("fun clearSpotifyCollection")]
        self.assertIn("Spotify.readMatchCache", inspect)
        self.assertIn("matches=saved?.matches.orEmpty()", inspect)
        self.assertIn("failures=saved?.failures.orEmpty()", inspect)
        matching = view_model[view_model.index("fun matchSpotifyTracks"):view_model.index("fun cancelSpotifyMatch")]
        self.assertIn("Spotify.writeMatchCache", matching)
        save = matching.index("Spotify.writeMatchCache")
        state_update = matching.index("_spotifyCollection.value=current.copy")
        loop_end = matching.rindex("} catch(cancelled: CancellationException)")
        self.assertLess(state_update, save)
        self.assertLess(save, loop_end)
        self.assertIn("matched.toMap()", matching[save - 120:save + 120])

    def test_kotlin_round_trip_test_exists(self):
        test = (ROOT / "app/src/test/java/id/local/tubeflow/core/SpotifyMatchCacheTest.kt").read_text(encoding="utf-8")
        self.assertIn("writesAndReadsMatchesAndFailures", test)
        self.assertIn("ignoresUnknownTracksAndExpiresOldCache", test)


class FilterLimitNoticeTest(unittest.TestCase):
    def test_dao_exposes_totals(self):
        dao = (CORE / "SmartMedia.kt").read_text(encoding="utf-8")
        self.assertIn("fun foldersTotal(): Flow<Int>", dao)
        self.assertIn("fun artistsTotal(): Flow<Int>", dao)
        self.assertIn("fun albumsTotal(): Flow<Int>", dao)
        self.assertIn("COUNT(DISTINCT folder)", dao)
        self.assertIn("COUNT(DISTINCT artist)", dao)
        self.assertIn("COUNT(DISTINCT album)", dao)

    def test_view_model_and_screen_show_truncation_notice(self):
        view_model = (CORE / "MediaLibraryViewModel.kt").read_text(encoding="utf-8")
        for name in ("foldersTotal", "artistsTotal", "albumsTotal"):
            self.assertIn(f"val {name} = dao.{name}()", view_model)
        screen = (UI / "MediaLibraryScreen.kt").read_text(encoding="utf-8")
        self.assertIn("val foldersTotal by model.foldersTotal.collectAsStateWithLifecycle()", screen)
        self.assertIn("val artistsTotal by model.artistsTotal.collectAsStateWithLifecycle()", screen)
        self.assertIn("val albumsTotal by model.albumsTotal.collectAsStateWithLifecycle()", screen)
        for condition in ("foldersTotal > folders.size", "artistsTotal > artists.size", "albumsTotal > albums.size"):
            self.assertIn(condition, screen)
        self.assertIn("folder pertama di pilihan ini", screen)
        self.assertIn("artis pertama di pilihan ini", screen)
        self.assertIn("album pertama di pilihan ini", screen)


if __name__ == "__main__":
    unittest.main()
