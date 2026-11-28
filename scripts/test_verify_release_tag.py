import unittest

from verify_release_tag import parse_version, verify

GRADLE = 'defaultConfig { versionCode = 101; versionName = "1.1.86" }'
HIGHLIGHT = "Sorotan rilis yang cukup panjang untuk lolos validasi."
README = "Rilis **28 November 2026 — 1.1.86 (101)**: penguatan proses rilis."


def entry(code=101, name="1.1.86", highlights=None):
    return {
        "versionCode": code,
        "versionName": name,
        "highlights": list(highlights) if highlights is not None else [HIGHLIGHT],
    }


class VerifyReleaseTagTest(unittest.TestCase):
    def test_parse_version(self):
        self.assertEqual((101, "1.1.86"), parse_version(GRADLE))

    def test_accepts_matching_tag_version_changelog_and_readme(self):
        errors = verify(
            "v1.1.86",
            101,
            "1.1.86",
            [entry(), entry(100, "1.1.85")],
            README,
        )
        self.assertEqual([], errors)

    def test_version_only_skips_tag_check(self):
        self.assertEqual([], verify(None, 101, "1.1.86", [entry()], README))

    def test_rejects_tag_without_v_prefix(self):
        errors = verify("1.1.86", 101, "1.1.86", [entry()], README)
        self.assertTrue(any("harus 'v1.1.86'" in error for error in errors))

    def test_rejects_tag_mismatch(self):
        errors = verify("v1.1.85", 101, "1.1.86", [entry()], README)
        self.assertTrue(any("harus 'v1.1.86'" in error for error in errors))

    def test_rejects_missing_top_entry(self):
        errors = verify("v1.1.86", 101, "1.1.86", [entry(100, "1.1.85")], README)
        self.assertTrue(any("versionCode 101" in error for error in errors))

    def test_rejects_duplicate_version_code(self):
        errors = verify(
            "v1.1.86",
            101,
            "1.1.86",
            [entry(), entry(101, "1.1.86")],
            README,
        )
        self.assertTrue(any("tidak boleh duplikat" in error for error in errors))

    def test_rejects_unsorted_entries(self):
        errors = verify(
            "v1.1.86",
            101,
            "1.1.86",
            [entry(100, "1.1.85"), entry()],
            README,
        )
        self.assertTrue(any("urut menurun" in error for error in errors))

    def test_rejects_short_highlight(self):
        errors = verify(
            "v1.1.86",
            101,
            "1.1.86",
            [entry(highlights=["pendek"])],
            README,
        )
        self.assertTrue(any("20-220" in error for error in errors))

    def test_rejects_long_highlight(self):
        errors = verify(
            "v1.1.86",
            101,
            "1.1.86",
            [entry(highlights=["x" * 221])],
            README,
        )
        self.assertTrue(any("20-220" in error for error in errors))

    def test_rejects_trailing_space(self):
        errors = verify(
            "v1.1.86",
            101,
            "1.1.86",
            [entry(highlights=[HIGHLIGHT + " "])],
            README,
        )
        self.assertTrue(any("diakhiri spasi" in error for error in errors))

    def test_rejects_missing_readme_paragraph(self):
        errors = verify(
            "v1.1.86",
            101,
            "1.1.86",
            [entry()],
            "Tidak ada catatan rilis.",
        )
        self.assertTrue(any("README.md" in error for error in errors))

    def test_rejects_malformed_changelog(self):
        errors = verify("v1.1.86", 101, "1.1.86", {}, README)
        self.assertTrue(any("minimal satu entri" in error for error in errors))


if __name__ == "__main__":
    unittest.main()
