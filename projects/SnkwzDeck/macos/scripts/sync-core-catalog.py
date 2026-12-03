"""Reuse Android platform/core presets, adding older macOS core variants."""
import json, pathlib, re
root = pathlib.Path(__file__).resolve().parents[2]
source = (root / 'app/src/main/java/io/orbit/launcher/RetroArchCores.java').read_text()
catalog = {}
for cases, rows in re.findall(r'((?:\s*case\s+"[^"]+"\s*:\s*)+)return new String\[\]\[\]\{(.*?)\};', source, re.S):
    ids = re.findall(r'\{"[^"]+","([^"]+)"\}', rows)
    for platform in re.findall(r'case\s+"([^"]+)"', cases):
        catalog[platform] = list(ids)
variants = {
    'MAME': ['mame2000', 'mame2010', 'mame2015', 'mame2016', 'hbmame'],
    '街机': ['mame2000', 'mame2010', 'mame2015', 'mame2016', 'hbmame', 'fbalpha', 'fbalpha2012', 'fbalpha2012_neogeo', 'fbalpha2012_cps1', 'fbalpha2012_cps2', 'fbalpha2012_cps3'],
    'FBNeo': ['fbalpha', 'fbalpha2012'],
    'CPS1': ['fbalpha2012_cps1', 'fbalpha2012'],
    'CPS2': ['fbalpha2012_cps2', 'fbalpha2012'],
    'CPS3': ['fbalpha2012_cps3', 'fbalpha2012'],
    'Neo Geo': ['fbalpha2012_neogeo', 'fbalpha2012'],
    'PS1': ['mednafen_psx_hw'],
    'SFC': ['snes9x2005', 'snes9x2002', 'bsnes', 'bsnes_hd_beta'],
    'GBA': ['vbam', 'vba_m'],
    'MSX': ['fmsx']
}
for platform, ids in variants.items():
    catalog[platform] = list(dict.fromkeys(catalog[platform] + ids))
output = root / 'macos/Sources/SnkwzDeck/Resources/core-platforms.json'
output.write_text(json.dumps(catalog, ensure_ascii=False, indent=2) + '\n')
print('Synced core presets for', len(catalog), 'platforms')
