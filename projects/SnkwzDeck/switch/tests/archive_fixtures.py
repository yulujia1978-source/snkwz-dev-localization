import pathlib,zipfile,tempfile
root=pathlib.Path(tempfile.gettempdir())/'snkwz-archive-fixtures';root.mkdir(exist_ok=True)
for name,entry,data in [('good.zip','theme/skin.ini','bg=#010203\ntext=#ffffff\n'),('escape.zip','../escape.txt','escape'),('rom.zip','nested/game.gba','fixture')]:
 with zipfile.ZipFile(root/name,'w',zipfile.ZIP_DEFLATED) as z:z.writestr(entry,data)
