"""Guard item 18: pinned Actions, AGENTS/FFmpeg alignment, and split big files."""
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[1]
UI = ROOT / 'app/src/main/java/id/local/tubeflow/ui'
WORKFLOWS = ROOT / '.github/workflows'


class ReleaseHygieneTest(unittest.TestCase):
    def test_every_workflow_action_is_pinned_to_full_commit_sha(self):
        uses = []
        for workflow in sorted(WORKFLOWS.glob('*.yml')):
            for line in workflow.read_text(encoding='utf-8').splitlines():
                match = re.search(r'uses:\s*(\S+)', line)
                if match:
                    uses.append((workflow.name, match.group(1), line))
        self.assertTrue(uses)
        for name, action, line in uses:
            if action.startswith('./'):
                continue
            self.assertRegex(
                action,
                r'^[\w.-]+/[\w./-]+@[0-9a-f]{40}$',
                f'{name}: action belum dipin ke SHA penuh: {action}',
            )
            self.assertRegex(line, r'#\s*v\d+\s*$', f'{name}: komentar tag major hilang: {line}')

    def test_release_waits_for_tests_and_keeps_r8_mapping(self):
        release = (WORKFLOWS / 'release-apk.yml').read_text(encoding='utf-8')
        android = (WORKFLOWS / 'android.yml').read_text(encoding='utf-8')
        self.assertIn('workflow_call:', android)
        self.assertIn('uses: ./.github/workflows/android.yml', release)
        self.assertIn('needs: tests', release)
        self.assertIn('outputs/mapping/release/mapping.txt', release)
        self.assertIn('*-mapping.txt.gz) continue', release)

    def test_agents_matches_slim_ffmpeg_script_used_by_ci(self):
        agents = (ROOT / 'AGENTS.md').read_text(encoding='utf-8')
        self.assertIn('bash scripts/build_slim_ffmpeg.sh', agents)
        self.assertNotIn('rebuild_ffmpeg_webp.sh', agents)
        self.assertTrue((ROOT / 'scripts/build_slim_ffmpeg.sh').is_file())
        android = (WORKFLOWS / 'android.yml').read_text(encoding='utf-8')
        self.assertIn('bash scripts/build_slim_ffmpeg.sh', android)

    def test_player_sheet_and_queue_card_live_in_their_own_files(self):
        screen = (UI / 'VideoPlayerScreen.kt').read_text(encoding='utf-8')
        sheet = (UI / 'VideoOptionsSheet.kt').read_text(encoding='utf-8')
        components = (UI / 'components.kt').read_text(encoding='utf-8')
        cards = (UI / 'JobCardComponents.kt').read_text(encoding='utf-8')
        self.assertIn('internal fun VideoOptionsSheet(', sheet)
        self.assertIn('internal fun VideoQueuePanel(', sheet)
        self.assertNotIn('fun VideoOptionsSheet(', screen)
        self.assertIn('VideoOptionsSheet(', screen)
        self.assertIn('VideoQueuePanel(', screen)
        self.assertIn('fun QueueRow(', cards)
        self.assertIn('fun JobCard(', cards)
        self.assertNotIn('fun QueueRow(', components)
        self.assertNotIn('fun JobCard(', components)
        self.assertLess(len(components.splitlines()), 1200)
        self.assertLess(len(screen.splitlines()), 1800)


if __name__ == '__main__':
    unittest.main()
