"""Generates per-machine-family GUI textures + font definitions for the slimefun
merged resource pack. All variants share the exact vanilla 9x6 container pixel
layout (so they feel native) but carry purpose-specific accent colors and
title-bar motifs. Referenced from menu titles via negative-space font glyphs."""
import json, os
from PIL import Image, ImageDraw

OUT = os.path.dirname(os.path.abspath(__file__)) + "/out"
os.makedirs(OUT + "/assets/slimefun/textures/gui", exist_ok=True)
os.makedirs(OUT + "/assets/slimefun/font", exist_ok=True)

# machine family -> (metallic accent, steel faceplate, recessed nameplate)
THEMES = {
    "machine":    ("#60B2BB", "#A6AEBA", "#1B1F28"),
    "furnace":    ("#D7975C", "#B1ACA8", "#261E18"),
    "industrial": ("#72AD99", "#A3AFAD", "#1C2524"),
    "crafter":    ("#779ED3", "#A3ADBD", "#1B1F28"),
    "energy":     ("#D4AD5B", "#B2AFA6", "#262119"),
    "magic":      ("#A58CC8", "#AEA9BA", "#231E28"),
    "guide":      ("#83B6C2", "#A8B1B9", "#1B1F28"),
}

def shade(color, amount):
    return tuple(max(0, min(255, int(color[i:i + 2], 16) + amount)) for i in (1, 3, 5))


def bevel(d, box, fill, top_left, bottom_right):
    x0, y0, x1, y1 = box
    d.rectangle(box, fill=fill)
    d.line((x0, y1, x0, y0, x1, y0), fill=top_left)
    d.line((x0 + 1, y1, x1, y1, x1, y0 + 1), fill=bottom_right)


def slot(d, x, y, fill, shadow, highlight, size=18):
    bevel(d, (x, y, x + size - 1, y + size - 1), fill, shadow, highlight)


def flow_arrow(d, x, y, accent):
    d.polygon([(x, y + 3), (x + 6, y + 3), (x + 6, y),
               (x + 13, y + 6), (x + 6, y + 12), (x + 6, y + 9),
               (x, y + 9)], fill=accent, outline="#34383F")
    d.line((x + 1, y + 4, x + 7, y + 4, x + 7, y + 2, x + 11, y + 6),
           fill=shade(accent, 44))
    d.line((x + 1, y + 8, x + 7, y + 8, x + 7, y + 10, x + 11, y + 7),
           fill=shade(accent, -38))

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

def window(kind, accent, panel, titlebar, rows=6):
    shift = (6 - rows) * 18
    w, h = 176, 222 - shift
    img = Image.new("RGBA", (w, h))
    d = ImageDraw.Draw(img)
    bevel(d, (0, 0, w - 1, h - 1), "#555E69", "#E6EDF1", "#2B3038")
    bevel(d, (1, 1, w - 2, h - 2), "#8E98A3", "#C9D2D9", "#535B64")

    bevel(d, (3, 2, w - 4, 14), titlebar, "#424953", "#59636E")
    d.line((4, 13, w - 5, 13), fill=shade(accent, 38))
    d.line((4, 14, w - 5, 14), fill=accent)
    motif(d, kind, accent, w)

    for y in range(16, 126 - shift):
        d.line((4, y, w - 5, y), fill=shade(panel, (0, 3, -3, 1, -1)[y % 5]))
        x = 6 + (y * 47) % 134
        d.line((x, y, x + 9 + y % 16, y), fill=shade(panel, 5 if y % 2 else -5))

    machine = kind != "guide" and rows == 6
    for row in range(rows):
        for col in range(9):
            x, y = 7 + col * 18, 17 + row * 18
            if machine:
                slot(d, x + 1, y + 1, shade(panel, -7), shade(panel, -17),
                     shade(panel, 9), size=16)
            else:
                slot(d, x, y, "#8B8B8B", "#373737", "#FFFFFF")

    if machine:
        for x in (7, 79):
            bevel(d, (x, 17, x + 17, 34), "#7F8995", "#D6DDE3", "#626D79")
            slot(d, x + 1, 18, "#8C96A1", "#55616D", "#AEB8C0", size=16)

        bevel(d, (24, 52, 60, 70), "#3B82C4", "#7CC0FF", "#1D3E63")
        for x in (25, 43):
            slot(d, x + 1, 54, "#4A5262", "#1D3E63", "#3B82C4", size=16)
        d.line((39, 52, 45, 52), fill="#1D3E63")
        d.line((40, 53, 44, 53), fill="#1D3E63")
        d.point((42, 54), fill="#7CC0FF")

        d.polygon([(82, 53), (93, 53), (96, 56), (96, 67), (93, 70),
                   (82, 70), (79, 67), (79, 56)], fill=accent, outline="#414750")
        d.line((80, 59, 80, 56, 82, 54, 93, 54), fill=shade(accent, 42))
        d.polygon([(83, 55), (92, 55), (94, 57), (94, 66), (92, 68),
                   (83, 68), (81, 66), (81, 57)], fill="#48515D", outline="#2E343D")
        for x in (63, 99):
            flow_arrow(d, x, 55, accent)

        bevel(d, (114, 52, 150, 106), "#C88A2B", "#F5C963", "#6E4710")
        for y in (53, 71, 89):
            for x in (115, 133):
                slot(d, x + 1, y + 1, "#4E4A44", "#6E4710", "#D7A84D", size=16)

        bevel(d, (61, 71, 78, 88), "#5BC8E8", "#A3E9F4", "#286A80")
        slot(d, 62, 72, "#527F8C", "#286A80", "#5BC8E8", size=16)
        d.point((64, 74), fill="#85CCD9")
        d.point((75, 85), fill="#85CCD9")

        bevel(d, (6, 107, 169, 125), "#454E58", "#292F37", "#737E89")
        for col in range(9):
            slot(d, 8 + col * 18, 108, "#363E48", "#262C34", "#505A65", size=16)
        for x in (7, 168):
            d.line((x, 111, x, 121), fill=shade(accent, -22))

    bevel(d, (3, 126 - shift, w - 4, h - 4), "#C4C7CC", "#E0E3E8", "#777F89")
    for y in (139 - shift, 157 - shift, 175 - shift, 197 - shift):
        for col in range(9):
            slot(d, 7 + col * 18, y, "#8B8B8B", "#373737", "#FFFFFF")

    for x in (3, w - 5):
        for y in (16, h - 7):
            d.rectangle((x, y, x + 1, y + 1), fill="#747E89")
            d.point((x, y), fill="#DFE6EB")
    for x, dx in ((0, 1), (w - 1, -1)):
        for y, dy in ((0, 1), (h - 1, -1)):
            d.point([(x, y), (x + dx, y), (x, y + dy)], fill=(0, 0, 0, 0))
    img.save(OUT + "/assets/slimefun/textures/gui/%s_9x%d.png" % (kind, rows))

for kind, (accent, panel, tb) in THEMES.items():
    for rows in (6, 3, 1, 2, 4, 5):
        window(kind, accent, panel, tb, rows=rows)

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
    # vent slots middle with bevel highlight
    for i in range(3):
        y = 6 + i * 2
        d.line([4, y, 11, y], fill=(12, 13, 17, 255))
        d.line([4, y + 1, 11, y + 1], fill=(48, 52, 64, 255))
    # panel seams
    d.line([3, 2, 3, 13], fill=(24, 26, 33, 255))
    d.line([12, 2, 12, 13], fill=(24, 26, 33, 255))
    # accent strip bottom
    d.line([2, 14, 13, 14], fill=accent + (255,))
    return img

def casing_front(accent, kind):
    img = casing_side(accent)
    d = ImageDraw.Draw(img)
    # recessed machine face plate
    d.rectangle([3, 2, 12, 10], fill=(14, 15, 20, 255))
    d.rectangle([3, 2, 12, 2], fill=accent + (255,))
    a = accent + (255,)
    dark = (8, 9, 12, 255)
    if kind == "furnace":
        # firebox: ember glow with heat shimmer columns
        d.rectangle([5, 4, 10, 9], fill=(60, 20, 6, 255))
        for x in range(5, 11):
            for y in range(4, 10):
                heat = (9 - y) / 5.0
                r = int(120 + 135 * heat); g = int(30 + 100 * heat); b = int(8 + 20 * heat)
                if (x + y) % 2 == 0 or y > 7:
                    d.point((x, y), fill=(r, g, b, 255))
        d.rectangle([4, 4, 4, 9], fill=dark); d.rectangle([11, 4, 11, 9], fill=dark)
    elif kind == "industrial":
        # gear: teeth ring + hub
        cx, cy = 7, 6
        teeth = [(cx+3,cy),(cx-3,cy),(cx,cy-2),(cx,cy+2),(cx+2,cy-2),(cx-2,cy-2),(cx+2,cy+2),(cx-2,cy+2)]
        for (x, y) in teeth: d.point((x, y), fill=(150, 155, 170, 255))
        d.rectangle([cx-1, cy-1, cx+1, cy+1], fill=(100, 105, 120, 255))
        d.point((cx, cy), fill=a)
        # hazard ticks bottom of face
        for i in range(4):
            d.point((4 + i * 2, 9), fill=(200, 170, 40, 255))
    elif kind == "crafter":
        # blueprint grid window
        d.rectangle([4, 3, 11, 8], fill=(16, 24, 40, 255))
        for gx in (6, 8, 10):
            d.line([gx, 3, gx, 8], fill=(40, 70, 130, 255))
        for gy in (5, 7):
            d.line([4, gy, 11, gy], fill=(40, 70, 130, 255))
        d.point((7, 5), fill=a); d.point((9, 6), fill=(160, 200, 255, 255))
    elif kind == "energy":
        # bolt + charge segments
        d.line([8, 3, 6, 6], fill=(255, 220, 60, 255))
        d.line([6, 6, 8, 6], fill=(255, 220, 60, 255))
        d.line([8, 6, 6, 9], fill=(255, 200, 40, 255))
        for i in range(5):
            col = a if i < 4 else (60, 64, 76, 255)
            d.point((4 + i, 9), fill=col)
    elif kind == "magic":
        # rune circle: corner glyphs + center eye
        for (x, y) in [(5, 4), (10, 4), (5, 8), (10, 8)]:
            d.point((x, y), fill=a)
        d.rectangle([7, 5, 8, 6], fill=(120, 60, 200, 255))
        d.point((7, 5), fill=(220, 180, 255, 255))
        d.line([6, 7, 9, 7], fill=(90, 45, 160, 255))
    else:
        # machine: terminal screen with scanlines + status pixel
        d.rectangle([4, 3, 11, 7], fill=(6, 18, 22, 255))
        for y in (4, 6):
            d.line([5, y, 10, y], fill=(0, 90, 105, 255))
        d.point((5, 3), fill=(0, 220, 200, 255))
        d.point((10, 3), fill=a)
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

# ---- mass carrier generation: every note-block-based electric machine gets a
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
machine_ids = []
for section in ("machineConfig", "generators", "capacitors"):
    for mid in electric.get(section, {}):
        it = items_map.get(mid)
        if not it or it.get("base") != "NOTE_BLOCK": continue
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

# Override only carrier states; all other states use the underlying vanilla pack.
nb = {"variants": {}}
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
    font["providers"].append({
        "type": "bitmap",
        "file": "slimefun:gui/%s_9x3.png" % kind,
        "ascent": 13,
        "height": 168,
        "chars": [chr(0xE020 + idx)]})
    font["providers"].append({
        "type": "bitmap",
        "file": "slimefun:gui/%s_9x1.png" % kind,
        "ascent": 13,
        "height": 132,
        "chars": [chr(0xE040 + idx)]})
    for rows, base in ((2, 0xE060), (4, 0xE080), (5, 0xE0A0)):
        font["providers"].append({
            "type": "bitmap",
            "file": "slimefun:gui/%s_9x%d.png" % (kind, rows),
            "ascent": 13,
            "height": 222 - (6 - rows) * 18,
            "chars": [chr(base + idx)]})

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
