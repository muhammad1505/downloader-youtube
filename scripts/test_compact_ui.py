import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
UI = ROOT / "app" / "src" / "main" / "java" / "id" / "local" / "tubeflow" / "ui"


def read(name: str) -> str:
    return (UI / name).read_text(encoding="utf-8")


class CompactUiTest(unittest.TestCase):
    def test_spacing_tokens_are_compact(self) -> None:
        source = read("components.kt")
        block = re.search(r"object UiSpacing \{(.*?)\n\}", source, re.S)
        self.assertIsNotNone(block)
        body = block.group(1)
        expected = {"screen": "12", "panel": "12", "item": "8", "row": "6", "group": "16"}
        for name, value in expected.items():
            self.assertRegex(
                body,
                rf"val {name}\s*=\s*{value}\.dp",
                f"UiSpacing.{name} harus {value}.dp",
            )

    def test_main_screens_use_shared_spacing(self) -> None:
        for name in (
            "SearchScreen.kt",
            "MediaLibraryScreen.kt",
            "SettingsScreen.kt",
            "ToolsScreen.kt",
            "DownloadScreen.kt",
        ):
            with self.subTest(file=name):
                self.assertIn("UiSpacing.", read(name))

    def test_video_options_sheet_is_compact_and_touch_safe(self) -> None:
        source = read("VideoOptionsSheet.kt")
        self.assertNotIn("padding(horizontal = 20.dp)", source)
        self.assertNotIn("padding(horizontal=20.dp)", source)
        self.assertIn("heightIn(min = 48.dp)", source)
        pill = re.search(r"private fun ChoicePill\(.*?\n\}", source, re.S)
        self.assertIsNotNone(pill)
        self.assertIn("heightIn(min = 48.dp)", pill.group(0))

    def test_compact_rows_keep_minimum_touch_target(self) -> None:
        library = read("MediaLibraryScreen.kt")
        action = re.search(r"private fun FolderMenuAction\(.*?\n\}", library, re.S)
        self.assertIsNotNone(action)
        self.assertIn("heightIn(min = 48.dp)", action.group(0))

        tools = read("ToolsScreen.kt")
        self.assertIn("heightIn(min = 124.dp)", tools)
        self.assertIn("heightIn(min = 48.dp)", tools)

        settings = read("SettingsScreen.kt")
        self.assertIn("heightIn(min = 56.dp)", settings)

    def test_player_music_screen_is_compact(self) -> None:
        player = read("PlayerUi.kt")
        self.assertIn("padding(horizontal=12.dp,vertical=4.dp)", player)
        self.assertIn("padding(horizontal=12.dp).padding(bottom=12.dp)", player)
        self.assertNotIn("padding(20.dp)", player)
        self.assertNotIn("padding(24.dp", player)

    def test_player_overlay_geometry_is_not_tightened(self) -> None:
        player = read("VideoPlayerScreen.kt")
        self.assertIn("widthIn(max = 460.dp)", player)
        self.assertIn("heightIn(min = 48.dp)", player)
        self.assertNotIn("padding(horizontal = 20.dp)", player)


if __name__ == "__main__":
    unittest.main()
