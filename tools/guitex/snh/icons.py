"""Material x form icon grid (art direction 2.5 / 5.1 icons.py, phase 6 row 12
pulled forward for post-Infinity materials).

Every icon is a fixed form silhouette recoloured by a 5-stop material ramp:
this is what makes thousands of items read as one set. Components get a
discipline accent on one edge and tier pips bottom-left (2.5 conventions);
raw forms (dust/shard) carry no frame. Reads horizons/materials.json.
"""
import json
import os

from PIL import Image, ImageDraw

from . import palette


def _hex(color):
    return tuple(int(color[i:i + 2], 16) for i in (1, 3, 5))


# Form silhouettes as 16x16 bitmaps. '.' transparent, others ramp stops
# 1(darkest)..5(lightest). Hand-drawn pixel art, one per form.
FORMS = {
    "ingot": [
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        ".....555554.....",
        "....55444455....",
        "...5543333345...",
        "..554322222345..",
        "..543222111234..",
        "..543221111134..",
        "..554322222345..",
        "...5543333345...",
        "....11111111....",
        "................",
    ],
    "dust": [
        "................",
        "................",
        "................",
        "................",
        "................",
        ".......44.......",
        "......4454......",
        ".....44554......",
        "....4455444.....",
        "...445544444....",
        "..44544333444...",
        "..44433333344...",
        ".4433322223344..",
        ".4332222112334..",
        ".1111111111111..",
        "................",
    ],
    "shard": [
        "................",
        "................",
        "......5.........",
        "......55........",
        ".....554........",
        ".....5445.......",
        "....54445.......",
        "....544345......",
        "...5443345......",
        "...54332345.....",
        "..5443222355....",
        "..5432221235....",
        ".54432211234....",
        ".5432211123.....",
        ".111111111......",
        "................",
    ],
    "crystal": [
        "................",
        ".......55.......",
        "......5455......",
        "......5445......",
        ".....54445......",
        ".....54345......",
        "....554345......",
        "....544345......",
        "....5443455.....",
        "....54334445....",
        "....54332345....",
        "....54322345....",
        ".....5322345....",
        ".....532234.....",
        "......1113......",
        "................",
    ],
    "core": [
        "................",
        "................",
        "................",
        ".....5555.......",
        "....5444455.....",
        "...5443334445...",
        "..554325523455..",
        "..544325523445..",
        "..544325523445..",
        "..554325523455..",
        "...5443334445...",
        "....5444445.....",
        ".....5555.......",
        "................",
        "................",
        "................",
    ],
    "cell": [
        "................",
        "................",
        "......1111......",
        "......5445......",
        ".....554455.....",
        ".....544445.....",
        ".....543345.....",
        ".....543345.....",
        ".....543345.....",
        ".....543345.....",
        ".....543345.....",
        ".....543345.....",
        ".....543345.....",
        ".....544445.....",
        "......1111......",
        "................",
    ],
    "plate": [
        "................",
        "................",
        "................",
        "...5555555555...",
        "..544444444445..",
        "..543333333345..",
        "..543222222345..",
        "..543222222345..",
        "..543222222345..",
        "..543222222345..",
        "..543222222345..",
        "..543222222345..",
        "..543333333345..",
        "..511111111115..",
        "................",
        "................",
    ],
    "circuit": [
        "................",
        "................",
        "................",
        "...1111111111...",
        "..144444444441..",
        "..143443344341..",
        "..144444444441..",
        "..143443344341..",
        "..144444444441..",
        "..143443344341..",
        "..144444444441..",
        "..144444444441..",
        "...1111111111...",
        "................",
        "................",
        "................",
    ],
    "wire": [
        "................",
        "................",
        "................",
        "................",
        ".....5..........",
        "....545.........",
        "...54445........",
        "..54444445......",
        "..544344445.....",
        "...5443444445...",
        "....5443444445..",
        ".....54434445...",
        "......544445....",
        ".......5445.....",
        "........55......",
        "................",
    ],
}


def ramp5(base_hex):
    """Five stops from dark outline to bright highlight for a material hue."""
    base = _hex(base_hex)
    return {
        "1": palette.shade(base, -90),
        "2": palette.shade(base, -45),
        "3": base,
        "4": palette.shade(base, 45),
        "5": palette.shade(base, 95),
    }


def paint_icon(form, material_hex, tier=None, discipline=None):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    ramp = ramp5(material_hex)
    bitmap = FORMS[form]
    for y, row in enumerate(bitmap):
        for x, ch in enumerate(row):
            if ch in ramp:
                img.putpixel((x, y), ramp[ch] + (255,))
    if discipline is not None:
        accent = _hex(palette.DISCIPLINES[discipline]["accent"])
        # one-edge accent: rightmost column of the form's bounding box
        d = ImageDraw.Draw(img)
        d.line((15, 2, 15, 13), fill=accent)
        d.line((14, 3, 14, 12), fill=palette.shade(accent, -40))
    if tier is not None:
        # tier pips bottom-left 7x3: same grammar as the casing/font pips
        glow = _hex(palette.TIERS[tier]["glow"])
        dots = tier % 4 + 1
        bars = tier // 4
        d = ImageDraw.Draw(img)
        y0 = 13
        for b in range(bars):
            d.line((1, y0 + 2 - b, 7, y0 + 2 - b), fill=palette.shade(glow, -60))
        for i in range(dots):
            d.point((1 + i * 2, y0), fill=glow)
    return img


def load_materials(repo):
    path = repo + "/src/main/resources/slimefun/horizons/materials.json"
    if not os.path.exists(path):
        return None
    with open(path) as f:
        return json.load(f)


def write_icons(out, materials):
    count = 0
    os.makedirs(out + "/assets/slimefun/textures/item/mat", exist_ok=True)
    os.makedirs(out + "/assets/slimefun/models/item/mat", exist_ok=True)
    for mid, spec in materials["items"].items():
        icon = paint_icon(spec["form"], spec["material"],
                          tier=spec.get("tier"), discipline=spec.get("discipline"))
        sfid = mid.lower()
        icon.save(out + "/assets/slimefun/textures/item/mat/%s.png" % sfid)
        model = {"parent": "minecraft:item/generated",
                 "textures": {"layer0": "slimefun:item/mat/%s" % sfid}}
        with open(out + "/assets/slimefun/models/item/mat/%s.json" % sfid, "w") as f:
            json.dump(model, f, indent=1)
        count += 1
    return count
