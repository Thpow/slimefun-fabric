"""Genesis spectacle art: prestige item icons, the worn Atlas Crown equipment
asset, and the ceremony countdown digit glyph set.

The three Genesis prestige items (HZ_GENESIS_SEED, HZ_CREATIVE_CAPACITOR,
HZ_ATLAS_CROWN) currently render through the generic material x form icons;
they are the server's rarest trophies, so each gets bespoke pixel art in its
palette — re-pointed at the SAME custom-model-data values (append-only).

Countdown digits are monospace bitmap glyphs in the slimefun:gui font
(U+E480-E48A): dawn-white faces with a verdant genesis glow, so the World
Engine ceremony countdown reads as designed type in the boss bar and the
status hologram instead of plain ASCII.
"""
import json
import os

from PIL import Image, ImageDraw

from . import palette

PRESTIGE = {
    # sf id -> vanilla base (for dispatch re-pointing; same CMDs, append-only)
    "HZ_GENESIS_SEED": "heart_of_the_sea",
    "HZ_CREATIVE_CAPACITOR": "player_head",
    "HZ_ATLAS_CROWN": "golden_helmet",
}

VERDANT = "#8FD46A"     # genesis world-green (t7 wave)
VERDANT_DARK = "#3E6A2E"
DAWN = "#F2E9C8"        # dawn white-gold
DAWN_DARK = "#8A7A4E"
GRID_GOLD = "#D4AD5B"   # grid discipline accent


def _hex(color):
    return tuple(int(color[i:i + 2], 16) for i in (1, 3, 5))


def prestige_icon(sf_id):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    verdant, vdark = _hex(VERDANT), _hex(VERDANT_DARK)
    dawn, ddark = _hex(DAWN), _hex(DAWN_DARK)
    gold = _hex(GRID_GOLD)
    if sf_id == "HZ_GENESIS_SEED":
        # a world asleep in a seed: green orb in a dark shell, sprout of light
        d.ellipse((4, 5, 11, 12), fill=vdark, outline=vdark)
        d.ellipse((5, 6, 10, 11), fill=verdant)
        d.point((6, 7), fill=palette.shade(verdant, 70))
        d.point((7, 7), fill=palette.shade(verdant, 70))
        # continents
        d.point((8, 8), fill=vdark)
        d.point((9, 9), fill=vdark)
        d.point((7, 9), fill=vdark)
        # sprout
        d.line((8, 5, 8, 2), fill=dawn)
        d.point((7, 3), fill=dawn)
        d.point((9, 2), fill=dawn)
        d.point((6, 4), fill=palette.shade(verdant, 40))
    elif sf_id == "HZ_CREATIVE_CAPACITOR":
        # capacitor core: gold frame, endless white charge inside
        d.rectangle((3, 2, 12, 13), fill=ddark, outline=palette.shade(ddark, -30))
        d.rectangle((4, 3, 11, 12), fill=gold)
        d.rectangle((5, 4, 10, 11), fill=ddark)
        d.rectangle((6, 5, 9, 10), fill=dawn)
        d.point((7, 6), fill=(255, 255, 255))
        d.point((8, 7), fill=(255, 255, 255))
        # terminals
        d.line((5, 1, 10, 1), fill=gold)
        d.line((5, 14, 10, 14), fill=gold)
    elif sf_id == "HZ_ATLAS_CROWN":
        # the crown of the atlas: white-gold band, five verdant star-points
        d.rectangle((2, 8, 13, 12), fill=dawn, outline=ddark)
        d.line((3, 9, 12, 9), fill=ddark)
        for x in (3, 5, 8, 10, 12):
            d.line((x, 8, x, 4 if x == 8 else 6), fill=dawn)
            d.point((x, 4 if x == 8 else 6), fill=verdant)
        d.point((8, 3), fill=verdant)
        d.line((3, 11, 12, 11), fill=palette.shade(dawn, -25))
    return img


def write_prestige(out):
    os.makedirs(out + "/assets/slimefun/textures/item/prestige", exist_ok=True)
    os.makedirs(out + "/assets/slimefun/models/item/prestige", exist_ok=True)
    for sf_id in PRESTIGE:
        sfid = sf_id.lower()
        prestige_icon(sf_id).save(out + "/assets/slimefun/textures/item/prestige/%s.png" % sfid)
        model = {"parent": "minecraft:item/generated",
                 "textures": {"layer0": "slimefun:item/prestige/%s" % sfid}}
        with open(out + "/assets/slimefun/models/item/prestige/%s.json" % sfid, "w") as f:
            json.dump(model, f, indent=1)
    return len(PRESTIGE)


def write_atlas_crown_equipment(out):
    """Worn Atlas Crown: humanoid-layer-only equipment asset, white-gold
    plates with verdant star seams, full-canvas painting (vanilla UVs scatter
    the helmet regions across the texture; unsampled texels are ignored)."""
    os.makedirs(out + "/assets/slimefun/textures/entity/equipment/humanoid", exist_ok=True)
    os.makedirs(out + "/assets/slimefun/equipment", exist_ok=True)
    img = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    dawn, ddark = _hex(DAWN), _hex(DAWN_DARK)
    verdant = _hex(VERDANT)
    d.rectangle((0, 0, 63, 31), fill=dawn)
    for y in range(0, 32, 2):
        d.line((0, y, 63, y), fill=palette.shade(dawn, -12))
    # verdant star seams along the crown band rows
    for x in range(2, 62, 6):
        d.point((x, 9), fill=verdant)
        d.point((x + 1, 8), fill=palette.shade(verdant, 50))
    d.line((0, 0, 63, 0), fill=palette.shade(dawn, 30))
    d.line((0, 31, 63, 31), fill=ddark)
    img.save(out + "/assets/slimefun/textures/entity/equipment/humanoid/atlas_crown.png")
    asset = {"layers": {"humanoid": [{"texture": "slimefun:atlas_crown"}]}}
    with open(out + "/assets/slimefun/equipment/atlas_crown.json", "w") as f:
        json.dump(asset, f, indent=1)
    return 1


# --- countdown digits ------------------------------------------------------
# 5x7 monospace digit bitmaps. '#' dawn-white face, '+' verdant glow shadow.

_DIGITS = {
    "0": ["###", "#+#", "#+#", "#+#", "#+#", "#+#", "###"],
    "1": ["+# ", "## ", "+# ", "+# ", "+# ", "+# ", "###"],
    "2": ["###", "+.#", "+.#", "###", "#+.", "#+.", "###"],
    "3": ["###", "+.+", "+.+", "+##", "+.+", "+.+", "###"],
    "4": ["#+#", "#+#", "#+#", "###", "+.+", "+.+", "+.+"],
    "5": ["###", "#+.", "#+.", "###", "+.+", "+.+", "###"],
    "6": ["###", "#+.", "#+.", "###", "#+#", "#+#", "###"],
    "7": ["###", "+.+", "+.+", "+#+", "+#+", "+#+", "+#+"],
    "8": ["###", "#+#", "#+#", "###", "#+#", "#+#", "###"],
    "9": ["###", "#+#", "#+#", "###", "+.+", "+.+", "###"],
    ":": ["...", ".#.", ".#.", "...", ".#.", ".#.", "..."],
}
DIGIT_ORDER = list("0123456789") + [":"]


def write_countdown_digits(out):
    os.makedirs(out + "/assets/slimefun/textures/gui/digit", exist_ok=True)
    dawn, ddark = _hex(DAWN), _hex(DAWN_DARK)
    verdant = _hex(VERDANT)
    count = 0
    for ch in DIGIT_ORDER:
        bitmap = _DIGITS[ch]
        img = Image.new("RGBA", (5, 8), (0, 0, 0, 0))
        for y, row in enumerate(bitmap):
            for x, c in enumerate(row):
                if c == "#":
                    img.putpixel((x, y), dawn + (255,))
                elif c == "+":
                    img.putpixel((x, y), verdant + (255,))
        name = "colon" if ch == ":" else ch
        img.save(out + "/assets/slimefun/textures/gui/digit/%s.png" % name)
        count += 1
    return count
