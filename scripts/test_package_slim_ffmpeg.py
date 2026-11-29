import io
import os
import tempfile
import unittest
import zipfile
from pathlib import Path

import package_slim_ffmpeg as package


def host_binary():
    for candidate in ("/bin/true", "/usr/bin/true"):
        path = Path(candidate)
        if path.is_file():
            return path
    return None


class PackageSlimFfmpegTest(unittest.TestCase):
    def test_parse_elf_reads_dynamic_dependencies(self):
        binary = host_binary()
        if binary is None:
            self.skipTest("no host ELF binary")
        info = package.parse_elf(binary.read_bytes())
        self.assertEqual(info["type"], 3)
        self.assertTrue(info["has_interp"])
        self.assertTrue(any(name.startswith("libc.so") for name in info["needed"]))

    def test_payload_zip_keeps_symlinks(self):
        with tempfile.TemporaryDirectory() as temporary:
            libdir = Path(temporary) / "lib"
            libdir.mkdir()
            (libdir / "libavcodec.so.61.19.101").write_bytes(b"library")
            (libdir / "libavcodec.so.61").symlink_to("libavcodec.so.61.19.101")
            (libdir / "libavcodec.so").symlink_to("libavcodec.so.61")
            data, libraries = package.payload_zip(temporary)
        self.assertEqual(sorted(libraries), ["libavcodec.so", "libavcodec.so.61",
                                             "libavcodec.so.61.19.101"])
        with zipfile.ZipFile(io.BytesIO(data)) as archive:
            self.assertEqual(archive.read("usr/lib/libavcodec.so.61.19.101"), b"library")
            self.assertEqual(archive.read("usr/lib/libavcodec.so.61"), b"libavcodec.so.61.19.101")
            self.assertEqual(archive.getinfo("usr/lib/libavcodec.so.61").external_attr >> 16,
                             0o120777)

    def test_patch_aar_replaces_only_arm64_payload(self):
        source = io.BytesIO()
        with zipfile.ZipFile(source, "w", zipfile.ZIP_DEFLATED) as archive:
            archive.writestr(package.PAYLOAD_ENTRY, b"old-payload")
            archive.writestr(package.FFMPEG_ENTRY, b"old-ffmpeg")
            archive.writestr(package.FFPROBE_ENTRY, b"old-ffprobe")
            archive.writestr("jni/x86_64/libffmpeg.zip.so", b"x86-payload")
            archive.writestr("classes.jar", b"classes")
        patched = package.patch_aar(source.getvalue(), b"new-payload", b"new-ffmpeg", b"new-ffprobe")
        with zipfile.ZipFile(io.BytesIO(patched)) as archive:
            self.assertEqual(archive.read(package.PAYLOAD_ENTRY), b"new-payload")
            self.assertEqual(archive.read(package.FFMPEG_ENTRY), b"new-ffmpeg")
            self.assertEqual(archive.read(package.FFPROBE_ENTRY), b"new-ffprobe")
            self.assertEqual(archive.read("jni/x86_64/libffmpeg.zip.so"), b"x86-payload")
            self.assertEqual(archive.read("classes.jar"), b"classes")


if __name__ == "__main__":
    unittest.main()
