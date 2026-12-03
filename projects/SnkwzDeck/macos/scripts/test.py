"""Integration checks using the installed macOS SDK; no XCTest/Xcode requirement."""
import pathlib, subprocess, tempfile, zipfile, sqlite3, struct, zlib
root = pathlib.Path(__file__).resolve().parents[1]
subprocess.run(['clang','-Wall','-Wextra','-Werror','-dynamiclib','-arch','arm64','-arch','x86_64','-mmacosx-version-min=13.0',str(root/'Native/input_adapter.c'),'-o',str(root/'Sources/SnkwzDeck/Resources/deck-input.dylib')],check=True)
subprocess.run(['codesign','--force','--sign','-',str(root/'Sources/SnkwzDeck/Resources/deck-input.dylib')],check=True)
subprocess.run(['python3',str(root/'scripts/test-input-adapter.py')],check=True)
subprocess.run(['swift', 'build'], cwd=root, check=True)
bin_dir = pathlib.Path(subprocess.check_output(['swift', 'build', '--show-bin-path'], cwd=root, text=True).strip())
def png(width=2, height=2):
    def chunk(tag, data):
        return struct.pack('>I', len(data)) + tag + data + struct.pack('>I', zlib.crc32(tag+data))
    pixels = (b'\0' + bytes([40, 120, 220, 255]) * width) * height
    return b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', width, height, 8, 6, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(pixels)) + chunk(b'IEND', b'')
with tempfile.TemporaryDirectory(prefix='snkwzdeck-tests-') as directory:
    fixtures = pathlib.Path(directory)
    def write(path, data):
        file = fixtures / path
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_bytes(data if isinstance(data, bytes) else data.encode())
    for path in ['roms/FC/10-Yard Fight (Japan) (En).nes', 'roms/FC/Pegasus.nes', 'roms/FC/XML.nes', 'roms/PS1/Disc.cue', 'roms/PS1/Disc.bin', 'roms/FC/Common.nes']:
        write(path, b'')
    for path in ['roms/PS1/Disc.png', 'roms/FC/media/pegasus-cover.png', 'roms/FC/media/xml-cover.png', 'roms/FC/media/screenshot.png', 'covers/FC/boxfront/Common.png', 'covers/PS1/boxfront/Common.png', 'covers/FC/a/Duplicate.png', 'covers/FC/b/Duplicate.png', 'es/background.png']:
        write(path, png())
    write('large.png', png(2048, 1024))
    write('broken.png', b'not-an-image')
    write('roms/FC/metadata.txt', 'collection: FC\ngame: 天马游戏\nfiles:\n  Pegasus.nes\nassets.screenshot: media/screenshot.png\nassets.boxFront: media/pegasus-cover.png\n')
    write('roms/FC/gamelist.xml', '<gameList><game><path>./XML.nes</path><name>ES 游戏</name><image>./media/xml-cover.png</image></game></gameList>')
    write('es/theme.xml', '<theme><variables><title>F0F0F0</title></variables><include>colors.xml</include><view name="gamelist"><image name="background"><color>102030</color><path>background.png</path></image><textlist name="gamelist"><selectedColor>FF000080</selectedColor></textlist></view></theme>')
    write('es/colors.xml', '<theme><include>theme.xml</include><view name="gamelist"><text name="title"><color>${title}</color></text></view></theme>')
    with zipfile.ZipFile(fixtures / 'es.zip', 'w', zipfile.ZIP_DEFLATED) as archive:
        for file in (fixtures / 'es').iterdir(): archive.write(file, 'example/' + file.name)
    write('pegasus-theme/theme.cfg', 'name: 天马测试\n')
    write('pegasus-theme/theme.qml', 'Item { property color backgroundColor: "#121212"; property color accentColor: "#00aaff"; property color textColor: "#eeeeee"; /* color: "#ffffff" */ }')
    write('font-theme/font.ttf', pathlib.Path('/System/Library/Fonts/Apple Symbols.ttf').read_bytes())
    write('font-theme/background.png', png())
    write('font-theme/theme.json', '{"name":"Font Theme","font":"font.ttf","background":"background.png"}')
    write('native/theme.json', '{"name":"Native","bg":"112233","columns":5}')
    write('unsafe/theme.xml', '<theme><include>../outside.xml</include></theme>')
    write('dtd/theme.xml', '<!DOCTYPE theme [<!ENTITY x SYSTEM "file:///etc/passwd">]><theme><color>&x;</color></theme>')
    with zipfile.ZipFile(fixtures / 'unsafe.zip', 'w') as archive: archive.writestr('../theme.xml', '<theme/>')
    with zipfile.ZipFile(fixtures / 'wildcard.zip', 'w') as archive: archive.writestr('bad*.xml', '<theme/>')
    write('oversize/theme.xml', '<theme><view><image name="background"><color>112233</color><path>huge.png</path></image></view></theme>')
    write('oversize/huge.png', b'0' * (24 * 1024 * 1024 + 1))
    write('dynamic/theme.cfg', 'name: Dynamic\n')
    write('dynamic/theme.qml', 'Item { color: model.color; Component.onCompleted: runShell("do-not-run"); }')
    db = sqlite3.connect(fixtures / 'conflicts.sqlite')
    db.executescript("CREATE TABLE names(id INTEGER PRIMARY KEY,cn TEXT); CREATE TABLE lookup(platform TEXT,kind INTEGER,key TEXT,record_id INTEGER,english TEXT); INSERT INTO names VALUES(1,'错误回退'); INSERT INTO lookup VALUES('FC',0,'collision (japan)',-1,NULL); INSERT INTO lookup VALUES('FC',1,'collision',1,'Collision');")
    db.close()
    sources = [root / 'Sources/SnkwzDeck' / name for name in ['Library.swift', 'Names.swift', 'Media.swift', 'Theme.swift', 'Navigation.swift', 'Store.swift', 'CoreCatalog.swift', 'Launch.swift', 'InputSettings.swift']]
    binary = fixtures / 'feature-checks'
    subprocess.run(['swiftc', '-swift-version', '5', '-parse-as-library', '-I', str(root / 'Sources/CSQLite'), *map(str, sources), str(root / 'Tests/FeatureChecks.swift'), '-o', str(binary)], check=True)
    subprocess.run([str(binary), str(bin_dir / 'SnkwzDeck_SnkwzDeck.bundle'), str(fixtures)], check=True)
