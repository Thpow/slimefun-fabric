"""Inject generated gui textures + font into the merged resource pack zip."""
import zipfile, shutil, os, sys

SRC = "tools/guitex/out"
ZIP = "resourcepack/Slimefun-ResourcePack.zip"
tmp = ZIP + ".new"
shutil.copy(ZIP, tmp)
zin = zipfile.ZipFile(ZIP, "r")
zout = zipfile.ZipFile(tmp, "w", zipfile.ZIP_DEFLATED)
skip = set()
for root, _, files in os.walk(SRC):
    for fn in files:
        full = os.path.join(root, fn)
        arc = os.path.relpath(full, SRC)
        skip.add(arc)
        zout.write(full, arc)
for item in zin.infolist():
    if item.filename not in skip:
        zout.writestr(item, zin.read(item.filename))
zin.close(); zout.close()
shutil.move(tmp, ZIP)
print("injected", len(skip), "files")
