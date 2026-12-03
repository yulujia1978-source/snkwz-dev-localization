import importlib.util
from pathlib import Path
import tempfile
from types import SimpleNamespace
import json
s=importlib.util.spec_from_file_location('steamos',Path(__file__).parents[1]/'tools/steamos_emulators.py')
m=importlib.util.module_from_spec(s);s.loader.exec_module(m)
which=lambda x: '/usr/bin/'+x if x in {'flatpak','retroarch','PPSSPPSDL'} else None
calls=[]
def run(argv,**kw):
    calls.append(argv);assert kw['timeout']==5
    return SimpleNamespace(returncode=0,stdout='org.libretro.RetroArch\nnet.pcsx2.PCSX2\norg.ppsspp.PPSSPP\n')
found=m.discover(which,run,'linux')
assert len(found)==5 and all('android' not in str(p) for p in found)
assert calls[0]==['/usr/bin/flatpak','list','--app','--columns=application']
assert not m.discover(lambda x:None,run,'linux')
try:m.discover(which,run,'darwin');raise AssertionError('wrong host accepted')
except RuntimeError:pass
with tempfile.TemporaryDirectory() as folder:
    root=Path(folder);rom=root/'中文 Game $(safe).iso';rom.write_bytes(b'legal synthetic fixture')
    ra=next(x for x in found if x['adapter']=='retroarch' and x['kind']=='flatpak')
    try:m.command(ra,'GBA',rom,user_home=root);raise AssertionError('missing core accepted')
    except ValueError as e:assert 'CORE_MISSING' in str(e)
    core=root/'.var/app/org.libretro.RetroArch/config/retroarch/cores/mgba_libretro.so';core.parent.mkdir(parents=True);core.write_bytes(b'fixture')
    argv=m.command(ra,'GBA',rom,user_home=root);assert f"--filesystem={rom.resolve().parent}:ro" in argv;assert argv[-3:]==['-L',str(core.resolve()),str(rom.resolve())]
    psp=next(x for x in found if x['adapter']=='ppsspp');assert m.command(psp,'PSP',rom)[-1]==str(rom.resolve())
    try:m.command(psp,'PS2',rom);raise AssertionError('wrong platform')
    except ValueError as e:assert 'ROM_INCOMPATIBLE' in str(e)
    config=root/'settings/emulators.json';m.save_choice(config,'GBA',ra);m.save_choice(config,'PSP',psp)
    assert json.loads(config.read_text())['GBA']==ra
print('PASS SteamOS adapter: native/Flatpak discovery, host separation, missing emulator/core, Linux core suffix, safe Unicode/space argv, persisted choices (mocked discovery; no Steam Deck gameplay)')
