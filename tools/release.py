"""Build and check local Landlord releases. Python 3.10+, standard library only, no network."""
import argparse
import hashlib
import json
from pathlib import Path
import posixpath
import re
import shutil
from urllib.parse import unquote
import zipfile

ROOT = Path(__file__).resolve().parents[1]
DIST = ROOT / 'dist'
PREVIEWS = ROOT / 'docs/preview'
CONFIG = dict(line.split('=', 1) for line in (ROOT / 'gradle.properties').read_text('utf-8').splitlines()
              if '=' in line and not line.startswith('#'))
MC = CONFIG['minecraft_version']
VERSION = CONFIG['mod_version'] + '+mc' + MC
APP = 'Landlord-' + MC
JAR = f'landlord-{VERSION}.jar'
MAPS = {name: f'{name}-{MC}.zip' for name in ('RiverValley', 'RiverTrial')}
PRINT = 'Songfeng-Atlas.png'
PACK = APP + '.mrpack'
DELIVERY = APP + '.zip'
FILES = (JAR, *MAPS.values(), PRINT, PACK)
RELEASES = 'https://github.com/TaiRuiQu/Landlord/releases/download/'
DOWNLOAD = RELEASES + 'v' + CONFIG['mod_version'] + '/'
CHECKSUMS = 'SHA256SUMS.txt'
API = {
    'path': 'mods/fabric-api-0.169.0+26.3.jar',
    'env': {'client': 'required', 'server': 'required'},
    'downloads': ['https://cdn.modrinth.com/data/P7dR8mSH/versions/nhe4QKNC/fabric-api-0.169.0%2B26.3.jar'],
    'hashes': {'sha1': 'c44058a55280aea963774abe2861bdb21a22620f',
               'sha512': 'de3cf06d71059aeaf57f8e24ef32ca32316ef0d97b499998797807c30d87509868dad221d752658d50f0a4940342cd4dbe11ded3aa7a04b8c9c3c2c2c86b6772'},
    'fileSize': 1830910
}
DEPS = {'minecraft': MC, 'fabric-loader': CONFIG['loader_version']}
DOCS = ['README.md', '开始试玩.html', 'GAME_DESIGN.md', 'CATALOG.md', 'PLAYTEST.md',
        'AGENTS.md', 'CONTRIBUTING.md', 'CHANGELOG.md', 'LICENSE', 'ASSETS.md',
        'docs/安装与验收.md', 'docs/玩家手册.md', 'docs/开发与接手.md', 'docs/地图与发布.md',
        'docs/history/PLAYTEST_NOTES.md', 'docs/catalog.js', 'docs/guide.css', 'docs/guide.js']
STATIC_PREVIEWS = ['songfeng.png', 'qingxi.png', 'shancheng.png', 'yidao.png', 'songling.png', 'chitong.png',
                   'qingsui.png', 'chifeng.png', 'frontier.png', 'gallery.png', 'foley.mp3', 'valley.png', 'crest.png']
SAMPLES = [key + '.ogg' for key in 'tap1 tap2 leaf atlas pin seal blocked trade study muster banner'.split()]


def check(condition, message):
    if not condition:
        raise ValueError(message)


def digest(data):
    return hashlib.sha256(data).hexdigest()


def checksum(names):
    return ''.join(f'{digest((DIST / name).read_bytes())}  {name}\n' for name in names)


def index():
    check(API['path'] == 'mods/fabric-api-' + CONFIG['fabric_api_version'] + '.jar',
          'Update the validated API dependency when changing versions')
    return {'formatVersion': 1, 'game': 'minecraft', 'versionId': VERSION,
            'name': 'Landlord · 河谷争矿', 'summary': '第一赛季 · 松风渡生存地图与双人试营',
            'files': [API], 'dependencies': DEPS}


def write_zip(target, entries):
    temp = target.with_suffix(target.suffix + '.tmp')
    with zipfile.ZipFile(temp, 'w', compression=zipfile.ZIP_DEFLATED) as out:
        for name, data in sorted(entries.items()):
            info = zipfile.ZipInfo(name, (2026, 12, 12, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o100644 << 16
            out.writestr(info, data)
    check(read_zip(temp) == entries, 'Zip round trip: ' + target.name)
    temp.replace(target)


def read_zip(path):
    with zipfile.ZipFile(path) as src:
        files = {}
        for info in src.infolist():
            name = info.filename
            check(not name.startswith('/') and '\\' not in name and ':' not in name
                  and '..' not in name.split('/') and name not in files, 'Unsafe entry ' + name)
            if not info.is_dir():
                files[name] = src.read(info)
        return files


def validate_jar():
    contents = read_zip(DIST / JAR)
    meta = json.loads(contents['fabric.mod.json'])
    check(meta['id'] == 'landlord' and meta['version'] == VERSION and meta['depends']['minecraft'] == MC, 'Wrong mod metadata')
    for note in ('LICENSE', 'ASSETS.md'):
        check(contents[note] == (ROOT / note).read_bytes(), 'Rebuild JAR after changing ' + note)
    base = 'dev/rivervalley/landlord/'
    for name in ['Landlord', 'client/LandlordClient', 'client/AtlasScreen', 'client/LedgerScreen',
                 'client/TacticsScreen', 'client/Pointer', 'client/FrontierLights', 'ui/Frontiers',
                 'Quarry', 'QuarryQueue', 'core/MineSites', 'core/Engine', 'FirstLine']:
        check(base + name + '.class' in contents, 'Missing class ' + name)
    check(not any('ServerTests' in n or '/workshop/' in n or 'TrialInspection' in n or n.startswith('net/minecraft/')
                  for n in contents), 'Test or game code in mod')
    media = 'assets/landlord/'
    check(media+'atlas/songfeng.relief' in contents, 'Missing survey')
    check(media+'textures/particle/frontier.png' in contents, 'Missing frontier sprite')
    sounds = json.loads(contents[media+'sounds.json'])
    check(len(sounds) == 10 and sum(n.endswith('.ogg') for n in contents) == 11, 'Missing SFX')
    for k, v in sounds.items():
        for variant in v['sounds']:
            name = variant['name'] if isinstance(variant, dict) else variant
            sound = media + 'sounds/' + name.split(':')[-1] + '.ogg'
            check(contents[sound].startswith(b'OggS'), 'Unplayable entry: '+k)
    print('JAR', VERSION, sum(n.endswith('.class') for n in contents), 'classes,',
          sum(n.endswith('.png') for n in contents), 'textures, 11 OGG files')


def pack_entries():
    items = {'modrinth.index.json': json.dumps(index(), ensure_ascii=False, indent=2).encode('utf-8'),
             'overrides/mods/' + JAR: (DIST / JAR).read_bytes()}
    for world, name in MAPS.items():
        entries = read_zip(DIST / name)
        check(world+'/level.dat' in entries and world+'/icon.png' in entries, 'Invalid world')
        check(world+'/data/landlord/songfeng-v1' in entries, 'Missing survey marker')
        survey = json.loads(entries[world+'/data/landlord/quarries.json'])
        check([s['id'] for s in survey] == [4,5] and survey == json.loads((PREVIEWS/'quarries.json').read_text('utf-8')),
              'Atlas and mine survey differ')
        for site in survey:
            pos = site['post']
            xyz = '  '.join(str(pos[key]) for key in 'xyz')
            check(xyz in (ROOT/'docs/guide.js').read_text('utf-8') and
                  xyz.replace('  ', ' ') in (ROOT/'docs/玩家手册.md').read_text('utf-8'), 'Incorrect printed coordinates')
        check((world+'/data/landlord/trial-estates.json' in entries) == (world == 'RiverTrial'), 'Wrong estates')
        for path, data in entries.items():
            check(path.startswith(world + '/') and not any(word in path for word in (
                'session.lock', 'season.json', 'season.previous.json', 'playerdata/', '/players/',
                '/advancements/', '/stats/', 'level.dat_old', 'latest.log')), 'Unexpected world data ' + path)
            items['client-overrides/saves/' + path] = data
    return items


def check_api(path):
    data = path.read_bytes()
    check(len(data) == API['fileSize'] and all(hashlib.new(alg, data).hexdigest() == expected
          for alg, expected in API['hashes'].items()), 'Fabric API checksum mismatch')
    print('Fabric API checked against index (size, SHA-1, SHA-512)')


def prepare():
    required = [ROOT / 'build/libs' / JAR, ROOT / 'build/previews' / PRINT, *(DIST / name for name in MAPS.values())]
    missing = [str(path.relative_to(ROOT)) for path in required if not path.is_file()]
    check(not missing, 'Missing release inputs: ' + ', '.join(missing) + '. See docs/地图与发布.md')
    DIST.mkdir(exist_ok=True)
    shutil.copyfile(ROOT / 'build/libs' / JAR, DIST / JAR)
    validate_jar()
    shutil.copyfile(ROOT / 'build/previews' / PRINT, DIST / PRINT)
    write_zip(DIST / PACK, pack_entries())
    print('Built', PACK)


def catalog():
    results = {}
    for row in (ROOT / 'CATALOG.md').read_text('utf-8').splitlines():
        if re.match(r'^\| (?:[A-FKTU]\d\d) \|', row):
            values = [col.strip() for col in row.strip('|').split('|')]
            check(values[0] not in results, 'Duplicate '+values[0])
            results[values[0]] = values[1:]
    check(len(results) == 61, 'Catalog incomplete')
    data = json.dumps(results, ensure_ascii=False, indent=2)
    return ('/* Built from CATALOG.md by tools/release.py */\nconst handbookCatalog = ' + data
            + ';\nif (typeof module !== "undefined") module.exports = handbookCatalog;\n')


def write_catalog():
    (ROOT / 'docs/catalog.js').write_text(catalog(), encoding='utf-8', newline='\n')


def make_docs():
    PREVIEWS.mkdir(exist_ok=True, parents=True)
    (PREVIEWS / 'sounds').mkdir(exist_ok=True)
    with zipfile.ZipFile(DIST / JAR) as mod:
        for clip in SAMPLES:
            (PREVIEWS / 'sounds' / clip).write_bytes(mod.read('assets/landlord/sounds/' + clip))
    for file in pics_in_release() + ['atlas-320.png']:
        source = ROOT / 'build/previews' / file
        if source.is_file():
            shutil.copyfile(source, PREVIEWS / file)
    for name in ['valley.png', 'crest.png']:
        shutil.copyfile(ROOT / 'src/main/resources/assets/landlord/textures/gui' / name, PREVIEWS / name)
    write_catalog()


def guide_files():
    previews = ['docs/preview/' + n for n in sorted(set(STATIC_PREVIEWS+pics_in_release()))]
    previews.extend('docs/preview/sounds/'+n for n in SAMPLES)
    return {file: (ROOT / file).read_bytes() for file in DOCS + previews}


def offline_doc(name, data):
    """Use sibling files in the player ZIP and versioned GitHub downloads in a checkout."""
    if not name.endswith(('.md', '.html')):
        return data
    up = '../' * name.count('/')
    text = data.decode('utf-8')

    def local(match):
        asset = unquote(match[1])
        check(asset in (*FILES, DELIVERY, CHECKSUMS), 'Unknown release asset in ' + name + ': ' + asset)
        return up + ('开始试玩.html' if asset == DELIVERY else 'dist/' + asset)

    text = re.sub(re.escape(DOWNLOAD) + r'([-\w.%+]+)', local, text)
    if name == '开始试玩.html':
        text = text.replace('src="docs/preview/songfeng-atlas-854.png"', 'src="dist/' + PRINT + '"')
    check(RELEASES not in text, 'Outdated release link in ' + name)
    return text.replace('下载完整试玩包', '打开离线手册').replace('含离线图鉴的完整包', '打开离线图鉴').encode('utf-8')


def release_entries():
    info = {name: offline_doc(name, data) for name, data in guide_files().items()}
    for name in FILES:
        info['dist/' + name] = (DIST / name).read_bytes()
    info['dist/' + CHECKSUMS] = checksum(FILES).encode('utf-8')
    return {APP + '/' + name: contents for name, contents in info.items()}


def pics_in_release():
    # Only fixed, project-authored examples. Never collect user screenshots or logs.
    samples = 'atlas-580 contest devices dialog handbook-electric handbook-farm handbook-monument ledger-320 ledger-428 ledger-568 research-320 research-428 research-568 research-path songfeng-atlas-320 songfeng-atlas-580 songfeng-atlas-854 tactics tactics-confirm'.split()
    trial = 'arrival atlas build camp contest diplomacy escrow estate farm help history home lab land mines offer outcome oven packer path people rank report research squad start trade waiting waterwheel windmill works'.split()
    return [n+'.png' for n in samples]+['trial-'+n+'.png' for n in trial]


def check_links(files):
    for item, raw in files.items():
        if item == 'docs/guide.js':
            # Gallery names are assigned dynamically, not present as literal img links.
            images = re.findall(r"'((?:trial-|songfeng-atlas-|handbook-)[a-z0-9-]+|devices|tactics(?:-confirm)?|contest|qingxi|yidao|shancheng|songling|chitong|qingsui|chifeng|songfeng|gallery|frontier)'", raw.decode('utf-8'))
            check(len(images) >= 30, 'Cannot find guide illustrations')
            for image in images:
                check('docs/preview/'+image+'.png' in files, 'Gallery missing '+image)
        if not item.endswith(('.md', '.html', '.css')):
            continue
        links = re.findall(r'(?:\]\(|(?:src|href)="|url\(["\x27]?)([^\s"\x27\)]+)', raw.decode('utf-8'))
        for url in links:
            if url.startswith(('https://', '#', 'data:')):
                continue
            local = posixpath.normpath(posixpath.join(posixpath.dirname(item), unquote(url.split('#')[0])))
            check(local in files, 'Broken local link in '+item+' to '+local)


def check_docs():
    files = guide_files()
    check(files['docs/catalog.js'].decode('utf-8').replace('\r\n', '\n') == catalog(),
          'Outdated catalog. Run python tools/release.py --catalog')
    check_links(files)
    offline = {name: offline_doc(name, data) for name, data in files.items()}
    offline.update({'dist/' + name: b'' for name in (*FILES, CHECKSUMS)})
    check_links(offline)
    for world, name in MAPS.items():
        link = f'id="{world}" href="dist/{name}"'
        check(link in offline['开始试玩.html'].decode('utf-8'), 'Missing map link: ' + world)
    for clip in SAMPLES:
        check(files['docs/preview/sounds/' + clip] == (ROOT / 'src/main/resources/assets/landlord/sounds' / clip).read_bytes(),
              'Outdated audio preview: ' + clip)
    print('Checked', len(files), 'guide files, catalog, audio and links in both source and offline editions')


def verify():
    validate_jar()
    check(read_zip(DIST / PACK) == pack_entries(), 'Modrinth index or overrides differ from the release')
    files = read_zip(DIST / DELIVERY)
    check(files == release_entries(), 'Release differs from local files')
    with zipfile.ZipFile(DIST / JAR) as mod:
        for clip in SAMPLES:
            check(files[APP+'/docs/preview/sounds/'+clip] == mod.read('assets/landlord/sounds/'+clip),
                  'Preview differs from game audio: '+clip)
    check((DIST / 'SHA256SUMS.txt').read_text('utf-8') == checksum((*FILES, DELIVERY)), 'Bad checksum file')
    check_links({key.removeprefix(APP + '/'): value for key, value in files.items()})
    print('Validated', len(files), 'files including guides, both maps, SHA-256 and mrpack contents')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--api', type=Path, help='independently verify the pinned Fabric API JAR')
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument('--verify', action='store_true', help='only check, never rebuild the release')
    mode.add_argument('--prepare', action='store_true', help='stage the JAR, mrpack, atlas and refresh guide assets')
    mode.add_argument('--check-docs', action='store_true', help='validate both guide editions without a build or maps')
    mode.add_argument('--catalog', action='store_true', help='regenerate docs/catalog.js from CATALOG.md only')
    args = parser.parse_args()
    if args.api:
        check_api(args.api)
    if args.catalog:
        write_catalog()
    elif args.prepare:
        prepare()
        make_docs()
    else:
        check_docs()
        if not args.check_docs:
            if not args.verify:
                prepare()
                write_zip(DIST / DELIVERY, release_entries())
                (DIST / CHECKSUMS).write_text(checksum((*FILES, DELIVERY)), 'utf-8', newline='\n')
            verify()
