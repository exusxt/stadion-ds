#!/usr/bin/env python3
"""The HD builder's search for battle effect textures, on a made-up archive. Needs Pillow."""
import json
import random
import struct
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent / 'stadium4x'))
import builder
import effects

BASE = 0x8F000000


def entry():
    """Two of Surf's pictures, and one that only a display list names."""
    rng = random.Random(1)
    data = bytearray(64) + rng.randbytes(512 + 512 + 1024)
    struct.pack_into('>BxhIBxhIBxhI', data, 32, 1, 0xB8, BASE + 64, 1, 0xB9, BASE + 576, 3, 0x21, BASE + 2112)
    return bytes(data) + struct.pack('>10I', 0xFD100000, BASE + 1088, 0xF5100000, 0x07000000, 0xF3000000, 0x071FF200,
                                     0xF5101000, 0, 0xF2000000, 31 << 14 | 15 << 2)


class Effects(unittest.TestCase):
    def test_textures(self):
        self.assertEqual(list(effects.textures(entry())), [
            (0xB8, 64, 'I4', 32, 32), (0xB9, 576, 'I4', 32, 32), (None, 1088, 'RGBA16', 32, 16)])
        self.assertEqual(list(effects.textures(bytes(64))), [])

    def test_upgrade_queues_only_new_pictures(self):
        data, base = entry(), builder.archive_base(0)
        rom = bytearray(base + 64) + data
        struct.pack_into('>I', rom, base + 12, 1)
        struct.pack_into('>II', rom, base + 16, 64, len(data))
        with tempfile.TemporaryDirectory() as tmp:
            folder = Path(tmp)
            for group in builder.GROUPS:
                (folder / 'Input' / group).mkdir(parents=True)
            rows = {}
            builder.add_rom_extras(folder, 0, rows, bytes(rom))
            pictures = [name for name, *_ in rows.values() if '/effect_' in name]
            self.assertEqual(len(pictures), 3)
            self.assertTrue(all((folder / 'Input' / name).is_file() for name in pictures))
            before = json.dumps(rows)
            builder.add_rom_extras(folder, 0, rows, bytes(rom))
            self.assertEqual(json.dumps(rows), before)

    def test_every_release_has_an_archive(self):
        self.assertTrue(all(builder.archive_base(v) > 0x800000 for v in range(len(builder.roms))))


if __name__ == '__main__':
    unittest.main()
