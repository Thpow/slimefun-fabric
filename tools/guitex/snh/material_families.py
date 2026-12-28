"""Unified material families (art direction 2.5 extended across addons):
dusts, ingots, plates, gems and ore-processing materials all over the former
addons are re-paletted into the SNH material x form language so the same
material class reads the same everywhere.

Identity carries by hue: each item's dominant colour is sampled from its
current upstream texture in the pack zip, then the fixed form silhouette
(dust/ingot/plate/crystal/shard) is recoloured by a 5-stop ramp of that hue.
Item ids and custom-model-data values are untouched — the new art re-points
the same dispatch entries (append-only).

The scan emits horizons/material_families.json (committed data, linted) so
the mapping is reviewable and stable; regeneration is idempotent.
"""
import glob
import io
import json
import os
import zipfile

from PIL import Image

from . import icons

CLASS_TOKENS = {
    "DUST": "dust",
    "INGOT": "ingot",
    "PLATE": "plate",
    "GEM": "crystal",
}
# ore-processing line: named materials without class tokens
EXTRA_FORMS = {
    # ore-processing line
    "CRUSHED_ORE": "shard",
    "PULVERIZED_ORE": "dust",
    "PURE_ORE_CLUSTER": "crystal",
    "SIFTED_ORE": "dust",
    # gems without a GEM token in the id
    "SYNTHETIC_EMERALD": "crystal",
    "SYNTHETIC_SAPPHIRE": "crystal",
    "SUPREME_SYNTHETIC_RUBY": "crystal",
    "SUPREME_SYNTHETIC_AMETHYST": "crystal",
    "LAVA_CRYSTAL": "crystal",
    "POWER_CRYSTAL": "crystal",
    # GEO resources in item form (head-based ones keep their skull art)
    "SALT": "dust",
    "END_ESSENCE": "shard",
}
# bases that mean "machine/carrier/head", never a raw material
SKIP_BASES = {"PLAYER_HEAD", "NOTE_BLOCK"}
# CAST tokens are slimetinker/linx casting molds, not material plates or gems
EXCLUDE_TOKENS = {"CAST"}
# explicit exclusions: class token present but not a raw material
EXCLUDE_IDS = {"OSMIUM_DUST_GRENADE"}


def load_items(repo):
    files = [repo + "/src/main/resources/slimefun/items.json"] + sorted(
        glob.glob(repo + "/src/main/resources/slimefun/addons/*.json"))
    items = {}
    for path in files:
        try:
            data = json.load(open(path))
        except Exception:
            continue
        entries = data.get("items", data) if isinstance(data, dict) else {}
        if isinstance(entries, dict):
            for iid, spec in entries.items():
                if isinstance(spec, dict) and "base" in spec:
                    items.setdefault(iid, spec)
    return items


def scan_materials(repo):
    items = load_items(repo)
    md = json.load(open(repo + "/src/main/resources/slimefun/model_data.json"))
    # horizons materials.json carries dedicated tier-palette art already —
    # those keep it and never enter the generic hue grid
    dedicated = set()
    mats_path = repo + "/src/main/resources/slimefun/horizons/materials.json"
    if os.path.exists(mats_path):
        dedicated = set(json.load(open(mats_path))["items"])
    found = {}
    for iid, spec in sorted(items.items()):
        if iid not in md or iid in dedicated or iid in EXCLUDE_IDS:
            continue
        if EXCLUDE_TOKENS & set(iid.split("_")):
            continue
        base = spec.get("base", "")
        if base in SKIP_BASES:
            continue
        form = None
        if iid in EXTRA_FORMS:
            form = EXTRA_FORMS[iid]
        else:
            for token, f in CLASS_TOKENS.items():
                if token in iid.split("_"):
                    form = f
                    break
        if form is None:
            continue
        found[iid] = {"form": form, "base": base.lower()}
    return found, md


class ZipArt:
    """Resolve dispatch entries in the current pack zip to textures."""

    def __init__(self, zip_path):
        self.z = zipfile.ZipFile(zip_path)
        self.names = set(self.z.namelist())
        self._item_docs = {}

    def item_doc(self, base):
        if base not in self._item_docs:
            path = "assets/minecraft/items/%s.json" % base
            self._item_docs[base] = (
                json.loads(self.z.read(path)) if path in self.names else None)
        return self._item_docs[base]

    def target_for(self, base, cmd):
        doc = self.item_doc(base)
        if not doc or doc.get("model", {}).get("type") != "range_dispatch":
            return None
        entry = next((e for e in doc["model"]["entries"] if e["threshold"] == cmd), None)
        if not entry:
            return None
        return entry["model"].get("model")

    def texture_for(self, base, cmd):
        ref = self.target_for(base, cmd)
        if not ref:
            return None
        ns, _, p = ref.partition(":")
        mpath = "assets/%s/models/%s.json" % (ns, p)
        if mpath not in self.names:
            return None
        tex = json.loads(self.z.read(mpath)).get("textures", {}).get("layer0")
        if not tex:
            return None
        tns, _, tp = tex.partition(":")
        tpath = "assets/%s/textures/%s.png" % (tns, tp)
        return self.z.read(tpath) if tpath in self.names else None

    def read_png(self, base, cmd):
        return self.texture_for(base, cmd)


def dominant_colour(png_bytes):
    """Hue-preserving average: weigh by saturation so greyscale noise doesn't
    wash the material colour out; falls back to plain average."""
    img = Image.open(io.BytesIO(png_bytes)).convert("RGBA")
    import colorsys
    wr = wg = wb = wsum = 0.0
    ar = ag = ab = n = 0
    for r, g, b, a in img.getdata():
        if a <= 100:
            continue
        ar += r; ag += g; ab += b; n += 1
        h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
        w = 0.15 + s
        wr += r * w; wg += g * w; wb += b * w; wsum += w
    if n < 10:
        return None
    if wsum == 0:
        return None
    return "#%02X%02X%02X" % (int(wr / wsum), int(wg / wsum), int(wb / wsum))


def build_spec(repo, zip_path, upstream_zip_path=None):
    """Scan items and sample upstream hues. Returns (spec, before_pngs):
    spec = {item_id: {form, base, material, upstream}} for data file;
    before_pngs = {item_id: png bytes} for the contact sheet.

    upstream is the pre-family dispatch target, needed to restore the entry
    if the id ever leaves the scan. It is captured from upstream_zip_path
    (a pre-family zip) when given, else from zip_path when the entry does not
    already point at family art; values already committed in the data file
    always win so regeneration never loses them."""
    found, md = scan_materials(repo)
    art = ZipArt(zip_path)
    upstream_art = ZipArt(upstream_zip_path) if upstream_zip_path else None
    committed = {}
    if os.path.exists(data_path(repo)):
        try:
            committed = json.load(open(data_path(repo))).get("items", {})
        except Exception:
            committed = {}
    spec = {}
    before = {}
    missing = []
    for iid, meta in sorted(found.items()):
        png = art.read_png(meta["base"], md[iid])
        hue_png = png
        if png is not None and "item/fam/" in str(art.target_for(meta["base"], md[iid]) or ""):
            hue_png = None  # never sample our own silhouette
        if hue_png is None and upstream_art is not None:
            hue_png = upstream_art.read_png(meta["base"], md[iid])
        if hue_png is None:
            hue_png = png
        if hue_png is None:
            missing.append(iid)
            continue
        colour = dominant_colour(hue_png)
        if colour is None:
            missing.append(iid)
            continue
        upstream = committed.get(iid, {}).get("upstream")
        if upstream is None and upstream_art is not None:
            upstream = upstream_art.target_for(meta["base"], md[iid])
        if upstream is None:
            target = art.target_for(meta["base"], md[iid])
            if target and "item/fam/" not in target:
                upstream = target
        spec[iid] = {"form": meta["form"], "base": meta["base"], "material": colour}
        if upstream:
            spec[iid]["upstream"] = upstream
        if png is not None and "item/fam/" not in str(art.target_for(meta["base"], md[iid]) or ""):
            before[iid] = png
        elif upstream_art is not None:
            orig = upstream_art.read_png(meta["base"], md[iid])
            if orig:
                before[iid] = orig
    return spec, before, missing


def write_family_icons(out, spec):
    # clean stale icons from earlier wider scans — undispatched art must not ship
    for sub in ("textures", "models"):
        folder = out + "/assets/slimefun/%s/item/fam" % sub
        if os.path.isdir(folder):
            for stale in os.listdir(folder):
                os.remove(os.path.join(folder, stale))
    os.makedirs(out + "/assets/slimefun/textures/item/fam", exist_ok=True)
    os.makedirs(out + "/assets/slimefun/models/item/fam", exist_ok=True)
    count = 0
    for iid, meta in sorted(spec.items()):
        icon = icons.paint_icon(meta["form"], meta["material"])
        sfid = iid.lower()
        icon.save(out + "/assets/slimefun/textures/item/fam/%s.png" % sfid)
        model = {"parent": "minecraft:item/generated",
                 "textures": {"layer0": "slimefun:item/fam/%s" % sfid}}
        with open(out + "/assets/slimefun/models/item/fam/%s.json" % sfid, "w") as f:
            json.dump(model, f, indent=1)
        count += 1
    return count


def data_path(repo):
    return repo + "/src/main/resources/slimefun/horizons/material_families.json"


def update_data(repo, zip_path, upstream_zip_path=None):
    """Rescan and rewrite the data file. Ids that drop out of the scan move
    to the retired map (append-only) with their pre-family dispatch target so
    inject.py can restore the original art instead of leaving a dangling
    reference. Hues and upstream targets already committed always win."""
    old = {"items": {}, "retired": {}}
    if os.path.exists(data_path(repo)):
        try:
            old = json.load(open(data_path(repo)))
        except Exception:
            pass
    spec, before, missing = build_spec(repo, zip_path, upstream_zip_path)
    for iid, meta in spec.items():
        keep = old.get("items", {}).get(iid)
        if keep is not None:
            meta["material"] = keep.get("material", meta["material"])
            if keep.get("upstream"):
                meta["upstream"] = keep["upstream"]
    retired = dict(old.get("retired", {}))
    for iid, meta in old.get("items", {}).items():
        if iid not in spec and meta.get("upstream"):
            retired[iid] = {"base": meta["base"], "upstream": meta["upstream"]}
    payload = {
        "_comment": "Unified material families: id -> form silhouette + material hue "
                    "sampled from the item's upstream art. Generated by "
                    "tools/guitex/snh/material_families.py; icons re-point the same "
                    "custom-model-data dispatch entries (append-only). 'retired' "
                    "keeps pre-family dispatch targets for ids that left the scan "
                    "so inject can restore their original art.",
        "items": spec,
        "retired": retired,
    }
    with open(data_path(repo), "w") as f:
        json.dump(payload, f, indent=1, sort_keys=True)
    return spec, before, missing, retired


def write_data(repo, spec):
    payload = {
        "_comment": "Unified material families: id -> form silhouette + material hue "
                    "sampled from the item's upstream art. Generated by "
                    "tools/guitex/snh/material_families.py; icons re-point the same "
                    "custom-model-data dispatch entries (append-only).",
        "items": spec,
    }
    with open(data_path(repo), "w") as f:
        json.dump(payload, f, indent=1, sort_keys=True)
