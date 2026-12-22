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
