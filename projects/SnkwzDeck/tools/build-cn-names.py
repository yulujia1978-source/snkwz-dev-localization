#!/usr/bin/env python3
"""Compile supplied rom-name-cn ZIP into an indexed offline SQLite asset. No ROM bytes."""
import csv, hashlib, io, json, re, sqlite3, unicodedata, zipfile
from collections import defaultdict
from pathlib import Path
import xml.etree.ElementTree as ET
ROOT=Path(__file__).resolve().parent.parent
ZIP=next((p for p in [ROOT/'rom-name-cn-master.zip',ROOT/'ruanjian/rom-name-cn-master.zip'] if p.is_file()),ROOT/'rom-name-cn-master.zip')
OUT=ROOT/'app/src/main/assets/databases'
PLATFORMS={
'Arcade - CPS1':'ARCADE','Arcade - CPS2':'ARCADE','Arcade - CPS3':'ARCADE','Arcade - NEOGEO':'ARCADE',
'Atari - Atari 2600':'Atari 2600','Atari - Atari 5200':'Atari 5200','Atari - Atari 7800':'Atari 7800',
'Bandai - WonderSwan':'WonderSwan','Bandai - WonderSwan Color':'WonderSwan Color',
'Microsoft - MSX':'MSX','Microsoft - MSX2':'MSX',
'NEC - PC Engine - TurboGrafx-16':'PCE','NEC - PC Engine SuperGrafx':'PCE','NEC - PC Engine CD & TurboGrafx CD':'PCE-CD',
'Nintendo - Family Computer Disk System':'FDS','Nintendo - Game Boy':'GB','Nintendo - Game Boy Color':'GBC','Nintendo - Game Boy Advance':'GBA',
'Nintendo - GameCube':'GC','Nintendo - New Nintendo 3DS':'3DS','Nintendo - Nintendo 3DS':'3DS','Nintendo - Nintendo 64':'N64','Nintendo - Nintendo DS':'NDS',
'Nintendo - Nintendo Entertainment System':'FC','Nintendo - Sufami Turbo':'SFC','Nintendo - Super Nintendo Entertainment System':'SFC','Nintendo - Wii':'Wii',
'Panasonic - 3DO Interactive Multiplayer':'3DO','SNK - NeoGeo Pocket':'Neo Geo Pocket','SNK - NeoGeo Pocket Color':'Neo Geo Pocket Color',
'Sega - 32X':'32X','Sega - Dreamcast':'DC','Sega - Game Gear':'GG','Sega - Master System - Mark III':'SMS','Sega - Mega CD & Sega CD':'Mega-CD','Sega - Mega Drive - Genesis':'MD','Sega - Saturn':'SS','Sony - PlayStation Portable':'PSP','Sony - PlayStation':'PS1'}
def key(s):return re.sub(r'\s+',' ',unicodedata.normalize('NFKC',s).strip()).lower()
def han(s):return any('\u3400'<=c<='\u9fff' or '\U00020000'<=c<='\U0003134f' for c in s)
def base(s):
 # Only documented region/language/revision/disc decoration is removable. Game title punctuation remains.
 while True:
  m=re.search(r'\s+\(([^()]*)\)$',s)
  if not m or not re.match(r'(?i)^(USA|Europe|Japan|World|Asia|Korea|China|Brazil|Australia|France|Germany|Spain|Italy|Russia|Taiwan|Hong Kong|Canada|Sweden|Netherlands|En(?:,|$)|Ja(?:,|$)|Rev\b|Disc\b|Disk\b|v\d)',m.group(1)):return s
  s=s[:m.start()]
def build():
 OUT.mkdir(parents=True,exist_ok=True);dbpath=OUT/'rom-name-cn.sqlite';tmp=dbpath.with_suffix('.part');tmp.unlink(missing_ok=True)
 report={'zip_sha256':hashlib.sha256(ZIP.read_bytes()).hexdigest(),'files':[],'license':'No standalone LICENSE file. README requests noncommercial use, attribution and retaining its copyright statement.','unsupported_requested':['PS2','complete MAME','FBNeo outside CPS1/CPS2/CPS3/NeoGeo']}
 records=[];candidates=defaultdict(set);bases=defaultdict(list);by_en=defaultdict(list)
 with zipfile.ZipFile(ZIP) as z:
  # Extract only inspected metadata into a dedicated tools directory, never arbitrary ZIP paths.
  dest=ROOT/'tools/rom-name-cn/source';dest.mkdir(parents=True,exist_ok=True)
  for n in z.namelist():
   if n.endswith('/') or not n.lower().endswith(('.csv','.md','.json','.dat')):continue
   parts=Path(n).parts
   if '..' in parts or Path(n).is_absolute():raise ValueError('unsafe ZIP path')
   target=dest.joinpath(*parts[1:]);target.parent.mkdir(parents=True,exist_ok=True);target.write_bytes(z.read(n))
  alias=json.loads(z.read('rom-name-cn-master/name_alias(Chinese).json'))
  readme=z.read('rom-name-cn-master/README.md').decode('utf-8-sig')
  (OUT/'rom-name-cn-NOTICE.txt').write_text('中文名称数据来源：用户提供的 ROM Name CN / rom-name-cn-master.zip\n非商业用途；保留原作者声明。SnkwzDeck 仅转换格式，未自行翻译。\n\n'+readme)
  for n in sorted(z.namelist()):
   if not n.lower().endswith('.csv'):continue
   table=list(csv.reader(io.StringIO(z.read(n).decode('utf-8-sig'))));header=[x.strip().lower() for x in table[0]];p=PLATFORMS.get(Path(n).stem)
   en=next((i for i,h in enumerate(header) if h in ['name en','en name']),None);cn=next((i for i,h in enumerate(header) if h in ['name cn','cn name','name zh']),None);short=header.index('mame name') if 'mame name' in header else None
   item={'file':Path(n).name,'platform':p,'fields':table[0],'rows':len(table)-1,'included':0,'blank_or_non_chinese':0,'bios':0,'malformed':0};report['files'].append(item)
   if en is None or cn is None:raise ValueError('unknown CSV schema '+n)
   for row in table[1:]:
    if len(row)!=len(header):item['malformed']+=1;continue
    eng,chi=row[en].strip(),row[cn].strip();ident=row[short].strip() if short is not None else eng
    if eng.startswith('[BIOS]'):item['bios']+=1;continue
    if not eng or not chi or not han(chi):item['blank_or_non_chinese']+=1;continue
    if not p:continue
    rid=len(records)+1;records.append((rid,p,ident,eng,chi,Path(n).name));item['included']+=1
    if p=='ARCADE':
     if short is None:raise ValueError('Arcade CSV requires MAME Name')
     candidates[(p,2,ident.lower())].add(rid)
    else:
     for k in [eng,chi]:candidates[(p,0,key(k))].add(rid)
    if p=='ARCADE':continue
    by_en[(p,key(eng))].append(rid);bases[(p,key(base(eng)))].append(rid)
    # Family aliases are exact, full Chinese title variants. No fuzzy/prefix matching at runtime.
    for family,rule in alias.items():
     if not (eng==family or eng.startswith(family+' ') or eng.startswith(family+' -')):continue
     if any(eng==e or eng.startswith(e+' ') for e in rule.get('exclude',[])):continue
     default=rule.get('default','')
     if default and chi.startswith(default):
      for alt in rule.get('alias',[]):candidates[(p,1,key(alt+chi[len(default):]))].add(rid)
  # DAT identifiers and ROM filename aliases only when DAT game names equal the CSV's canonical English name.
  for n in z.namelist():
   if '/Dats/' not in n or not n.endswith('.dat'):continue
   prefix=Path(n).stem;platform=None
   for label,p in sorted(PLATFORMS.items(),key=lambda x:-len(x[0])):
    if prefix.startswith(label+' ') or prefix==label:platform=p;break
   if not platform:continue
   try:root=ET.fromstring(z.read(n))
   except ET.ParseError:continue
   for game in root.findall('game')+root.findall('machine'):
    ids=by_en.get((platform,key(game.get('name',''))),[])
    if not ids:continue
    for value in [game.get('id','')]+[r.get('name','') for r in game.findall('rom')]:
     if value:
      # Track names are excluded: they identify companion files, not playable game entries.
      if re.search(r'(?i)\(track \d+\)',value):continue
      candidates[(platform,1,key(value))].update(ids)
  # Safe base-name aliases only if every translated regional row agrees on the Chinese title.
  for (p,k),ids in bases.items():
   if k and len({records[i-1][4] for i in ids})==1:candidates[(p,1,k)].update(ids)
 db=sqlite3.connect(tmp);db.executescript('PRAGMA user_version=1; CREATE TABLE names(id INTEGER PRIMARY KEY,platform TEXT NOT NULL,identifier TEXT,en TEXT,cn TEXT,source TEXT); CREATE TABLE lookup(platform TEXT,kind INTEGER,key TEXT,record_id INTEGER,english TEXT,PRIMARY KEY(platform,kind,key)) WITHOUT ROWID; CREATE TABLE info(key TEXT PRIMARY KEY,value TEXT);')
 db.executemany('INSERT INTO names VALUES(?,?,?,?,?,?)',records);safe=[];conflicts=0
 for (p,kind,k),ids in sorted(candidates.items()):
  cn={records[i-1][4] for i in ids}
  if len(cn)!=1:conflicts+=1;safe.append((p,kind,k,-1,None));continue
  english={records[i-1][3] for i in ids};plain={base(e) for e in english}
  display_en=next(iter(english)) if len(english)==1 else next(iter(plain)) if len(plain)==1 else None
  safe.append((p,kind,k,min(ids),display_en))
 db.executemany('INSERT INTO lookup VALUES(?,?,?,?,?)',safe)
 report.update(records=len(records),lookup_keys=len(safe),rejected_conflicting_keys=conflicts,csv_count=len(report['files']),platform_count=len({r[1] for r in records}))
 db.executemany('INSERT INTO info VALUES(?,?)',[('version',report['zip_sha256']),('source','ROM Name CN, user-supplied archive'),('license',report['license'])]);db.commit();assert db.execute('PRAGMA integrity_check').fetchone()[0]=='ok';db.execute('VACUUM');db.close();tmp.replace(dbpath)
 (OUT/'rom-name-cn-version.txt').write_text(report['zip_sha256']+'-3');(OUT/'rom-name-cn-report.json').write_text(json.dumps(report,ensure_ascii=False,indent=2));(ROOT/'tools/rom-name-cn/analysis.json').write_text(json.dumps(report,ensure_ascii=False,indent=2));print(json.dumps({k:report[k] for k in ['csv_count','platform_count','records','lookup_keys','rejected_conflicting_keys']},ensure_ascii=False))
if __name__=='__main__':build()
