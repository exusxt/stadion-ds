"""Maintainers only. Refresh relative archive indices from a verified USA 1.0 dump."""
import hashlib, json, re, struct, sys
from pathlib import Path

here = Path(__file__).resolve().parent
src = here.parents[1] / 'src/port'
hashes = re.findall(r'"([0-9a-f]{40})", PORT_ROM_(\w+)', (src/'rom_check.h').read_text())
rom = Path(sys.argv[1]).read_bytes()
assert hashlib.sha1(rom).hexdigest() == hashes[0][0]
data = json.loads((here/'layout.json').read_text())
maps = {}
for name, block in re.findall(r'sSegments_(\w+)\[\] = \{(.*?)\};', (src/'generated/rom_layouts.c').read_text(), re.S):
    maps[name] = {a:(c,d) for a,b,c,d in (tuple(int(x,16) for x in row) for row in
        re.findall(r'\{ (0x\w+), (0x\w+), (0x\w+), (0x\w+) \}',block))}
addresses = {}
for start in sorted({s['us'][0] for s in data['files'].values()}):
    a,c = next((a,c) for a,(c,d) in maps['us'].items() if c<=start<d)
    index = -1
    if start-c>16:
        count = struct.unpack_from('>I',rom,c+12)[0]
        assert count<5000
        index = next((i for i in range(count) if struct.unpack_from('>I',rom,c+16*i+16)[0] in (start-c,start-c-16)),-1)
        if index<0: print('relative',hex(start))
        else: delta=start-c-struct.unpack_from('>I',rom,c+16*index+16)[0]
    addresses[start]=[index,delta if index>=0 else start-c,rom.startswith(b'PERS-SZP',start),
        [a if n=='US_REV2' else maps.get(n.lower(),{}).get(a,[None])[0] for _,n in hashes]]
data.update(roms=hashes,addresses=addresses)
(here/'layout.json').write_text(json.dumps(data,separators=(',',':')).replace('},"','},\n"'))
