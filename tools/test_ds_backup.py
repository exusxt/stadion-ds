"""Exercise the backup of settings and saves (src/port/ds/backup.cpp): a round trip into a new install and damaged files."""
from pathlib import Path
import json
import os
import shutil
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
DRIVER = r'''#include "ds/backup.h"
#include <iostream>
int main(int, char** argv) {
    const std::string mode = argv[1];
    std::string output, error;
    if (mode == "create") {
        if (!DsBackup::Create(argv[2], "star25,autoCry", output, error)) { std::cerr << error; return 1; }
        std::cout << output;
        return 0;
    }
    DsBackup::Pack pack;
    if (!DsBackup::Read(argv[3], pack, error) || !DsBackup::Restore(pack, argv[2], error)) { std::cerr << error; return 1; }
    std::cout << pack.SaveCount() << " " << pack.favorites;
}
'''


def cartridge(title):
    data = bytearray(0x8000)
    data[0x134:0x134 + len(title)] = title
    return bytes(data)


class BackupTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        compiler = os.environ.get('CXX') or shutil.which('clang++') or shutil.which('g++')
        if not compiler:
            raise unittest.SkipTest('A C++17 compiler is needed')
        cls.build = tempfile.TemporaryDirectory()
        source = Path(cls.build.name) / 'driver.cpp'
        source.write_text(DRIVER, encoding='utf-8')
        cls.exe = Path(cls.build.name) / 'driver'
        port = ROOT / 'src/port'
        subprocess.run([compiler, '-std=c++17', '-pthread', '-Wall', '-I' + str(port), str(source),
                        *(str(port / name) for name in ('ds/backup.cpp', 'launcher_files.cpp', 'launcher_reliability.cpp',
                                                        'gb_jp_save.cpp')), '-o', str(cls.exe)], check=True)
        cls.fixture = (ROOT / 'tools/save_editor/fixtures/first_save.flash').read_bytes()

    @classmethod
    def tearDownClass(cls):
        cls.build.cleanup()

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.old, self.new = Path(self.tmp.name) / 'old', Path(self.tmp.name) / 'new'
        for name, data in {'saves/stadium.flash': self.fixture, 'saves/stadium.flash.hue': b'\x00hue\xff',
                           'saves/stadium-jp.flash': b'\xff' * 0x20000, 'imported/pick-1/Red.gb': cartridge(b'RED'),
                           'imported/pick-1/Red.sav': b'red save' * 4096, 'imported/pick-2/game.z64': b'rom',
                           'gamecontrollerdb.txt': b'# comment\nmapping A\n'}.items():
            (self.old / name).parent.mkdir(parents=True, exist_ok=True)
            (self.old / name).write_bytes(data)
        self.new.mkdir()
        self.write(self.old, {
            'Window': {'Backend': {'Id': 3}},
            'CVars': {'gLauncher': {'Rom': 'imported/pick-2/game.z64', 'Save': 'saves/stadium.flash', 'Renderer': 3,
                                    'Gb1': {'Enabled': 1, 'Rom': 'imported/pick-1/Red.gb', 'Save': ''}},
                      'gPort': {'Graphics': {'TunePending': 1}},
                      'gDS': {'SetupPending': 1, 'Touch': 1, 'Pack0': 'imported/pick-3/hd.sds4', 'Record': {'Ekans': 42}}}})

    @staticmethod
    def write(home, config):
        (home / 'stadion.cfg.json').write_text(json.dumps(config))

    @staticmethod
    def cvars(home):
        return json.loads((home / 'stadion.cfg.json').read_text())['CVars']

    def run_driver(self, *args):
        return subprocess.run([str(self.exe), *map(str, args)], capture_output=True, text=True, timeout=30)

    def create(self):
        result = self.run_driver('create', self.old)
        self.assertEqual(result.returncode, 0, result.stderr)
        return Path(result.stdout)

    def restore(self, home, pack):
        result = self.run_driver('restore', home, pack)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(result.stdout, '3 star25,autoCry')
        return self.cvars(home)

    def test_new_install(self):
        cvars = self.restore(self.new, self.create())
        self.assertEqual(cvars['gDS'], {'Touch': 1, 'Pack0': '', 'Record': {'Ekans': 42}})
        launcher = cvars['gLauncher']
        self.assertEqual(launcher['Rom'], '')
        self.assertNotIn('Renderer', launcher)
        self.assertNotIn('gPort', cvars)  # no empty group is left
        self.assertNotIn('Window', json.loads((self.new / 'stadion.cfg.json').read_text()))
        self.assertEqual((self.new / launcher['Save']).read_bytes(), self.fixture)
        self.assertEqual((self.new / (launcher['Save'] + '.hue')).read_bytes(), b'\x00hue\xff')
        self.assertEqual((self.new / launcher['SaveJapan']).read_bytes(), b'\xff' * 0x20000)
        self.assertEqual((launcher['Gb1']['Enabled'], launcher['Gb1']['Rom']), (0, ''))
        self.assertTrue(launcher['Gb1']['Save'].endswith('/Red.sav'))
        self.assertEqual((self.new / launcher['Gb1']['Save']).read_bytes(), b'red save' * 4096)
        self.assertIn('mapping A', (self.new / 'gamecontrollerdb.txt').read_text())

    def test_install_with_roms_keeps_them(self):
        for name, data in {'imported/pick-1/Red.gb': cartridge(b'GOLD'), 'r.gb': cartridge(b'RED'), 'n64.z64': b'rom',
                           'saves/stadium.flash': b'mine'}.items():
            (self.new / name).parent.mkdir(parents=True, exist_ok=True)
            (self.new / name).write_bytes(data)
        before = {'Window': {'Backend': {'Id': 1}},
                  'CVars': {'gLauncher': {'Rom': 'n64.z64', 'Renderer': 1, 'Gb1': {'Rom': 'imported/pick-1/Red.gb'},
                                          'Gb2': {'Rom': 'r.gb'}}}}
        self.write(self.new, before)
        launcher = self.restore(self.new, self.create())['gLauncher']
        self.assertEqual((launcher['Rom'], launcher['Renderer']), ('n64.z64', 1))
        self.assertEqual((launcher['Gb1']['Enabled'], launcher['Gb1']['Rom']), (1, 'r.gb'))  # not the other game
        self.assertEqual((self.new / 'saves/stadium.flash').read_bytes(), b'mine')
        kept = list((self.new / 'stadion.cfg.json.backups').iterdir())
        self.assertEqual([json.loads(f.read_text()) for f in kept], [before])

    def test_same_install_twice(self):
        pack = self.create()
        self.restore(self.old, pack)
        launcher = self.restore(self.old, self.create())['gLauncher']
        self.assertEqual(launcher['Gb1']['Rom'], 'imported/pick-1/Red.gb')
        self.assertEqual(launcher['Save'], 'saves/restored-2/western/stadium.flash')

    def test_bad_files_change_nothing(self):
        pack = self.create()
        good = pack.read_text()
        changed = json.loads(good)
        changed['saves'][0]['data'] = 'AAAA'
        outside = json.loads(good)
        outside['saves'][2]['slot'] = '../'
        newer = json.loads(good)
        newer['version'] = 2
        for text in (good[:-200], '[]', 'x', json.dumps(changed), json.dumps(outside), json.dumps(newer)):
            pack.write_text(text)
            result = self.run_driver('restore', self.new, pack)
            self.assertEqual(result.returncode, 1)
            self.assertTrue(result.stderr)
            self.assertEqual(list(self.new.iterdir()), [])

    def test_names_cannot_leave_the_folder(self):
        pack = self.create()
        data = json.loads(pack.read_text())
        data['saves'][2]['name'] = '../../../evil.sav'
        pack.write_text(json.dumps(data))
        self.assertTrue(self.restore(self.new, pack)['gLauncher']['Gb1']['Save'].endswith('/gb1/gameboy.sav'))

    def test_unreadable_save_makes_no_backup(self):
        (self.old / 'saves/stadium.flash').write_bytes(b'broken')
        result = self.run_driver('create', self.old)
        self.assertEqual(result.returncode, 1)
        self.assertIn('stadium.flash', result.stderr)


if __name__ == '__main__':
    unittest.main()
