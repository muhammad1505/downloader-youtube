"""Guard item 30: Acak starts from a random track, repeat-all reshuffles, Putar clears saved shuffle."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'app/src/main/java/id/local/tubeflow'
TESTS = ROOT / 'app/src/test/java/id/local/tubeflow'


def read(base: Path, relative: str) -> str:
    return (base / relative).read_text(encoding='utf-8')


class ShufflePlaybackTest(unittest.TestCase):
    def test_collection_shuffle_picks_random_start_without_selected_uri(self):
        source = read(JAVA, 'core/MediaLibraryViewModel.kt')
        selection = source[source.index('fun playSelection('):source.index('suspend fun canPlay(')]
        self.assertIn('val start = startUri?.let { uri ->', selection)
        self.assertIn('selected.indexOfFirst { it.uri == uri }', selection)
        self.assertIn('} ?: if (shuffle == true)', selection)
        self.assertIn('selected.indices.randomOrNull() ?: 0', selection)
        self.assertIn('else 0', selection)
        self.assertLess(selection.index('startUri?.let'), selection.index('randomOrNull()'))

    def test_repeat_all_reshuffles_without_repeating_finished_track(self):
        source = read(JAVA, 'core/PlaybackQueue.kt')
        next_block = source[source.index('fun next():'):source.index('fun previous():')]
        self.assertIn('repeat == Repeat.ALL && shuffled && size > 1 -> {', next_block)
        self.assertIn('val mixed = items.shuffled()', next_block)
        self.assertIn('mixed.first().id == items[index].id', next_block)
        self.assertIn('mixed.drop(1) + mixed.first()', next_block)
        self.assertLess(
            next_block.index('repeat == Repeat.ALL && shuffled && size > 1'),
            next_block.index('repeat == Repeat.ALL -> rebuilt(items, 0)'),
        )

    def test_play_button_persists_shuffle_off_while_acak_persists_on(self):
        source = read(JAVA, 'core/PlayerViewModel.kt')
        queue = source[source.index('private fun startQueue('):source.index('private fun persistShuffle(')]
        self.assertIn('if (shuffle != null) persistShuffle(shuffle)', queue)
        self.assertNotIn('if (shuffle == true) persistShuffle(true)', queue)
        screen = read(JAVA, 'ui/MediaLibraryScreen.kt')
        self.assertIn('ActionChip("Putar", { model.playSelection(player, shuffle = false) }', screen)
        self.assertIn('ActionChip("Acak", { model.playSelection(player, shuffle = true) }', screen)

    def test_kotlin_regression_covers_reshuffle_and_single_track(self):
        source = read(TESTS, 'core/PlaybackQueueTest.kt')
        self.assertIn('repeatAllReshufflesAfterLastTrackWithoutImmediateRepeat', source)
        self.assertIn('assertNotEquals(finished, next.current)', source)
        self.assertIn('Antrean satu lagu tetap berputar pada lagu yang sama', source)


if __name__ == '__main__':
    unittest.main()
