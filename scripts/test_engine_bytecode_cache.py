"""Guard item 31: the verified engine zip gets precompiled into a separate cache directory."""
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest
import uuid
import zipfile

ROOT = Path(__file__).resolve().parent.parent
BOOTSTRAP = ROOT / "app/src/main/assets/engine-bootstrap.py"
COPY = ROOT / "scripts/engine_bootstrap.py"
ENGINE_KT = ROOT / "app/src/main/java/id/local/tubeflow/core/Engine.kt"


def load_bootstrap():
    import ast
    source = BOOTSTRAP.read_text(encoding="utf-8")
    tree = ast.parse(source)
    wanted = {
        "take_option", "engine_digest", "ready_bytecode_directory",
        "safe_member_path", "prune_bytecode_directories", "prepare_bytecode_cache",
    }
    functions = {node.name: node for node in tree.body if isinstance(node, ast.FunctionDef) and node.name in wanted}
    module = ast.Module(body=[functions[name] for name in sorted(functions)], type_ignores=[])
    namespace = {
        "Path": Path, "os": os, "re": __import__("re"), "shutil": shutil, "sys": sys,
        "tempfile": tempfile, "time": __import__("time"), "zipfile": zipfile,
        "json": json, "hashlib": hashlib, "BYTECODE_READY_MARKER": ".ready",
        "BYTECODE_FORMAT": 1,
    }
    exec(compile(module, str(BOOTSTRAP), "exec"), namespace)
    return namespace


def make_zip(path):
    with zipfile.ZipFile(path, "w") as archive:
        archive.writestr("__main__.py", "import sys\nimport yt_dlp\nprint('ran', yt_dlp.VALUE, yt_dlp.__file__)\n")
        archive.writestr("yt_dlp/__init__.py", "VALUE = 42\n")
        archive.writestr("yt_dlp/data.txt", "payload\n")
        archive.writestr("../escape.txt", "bad\n")


class EngineBytecodeCacheTest(unittest.TestCase):
    def setUp(self):
        self.namespace = load_bootstrap()
        self.temporary = tempfile.TemporaryDirectory()
        self.directory = Path(self.temporary.name)
        self.original = self.directory / "yt-dlp-original"
        make_zip(self.original)

    def tearDown(self):
        self.temporary.cleanup()

    def test_assets_bootstrap_copy_is_identical(self):
        self.assertEqual(BOOTSTRAP.read_bytes(), COPY.read_bytes())

    def test_prepare_compiles_into_separate_directory_and_keeps_original(self):
        before = hashlib.sha256(self.original.read_bytes()).hexdigest()
        root = self.directory / "bytecode"
        prepared = self.namespace["prepare_bytecode_cache"](self.original, root)
        self.assertIsNotNone(prepared)
        self.assertEqual(prepared, root / before)
        self.assertEqual(before, hashlib.sha256(self.original.read_bytes()).hexdigest())
        self.assertTrue((prepared / ".ready").is_file())
        self.assertTrue((prepared / "yt_dlp" / "__pycache__").is_dir())
        self.assertTrue(list((prepared / "yt_dlp" / "__pycache__").glob("__init__*.pyc")))
        self.assertTrue((prepared / "yt_dlp" / "data.txt").is_file())
        self.assertFalse((self.directory / "escape.txt").exists())
        self.assertEqual(prepared, self.namespace["ready_bytecode_directory"](self.original, root))
        self.assertEqual(prepared, self.namespace["prepare_bytecode_cache"](self.original, root))

    def test_missing_or_unknown_digest_falls_back_to_zip(self):
        root = self.directory / "bytecode"
        self.assertIsNone(self.namespace["ready_bytecode_directory"](self.original, root))
        self.assertIsNone(self.namespace["ready_bytecode_directory"](self.original, None))

    def test_compiled_directory_imports_before_original_zip(self):
        prepared = self.namespace["prepare_bytecode_cache"](self.original, self.directory / "bytecode")
        code = (
            "import sys, runpy\n"
            f"sys.path.insert(0, {str(self.original)!r})\n"
            f"sys.path.insert(0, {str(prepared)!r})\n"
            f"runpy.run_path({str(prepared / '__main__.py')!r}, run_name='__main__')\n"
        )
        result = subprocess.run([sys.executable, "-c", code], capture_output=True, text=True)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn(f"ran 42 {prepared / 'yt_dlp' / '__init__.py'}", result.stdout)

    def test_old_digest_directory_is_pruned(self):
        root = self.directory / "bytecode"
        old = root / ("0" * 64)
        old.mkdir(parents=True)
        (old / ".ready").write_text("old", encoding="utf-8")
        prepared = self.namespace["prepare_bytecode_cache"](self.original, root)
        self.assertIsNotNone(prepared)
        self.assertFalse(old.exists())
        self.assertTrue(prepared.is_dir())

    def test_bootstrap_prepare_flag_builds_cache_and_cleans_control_file(self):
        work = self.directory / "work"
        work.mkdir()
        entry = work / "yt-dlp"
        shutil.copyfile(BOOTSTRAP, entry)
        shutil.copyfile(self.original, work / "yt-dlp-original")
        token = uuid.uuid4().hex
        control = self.directory / (token + ".json")
        cache = self.directory / "bytecode"
        arguments = [
            sys.executable, str(entry), "--tubeflow-process-file", str(control),
            "--tubeflow-process-token", token, "--tubeflow-bytecode-dir", str(cache),
            "--tubeflow-prepare-bytecode", "https://example.com/video",
        ]
        prepared = subprocess.run(arguments, capture_output=True, text=True)
        self.assertEqual(prepared.returncode, 0, prepared.stderr)
        self.assertFalse(control.exists())
        digest = hashlib.sha256((work / "yt-dlp-original").read_bytes()).hexdigest()
        self.assertTrue((cache / digest / ".ready").is_file())
        ran = subprocess.run([
            sys.executable, str(entry), "--tubeflow-process-file", str(control),
            "--tubeflow-process-token", token, "--tubeflow-bytecode-dir", str(cache),
        ], capture_output=True, text=True)
        self.assertEqual(ran.returncode, 0, ran.stderr)
        self.assertIn(f"ran 42 {cache / digest / 'yt_dlp' / '__init__.py'}", ran.stdout)
        self.assertFalse(control.exists())

    def test_engine_passes_bytecode_directory_and_prepares_in_background(self):
        engine = ENGINE_KT.read_text(encoding="utf-8")
        self.assertIn('--tubeflow-bytecode-dir', engine)
        self.assertIn('--tubeflow-prepare-bytecode', engine)
        self.assertIn('File(context.cacheDir, "engine-bytecode")', engine)
        self.assertIn('scheduleBytecodePreparation(context)', engine)
        self.assertIn('".ready"', engine)
        self.assertIn('prepareBytecode(context)', engine)
        self.assertIn('tracked = false', engine)


if __name__ == "__main__":
    unittest.main()
