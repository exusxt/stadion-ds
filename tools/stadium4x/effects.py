"""Find the textures of the battle effects (Surf's water, flames, sparks and so on).

An effect archive entry starts with a resource table {s8 type, s16 asset, u32 address}. The battle engine keeps the
addresses by asset number and knows each texture's format itself. ASSETS repeats that knowledge, see
gParticleDescriptorChildren and the uses of sBattleAnimAssetPointers in game/src/fragments/battle_engine.
Textures of effect models are read from their display lists.
"""
import struct
import sys
from pathlib import Path

from rom import yay0

# asset: format, width, height, frames in a row (None: up to the next object in the file)
ASSETS = {
    0x02: ('IA8', 32, 32, None), 0x03: ('I4', 32, 32, 1), 0x04: ('I4', 32, 32, 4), 0x05: ('I4', 32, 32, 8),
    0x08: ('I4', 24, 24, None), 0x09: ('I4', 32, 64, None), 0x0B: ('I4', 64, 64, 1), 0x0D: ('I4', 32, 32, 4),
    0x0E: ('I4', 32, 32, 4), 0x10: ('I4', 32, 32, 1), 0x11: ('IA8', 32, 32, None), 0x12: ('I4', 64, 64, 8),
    0x13: ('I4', 32, 96, 8), 0x14: ('I4', 32, 64, 10), 0x17: ('I4', 32, 32, 4), 0x18: ('I4', 32, 32, None),
    0x19: ('I4', 64, 64, 1), 0x1A: ('I4', 32, 32, None), 0x1B: ('I4', 16, 256, 1), 0x1C: ('RGBA16', 32, 32, 1),
    0x1D: ('I4', 32, 32, 1), 0x1E: ('RGBA16', 32, 32, 1), 0x1F: ('I4', 32, 64, 1), 0x27: ('I4', 64, 64, 1),
    0x28: ('I4', 64, 64, 1), 0x29: ('I4', 32, 32, 1), 0x3F: ('I4', 64, 64, 1), 0x43: ('I4', 32, 32, 1),
    0x44: ('I4', 32, 32, 1), 0x48: ('RGBA16', 32, 32, 1), 0x49: ('I4', 32, 32, 1), 0x52: ('IA8', 32, 32, None),
    0x53: ('I4', 32, 32, None), 0x54: ('IA8', 32, 32, 1), 0x59: ('I4', 64, 64, None), 0x5E: ('I4', 64, 64, 1),
    0x5F: ('IA8', 32, 32, 1), 0x64: ('IA8', 32, 32, None), 0x65: ('I4', 32, 32, None), 0x70: ('IA8', 64, 64, 1),
    0x75: ('IA8', 32, 64, None), 0x76: ('IA8', 32, 64, None), 0x77: ('I4', 64, 64, 1), 0x7A: ('IA8', 32, 32, None),
    0x87: ('I4', 32, 32, 1), 0xA6: ('I4', 32, 32, 1), 0xA7: ('I4', 32, 32, 1), 0xA8: ('RGBA16', 32, 32, 1),
    0xA9: ('I4', 32, 32, 1), 0xAC: ('I4', 32, 32, 1), 0xB8: ('I4', 32, 32, 1), 0xB9: ('I4', 32, 32, 1),
    0xBA: ('I4', 32, 32, 1), 0xBC: ('RGBA16', 32, 32, 1), 0xC3: ('RGBA16', 32, 32, 1),
    # the beams (DoubleTextureTrail_Spawn, HyperBeamIceBeamTrail_Spawn)
    **{asset: ('I4', 32, 32, 1) for asset in range(0x8F, 0x99)},
}
FORMATS = {(0, 2): 'RGBA16', (0, 3): 'RGBA32', (3, 0): 'IA4', (3, 1): 'IA8', (3, 2): 'IA16', (4, 0): 'I4', (4, 1): 'I8'}


def size_of(fmt, w, h):
    return w * h * int(fmt.lstrip('RGBAIC')) // 8


def archive(rom, base):
    """The decompressed entries of a file archive."""
    count = struct.unpack_from('>I', rom, base + 12)[0]
    if not 0 < count < 1000:
        raise ValueError(f'No effect archive at {base:x}')
    for i in range(count):
        start, length = struct.unpack_from('>II', rom, base + 16 + 16 * i)
        data = rom[base + start:base + start + length]
        yield i, yay0(data, 24) if data.startswith(b'PERS-SZP') else data


def textures(data):
    """Yield (asset or None, offset, format, width, height) for one entry."""
    table = []
    for at in range(32, len(data) - 7, 8):
        kind, asset, address = struct.unpack_from('>BxhI', data, at)
        if kind == 0:
            break
        table.append((asset, address))
    if not table or any(a >> 20 != table[0][1] >> 20 or not 32 <= a & 0xFFFFF < len(data) for _, a in table):
        return
    segment = table[0][1] >> 20
    words = struct.unpack_from(f'>{len(data) // 4}I', data)
    # every address in the file marks the start of some object
    marks = sorted({w & 0xFFFFF for w in words if w >> 20 == segment} | {len(data)})
    for asset, address in table:
        if asset not in ASSETS:
            continue
        fmt, w, h, frames = ASSETS[asset]
        start, size = address & 0xFFFFF, size_of(ASSETS[asset][0], w, h)
        room = (next(m for m in marks if m > start) - start) // size
        for frame in range(min(frames or room, room)):
            yield asset, start + frame * size, fmt, w, h
    for i, word in enumerate(words[:-1]):
        # G_SETTIMG, then G_SETTILE and G_SETTILESIZE of the render tile
        if word >> 24 != 0xFD or words[i + 1] >> 20 != segment:
            continue
        kind = None
        for a, b in zip(words[i + 2:i + 18:2], words[i + 3:i + 19:2]):
            if a >> 24 == 0xF5 and b >> 24 & 7 == 0:
                kind = FORMATS.get((a >> 21 & 7, a >> 19 & 3))
            elif a >> 24 == 0xF2 and b >> 24 & 7 == 0:
                w, h = (b >> 14 & 0x3FF) + 1, (b >> 2 & 0x3FF) + 1
                start = words[i + 1] & 0xFFFFF
                if kind and w * h <= 8192 and start + size_of(kind, w, h) <= len(data):
                    yield None, start, kind, w, h
                break
            elif a >> 24 == 0xFD:
                break


if __name__ == '__main__':
    # Maintainers only: the keys for src/port/ds/effect_keys.inc, from a verified dump.
    from builder import archive_base, fingerprint, hashlib, roms
    from rom import decode_pixels
    rom = Path(sys.argv[1]).read_bytes()
    version = [r[0] for r in roms].index(hashlib.sha1(rom).hexdigest())
    keys = set()
    for _, data in archive(rom, archive_base(version)):
        for _, start, fmt, w, h in textures(data):
            image = decode_pixels(data, start, fmt, w, h)
            if image.getbbox():
                keys.add(int(fingerprint(image)))
    print('// Generated by tools/stadium4x/effects.py: texture keys (texture_pack.cpp) of the battle effects.')
    for key in sorted(keys):
        print(f'0x{key:016X}ull,')
