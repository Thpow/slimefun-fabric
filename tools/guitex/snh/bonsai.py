"""Still Path bonsai inventory/guide icons (design 7.1 continuation).

The twelve STILL_BONSAI_* items share the vanilla FLOWER_POT base, so without
custom art all twelve read as the same empty pot in inventory and the guide.
Every icon here keeps ONE common silhouette — ceramic pot, curved trunk,
clipped canopy — so the set reads as bonsai at a glance, and distinguishes
species through canopy hue plus fruit accents in the fruit's own colour.
(The display-name colours in stillpath.json collide across species — lime
and green apple share one, pineapple and lemon another — so they cannot
carry the distinction; fruit colour + dot arrangement + accent shape can.)

Flat-shaded 16x16 pixel art in the SNH hand-drawn bitmap style of
snh/icons.py: digits are foliage ramp stops 1(darkest)..3(lightest),
t/T trunk, r rim, p/P pot, s soil, f fruit accent.
"""
import json
import os

from PIL import Image

# rows top-to-bottom, exactly 16 chars per row; '.' transparent
TEMPLATE = [
    "................",
    ".....11111......",
    "...112222211....",
    "..12233333221...",
    ".1233333333321..",
    ".1233333333321..",
    ".1223333333221..",
    "..11233333211...",
    "....11tTT11.....",
    ".......tT.......",
    "......tT........",
    "...rrrrrrrrrr...",
    "..ppsssssssspp..",
    "..pPPPPPPPPPp...",
    "...pPPPPPPPp....",
    "....ppppppp.....",
]

assert all(len(row) == 16 for row in TEMPLATE)


def hx(color):
    return tuple(int(color[i:i + 2], 16) for i in (1, 3, 5))


def shade(rgb, amount):
    return tuple(max(0, min(255, v + amount)) for v in rgb)


def ramp3(base_hex):
    base = hx(base_hex)
    return {
        "1": shade(base, -70),
        "2": base,
        "3": shade(base, 55),
    }


# species -> (foliage hue, fruit colour, fruit dot positions, accent kind)
# fruit positions are (x, y) pixels inside the canopy, overwritten with the
# species fruit colour; arrangement is per-species so colour alone is never
# the only distinction (colour-blind readability)
SPECIES = {
    "STILL_BONSAI_BANANA":      ("#4E7A38", "#E8D24A", [(5, 5), (6, 6), (7, 6), (4, 4)], "hang"),
    "STILL_BONSAI_LEMON":       ("#3E7048", "#F0E05A", [(4, 3), (9, 4), (6, 5)], None),
    "STILL_BONSAI_ORANGE":      ("#3A6B3A", "#E89030", [(5, 3), (8, 4), (10, 5), (6, 5)], None),
    "STILL_BONSAI_GREEN_APPLE": ("#55803D", "#9CCB3B", [(4, 4), (8, 3), (10, 5)], None),
    "STILL_BONSAI_PINEAPPLE":   ("#2F6B4F", "#C99B3A", [(7, 3), (8, 3), (7, 4), (8, 4)], "crown"),
    "STILL_BONSAI_MANGO":       ("#3E6B35", "#E8763C", [(5, 4), (9, 3), (7, 5)], None),
    "STILL_BONSAI_PEACH":       ("#507546", "#EBA070", [(4, 3), (8, 4), (10, 4)], None),
    "STILL_BONSAI_APRICOT":     ("#5B7A48", "#EFB454", [(5, 3), (7, 5), (10, 4)], None),
    "STILL_BONSAI_PEAR":        ("#48703E", "#C8C85A", [(6, 3), (9, 4), (5, 5)], None),
    "STILL_BONSAI_CHERRY":      ("#4E7A40", "#C02E2E", [(4, 5), (10, 5)], "pair"),
    "STILL_BONSAI_KIWI":        ("#5E7040", "#8A6B3C", [(5, 4), (8, 3), (10, 5)], "speckle"),
    "STILL_BONSAI_LIME":        ("#3D7A45", "#7AB83A", [(5, 3), (9, 4), (7, 5)], None),
}

TRUNK_DARK = hx("#4A3626")
TRUNK_LIGHT = hx("#6B503A")
RIM = hx("#8C7B62")
POT_DARK = hx("#6E5F4A")
POT_LIGHT = hx("#A89575")
SOIL = hx("#3A2E20")


def check_species_coverage(repo):
    """SPECIES must cover exactly the STILL_BONSAI_* items in stillpath.json —
    a thirteenth species added to the data without art here would silently
    fall back to the vanilla empty pot this module exists to prevent."""
    with open(repo + "/src/main/resources/slimefun/addons/stillpath.json") as f:
        items = json.load(f)["items"]
    data_ids = {k for k in items if k.startswith("STILL_BONSAI_")}
    missing = data_ids - set(SPECIES)
    extra = set(SPECIES) - data_ids
    if missing:
        raise SystemExit("bonsai species without icon art: " + ",".join(sorted(missing)))
    if extra:
        raise SystemExit("bonsai icon art without species item: " + ",".join(sorted(extra)))


def paint_bonsai(sfid, foliage_hex, fruit_rgb, dots, accent):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    ramp = ramp3(foliage_hex)
    static = {
        "t": TRUNK_DARK, "T": TRUNK_LIGHT,
        "r": RIM, "p": POT_DARK, "P": POT_LIGHT, "s": SOIL,
    }
    for y, row in enumerate(TEMPLATE):
        for x, ch in enumerate(row):
            if ch in ramp:
                img.putpixel((x, y), ramp[ch] + (255,))
            elif ch in static:
                img.putpixel((x, y), static[ch] + (255,))
    # canopy sheen: deterministic noise so the foliage is not a flat fill
    for y in range(1, 8):
        for x in range(16):
            px = img.getpixel((x, y))
            if px[3] and (x * 31 + y * 57 + len(sfid) * 13) % 5 == 0:
                img.putpixel((x, y), shade(px[:3], -14) + (255,))
    dark = shade(fruit_rgb, -60)
    for x, y in dots:
        img.putpixel((x, y), fruit_rgb + (255,))
        if x + 1 < 16:
            img.putpixel((x + 1, y), dark + (255,))
    if accent == "crown":
        # pineapple: spiky leaf crown breaking the canopy top edge
        spike = shade(hx("#2F6B4F"), 40)
        for x, y in ((6, 0), (8, 0), (10, 1), (5, 1), (9, 0)):
            img.putpixel((x, y), spike + (255,))
        img.putpixel((7, 0), shade(fruit_rgb, 20) + (255,))
    elif accent == "pair":
        # cherry: paired fruit hanging below the canopy on thin stems
        for x, y in dots:
            img.putpixel((x, y - 1), TRUNK_DARK + (255,))
    elif accent == "hang":
        # banana: crescent cluster already sits at the canopy's lower edge;
        # a single stem pixel ties it to the branch
        img.putpixel((6, 4), TRUNK_DARK + (255,))
    elif accent == "speckle":
        # kiwi: fuzzy brown fruit — dark halo pixels around each dot
        for x, y in dots:
            img.putpixel((x, y + 1), dark + (255,))
    return img


def write_bonsai_icons(out, repo):
    """Writes item textures + models for the twelve bonsai species. Returns
    the number of icons written; raises if a species item is missing."""
    check_species_coverage(repo)
    texdir = out + "/assets/slimefun/textures/item/bonsai"
    modeldir = out + "/assets/slimefun/models/item/bonsai"
    os.makedirs(texdir, exist_ok=True)
    os.makedirs(modeldir, exist_ok=True)
    count = 0
    for sfid, (foliage, fruit_hex, dots, accent) in sorted(SPECIES.items()):
        name = sfid.lower()
        icon = paint_bonsai(sfid, foliage, hx(fruit_hex), dots, accent)
        icon.save("%s/%s.png" % (texdir, name))
        model = {"parent": "minecraft:item/generated",
                 "textures": {"layer0": "slimefun:item/bonsai/%s" % name}}
        with open("%s/%s.json" % (modeldir, name), "w") as f:
            json.dump(model, f, indent=1)
        count += 1
    return count
