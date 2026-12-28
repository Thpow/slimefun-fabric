"""Slimetech New Horizons asset pipeline.

Phase 0: byte-identical re-implementation of the legacy generate.py output.
Phase 1: when src/main/resources/slimefun/horizons/visual.json exists, machine
casings are re-skinned parametrically (tier + discipline) through the vendored
casings module, tier-pip glyphs and palette.json are emitted, and SNH_CASING_T*
structural hulls join the carrier set.
"""
import json
import os

from . import bonsai, budget, carriers, font as fontmod, gui, sprites, still, visual
from .casing_legacy import machine_casing

GUITEX = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = GUITEX + "/out"
REPO = os.path.dirname(os.path.dirname(GUITEX))


def load_inputs():
    with open(REPO + "/src/main/resources/slimefun/electric.json") as f:
        electric = json.load(f)
    with open(REPO + "/src/main/resources/slimefun/items.json") as f:
        items = json.load(f)
    return electric, items.get("items", items)


def still_carrier_ids():
    """NOTE_BLOCK-based fixtures from addons/stillpath.json plus the synthetic
    raked-sand pattern states the rake practice swaps between."""
    path = REPO + "/src/main/resources/slimefun/addons/stillpath.json"
    if not os.path.exists(path):
        return []
    with open(path) as f:
        addon = json.load(f)
    real = sorted(sfid for sfid, data in addon.get("items", {}).items()
                  if data.get("base") == "NOTE_BLOCK")
    return sorted(set(real) | set(still.SYNTHETIC_IDS))


def write_legacy_casings(out, machine_ids):
    for mid in machine_ids:
        sfid = mid.lower()
        front, side, top = machine_casing(mid)
        for face, image in (("front", front), ("side", side), ("top", top)):
            image.save(f"{out}/assets/slimefun/textures/block/{sfid}_{face}.png")
        model = {
            "parent": "minecraft:block/cube",
            "textures": {
                "particle": "slimefun:block/%s_front" % sfid,
                "north": "slimefun:block/%s_front" % sfid,
                "south": "slimefun:block/%s_side" % sfid,
                "east": "slimefun:block/%s_side" % sfid,
                "west": "slimefun:block/%s_side" % sfid,
                "up": "slimefun:block/%s_top" % sfid,
                "down": "slimefun:block/%s_side" % sfid,
            },
        }
        with open(out + "/assets/slimefun/models/block/%s.json" % sfid, "w") as f:
            json.dump(model, f)


def write_reskin_casings(out, machine_ids, resolved):
    write_casing = None
    # Prefer a live sibling checkout of the pack repo (canonical casings.py);
    # fall back to the vendored copy.
    sibling = os.path.join(os.path.dirname(REPO), "slimefun-fabric-resourcepack")
    candidate = os.path.join(sibling, "tools/casings.py")
    if os.path.exists(candidate):
        import importlib.util
        spec = importlib.util.spec_from_file_location("snh_live_casings", candidate)
        live = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(live)
        write_casing = live.write_casing
        print("casings: using live sibling checkout at", candidate)
    else:
        from . import vendor_casings
        write_casing = vendor_casings.write_casing
        print("casings: using vendored copy")
    from . import identity
    overlaid = 0
    for mid in machine_ids:
        look = resolved[mid]
        write_casing(out, mid, look["family"], look["tier"] + 1)
        if identity.overlay_identity(out, mid):
            overlaid += 1
    print("identity overlay: %d machines carry legacy panel art" % overlaid)


def write_pips(out):
    """7x3 tier pip glyphs: dots = tier % 4 + 1, under-bars = tier // 4."""
    from PIL import Image, ImageDraw
    from . import palette
    for tier in range(12):
        img = Image.new("RGBA", (7, 3), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        glow = palette.TIERS[tier]["glow"]
        dots = tier % 4 + 1
        bars = tier // 4
        for b in range(bars):
            d.line((0, 2 - b, 6, 2 - b), fill=palette.shade(glow, -60))
        for i in range(dots):
            d.point((i * 2, 0), fill=glow)
        img.save(out + "/assets/slimefun/textures/gui/pip_t%d.png" % tier)


def main():
    for sub in ("assets/slimefun/textures/gui", "assets/slimefun/font",
                "assets/slimefun/textures/block", "assets/slimefun/models/block",
                "assets/minecraft/blockstates"):
        os.makedirs(OUT + "/" + sub, exist_ok=True)

    gui.write_windows(OUT)
    icons = gui.write_icons(OUT)

    electric, items_map = load_inputs()
    machine_ids = carriers.machine_ids_from_electric(electric, items_map)

    vis = visual.load(REPO)
    mushroom_ids = {}
    if vis is not None:
        carrier_items = dict(items_map)
        horizons_path = REPO + "/src/main/resources/slimefun/addons/horizons.json"
        if os.path.exists(horizons_path):
            with open(horizons_path) as f:
                carrier_items.update(json.load(f).get("items", {}))
        mushroom_ids = visual.mushroom_carrier_ids(carrier_items)
        extra = [mid for mid in visual.extra_carrier_ids(carrier_items) if mid not in machine_ids]
        machine_ids = sorted(set(machine_ids) | set(extra))

    still_ids = set(still_carrier_ids())
    machine_ids = sorted(set(machine_ids) | still_ids)
    note_carrier_ids = sorted(set(machine_ids) - set(mushroom_ids))
    carrier_map = carriers.allocate(note_carrier_ids)
    carriers.write_carriers_java(carrier_map, REPO)

    # still fixtures are garden architecture, not machine hulls: bespoke art
    # from snh/still.py, no parametric casing
    casing_ids = [mid for mid in machine_ids if mid not in still_ids]
    if vis is None:
        write_legacy_casings(OUT, casing_ids)
        pips = False
    else:
        resolved = visual.resolve_all(vis, machine_ids, REPO)
        write_reskin_casings(OUT, casing_ids, resolved)
        write_pips(OUT)
        pips = True
        with open(OUT + "/palette.json", "w") as f:
            json.dump(visual.palette_json(), f, indent=1)
        with open(REPO + "/src/main/resources/slimefun/horizons/palette.json", "w") as f:
            json.dump(visual.palette_json(), f, indent=1)
        with open(OUT + "/visual_resolved.json", "w") as f:
            json.dump(resolved, f, indent=1)
        with open(REPO + "/src/main/resources/slimefun/horizons/visual_resolved.json", "w") as f:
            json.dump(resolved, f, indent=1)

    still.write_still_art(OUT)
    print("bonsai icons: %d species icons" % bonsai.write_bonsai_icons(OUT, REPO))

    with open(OUT + "/carrier_map.json", "w") as f:
        json.dump(carrier_map, f, indent=1)
    print("carriers:", len(carrier_map), "machines")

    nb = {"variants": {}}
    for mid, (inst, note) in carrier_map.items():
        key = "instrument=%s,note=%d,powered=false" % (inst, note)
        nb["variants"][key] = {"model": "slimefun:block/%s" % mid.lower()}
    if vis is not None:
        from . import running
        on_count = running.write_on_variants(OUT, note_carrier_ids)
        nb["variants"].update(running.powered_variants(carrier_map))
        print("running variants: %d _on models (powered=true)" % on_count)
    with open(OUT + "/assets/minecraft/blockstates/note_block.json", "w") as f:
        json.dump(nb, f)

    sprites.write_item_sprites(OUT)

    families = None
    if vis is not None:
        from . import gui_frames, widgets, tooltips, guide_pages
        nf = gui_frames.write_frames(OUT)
        nl = gui_frames.write_layouts(OUT)
        ns = gui_frames.write_strips(OUT)
        nw = widgets.write_widgets(OUT)
        naw = widgets.write_animated_items(OUT)
        print("animated widget items: %d" % naw)
        nt = tooltips.write_tooltips(OUT)
        ng = guide_pages.write_guide_assets(OUT)
        from . import rigs as rigsmod
        nr = rigsmod.write_rigs(OUT)
        print("rigs: %d shell models" % nr)
        print("sanctuary halos: %d tier ring models" % rigsmod.write_sanctuary_halos(OUT))
        print("multiblock sigils: %d discipline ring models" % rigsmod.write_multiblock_sigils(OUT))
        from . import equipment as equipmod
        print("equipment: %d armor layers + gear icons" % equipmod.write_equipment(OUT))
        from . import material_families as fammod
        famspec = json.loads(open(fammod.data_path(REPO)).read())["items"]
        print("material families: %d unified icons" % fammod.write_family_icons(OUT, famspec))
        from . import chapters as chaptermod
        chapter_ids = chaptermod.load_chapter_order(REPO)
        chapter_disc = chaptermod.load_chapter_accents(REPO)
        nc = chaptermod.write_chapter_art(OUT, chapter_ids, chapter_disc)
        print("chapter art: %d emblem+splash glyphs for %d chapters"
              % (nc, len(chapter_ids)))
        from . import seals as sealmod
        nseals, seal_missing = sealmod.write_seals(OUT, REPO)
        print("seals: %d animated seal textures" % nseals)
        if seal_missing:
            print("WARNING: seals without palette colours:", ",".join(seal_missing))
        pack_zip = REPO + "/resourcepack/Slimefun-ResourcePack.zip"
        if os.path.exists(pack_zip):
            print("singularities: %d static textures animated"
                  % sealmod.write_animated_singularities(OUT, pack_zip))
        from . import genesis as genesismod
        print("prestige icons: %d" % genesismod.write_prestige(OUT))
        print("atlas crown equipment asset: %d" % genesismod.write_atlas_crown_equipment(OUT))
        print("countdown digits: %d" % genesismod.write_countdown_digits(OUT))
        from . import sounds as soundsmod
        from . import mushrooms
        mushroom_map = mushrooms.allocate(mushroom_ids)
        mushrooms.write_carriers_java(mushroom_map, REPO)
        mushrooms.write_blockstates(mushroom_map, OUT)
        with open(OUT + "/mushroom_carrier_map.json", "w") as f:
            json.dump(mushroom_map, f, indent=1)
        from . import casing_blocks
        tiers = casing_blocks.palette_tiers(REPO)
        casing_blocks.write_block_art(OUT, REPO, {
            "hz_casing_t10": casing_blocks.paint_casing_block("HZ_CASING_T10", tiers[10]),
            "hz_casing_t11": casing_blocks.paint_casing_block("HZ_CASING_T11", tiers[11]),
            "still_stone_lantern": casing_blocks.paint_stone_lantern("STILL_STONE_LANTERN"),
        })
        print("sound cues: %d layered entries" % soundsmod.write_sounds(OUT))
        from . import icons as iconmod
        materials = iconmod.load_materials(REPO)
        if materials is not None:
            print("icons: %d material x form icons" % iconmod.write_icons(OUT, materials))
        print("gui layers: %d frames, %d layouts, %d strips, %d widgets, %d tooltip sprites, %d guide assets"
              % (nf, nl, ns, nw, nt, ng))
        families = gui_frames.FAMILIES

    kinds = list(gui.THEMES.keys())
    chapter_ids_for_font = None
    if vis is not None:
        from . import chapters as chaptermod
        chapter_ids_for_font = chaptermod.load_chapter_order(REPO)
    fontdef = fontmod.build_font(kinds, icons, pips=pips, families=families,
                                 chapters=chapter_ids_for_font)
    fontmod.write_font(OUT, fontdef)
    if vis is not None:
        fontmod.write_manifest(OUT)
        fontmod.write_glyphs_java(REPO)
        print("glyphs.json + Glyphs.java written")
    print("generated %d variants: %s" % (len(kinds), ",".join(kinds)))
    print("glyph order:", {k: hex(0xE000 + i) for i, k in enumerate(kinds)})

    budget.check(OUT)


if __name__ == "__main__":
    main()
