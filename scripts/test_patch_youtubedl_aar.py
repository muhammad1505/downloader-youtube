import io
import unittest
import zipfile

import patch_youtubedl_aar as patch


def inner_payload():
    output = io.BytesIO()
    with zipfile.ZipFile(output, "w", zipfile.ZIP_DEFLATED) as archive:
        archive.writestr("usr/lib/quickjs/libquickjs.a", b"static" * 100)
        archive.writestr("usr/lib/python3.12/lib-dynload/_testcapi.cpython-312.so", b"test" * 50)
        archive.writestr("usr/lib/python3.12/lib-dynload/_ctypes_test.cpython-312.so", b"test" * 50)
        archive.writestr("usr/lib/python3.12/lib-dynload/readline.cpython-312.so", b"readline" * 50)
        archive.writestr("usr/lib/libreadline.so.8.3", b"readline" * 50)
        archive.writestr("usr/lib/python3.12/lib2to3/refactor.py", b"refactor" * 50)
        archive.writestr("usr/lib/python3.12/multiprocessing/process.py", b"multiprocessing" * 50)
        archive.writestr("usr/lib/python3.12/unittest/__init__.py", b"unittest" * 50)
        archive.writestr("usr/lib/python3.12/os.py", b"print('ok')\n")
        archive.writestr("usr/lib/libpython3.12.so.1.0", b"runtime" * 100)
        link = zipfile.ZipInfo("usr/lib/libpython3.12.so")
        link.create_system = 3
        link.external_attr = 0o120777 << 16
        archive.writestr(link, "libpython3.12.so.1.0")
    return output.getvalue()


def source_aar():
    output = io.BytesIO()
    with zipfile.ZipFile(output, "w", zipfile.ZIP_DEFLATED) as archive:
        archive.writestr("res/raw/ytdlp", b"engine" * 1000)
        archive.writestr("jni/arm64-v8a/libpython.zip.so", inner_payload())
        archive.writestr("jni/x86_64/libpython.zip.so", inner_payload())
        archive.writestr("classes.jar", b"classes")
        archive.writestr("AndroidManifest.xml", b"<manifest/>")
        archive.writestr("R.txt", b"int raw ytdlp 0x0\n")
    return output.getvalue()


class PatchYoutubedlAarTest(unittest.TestCase):
    def test_removes_duplicate_engine_and_build_artifacts(self):
        before = source_aar()
        after, removed = patch.patch_aar(before)

        self.assertGreater(removed, 0)
        self.assertLess(len(after), len(before))

        with zipfile.ZipFile(io.BytesIO(after)) as archive:
            self.assertEqual(archive.read("res/raw/ytdlp"), patch.ENGINE_STUB)
            self.assertEqual(archive.read("classes.jar"), b"classes")
            self.assertEqual(archive.read("R.txt"), b"int raw ytdlp 0x0\n")
            self.assertEqual(archive.read("jni/x86_64/libpython.zip.so"),
                             zipfile.ZipFile(io.BytesIO(before)).read("jni/x86_64/libpython.zip.so"))
            inner = zipfile.ZipFile(io.BytesIO(archive.read("jni/arm64-v8a/libpython.zip.so")))

        names = inner.namelist()
        self.assertNotIn("usr/lib/quickjs/libquickjs.a", names)
        self.assertNotIn("usr/lib/python3.12/lib-dynload/_testcapi.cpython-312.so", names)
        self.assertNotIn("usr/lib/python3.12/lib-dynload/_ctypes_test.cpython-312.so", names)
        self.assertNotIn("usr/lib/python3.12/lib-dynload/readline.cpython-312.so", names)
        self.assertNotIn("usr/lib/libreadline.so.8.3", names)
        self.assertNotIn("usr/lib/python3.12/lib2to3/refactor.py", names)
        self.assertIn("usr/lib/python3.12/os.py", names)
        # concurrent.futures dan doctest masih membutuhkan keduanya.
        self.assertIn("usr/lib/python3.12/multiprocessing/process.py", names)
        self.assertIn("usr/lib/python3.12/unittest/__init__.py", names)
        self.assertEqual(inner.read("usr/lib/libpython3.12.so"), b"libpython3.12.so.1.0")
        link = inner.getinfo("usr/lib/libpython3.12.so")
        self.assertEqual(link.external_attr >> 16, 0o120777)

    def test_keeps_unrelated_python_entries(self):
        patched, _ = patch.patch_python_zip(inner_payload())
        with zipfile.ZipFile(io.BytesIO(patched)) as archive:
            self.assertEqual(archive.read("usr/lib/python3.12/os.py"), b"print('ok')\n")
            self.assertIn("usr/lib/libpython3.12.so.1.0", archive.namelist())


if __name__ == "__main__":
    unittest.main()
