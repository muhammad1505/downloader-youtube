"""Pemeriksaan statis dan perilaku cache player yt-dlp pada bootstrap (Tahap 5 poin 19)."""
import ast
import json
from pathlib import Path
import tempfile
import time
import unittest

ROOT = Path(__file__).resolve().parent.parent
BOOTSTRAP = ROOT / "app/src/main/assets/engine-bootstrap.py"
COPY = ROOT / "scripts/engine_bootstrap.py"
ENGINE_KT = ROOT / "app/src/main/java/id/local/tubeflow/core/Engine.kt"
CACHE_BUDGET = ROOT / "app/src/main/java/id/local/tubeflow/core/CacheBudget.kt"


class BootstrapPlayerCacheTest(unittest.TestCase):
    def setUp(self):
        self.source = BOOTSTRAP.read_text(encoding="utf-8")
        self.tree = ast.parse(self.source)
        self.functions = {
            node.name: node for node in self.tree.body if isinstance(node, ast.FunctionDef)
        }

    def load_prune(self):
        namespace = {"Path": Path, "time": time, "os": __import__("os")}
        for name, value in {
            "PLAYER_CACHE_MAX_BYTES": 8 * 1024 * 1024,
            "PLAYER_CACHE_MAX_FILES": 4,
            "PLAYER_CACHE_MAX_AGE_SECONDS": 7 * 24 * 60 * 60,
        }.items():
            node = next(
                item for item in self.tree.body
                if isinstance(item, ast.Assign)
                and any(isinstance(target, ast.Name) and target.id == name for target in item.targets)
            )
            namespace[name] = eval(compile(ast.Expression(node.value), str(BOOTSTRAP), "eval"), {"__builtins__": {}})
        module = ast.Module(
            body=[self.functions["prune_player_cache"], self.functions["cache_directory"]],
            type_ignores=[],
        )
        exec(compile(module, str(BOOTSTRAP), "exec"), namespace)
        return namespace

    def test_assets_copy_is_identical(self):
        self.assertEqual(BOOTSTRAP.read_bytes(), COPY.read_bytes())

    def test_enable_uses_fail_soft_hasattr_guard(self):
        enable = self.functions["enable_preprocessed_player_cache"]
        source = ast.get_source_segment(self.source, enable)
        self.assertIn("from yt_dlp.extractor.youtube.jsc._builtin import ejs", source)
        self.assertIn("except Exception", source)
        self.assertIn("return False", source)
        self.assertIn("hasattr(value, '_ENABLE_PREPROCESSED_PLAYER_CACHE')", source)
        self.assertIn("_ENABLE_PREPROCESSED_PLAYER_CACHE = True", source)
        self.assertNotIn("_ENABLE_PREPROCESSED_PLAYER_CACHE = ", source.split("def enable_preprocessed_player_cache")[0])

    def test_run_enables_cache_and_prunes_before_and_after(self):
        run_source = ast.get_source_segment(self.source, self.functions["run"])
        self.assertIn("enable_preprocessed_player_cache()", run_source)
        self.assertIn("prune_player_cache(cache_root)", run_source)
        self.assertGreaterEqual(run_source.count("prune_player_cache(cache_root)"), 2)
        self.assertLess(
            run_source.index("sys.path.insert(0, str(original))"),
            run_source.index("enable_preprocessed_player_cache()"),
        )

    def test_cache_directory_parses_both_option_forms(self):
        namespace = self.load_prune()
        self.assertEqual(
            namespace["cache_directory"](["--cache-dir", "/tmp/cache", "--version"]),
            Path("/tmp/cache"),
        )
        self.assertEqual(
            namespace["cache_directory"](["--cache-dir=/tmp/cache2", "--version"]),
            Path("/tmp/cache2"),
        )
        self.assertIsNone(namespace["cache_directory"](["--version"]))

    def test_prune_bounds_file_count_age_and_size(self):
        namespace = self.load_prune()
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            section = root / "challenge-solver"
            section.mkdir()
            now = time.time()
            files = []
            for index in range(6):
                path = section / f"player,{index}.json"
                path.write_bytes(b"x" * 10)
                stamp = now - index * 60
                os = __import__("os")
                os.utime(path, (stamp, stamp))
                files.append(path)
            stale = section / "player,stale.json"
            stale.write_bytes(b"x" * 10)
            old_stamp = now - namespace["PLAYER_CACHE_MAX_AGE_SECONDS"] - 60
            __import__("os").utime(stale, (old_stamp, old_stamp))
            other = section / "other-file.json"
            other.write_bytes(b"x" * 10)
            namespace["prune_player_cache"](root, now=now)
            remaining = sorted(section.glob("player,*"))
            self.assertEqual(4, len(remaining))
            self.assertFalse(stale.exists())
            self.assertTrue(other.exists())
            for path in files[:4]:
                self.assertTrue(path.exists())
            for path in files[4:]:
                self.assertFalse(path.exists())

    def test_prune_bounds_total_bytes(self):
        namespace = self.load_prune()
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            section = root / "challenge-solver"
            section.mkdir()
            now = time.time()
            newest = section / "player,new.json"
            newest.write_bytes(b"x" * 20)
            older = section / "player,old.json"
            older.write_bytes(b"x" * 20)
            os = __import__("os")
            os.utime(newest, (now, now))
            os.utime(older, (now - 60, now - 60))
            namespace["PLAYER_CACHE_MAX_BYTES"] = 25
            namespace["prune_player_cache"](root, now=now)
            self.assertTrue(newest.exists())
            self.assertFalse(older.exists())

    def test_engine_bounds_extractor_cache_directory(self):
        engine = ENGINE_KT.read_text(encoding="utf-8")
        self.assertIn("CacheBudget.trim(extractorCache, CacheBudget.EXTRACTOR_CACHE_BYTES)", engine)
        budget = CACHE_BUDGET.read_text(encoding="utf-8")
        self.assertIn("EXTRACTOR_CACHE_BYTES = 32L * 1024 * 1024", budget)
        self.assertIn("fun trim(directory: File, maxBytes: Long): Long", budget)

    def test_extraction_duration_is_logged(self):
        download = (ROOT / "app/src/main/java/id/local/tubeflow/core/DownloadViewModel.kt").read_text(encoding="utf-8")
        self.assertIn("Pemeriksaan tautan video selesai dalam", download)
        self.assertIn("Pemutaran langsung disiapkan (${SourcePlatforms.fromUrl(result.url).label}) dalam", download)


class EngineCompatibilityProbeTest(unittest.TestCase):
    def setUp(self):
        self.engine = (ROOT / "app/src/main/java/id/local/tubeflow/core/Engine.kt").read_text(encoding="utf-8")
        self.updater = (ROOT / "app/src/main/java/id/local/tubeflow/core/EngineUpdater.kt").read_text(encoding="utf-8")

    def test_probe_runs_version_with_every_feature_flag(self):
        start = self.engine.index("private suspend fun verifyEngineCompatibility()")
        end = self.engine.index("\n }", start) + 3
        body = self.engine[start:end]
        for flag in (
            "--tubeflow-compress-cover",
            "--tubeflow-mix-snapshot",
            "--tubeflow-validate-resume",
            "--tubeflow-optional-audio",
            "--version",
        ):
            self.assertIn(f'addOption("{flag}")', body)
        self.assertIn("execute(request", body)

    def test_activation_probes_and_restores_previous_engine_on_failure(self):
        start = self.engine.index("suspend fun activateStoredEngine")
        end = self.engine.index("private suspend fun verifyEngineCompatibility", start)
        body = self.engine[start:end]
        self.assertIn("installEngineFile(context, force = true)", body)
        self.assertIn("verifyEngineCompatibility()", body)
        self.assertIn("yt-dlp.previous", body)
        self.assertIn("EngineUpdater.atomicReplace(previous, target)", body)
        self.assertIn("Mesin media baru gagal uji kompatibilitas; mesin sebelumnya dipakai kembali.", body)
        self.assertIn("installBootstrap(context)", body)
        self.assertIn("installThreadsPlugin(context)", body)

    def test_failed_probe_removes_new_worker_file_only_after_restore(self):
        start = self.engine.index("suspend fun activateStoredEngine")
        end = self.engine.index("private suspend fun verifyEngineCompatibility", start)
        body = self.engine[start:end]
        failure = body.index("catch (error: Throwable)")
        self.assertIn("previous.delete()", body[failure:])

    def test_updater_restores_previous_manifest_and_reactivates(self):
        start = self.updater.index("val manifestFile = manifestFile(app)")
        end = self.updater.index("removeOldBinaries", start)
        body = self.updater[start:end]
        self.assertIn("previousManifest", body)
        self.assertIn("atomicReplace(temporary, manifestFile)", body)
        self.assertIn("Files.deleteIfExists(manifestFile.toPath())", body)
        self.assertIn("Engine.activateStoredEngine(app)", body[body.index("catch (error: Throwable)"):])
        self.assertIn("Engine lama tetap dipakai.", body)


if __name__ == "__main__":
    unittest.main()
