"""Inject generated gui textures + font into the merged resource pack zip."""
import zipfile, shutil, os, sys, json

SRC = "tools/guitex/out"
ZIP = "resourcepack/Slimefun-ResourcePack.zip"
tmp = ZIP + ".new"
shutil.copy(ZIP, tmp)
zin = zipfile.ZipFile(ZIP, "r")
zout = zipfile.ZipFile(tmp, "w", zipfile.ZIP_DEFLATED)

# polymer-carrier item models: note_block based machine items must render as
# machine art in inventory/hand. Harvest cmd -> model mappings already present
# in the merged pack (from upstream slimefun packs), fall back to generated
# casing block models.
REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
try:
    cmap = json.load(open(REPO + "/tools/guitex/out/carrier_map.json"))
    mdata = json.load(open(REPO + "/src/main/resources/slimefun/model_data.json"))
    harvested = {}
    for name in zin.namelist():
        if not name.startswith("assets/minecraft/items/") or not name.endswith(".json"):
            continue
        if name.endswith("note_block.json"):
            continue
        try:
            doc = json.loads(zin.read(name))
            model = doc.get("model", {})
            if model.get("type") == "range_dispatch":
                for entry in model.get("entries", []):
                    m = entry.get("model", {}).get("model")
                    if m:
                        harvested[int(entry["threshold"])] = m
        except Exception:
            pass
    entries = []
    for mid in sorted(cmap):
        cmd = mdata.get(mid)
        if cmd is None:
            continue
        target = harvested.get(cmd, "slimefun:block/" + mid.lower())
        entries.append({"threshold": cmd,
                        "model": {"type": "model", "model": target}})
    note_block_model = {
        "model": {
            "type": "range_dispatch",
            "property": "custom_model_data",
            "index": 0,
            "fallback": {"type": "minecraft:model", "model": "minecraft:block/note_block"},
            "entries": entries,
        },
        "oversized_in_gui": True,
    }
    nb_arc = "assets/minecraft/items/items_note_block_placeholder"
    nb_path = os.path.join(SRC, "assets/minecraft/items/note_block.json")
    os.makedirs(os.path.dirname(nb_path), exist_ok=True)
    with open(nb_path, "w") as f:
        json.dump(note_block_model, f)
    print("note_block dispatch:", len(entries), "entries,",
          sum(1 for e in entries if not e["model"]["model"].startswith("slimefun:block/")),
          "upstream-art")
except FileNotFoundError:
    pass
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
