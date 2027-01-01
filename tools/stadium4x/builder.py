"""Portable two-stage Stadium4x builder. No network access at runtime."""
import argparse
import hashlib
import io
import json
import os
import re
from pathlib import Path
import shutil
import struct
import tempfile
import zlib
from collections import defaultdict
from functools import lru_cache

from PIL import Image
from effects import archive, textures
from rom import jpeg_bytes, decode_pixels, decoder, rgba16, yay0

HERE = Path(__file__).resolve().parent
TEMPLATE_ROOT = r'C:\Stadium4x'
DEFAULT = Path(TEMPLATE_ROOT) if os.name == 'nt' else Path.home() / 'Stadium4x'
LAYOUT = (HERE / 'layout.json').read_bytes()
VERSION = hashlib.sha256(LAYOUT).hexdigest()
FILES, TILES = (json.loads(LAYOUT)[k] for k in ('files', 'tiles'))
GROUPS = ('01-Modelle', '02-Menues', '03-Illustrationen', '04-Symbole')
MODELS = {
    'TextureDAT2.safetensors': '5851f91a4c95d803c919dd279a9353e32b212495cf54c5fbc868eed23b9f068b',
    'Siax.pth': '560424d9f68625713fc47e9e7289a98aabe1d744e1cd6a9ae5a35e9957fd127e',
}



def write_workflow(folder, dest, group, source=None, output_name=None):
    template = HERE / 'workflows' / (group + '.chn')
    wf = json.loads(template.read_bytes())
    for node in wf['content']['nodes']:
        values = node['data']['inputData']
        for key, value in values.items():
            if isinstance(value, str) and value.startswith(TEMPLATE_ROOT + '\\'):
                values[key] = str(dest.joinpath(*value[len(TEMPLATE_ROOT)+1:].split('\\')))
                if source and values[key] == str(dest/'Input'/group):
                    values[key] = str(source)
    data = json.dumps(wf['content'], ensure_ascii=False, separators=(',', ':'))
    wf['checksum'] = hashlib.md5(data.encode()).hexdigest()
    (folder / (output_name or template.name)).write_text(json.dumps(wf, ensure_ascii=False), encoding='utf8')


def project_files(folder, dest):
    for group in GROUPS:
        for part in ('Input', 'Output'):
            (folder / part / group).mkdir(parents=True)
        write_workflow(folder, dest, group)
    (folder / 'Models').mkdir()
    for model, expected in MODELS.items():
        path = HERE / 'Models' / model
        if not path.is_file():
            raise FileNotFoundError(f'Missing model {path}. See README.md.')
        with path.open('rb') as f:
            if hashlib.file_digest(f, 'sha256').hexdigest() != expected:
                raise ValueError(f'Unexpected model checksum: {path}')
        shutil.copyfile(path, folder / 'Models' / model)
    shutil.copyfile(HERE / 'README.md', folder / 'README.md')


def pick(title):
    if os.name != 'nt':
        import subprocess
        if shutil.which('zenity') and (os.getenv('DISPLAY') or os.getenv('WAYLAND_DISPLAY')):
            result = subprocess.run(['zenity', '--file-selection', '--title', title],
                                    stdout=subprocess.PIPE, text=True)
            if result.returncode == 0 and result.stdout.strip():
                return Path(result.stdout.rstrip('\n'))
            if result.returncode == 1:
                raise SystemExit(0)
        name = input(f'{title} — path: ').strip().strip('"').strip("'")
        if not name:
            raise SystemExit(0)
        return Path(name).expanduser()
    import ctypes as c
    from ctypes import wintypes as w

    class OpenFile(c.Structure):
        _fields_ = [('size', w.DWORD), ('owner', w.HWND), ('instance', w.HINSTANCE),
                    ('filters', w.LPCWSTR), ('custom', w.LPWSTR), ('maxCustom', w.DWORD),
                    ('index', w.DWORD), ('file', w.LPWSTR), ('maxFile', w.DWORD),
                    ('fileTitle', w.LPWSTR), ('maxTitle', w.DWORD), ('dir', w.LPCWSTR),
                    ('title', w.LPCWSTR), ('flags', w.DWORD), ('offset', w.WORD),
                    ('extension', w.WORD), ('defaultExt', w.LPCWSTR), ('data', c.c_void_p),
                    ('hook', c.c_void_p), ('template', w.LPCWSTR), ('reserved', c.c_void_p),
                    ('reserved2', w.DWORD), ('flagsEx', w.DWORD)]

    buf = c.create_unicode_buffer(32768)
    dlg = OpenFile(size=c.sizeof(OpenFile), file=c.cast(buf, w.LPWSTR), maxFile=len(buf),
                   title=title, filters='ROM or capture\0*.z64;*.v64;*.n64;*.rgba\0All files\0*.*\0\0',
                   flags=0x80000 | 0x1000 | 0x800 | 8)
    if not c.windll.comdlg32.GetOpenFileNameW(c.byref(dlg)):
        err = c.windll.comdlg32.CommDlgExtendedError()
        if err:
            raise OSError(f'Windows file picker error {err}')
        raise SystemExit(0)
    return Path(buf.value)


layout = json.loads(LAYOUT)
roms = layout['roms']


def fingerprint(image):
    data = image.tobytes()
    if image.getchannel('A').getextrema()[0] == 0:
        masked = image.copy()
        masked.paste((0,0,0,0), (0,0,*image.size), image.getchannel('A').point([255]+[0]*255))
        data = masked.tobytes()
    seed = zlib.crc32(struct.pack('<II', *image.size))
    return str(zlib.crc32(data, seed) << 32 | zlib.adler32(data))


def register(folder, rows, name, image, crops=()):
    for x,y,w,h in [(0,0,*image.size), *crops]:
        if not (0<w<=1024 and 0<h<=1024 and w*h<=262144 and
                0<=x<=image.width-w and 0<=y<=image.height-h):
            continue
        key = fingerprint(image.crop((x,y,x+w,y+h)))
        rows.setdefault(key, [name,x,y,w,h,*image.size])


# title_ui and n64_logo_texture from src/port/generated/rom_layouts.c, in ROM enum order.
TITLE_UI = (0x52aba0,0x52bde0,0x52c2e0,0x51e090,0x51e590,0x51e2a0,0x521fa0,0x521c70,0x51f6e0)
BOOT_LOGO = (0x3b96b0,0x3b9750,0x3b9c50,0x3aba00,0x3abf00,0x3ac390,0x3ac1f0,0x3ac400,0x3ac360)


def register_jpeg(rows, rel, stream, width, height):
    crc,adler = zlib.crc32(stream),zlib.adler32(stream)
    # Upload order follows the padded JPEG MCU grid, even at partial edges.
    for y in range(0,height,16):
        for x in range(0,width,16):
            tile = (y//16)*((width+15)//16) + x//16
            key = (zlib.crc32(struct.pack('<4sI',b'JPEG',tile),crc)<<32) | adler
            rows[str(key)] = [rel,x,y,16,16,width,height]


def add_japanese_art(folder, rows, rom):
    # Verified JP dump. The icon and model directories have 152 and 215
    # entries respectively. The last model bank has a different layout.
    @lru_cache(maxsize=8)
    def bank(base, index):
        start, length = struct.unpack_from('>II', rom, base+16+16*index)
        data = rom[base+start:base+start+length]
        return yay0(data,24) if data.startswith(b'PERS-SZP') else data

    crops = defaultdict(set)
    for name,x,y,w,h in TILES.values():
        crops[name].add((x,y,w,h))
    for name,spec in FILES.items():
        index,delta,_,_ = layout['addresses'][str(spec['us'][0])]
        if name.startswith('Pokemon_') and 0 <= index < 152:
            buf = bank(0x818000,index)
        elif name.startswith('Modelle_') and 0 <= index < 214:
            buf = bank(0x920000,index)
        else:
            continue
        rel = GROUPS[spec['group']]+'/'+name
        image = decode_pixels(buf,delta+spec['us'][1],spec['fmt'],*spec['size'],spec.get('palette'))
        image.save(folder/'Input'/rel)
        register(folder,rows,rel,image,sorted(crops[name]))

    for match in re.finditer(b'PRESJPEG',rom):
        start = match.start()+struct.unpack_from('>I',rom,match.start()+8)[0]
        stream = jpeg_bytes(rom[start:start+524288])
        with Image.open(io.BytesIO(stream)) as jpg:
            image = jpg.convert('RGBA')
        rel = GROUPS[2]+f'/jp_{start:08X}.png'
        image.save(folder/'Input'/rel)
        register(folder,rows,rel,image)
        register_jpeg(rows,rel,stream,*image.size)


def add_display_assets(folder, version, rows, rom):
    if hashlib.sha1(rom).hexdigest() != roms[version][0]:
        raise ValueError('Choose the exact same ROM used for export')
    if roms[version][1] == 'JP':
        return add_japanese_art(folder,rows,rom)
    decode = decoder(rom, version, layout)
    for name,spec in FILES.items():
        if spec['fmt'] != 'JPEG':
            continue
        rel = GROUPS[spec['group']]+'/'+name
        if not (folder/'Input'/rel).is_file():
            continue
        stream = decode(spec, jpeg_stream=True)
        register_jpeg(rows, rel, stream, *spec['size'])

    # The international title prompt is IA8, not part of the background JPEG.
    raw = yay0(rom,TITLE_UI[version]+24)[:1500]
    prompt = Image.frombytes('RGBA',(100,15),b''.join(
        bytes([v//16*17]*3+[v%16*17]) for v in raw))
    logo = Image.frombytes('RGBA',(128,112),rgba16(yay0(rom,BOOT_LOGO[version]+24)))
    for name,image,tiles in [('title_start.png',prompt,[]),
                             ('boot_logo.png',logo,[(0,y,128,16) for y in range(0,112,16)])]:
        rel = GROUPS[1]+'/'+name
        image.save(folder/'Input'/rel)
        register(folder,rows,rel,image,tiles)


# See game/src/graphics_textures.c. International banks have 144 widths, 144 IA8 cells
# and one trailing intensity tile. Identify the whole sequence, not a
# single size (other archives can have the same decompressed length).
FONT_CELLS = ((16,10), (16,12), (16,16), (24,20), (24,24), (32,32))


def archive_base(version):
    """Where a release keeps its battle effects. JP: see game/src/display_object_textures.c."""
    effect = next(spec for name,spec in FILES.items() if name.startswith('Effekte_'))
    return layout['addresses'][str(effect['us'][0])][3][version] or 0x8C8000


def add_rom_extras(folder, version, rows, rom):
    extra = json.loads((HERE/'extra.json').read_bytes())
    archives = {int(size): specs for size,specs in extra['archives'].items()}
    international = roms[version][1] != 'JP'
    before = len(rows)

    def save(image, expected=None, prefix='rom'):
        key = fingerprint(image)
        if key in rows or (expected and key != expected) or not image.getbbox():
            return False
        # the effects known before are in the first group, too
        group = GROUPS[0 if prefix == 'effect' else 3 if max(image.size)<=48 else 1]
        rel = f'{group}/{prefix}_{key}.png'
        image.save(folder/'Input'/rel)
        register(folder,rows,rel,image)
        return True

    # Reuse full, already upscaled menu art for the strips uploaded by Fast3D.
    for name,spec in FILES.items():
        w,h = spec['size']
        step = {(196,64):4, (144,96):12, (64,64):28}.get((w,h))
        if not step or spec['fmt'] != 'RGBA16':
            continue
        rel = GROUPS[spec['group']]+'/'+name
        path = folder/'Input'/rel
        if path.is_file():
            with Image.open(path) as im:
                register(folder, rows, rel, im.convert('RGBA'),
                         [(0,y,w,min(step,h-y)) for y in range(0,h,step)])

    count = 0
    for _,data in archive(rom,archive_base(version)):
        for _,offset,fmt,w,h in textures(data):
            count += save(decode_pixels(data,offset,fmt,w,h),prefix='effect')
    print(count,'additional battle effect images')

    for bases,specs in extra['fragments'].values():
        base = bases[version]
        if base is not None:
            for offset,fmt,w,h,key in specs:
                save(decode_pixels(rom,base+offset,fmt,w,h),key)

    banks = [(m.start()+24,struct.unpack_from('>I',rom,m.start()+28)[0])
             for m in re.finditer(b'PERS-SZP',rom) if rom.startswith(b'Yay0',m.start()+24)]
    sizes = [size for _,size in banks]
    header, cells = (144,144) if international else (0,256)
    font_sizes = [header+(cells+1)*w*h for w,h in FONT_CELLS]
    for i,(base,size) in enumerate(banks):
        if sizes[i:i+6] == font_sizes:
            for (addr,_),(w,h) in zip(banks[i:i+6],FONT_CELLS):
                buf = yay0(rom,addr)
                for cell in range(cells+1):
                    fmt = 'IA8' if cell < cells else 'I8'
                    save(decode_pixels(buf,header+cell*w*h,fmt,w,h),prefix='font')
        if size not in archives:
            continue
        buf = yay0(rom,base)
        for offset,fmt,w,h,key,localized in archives[size]:
            # Only localized fixed slots in unique international UI banks
            # may differ. Other candidates must match a known decoded tile.
            translated = localized and international and sizes.count(size)==1
            if key not in rows or translated:
                save(decode_pixels(buf,offset,fmt,w,h),None if translated else key)
    print(len(rows)-before,'additional ROM keys')


def update_workflows(folder, rows):
    # Only queue missing outputs. Repeating an upgrade after a partial run
    # should never force a second upscale of finished images.
    for idx,group in enumerate(GROUPS,6):
        files = sorted({name for name,*_ in rows.values()
                        if name.startswith(group+'/') and not (folder/'Output'/name).is_file()})
        if not files:
            continue
        source = Path(tempfile.mkdtemp(prefix='Update-'+group+'-',dir=folder))
        for name in files:
            shutil.copyfile(folder/'Input'/name,source/Path(name).name)
        workflow = f'{idx:02d}-Update-{group[3:]}.chn'
        write_workflow(folder,folder,group,source,workflow)
        print('Run',workflow,'for',len(files),'images')


def export(folder, path):
    if folder.exists():
        raise ValueError(f'Move the existing project first: {folder}')
    rom = path.read_bytes()
    try:
        version = [r[0] for r in roms].index(hashlib.sha1(rom).hexdigest())
    except ValueError:
        raise ValueError('Select a supported big-endian Stadion ROM (.z64)') from None
    decode = decoder(rom, version, layout)
    crops = defaultdict(set)
    for name,x,y,w,h in TILES.values():
        crops[name].add((x,y,w,h))
    rows = {}
    folder.parent.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory(dir=folder.parent) as tmp:
        base = Path(tmp)/'project'
        project_files(base,folder)
        skipped = 0
        if roms[version][1] != 'JP':
            for name,spec in FILES.items():
                try:
                    image = decode(spec)
                except (OSError,ValueError,IndexError,struct.error):
                    skipped += 1
                    continue
                rel = GROUPS[spec['group']]+'/'+name
                image.save(base/'Input'/rel)
                register(base,rows,rel,image,sorted(crops[name]))
        else:
            print('Japan: exporting model textures, icons, backgrounds and recognized shared graphics.')
        add_display_assets(base,version,rows,rom)
        add_rom_extras(base,version,rows,rom)
        (base/'ds.json').write_text(json.dumps([VERSION,version,rows]))
        base.rename(folder)
    print(folder,roms[version][1],len(rows),'unique keys, skipped',skipped)


def capture(folder, version, rows, path):
    directory = path if path.is_dir() else path.parent
    if directory.name != str(version):
        raise ValueError(f'Select the original numbered capture directory {version}')
    before = len(rows)
    for p in directory.glob('*.rgba'):
        if not 8 < p.stat().st_size <= 1048584:
            continue
        data = p.read_bytes()
        w,h = struct.unpack_from('<II',data)
        if not (0<w<=1024 and 0<h<=1024 and len(data)==8+4*w*h):
            continue
        image = Image.frombytes('RGBA',(w,h),data[8:])
        key = fingerprint(image)
        if key != p.stem or key in rows:
            continue
        rel = GROUPS[3 if max(w,h)<=48 else 1]+'/thor_'+key+'.png'
        image.save(folder/'Input'/rel)
        register(folder,rows,rel,image)
    tmp = folder/'ds.tmp'
    tmp.write_text(json.dumps([VERSION,version,rows]))
    tmp.replace(folder/'ds.json')
    print(len(rows)-before,'new images')


def build(folder, version, rows):
    @lru_cache(maxsize=8)
    def load(name,width,height):
        path = folder/'Output'/name
        with Image.open(path) as image:
            if image.size != (width*4,height*4):
                raise ValueError(f'Expected 4x output: {path}')
            return image.convert('RGBA')

    if not 0<len(rows)<=200000:
        raise ValueError('Expected 1 to 200000 texture entries')
    target = folder/f'Stadion-{roms[version][1]}-4x.sds4'
    with tempfile.TemporaryDirectory(dir=folder) as tmp:
        path = Path(tmp)/'pack'
        with path.open('wb') as out:
            out.write(struct.pack('<4sIII',b'SDS4',1,version,len(rows)))
            index = bytearray()
            out.seek(16+24*len(rows))
            for key,(name,x,y,w,h,width,height) in rows.items():
                image = load(name,width,height)
                tile = image.crop((4*x,4*y,4*(x+w),4*(y+h)))
                data = zlib.compress(tile.tobytes(),2)
                if out.tell()+len(data)>0xffffffff:
                    raise ValueError('Pack exceeds 4 GiB')
                index.extend(struct.pack('<QIIII',int(key),w,h,out.tell(),len(data)))
                out.write(data)
            out.seek(16)
            out.write(index)
        path.replace(target)
    print(target)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('action',choices=['export','capture','build','upgrade'],nargs='?')
    parser.add_argument('--folder',type=Path,default=DEFAULT)
    parser.add_argument('--rom',type=Path)
    parser.add_argument('--capture',type=Path)
    args = parser.parse_args()
    action = args.action or {'1':'export','2':'capture','3':'build','4':'upgrade'}.get(input(
        '1 Export ROM\n2 Add optional Thor captures\n3 Build after chaiNNer\n4 Upgrade existing project with same ROM\n> ').strip())
    folder = args.folder.resolve()
    if action=='export':
        export(folder,args.rom or pick('Select Stadion .z64'))
    elif action:
        tag,version,rows = json.loads((folder/'ds.json').read_bytes())
        if tag!=VERSION:
            raise ValueError('Use the same builder version used to export this project')
        if action=='upgrade':
            path = args.rom or pick('Select the original project ROM')
            rom = path.read_bytes()
            add_display_assets(folder,version,rows,rom)
            add_rom_extras(folder,version,rows,rom)
            update_workflows(folder,rows)
            tmp = folder/'ds.tmp'
            tmp.write_text(json.dumps([VERSION,version,rows]))
            tmp.replace(folder/'ds.json')
            print('Run only the listed workflows, then choose 3 to rebuild.')
        elif action=='capture':
            capture(folder,version,rows,args.capture or pick('Select one .rgba from the numbered folder'))
        else:
            build(folder,version,rows)


if __name__=='__main__':
    try:
        main()
    except (OSError,ValueError) as error:
        raise SystemExit(str(error))
