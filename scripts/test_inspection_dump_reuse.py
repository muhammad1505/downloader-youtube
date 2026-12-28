"""Guard item 6: the first inspection dump is reused by download and original subtitles."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'app/src/main/java/id/local/tubeflow'


def read(relative: str) -> str:
    return (JAVA / relative).read_text(encoding='utf-8')


class InspectionDumpReuseTest(unittest.TestCase):
    def test_dump_info_reads_and_writes_the_raw_dump_cache(self):
        source = read('core/Engine.kt')
        dump = source[source.index('private suspend fun dumpInfo'):source.index('suspend fun inspect(')]
        self.assertIn('cache.readDump(url)', dump)
        self.assertIn('cache.writeDump(url, json)', dump)
        self.assertLess(dump.index('cache.readDump(url)'), dump.index('execute(request'))
        self.assertIn('withContext(Dispatchers.IO)', dump)

    def test_cache_stores_dump_next_to_metadata_entries(self):
        source = read('core/InspectionCache.kt')
        self.assertIn('fun readDump(', source)
        self.assertIn('fun writeDump(', source)
        self.assertIn('".dump.json"', source)
        self.assertIn('MAX_AGE_MS', source)

    def test_download_reuses_dump_for_original_subtitles(self):
        source = read('core/Engine.kt')
        download = source[source.index('suspend fun download('):]
        self.assertIn('if (subLangs == "asli") subLangs = SourceMetadata.originalSubtitleLang(', download)
        self.assertIn('dumpInfo(context, job.url, job.id)', download)


if __name__ == '__main__':
    unittest.main()
