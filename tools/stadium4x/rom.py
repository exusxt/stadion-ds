"""Decode the supported N64 dumps locally. Never execute ROM code."""
import hashlib
import io
import struct
from functools import lru_cache

from PIL import Image
def yay0(rom, base):
    magic, size, links, literals = struct.unpack_from(">4sIII", rom, base)
    if magic != b'Yay0' or size > 0x1000000:
        raise ValueError(f"Invalid compressed archive at {base:x}")
    links += base
    literals += base
    flags = base + 16
    buf = bytearray()
    while len(buf) < size:
        mask = rom[flags]
        flags += 1
        for bit in (128, 64, 32, 16, 8, 4, 2, 1):
            if mask & bit:
                buf.append(rom[literals])
                literals += 1
            else:
                token = struct.unpack_from(">H", rom, links)[0]
                links += 2
                distance = (token & 4095) + 1
                length = (token >> 12) + 2
                if length == 2:
                    length = rom[literals] + 18
                    literals += 1
                for _ in range(length):
                    buf.append(buf[-distance])
            if len(buf) >= size:
                break
    return bytes(buf)


def rgba16(raw):
    colors = [x*255//31 for x in range(32)]
    return b''.join(bytes((colors[p >> 11], colors[p >> 6 & 31],
                           colors[p >> 1 & 31], 255 * (p & 1)))
                    for p, in struct.iter_unpack('>H', raw))



def normalize(data, start, region):
    # Normalize UI tile order. For models only replace the texture slices.
    if start == 0x4BE810 and region != 'es':
        return data[:0x6C00] + data[0x7620:0x14F00] + data[0x6C00:0x7620] + data[0x14F00:]
    if start == 0x5046B0 and region == 'it':
        return data[:0x28EC0] + data[0x294E0:0x2EE60] + data[0x28EC0:0x294E0]
    if start == 0x4EB0C0:
        if region == 'it':
            return (data[0x7C40:0x16460] + data[:0xA20] + data[0x16460:0x1EFC0] +
                    data[0x1040:0x7C40] + data[0x1EFC0:0x230C0] + data[0xA20:0x1040] + data[0x230C0:])
        if region == 'fr':
            return data[:0xF240] + data[0x15E40:0x1E9A0] + data[0xF240:0x15E40] + data[0x1E9A0:]
        return data[0xA20:0xF240] + data[:0xA20] + data[0xF240:]
    return data


def decoder(rom, version, layout):
    region = layout['roms'][version][1].lower()

    @lru_cache(maxsize=32)
    def archive(us, de):
        index, delta, compressed, bases = layout['addresses'][str(us)]
        base = bases[version]
        if region == 'de':
            start = de
        elif base is None:
            raise ValueError('No matching segment')
        else:
            start = base + delta
            if index >= 0:
                if index >= struct.unpack_from('>I',rom,base+12)[0]:
                    raise ValueError('Missing archive entry')
                start += struct.unpack_from('>I',rom,base+16+16*index)[0]
        if rom.startswith(b'PERS-SZP', start) != compressed:
            raise ValueError('Archive type changed')
        if not compressed:
            return memoryview(rom)[start:]
        data = yay0(rom,start+24)
        return normalize(data,us,region) if region in ('fr','it','es') else data

    def decode(spec, *, jpeg_stream=False):
        buf = archive(spec['us'][0],spec['de'][0])
        off = spec['de' if region=='de' else 'us'][1]
        fmt = spec['fmt']
        w, h = spec['size']
        if fmt == 'JPEG':
            encoded = bytes(buf[:512*1024])
            if jpeg_stream:
                # Match the game's end marker. Skip length-prefixed marker payloads.
                pos = 2
                while pos < len(encoded):
                    marker = encoded.index(b'\xff', pos)
                    code = encoded[marker+1]
                    pos = marker+2
                    if code == 0xd9:
                        return encoded[:pos]
                    if code == 0xff:
                        pos -= 1
                    elif code != 0 and not 0xd0 <= code <= 0xd7:
                        pos += struct.unpack_from('>H',encoded,pos)[0]
                raise ValueError('Missing JPEG end marker')
            with Image.open(io.BytesIO(encoded)) as img:
                if img.size != (w,h):
                    raise ValueError('Unexpected JPEG dimensions')
                return img.convert('RGBA')
        return decode_pixels(buf, off, fmt, w, h, spec.get("palette"))
    return decode


def decode_pixels(buf, off, fmt, w, h, palette=None):
    count = w * h
    bits = int(fmt.lstrip("RGBAIC"))
    raw = bytes(buf[off:off+(count*bits+7)//8])
    if bits == 4:
        raw = bytes(v for p in raw for v in (p >> 4, p & 15))[:count]
    if fmt.startswith("CI"):
        pal = palette
        raw = b''.join(buf[pal+2*i:pal+2*i+2] for i in raw)
        fmt = "RGBA16"
    if fmt == "RGBA16":
        raw = rgba16(raw)
    elif fmt in ("I4", "I8"):
        raw = b''.join(bytes([p * (17 if bits == 4 else 1)]) * 4 for p in raw)
    elif fmt == "IA16":
        raw = b''.join(bytes([p]*3+[a]) for p, a in zip(raw[::2], raw[1::2]))
    elif fmt == "IA8":
        raw = b''.join(bytes([p//16*17]*3+[p%16*17]) for p in raw)
    elif fmt == "IA4":
        raw = b''.join(bytes([(p >> 1)*36]*3+[255*(p & 1)]) for p in raw)
    elif fmt != "RGBA32":
        raise ValueError(fmt)
    return Image.frombytes("RGBA", (w, h), raw)
