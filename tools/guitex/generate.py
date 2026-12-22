"""Generates per-machine-family GUI textures + font definitions for the slimefun
merged resource pack. All variants share the exact vanilla 9x6 container pixel
layout (so they feel native) but carry purpose-specific accent colors and
title-bar motifs. Referenced from menu titles via negative-space font glyphs."""
import json, os
from PIL import Image, ImageDraw

OUT = os.path.dirname(os.path.abspath(__file__)) + "/out"
os.makedirs(OUT + "/assets/slimefun/textures/gui", exist_ok=True)
os.makedirs(OUT + "/assets/slimefun/font", exist_ok=True)

BEZEL = (8, 9, 13, 255)
SLOT_DARK = (14, 15, 21, 255)
SLOT_HI = (72, 80, 98, 255)

# machine family -> (name, accent, background, panel, titlebar)
THEMES = {
    # default computer-terminal cyan
    "machine":   ((0, 200, 220), (17, 19, 25), (26, 30, 40), (22, 25, 33)),
    # heat/cooking: ember orange
    "furnace":   ((255, 138, 30), (24, 17, 13), (38, 27, 20), (34, 23, 16)),
    # industrial crushing/grinding: steel teal-green
    "industrial":((120, 200, 160), (15, 20, 18), (23, 32, 28), (20, 27, 24)),
    # crafting/assembly: blueprint blue
    "crafter":   ((90, 150, 255), (14, 17, 26), (20, 26, 42), (18, 22, 36)),
    # energy generation/storage: power amber
    "energy":    ((255, 200, 40), (22, 19, 12), (34, 29, 16), (30, 25, 14)),
    # magic/enchanting: arcane violet
    "magic":     ((190, 110, 255), (20, 14, 26), (30, 20, 40), (26, 17, 34)),
    # guide/os desktop: neutral slate cyan-grey
    "guide":     ((140, 220, 235), (16, 18, 24), (24, 28, 38), (21, 24, 32)),
}

def slot(d, x, y):
    d.rectangle([x, y, x + 17, y + 17], fill=SLOT_DARK)
    d.line([x + 1, y + 1, x + 16, y + 1], fill=(6, 7, 10, 255))
    d.line([x + 1, y + 1, x + 1, y + 16], fill=(6, 7, 10, 255))
    d.line([x, y + 17, x + 17, y + 17], fill=SLOT_HI)
    d.line([x + 17, y, x + 17, y + 17], fill=SLOT_HI)

def motif(d, kind, accent, w):
    """small pixel motif in the right end of the title bar"""
    x0 = w - 14
    a = accent
    if kind == "furnace":  # flame
        for (dx, dy) in [(3, 2), (2, 3), (3, 3), (4, 3), (2, 4), (3, 4), (4, 4),
                          (1, 5), (2, 5), (3, 5), (4, 5), (5, 5), (2, 6), (3, 6), (4, 6), (3, 7)]:
            d.point((x0 + dx, 3 + dy), fill=a)
    elif kind == "industrial":  # gear teeth cross
        for (dx, dy) in [(1, 1), (3, 0), (5, 1), (0, 3), (6, 3), (1, 5), (3, 6), (5, 5),
                          (2, 2), (4, 2), (2, 4), (4, 4)]:
            d.point((x0 + dx, 3 + dy), fill=a)
    elif kind == "crafter":  # wrench-ish diagonal
        for i in range(6):
            d.point((x0 + 1 + i, 4 + i), fill=a)
            d.point((x0 + 2 + i, 4 + i), fill=a)
        d.point((x0 + 1, 4), fill=a)
        d.point((x0 + 6, 10), fill=a)
    elif kind == "energy":  # lightning bolt
        for (dx, dy) in [(4, 1), (3, 2), (4, 2), (2, 3), (3, 3), (5, 3), (2, 4), (4, 4),
                          (1, 5), (3, 5), (2, 6), (1, 7), (2, 7)]:
            d.point((x0 + dx, 2 + dy), fill=a)
    elif kind == "magic":  # sparkle diamond
        for (dx, dy) in [(3, 0), (3, 1), (1, 3), (2, 3), (3, 3), (4, 3), (5, 3),
                          (3, 5), (3, 6), (2, 2), (4, 2), (2, 4), (4, 4)]:
            d.point((x0 + dx, 3 + dy), fill=a)
    elif kind == "guide":  # terminal prompt >_
        for (dx, dy) in [(0, 1), (1, 2), (2, 3), (1, 4), (0, 5), (3, 5), (4, 5), (5, 5)]:
            d.point((x0 + dx + 1, 3 + dy), fill=a)
    else:  # machine: power dot ring
        for (dx, dy) in [(2, 0), (3, 0), (1, 1), (4, 1), (1, 3), (4, 3), (2, 4), (3, 4), (2, 2)]:
            d.point((x0 + dx + 1, 3 + dy), fill=a)

def window(kind, accent, bg, panel, titlebar):
    w, h = 176, 222
    img = Image.new("RGBA", (w, h), bg + (255,))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, w - 1, h - 1], outline=BEZEL, width=2)
    # title bar with accent underline + motif
    d.rectangle([2, 2, w - 3, 14], fill=titlebar + (255,))
    d.line([3, 14, w - 4, 14], fill=accent + (255,))
    motif(d, kind, accent + (255,), w)
    # machine screen area (chest zone) — subtle panel tint
    d.rectangle([4, 16, w - 5, 125], fill=panel + (255,))
    # player-inventory zone: raised lighter panel so the hardcoded dark
    # 'Inventory' label stays readable — like a keyboard deck under the monitor
    d.rectangle([3, 129, w - 4, h - 4], fill=(42, 46, 58, 255))
    d.line([3, 129, w - 4, 129], fill=(90, 98, 118, 255))
    # chest slot grid 9x6 at (8,18): cell origins at 7+18c,17+18r (1px bezel inside)
    for row in range(6):
        for col in range(9):
            slot(d, 7 + col * 18, 17 + row * 18)
    # player inventory 9x3 at (8,140)
    for row in range(3):
        for col in range(9):
            slot(d, 7 + col * 18, 139 + row * 18)
    # hotbar at (8,198)
    for col in range(9):
        slot(d, 7 + col * 18, 197)
    img.save(OUT + "/assets/slimefun/textures/gui/%s_9x6.png" % kind)

for kind, (accent, bg, panel, tb) in THEMES.items():
    window(kind, accent, bg, panel, tb)

# ---- font json ----
font = {"providers": []}
space_adv = {}
NEG_BASE = 0xF800
for i in range(8):
    space_adv[chr(NEG_BASE + i)] = -(1 << i)
space_adv[chr(NEG_BASE + 8)] = 1
font["providers"].append({"type": "space", "advances": space_adv})

# ---- tiny HUD icons: 8x8 pixel art at 0xE100+ ----
import math
def icon_bolt():
    img = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = (255, 210, 60, 255)
    for (x, y) in [(4,0),(3,1),(4,1),(2,2),(3,2),(5,2),(2,3),(4,3),(1,4),(3,4),(2,5),(1,6),(2,6),(1,7)]:
        d.point((x, y), fill=c)
    return img
def icon_rad():
    img = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = (120, 255, 80, 255)
    for (x, y) in [(3,0),(4,0),(3,1),(4,1),(1,2),(6,2),(0,3),(2,3),(5,3),(7,3),(0,4),(7,4),(1,5),(6,5),(2,6),(5,6),(3,3),(4,3),(3,4),(4,4)]:
        d.point((x, y), fill=c)
    return img
def icon_drop():
    img = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = (80, 170, 255, 255)
    for (x, y) in [(3,0),(4,0),(3,1),(4,1),(2,2),(3,2),(4,2),(5,2),(2,3),(3,3),(4,3),(5,3),(1,4),(2,4),(3,4),(4,4),(5,4),(6,4),(1,5),(6,5),(2,6),(5,6),(3,7),(4,7)]:
        d.point((x, y), fill=c)
    return img
def icon_gear():
    img = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = (0, 200, 220, 255)
    for (x, y) in [(3,0),(4,0),(1,1),(6,1),(0,3),(7,3),(2,2),(5,2),(2,5),(5,5),(0,4),(7,4),(1,6),(6,6),(3,7),(4,7),(3,3),(4,3),(3,4),(4,4)]:
        d.point((x, y), fill=c)
    return img

icons = {"bolt": icon_bolt(), "rad": icon_rad(), "drop": icon_drop(), "gear": icon_gear()}
for name, img in icons.items():
    img.save(OUT + "/assets/slimefun/textures/gui/icon_%s.png" % name)

# ---- machine block textures (polymer-style noteblock carriers) ----
os.makedirs(OUT + "/assets/slimefun/textures/block", exist_ok=True)
os.makedirs(OUT + "/assets/slimefun/models/block", exist_ok=True)
os.makedirs(OUT + "/assets/minecraft/blockstates", exist_ok=True)

def casing_side(accent):
    img = Image.new("RGBA", (16, 16), (32, 34, 42, 255))
    d = ImageDraw.Draw(img)
    # metal frame border
    d.rectangle([0, 0, 15, 15], outline=(18, 19, 25, 255))
    d.line([1, 1, 14, 1], fill=(70, 74, 88, 255))
    d.line([1, 1, 1, 14], fill=(70, 74, 88, 255))
    # corner rivets
    for (x, y) in [(2, 2), (13, 2), (2, 13), (13, 13)]:
        d.point((x, y), fill=(90, 96, 112, 255))
    # vent slots middle
    for i in range(3):
        y = 6 + i * 2
        d.line([4, y, 11, y], fill=(12, 13, 17, 255))
    # accent strip bottom
    d.line([2, 14, 13, 14], fill=accent + (255,))
    return img

def casing_front(accent, kind):
    img = casing_side(accent)
    d = ImageDraw.Draw(img)
    # machine face: dark window top half
    d.rectangle([4, 3, 11, 8], fill=(10, 11, 15, 255))
    d.rectangle([4, 3, 11, 3], fill=accent + (255,))
    if kind == "furnace":
        # ember glow inside window
        d.rectangle([6, 5, 9, 7], fill=(120, 50, 12, 255))
        d.point((7, 6), fill=(255, 160, 40, 255))
    return img

def casing_top(accent):
    img = Image.new("RGBA", (16, 16), (40, 42, 52, 255))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 15], outline=(18, 19, 25, 255))
    d.rectangle([3, 3, 12, 12], outline=(24, 26, 33, 255))
    # accent corner ticks
    d.point((2, 2), fill=accent + (255,))
    d.point((13, 2), fill=accent + (255,))
    d.point((2, 13), fill=accent + (255,))
    d.point((13, 13), fill=accent + (255,))
    return img

# ---- mass carrier generation: every plain-base electric machine gets a
# noteblock carrier state + per-family casing texture with tier pips ----
import json as _json
REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
electric = _json.load(open(REPO + "/src/main/resources/slimefun/electric.json"))
items = _json.load(open(REPO + "/src/main/resources/slimefun/items.json"))
items_map = items.get("items", items)

FAMILY_ACCENTS = {
    "furnace": (255, 138, 30), "industrial": (120, 200, 160), "crafter": (90, 150, 255),
    "energy": (255, 200, 40), "magic": (190, 110, 255), "machine": (0, 200, 220),
}

def family_for(mid):
    id = mid.upper()
    if any(k in id for k in ["FURNACE","SMELT","OVEN","FORGE","KILN","HEATER","FREEZER","FOUNDRY","CRUCIBLE"]): return "furnace"
    if any(k in id for k in ["GRIND","CRUSH","MILL","PULVER","CRUSHER","PRESS","COMPACT","EXTRACT","QUARRY","MINER","DRILL","SAW","WASHER","PAN"]): return "industrial"
    if any(k in id for k in ["CRAFT","ASSEMBL","CONSTRUCT","FABRICAT","WORKBENCH","BUILDER"]): return "crafter"
    if any(k in id for k in ["GENERATOR","SOLAR","REACTOR","CAPACITOR","BATTERY","TURBINE","POWER","ENERGY"]): return "energy"
    if any(k in id for k in ["ENCHANT","MAGIC","ALTAR","RITUAL","SPELL","ARCANE","INFUSER","WAND","STAVE"]): return "magic"
    return "machine"

INSTRUMENTS = ["harp","basedrum","snare","hat","bass","flute","bell","guitar",
               "chime","xylophone","iron_xylophone","cow_bell","didgeridoo","bit",
               "banjo","pling"]
SKIP_BASES = {"PLAYER_HEAD", "PLAYER_WALL_HEAD"}

machine_ids = []
for section in ("machineConfig", "generators", "capacitors"):
    for mid in electric.get(section, {}):
        it = items_map.get(mid)
        if not it: continue
        if it.get("base") in SKIP_BASES: continue
        if mid not in machine_ids:
            machine_ids.append(mid)
machine_ids.sort()

BLOCK_SPECS = {}
carrier_map = {}
for idx, mid in enumerate(machine_ids):
    inst = INSTRUMENTS[idx % len(INSTRUMENTS)]
    note = 1 + (idx // len(INSTRUMENTS))  # note 1..24, skip 0 (default vanilla look state)
    fam = family_for(mid)
    tier = 1
    if mid.endswith("_3"): tier = 3
    elif mid.endswith("_2"): tier = 2
    BLOCK_SPECS[mid.lower()] = (FAMILY_ACCENTS[fam], fam, inst, note)
    carrier_map[mid] = [inst, note]

def casing_front2(accent, kind, tier):
    img = casing_side(accent)
    d = ImageDraw.Draw(img)
    d.rectangle([4, 3, 11, 8], fill=(10, 11, 15, 255))
    d.rectangle([4, 3, 11, 3], fill=accent + (255,))
    if kind == "furnace":
        d.rectangle([6, 5, 9, 7], fill=(120, 50, 12, 255))
        d.point((7, 6), fill=(255, 160, 40, 255))
    # tier pips bottom-left inside face
    for t in range(min(tier, 3)):
        d.point((2 + t * 2, 11), fill=accent + (255,))
    return img

for sfid, (accent, kind, inst, note) in BLOCK_SPECS.items():
    tier = 1
    if sfid.endswith("_3"): tier = 3
    elif sfid.endswith("_2"): tier = 2
    casing_side(accent).save(OUT + "/assets/slimefun/textures/block/%s_side.png" % sfid)
    casing_front2(accent, kind, tier).save(OUT + "/assets/slimefun/textures/block/%s_front.png" % sfid)
    casing_top(accent).save(OUT + "/assets/slimefun/textures/block/%s_top.png" % sfid)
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
    with open(OUT + "/assets/slimefun/models/block/%s.json" % sfid, "w") as f:
        json.dump(model, f)

# carrier map artifact for the java side + items.json flip list
with open(REPO + "/tools/guitex/out/carrier_map.json", "w") as f:
    json.dump(carrier_map, f, indent=1)
print("carriers:", len(carrier_map), "machines")

# note_block blockstate override: vanilla catch-all + specific carrier states
nb = {"variants": {"": {"model": "minecraft:block/note_block"}}}
for sfid, (accent, kind, inst, note) in BLOCK_SPECS.items():
    key = "instrument=%s,note=%d,powered=false" % (inst, note)
    nb["variants"][key] = {"model": "slimefun:block/%s" % sfid}
with open(OUT + "/assets/minecraft/blockstates/note_block.json", "w") as f:
    json.dump(nb, f)

kinds = list(THEMES.keys())
for idx, kind in enumerate(kinds):
    font["providers"].append({
        "type": "bitmap",
        "file": "slimefun:gui/%s_9x6.png" % kind,
        "ascent": 13,
        "height": 222,
        "chars": [chr(0xE000 + idx)]})

for i, name in enumerate(icons):
    font["providers"].append({
        "type": "bitmap",
        "file": "slimefun:gui/icon_%s.png" % name,
        "ascent": 8,
        "height": 8,
        "chars": [chr(0xE100 + i)]})

with open(OUT + "/assets/slimefun/font/gui.json", "w") as f:
    json.dump(font, f)
print("generated %d variants: %s" % (len(kinds), ",".join(kinds)))
print("glyph order:", {k: hex(0xE000 + i) for i, k in enumerate(kinds)})
