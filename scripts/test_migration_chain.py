"""Menjalankan semua migrasi Room berurutan dan mencocokkannya dengan skema tiap versi."""
import json
import re
import sqlite3
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SCHEMAS = ROOT / 'app/schemas/id.local.tubeflow.core.DownloadDatabase'
SOURCE = (ROOT / 'app/src/main/java/id/local/tubeflow/core/Models.kt').read_text(encoding='utf-8')
VERSION = int(re.search(r'@Database\(.*?version = (\d+)', SOURCE, re.S).group(1))


def statements(block):
    found = re.findall(r'db\.execSQL\("((?:[^"\\]|\\.)*)"\)', block)
    return [json.loads('"' + sql + '"') for sql in found]


def between(start, end):
    return SOURCE.split(start, 1)[1].split(end, 1)[0]


def migration(old):
    name = f'private val MIGRATION_{old}_{old + 1} '
    tail = SOURCE.split(name, 1)[1]
    block = re.split(r'private val MIGRATION_|private fun createMediaTables', tail)[0]
    sql = statements(block)
    if 'createMediaTables(db)' in block:
        sql += statements(between('private fun createMediaTables', 'private val eventCallback'))
    return sql


def entities(version):
    return json.loads((SCHEMAS / f'{version}.json').read_text(encoding='utf-8'))['database']['entities']


def create(db, entity):
    name = entity['tableName']
    db.execute(entity['createSql'].replace('${TABLE_NAME}', name))
    for index in entity.get('indices', []):
        db.execute(index['createSql'].replace('${TABLE_NAME}', name))


def shape(db, table):
    columns = {r[1]: (r[2], r[3], r[5], r[4]) for r in db.execute(f'PRAGMA table_info({table})')}
    indices = sorted(
        (r[1], r[2], tuple(c[2] for c in db.execute(f'PRAGMA index_info({r[1]})')))
        for r in db.execute(f'PRAGMA index_list({table})') if not r[1].startswith('sqlite_')
    )
    keys = sorted(tuple(r[2:7]) for r in db.execute(f'PRAGMA foreign_key_list({table})'))
    return columns, indices, keys


class MigrationChainTest(unittest.TestCase):
    def test_every_step_matches_exported_schema_and_keeps_data(self):
        db = sqlite3.connect(':memory:')
        for entity in entities(1):
            create(db, entity)
        db.execute(
            'INSERT INTO downloads(id,url,title,mode,format,quality,bitrate,state,progress,speed,eta,createdAt) '
            "VALUES('old','https://example.com/v','Lama','AUDIO','mp3','best','320','COMPLETED',100,'','',1)"
        )
        for old in range(1, VERSION):
            sql = migration(old)
            self.assertTrue(sql, f'migrasi {old} ke {old + 1} tidak terbaca')
            for statement in sql:
                db.execute(statement)
            reference = sqlite3.connect(':memory:')
            for entity in entities(old + 1):
                create(reference, entity)
                table = entity['tableName']
                actual_columns, actual_indices, actual_keys = shape(db, table)
                columns, indices, keys = shape(reference, table)
                label = f'{table} versi {old + 1}'
                self.assertEqual(sorted(columns), sorted(actual_columns), label)
                for name, expected in columns.items():
                    self.assertEqual(expected[:3], actual_columns[name][:3], f'{label}.{name}')
                    # Room hanya memvalidasi default yang dideklarasikan entity.
                    if expected[3] is not None:
                        self.assertEqual(expected[3], actual_columns[name][3], f'{label}.{name}')
                self.assertEqual(indices, actual_indices, label)
                self.assertEqual(keys, actual_keys, label)
            reference.close()
        self.assertEqual([('old', 'Lama')], db.execute('SELECT id,title FROM downloads').fetchall())
        db.close()

    def test_every_migration_is_registered(self):
        registered = SOURCE.split('.addMigrations(', 1)[1].split(')', 1)[0]
        for old in range(1, VERSION):
            self.assertIn(f'MIGRATION_{old}_{old + 1}', registered)


if __name__ == '__main__':
    unittest.main()
