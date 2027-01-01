"""Merge generated art and item dispatches into the resource pack."""
import json
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

ROOT = Path(__file__).resolve().parents[2]
SRC = Path(__file__).resolve().with_name("out")
PACK = ROOT / "resourcepack/Slimefun-ResourcePack.zip"
ITEMS = "assets/minecraft/items"

MOVED_ITEMS = {
    ("potion", "slime_ball"): (
        "APPLE_JUICE", "CARROT_JUICE", "MELON_JUICE", "PUMPKIN_JUICE",
        "SWEET_BERRY_JUICE", "GOLDEN_APPLE_JUICE", "GLOW_BERRY_JUICE",
        "CHRISTMAS_MILK", "CHRISTMAS_CHOCOLATE_MILK", "CHRISTMAS_EGG_NOG",
        "CHRISTMAS_APPLE_CIDER", "CHRISTMAS_HOT_CHOCOLATE",
    ),
    ("firework_star", "fire_charge"): ("FIREPROOF_RUNE",),
    ("firework_star", "ink_sac"): ("RUBBER",),
}
NEW_MODELS = {
    "FILLED_FLASK_OF_KNOWLEDGE": ("experience_bottle", "slimefun"),
    "DEBUG_FISH": ("salmon", "slimefun"),
    "CRAFTER_SMART_PORT": ("lime_stained_glass", "slimefun"),
    "NUGGET_CAST_REINFORCED_DRACONIUM": ("crimson_button", "slimetinker"),
    "INGOT_CAST_REINFORCED_DRACONIUM": ("brick", "slimetinker"),
    "BLOCK_CAST_REINFORCED_DRACONIUM": ("red_concrete", "slimetinker"),
}
BLOCK_ITEMS = {
    "ELECTRIC_INGOT_PULVERIZER", "ELECTRIC_ORE_GRINDER", "ELECTRIC_SMELTERY",
    "FREEZER", "OIL_PUMP",
}
VANILLA_BLOCK_MODELS = {
    "crimson_button": "minecraft:block/crimson_button_inventory",
    "red_concrete": "minecraft:block/red_concrete",
    "note_block": "minecraft:block/note_block",
    "brown_mushroom_block": "minecraft:block/brown_mushroom_block_inventory",
    "red_mushroom_block": "minecraft:block/red_mushroom_block_inventory",
    "mushroom_stem": "minecraft:block/mushroom_stem_inventory",
}


def model(target):
    return {"type": "minecraft:model", "model": target}


def item_file(base):
    return f"{ITEMS}/{base}.json"


def new_dispatch(base):
    return {"model": {
        "type": "range_dispatch",
        "property": "custom_model_data",
        "index": 0,
        "fallback": model(VANILLA_BLOCK_MODELS.get(base, f"minecraft:item/{base}")),
        "entries": [],
    }}


def entries(doc):
    return doc["model"]["entries"]


def set_target(doc, cmd, target):
    dispatch = entries(doc)
    dispatch[:] = [entry for entry in dispatch if entry["threshold"] != cmd]
    dispatch.append({"threshold": cmd, "model": model(target)})


def item_dispatches(pack, carrier_map, model_data):
    item_docs = {
        name: json.loads(pack.read(name)) for name in set(pack.namelist())
        if name.startswith(ITEMS + "/") and name.endswith(".json")
    }
    note_block_path = item_file("note_block")
    previous = {
        entry["threshold"]: entry["model"]["model"]
        for entry in entries(item_docs.get(note_block_path, new_dispatch("note_block")))
    }
    harvested = {}
    for name, doc in sorted(item_docs.items()):
        if name != note_block_path and doc["model"]["type"] == "range_dispatch":
            for entry in entries(doc):
                if target := entry["model"].get("model"):
                    harvested[int(entry["threshold"])] = target

    changed = {}

    def dispatch(base):
        path = item_file(base)
        if path not in changed:
            changed[path] = item_docs.get(path, new_dispatch(base))
        return changed[path]

    for (before, after), ids in MOVED_ITEMS.items():
        for item_id in ids:
            cmd = model_data[item_id]
            old_entries = entries(dispatch(before))
            match = next((entry for entry in old_entries if entry["threshold"] == cmd), None)
            if match is None:
                match = next(entry for entry in entries(dispatch(after)) if entry["threshold"] == cmd)
            else:
                old_entries.remove(match)
            set_target(dispatch(after), cmd, match["model"]["model"])

    for item_id, (base, namespace) in NEW_MODELS.items():
        set_target(dispatch(base), model_data[item_id], f"{namespace}:item/{item_id.lower()}")

    note_block = new_dispatch("note_block")
    note_block["oversized_in_gui"] = True
    for item_id in sorted(carrier_map):
        cmd = model_data[item_id]
        target = f"slimefun:block/{item_id.lower()}"
        if item_id not in BLOCK_ITEMS:
            target = previous.get(cmd, harvested.get(cmd, target))
        set_target(note_block, cmd, target)
    changed[note_block_path] = note_block

    mushroom_map_path = SRC / "mushroom_carrier_map.json"
    if mushroom_map_path.exists():
        mushroom_map = json.loads(mushroom_map_path.read_text())
        mushroom_bases = {
            "brown": "brown_mushroom_block",
            "red": "red_mushroom_block",
            "stem": "mushroom_stem",
        }
        dispatched = 0
        for item_id, (mtype, _bits) in sorted(mushroom_map.items()):
            if item_id not in model_data:
                print("WARNING: mushroom carrier", item_id, "has no item model data; placed-block art only")
                continue
            set_target(dispatch(mushroom_bases[mtype]), model_data[item_id],
                       "slimefun:block/%s" % item_id.lower())
            dispatched += 1
        print("mushroom carrier dispatches:", dispatched)

    # material x form icons (horizons/materials.json): re-point each item's
    # custom-model-data dispatch entry on its vanilla base to the generated icon
    materials_path = ROOT / "src/main/resources/slimefun/horizons/materials.json"
    if materials_path.exists():
        materials = json.loads(materials_path.read_text())["items"]
        for mat_id, spec in sorted(materials.items()):
            if mat_id not in model_data:
                print("WARNING: material", mat_id, "has no custom model data entry")
                continue
            set_target(dispatch(spec["base"]), model_data[mat_id],
                       "slimefun:item/mat/%s" % mat_id.lower())
        print("material dispatches:", len(materials))

    # Still Path bonsai species icons: all twelve share the FLOWER_POT base,
    # so each custom-model-data dispatch entry is re-pointed at the generated
    # species icon (pot + trunk silhouette, species canopy/fruit accents)
    bonsai_path = ROOT / "src/main/resources/slimefun/addons/stillpath.json"
    if bonsai_path.exists():
        bonsai_items = json.loads(bonsai_path.read_text()).get("items", {})
        nbonsai = 0
        missing = []
        for bonsai_id in sorted(k for k in bonsai_items if k.startswith("STILL_BONSAI_")):
            if bonsai_id not in model_data:
                missing.append(bonsai_id)
                print("WARNING: bonsai", bonsai_id, "has no custom model data entry")
                continue
            set_target(dispatch(bonsai_items[bonsai_id].get("base", "FLOWER_POT").lower()),
                       model_data[bonsai_id], "slimefun:item/bonsai/%s" % bonsai_id.lower())
            nbonsai += 1
        print("bonsai dispatches:", nbonsai)
        if missing:
            raise SystemExit("bonsai species without custom model data: "
                             + ",".join(missing)
                             + " - run python3 tools/guitex/allocate_icon_cmd.py "
                             + " ".join(sorted(missing)))

    # Genesis prestige icons (art direction 2.5 continuation): bespoke art for
    # the three rarest trophies, re-pointed at the SAME custom-model-data
    # values after the generic material-form pass so they override it.
    try:
        import sys as _sys
        _sys.path.insert(0, str(ROOT / "tools/guitex"))
        from snh.genesis import PRESTIGE
        nprestige = 0
        for prestige_id, base in sorted(PRESTIGE.items()):
            if prestige_id not in model_data:
                print("WARNING: prestige", prestige_id, "has no custom model data entry")
                continue
            set_target(dispatch(base), model_data[prestige_id],
                       "slimefun:item/prestige/%s" % prestige_id.lower())
            nprestige += 1
        print("prestige dispatches:", nprestige)
    except ImportError:
        pass

    # animated seal icons (HZ_SEAL_* in addons/horizons.json): same re-pointing
    seals_path = ROOT / "src/main/resources/slimefun/addons/horizons.json"
    if seals_path.exists():
        seal_items = json.loads(seals_path.read_text()).get("items", {})
        nseals = 0
        for seal_id in sorted(k for k in seal_items if k.startswith("HZ_SEAL_")):
            if seal_id not in model_data:
                print("WARNING: seal", seal_id, "has no custom model data entry")
                continue
            set_target(dispatch(seal_items[seal_id].get("base", "NETHER_STAR").lower()),
                       model_data[seal_id], "slimefun:item/seal/%s" % seal_id.lower())
            nseals += 1
        print("seal dispatches:", nseals)

    # SNH gear icons (visual.json equipmentAsset + INFINITY_SHIELD): re-point
    # each piece's custom-model-data dispatch on its vanilla armor base to
    # the generated palette-matched icon (art direction 2.4).
    gear_ids = ["INFINITY_CROWN", "INFINITY_CHESTPLATE", "INFINITY_LEGGINGS",
                "INFINITY_BOOTS", "INFINITY_SHIELD"]
    infinity_path = ROOT / "src/main/resources/slimefun/addons/infinityexpansion.json"
    if infinity_path.exists():
        infinity_items = json.loads(infinity_path.read_text()).get("items", {})
        ngear = 0
        for gear_id in gear_ids:
            spec = infinity_items.get(gear_id)
            if spec is None or gear_id not in model_data:
                print("WARNING: gear", gear_id, "missing item def or custom model data")
                continue
            set_target(dispatch(spec.get("base", "netherite_chestplate").lower()),
                       model_data[gear_id], "slimefun:item/gear/%s" % gear_id.lower())
            ngear += 1
        print("gear dispatches:", ngear)

    # unified material families (horizons/material_families.json): re-point
    # each dust/ingot/plate/gem/ore-material dispatch at the SAME custom-model-
    # data value to the generated form x hue icon — ids and CMDs untouched.
    fam_path = ROOT / "src/main/resources/slimefun/horizons/material_families.json"
    if fam_path.exists():
        fam_data = json.loads(fam_path.read_text())
        fam_items = fam_data["items"]
        nfam = 0
        for fam_id, spec in sorted(fam_items.items()):
            if fam_id not in model_data:
                print("WARNING: material", fam_id, "has no custom model data entry")
                continue
            set_target(dispatch(spec["base"]), model_data[fam_id],
                       "slimefun:item/fam/%s" % fam_id.lower())
            nfam += 1
        print("material family dispatches:", nfam)
        # ids that left the scan must not keep dangling references to deleted
        # icons: restore the pre-family upstream target recorded in 'retired',
        # or drop the entry (vanilla fallback) when none is known
        retired = fam_data.get("retired", {})
        restored = 0
        # walk EVERY dispatch doc, not only the ones this round already
        # touched: an id can leave the scan in a later round when its doc
        # is otherwise untouched
        for path, doc in sorted(item_docs.items()):
            if doc.get("model", {}).get("type") != "range_dispatch":
                continue
            dirty = False
            for entry in list(entries(doc)):
                ref = entry.get("model", {}).get("model") or ""
                if "item/fam/" not in ref:
                    continue
                fid = ref.rsplit("/", 1)[-1].upper()
                if fid in fam_items:
                    continue
                ret = retired.get(fid)
                if ret is not None:
                    entry["model"] = model(ret["upstream"])
                    restored += 1
                    dirty = True
                else:
                    entries(doc).remove(entry)
                    print("WARNING: dropped dangling family dispatch", fid, "in", path)
                    dirty = True
            if dirty and path not in changed:
                changed[path] = doc
        if restored:
            print("family dispatches restored to upstream art:", restored)

    print("note_block dispatch:", len(entries(note_block)), "entries,",
          sum(1 for entry in entries(note_block) if not entry["model"]["model"].startswith("slimefun:block/")),
          "upstream-art")
    for doc in changed.values():
        entries(doc).sort(key=lambda entry: entry["threshold"])
    return {path: json.dumps(doc) for path, doc in changed.items()}


# prefixes the generator owns wholesale: files dropped from the output must
# not survive in the zip from an earlier injection round
MANAGED_PREFIXES = (
    "assets/slimefun/textures/item/fam/",
    "assets/slimefun/models/item/fam/",
)


def voxel_rig_files():
    """Static vanilla-player-rig assets: the voxel cube model (dye-tinted)
    and its white texture. Versioned in tools/guitex/voxelassets so a pack
    rebuild can never silently drop the rig's rendering."""
    base = Path(__file__).resolve().with_name("voxelassets")
    out = {}
    for file in base.rglob("*"):
        if file.is_file():
            kind = "models" if "models" in file.parts else "textures"
            out[f"assets/vanillarig/{kind}/{file.name}"] = file.read_bytes()
    return out


def merge_voxel_atlas(doc_bytes):
    """The custom texture atlas only stitches explicitly-listed textures —
    vanillarig:white must be registered or the voxel model renders as the
    missing-texture checkerboard (the purple-black body bug)."""
    doc = json.loads(doc_bytes)
    sources = doc.setdefault("sources", [])
    if not any("vanillarig" in json.dumps(entry) for entry in sources):
        sources.append({"resource": "vanillarig:white", "type": "single"})
    return json.dumps(doc)


VOXEL_BOOTS_DISPATCH = {"threshold": 3100001, "model": {
    "type": "minecraft:model", "model": "vanillarig:voxel_cube",
    "tints": [{"type": "minecraft:dye", "default": -1}]}}


def main():
    carrier_map = json.loads((SRC / "carrier_map.json").read_text())
    model_data = json.loads((ROOT / "src/main/resources/slimefun/model_data.json").read_text())
    generated = {file.relative_to(SRC).as_posix(): file for file in SRC.rglob("*") if file.is_file()}
    tmp = PACK.with_suffix(".zip.new")
    with ZipFile(PACK) as source:
        dispatches = item_dispatches(source, carrier_map, model_data)
        voxel_files = voxel_rig_files()
        boots_path = item_file("leather_boots")
        raw = dispatches.get(boots_path)
        if raw is not None:
            doc = json.loads(raw)
        else:
            src_bytes = source.read(boots_path) if boots_path in source.namelist() else None
            doc = json.loads(src_bytes) if src_bytes else new_dispatch("leather_boots")
        dispatch = entries(doc)
        if not any(entry["threshold"] == 3100001 for entry in dispatch):
            dispatch.append(VOXEL_BOOTS_DISPATCH)
        entries(doc).sort(key=lambda entry: entry["threshold"])
        dispatches[boots_path] = json.dumps(doc)
        with ZipFile(tmp, "w", ZIP_DEFLATED) as pack:
            for path, data in sorted(voxel_files.items()):
                pack.writestr(path, data)
            for path, file in sorted(generated.items()):
                if path not in dispatches:
                    pack.write(file, path)
            for path, doc in dispatches.items():
                pack.writestr(path, doc)
            for entry in source.infolist():
                if entry.filename in voxel_files:
                    continue
                if entry.filename not in generated and entry.filename not in dispatches \
                        and not entry.filename.startswith(MANAGED_PREFIXES):
                    if entry.filename == "assets/minecraft/atlases/blocks.json":
                        pack.writestr(entry.filename, merge_voxel_atlas(source.read(entry.filename)))
                    else:
                        pack.writestr(entry, source.read(entry.filename))
    tmp.replace(PACK)
    print("injected", len(generated.keys() | dispatches.keys()), "files")


if __name__ == "__main__":
    main()
