"""Still Path fixture art: bespoke textures + block models for the note-block
carrier fixtures (design doc section 7, technique A).

Unlike machine casings these are garden architecture — pale stone, ceramic
roof tiles, raked sand — so they are generated here rather than through the
parametric casing hull writer. Everything is flat-shaded 16x16 pixel art in a
muted mineral palette; mandala tiles are the one saturated accent.

STILL_SAND_COURT_LINES_1..4 are synthetic carrier ids (never items): the rake
practice re-patterns a court by swapping the placed note-block state among
them, which is why they need carrier slots and art but no item dispatch.
"""
import json
import math
import os

from PIL import Image, ImageDraw

# real NOTE_BLOCK-based fixture items (read from addons/stillpath.json by the
# pipeline; this list is only the art we know how to draw)
SAND_PATTERNS = ["STILL_SAND_COURT_LINES_%d" % i for i in range(1, 5)]

# id -> art kind
ART = {
    "STILL_PILLAR": "pillar",
    "STILL_ROOF_TILE": "roof_plain",
    "STILL_ROOF_TILE_RED": ("roof", "#7A3B32"),
    "STILL_ROOF_TILE_GREEN": ("roof", "#4A6448"),
    "STILL_ROOF_TILE_BLUE": ("roof", "#3E5473"),
    "STILL_ROOF_TILE_GOLD": ("roof", "#8C6D2F"),
    "STILL_TEA_TABLE": "tea_table",
    "STILL_SAND_COURT": ("sand", None),
    "STILL_SAND_COURT_LINES_1": ("sand", "parallel"),
    "STILL_SAND_COURT_LINES_2": ("sand", "rings"),
    "STILL_SAND_COURT_LINES_3": ("sand", "waves"),
    "STILL_SAND_COURT_LINES_4": ("sand", "hatch"),
    "STILL_MANDALA_TILE_1": ("mandala", 1),
    "STILL_MANDALA_TILE_2": ("mandala", 2),
    "STILL_MANDALA_TILE_3": ("mandala", 3),
    "STILL_MANDALA_TILE_4": ("mandala", 4),
    "STILL_MANDALA_TILE_5": ("mandala", 5),
    "STILL_MANDALA_TILE_6": ("mandala", 6),
    "STILL_MANDALA_TILE_7": ("mandala", 7),
    "STILL_MANDALA_TILE_8": ("mandala", 8),
}

SYNTHETIC_IDS = list(SAND_PATTERNS)


def hx(color):
    return tuple(int(color[i:i + 2], 16) for i in (1, 3, 5))


def shade(rgb, amount):
    return tuple(max(0, min(255, v + amount)) for v in rgb)


def noise_into(img, base, spread, seed):
    """deterministic per-pixel mineral noise"""
    px = img.load()
    for y in range(16):
        for x in range(16):
            h = (x * 31 + y * 57 + seed * 13) % 97
            delta = (h % (spread * 2 + 1)) - spread
            px[x, y] = shade(base, delta)


def speckle(d, base, seed, count, spread=12):
    for i in range(count):
        x = (seed * 7 + i * 11) % 16
        y = (seed * 13 + i * 5 + (i // 3)) % 16
        d.point((x, y), fill=shade(base, ((i * 17) % (spread * 2)) - spread))


def tex_pillar(seed=1):
    side = Image.new("RGB", (16, 16), hx("#CFC8B8"))
    noise_into(side, hx("#CFC8B8"), 6, seed)
    d = ImageDraw.Draw(side)
    # horizontal dressed-stone bands
    for y in (3, 8, 13):
        d.line((0, y, 15, y), fill=shade(hx("#CFC8B8"), -22))
        d.line((0, y + 1, 15, y + 1), fill=shade(hx("#CFC8B8"), 10))
    # staggered vertical joints
    for y0, xs in ((0, (5, 11)), (4, (2, 9)), (9, (6, 13))):
        for x in xs:
            d.line((x, y0, x, min(y0 + 3, 15)), fill=shade(hx("#CFC8B8"), -16))
    # refinement: capital molding — a proud collar near the top so the column
    # reads as architecture rather than masonry wall
    d.line((0, 1, 15, 1), fill=shade(hx("#CFC8B8"), 24))
    d.line((0, 2, 15, 2), fill=shade(hx("#CFC8B8"), -30))
    # refinement: moss creeping up the foot — the garden claims the stone
    import random as _r
    moss = _r.Random(seed * 7 + 1)
    for _ in range(14):
        x = moss.randrange(16)
        y = 15 - moss.randrange(4)
        side.putpixel((x, y), hx("#7E9E6E") if moss.random() < 0.7 else hx("#5A704E"))
    top = Image.new("RGB", (16, 16), hx("#D8D2C4"))
    noise_into(top, hx("#D8D2C4"), 5, seed + 4)
    dt = ImageDraw.Draw(top)
    dt.rectangle((1, 1, 14, 14), outline=shade(hx("#D8D2C4"), -20))
    dt.rectangle((3, 3, 12, 12), outline=shade(hx("#D8D2C4"), 8))
    return side, top


def tex_roof(color_hex):
    base = hx(color_hex)
    img = Image.new("RGB", (16, 16), base)
    noise_into(img, base, 4, 7)
    d = ImageDraw.Draw(img)
    # curved tile ridges: vertical columns alternating ridge/valley
    for x in range(16):
        phase = x % 4
        for y in range(16):
            curve = int(10 * math.sin((y / 16.0) * math.pi))
            if phase == 0:
                img.putpixel((x, y), shade(base, -26 + curve // 3))
            elif phase == 2:
                img.putpixel((x, y), shade(base, 18 + curve // 2))
    # horizontal tile course lines every 4 rows
    for y in (3, 7, 11, 15):
        d.line((0, y, 15, y), fill=shade(base, -30))
    # refinement: bright ridge cap along the top edge, deep eave shadow below
    for x in range(16):
        img.putpixel((x, 0), shade(base, 42))
        img.putpixel((x, 15), shade(base, -42))
    return img


def tex_plain_roof():
    return tex_roof("#454B55")


def tex_tea_table(seed=3):
    side = Image.new("RGB", (16, 16), hx("#4A3A28"))
    noise_into(side, hx("#4A3A28"), 5, seed)
    d = ImageDraw.Draw(side)
    # dark timber frame with a lighter woven panel
    d.rectangle((2, 3, 13, 12), fill=hx("#6B5638"))
    for x in range(3, 13, 2):
        d.line((x, 4, x, 11), fill=hx("#5C4A30"))
    d.rectangle((2, 3, 13, 12), outline=hx("#332819"))
    d.line((0, 1, 15, 1), fill=hx("#332819"))
    top = Image.new("RGB", (16, 16), hx("#3A2D1E"))
    noise_into(top, hx("#3A2D1E"), 4, seed + 2)
    dt = ImageDraw.Draw(top)
    # lacquered top: near-black with a soft sheen diagonal
    dt.line((2, 13, 13, 2), fill=hx("#4E3F2B"))
    dt.line((3, 14, 14, 3), fill=hx("#453723"))
    dt.rectangle((0, 0, 15, 15), outline=hx("#241B10"))
    # refinement: brass inlay ring centre-top where the bowl sits
    dt.rectangle((6, 6, 9, 9), outline=hx("#8C6E3C"))
    dt.point((7, 7), fill=hx("#A8844C"))
    return side, top


def sand_base():
    img = Image.new("RGB", (16, 16), hx("#DCD3B8"))
    noise_into(img, hx("#DCD3B8"), 5, 11)
    speckle(ImageDraw.Draw(img), hx("#DCD3B8"), 5, 18)
    return img


def groove(d, points, base):
    for x, y in points:
        if 0 <= x < 16 and 0 <= y < 16:
            d.point((x, y), fill=shade(base, -30))
            if y + 1 < 16:
                d.point((x, y + 1), fill=shade(base, 14))


def tex_sand(pattern):
    img = sand_base()
    base = hx("#DCD3B8")
    d = ImageDraw.Draw(img)
    if pattern == "parallel":
        for y in (2, 5, 8, 11, 14):
            groove(d, [(x, y) for x in range(16)], base)
    elif pattern == "rings":
        cx, cy = 7.5, 7.5
        for r in (2.5, 4.5, 6.5):
            pts = []
            for deg in range(0, 360, 4):
                x = round(cx + r * math.cos(math.radians(deg)))
                y = round(cy + r * math.sin(math.radians(deg)))
                pts.append((x, y))
            groove(d, pts, base)
        # the rock the rings surround
        d.ellipse((6, 6, 9, 9), fill=hx("#8E8A7E"), outline=hx("#6E6A60"))
    elif pattern == "waves":
        for row in (2, 6, 10, 14):
            pts = []
            for x in range(16):
                y = row + int(1.5 * math.sin(x / 16.0 * 2 * math.pi))
                pts.append((x, y))
            groove(d, pts, base)
    elif pattern == "hatch":
        for off in range(-16, 32, 5):
            groove(d, [(x, x - off) for x in range(16)], base)
    return img


def tex_mandala(variant):
    deep = hx("#2E3040")
    gold = hx("#C9A84C")
    indigo = hx("#8E9CD8")
    img = Image.new("RGB", (16, 16), deep)
    noise_into(img, deep, 3, variant * 3)
    d = ImageDraw.Draw(img)
    cx, cy = 7.5, 7.5
    petals = 2 + variant  # 3..10-fold symmetry across the eight tiles
    accent = gold if variant % 2 else indigo
    second = indigo if variant % 2 else gold

    def ring(radius, color, width=1, step=2):
        for deg in range(0, 360, step):
            x = round(cx + radius * math.cos(math.radians(deg)))
            y = round(cy + radius * math.sin(math.radians(deg)))
            if 0 <= x < 16 and 0 <= y < 16:
                img.putpixel((x, y), color)

    # outer border key with corner accents
    d.rectangle((0, 0, 15, 15), outline=shade(deep, 30))
    for x, y in ((0, 0), (15, 0), (0, 15), (15, 15)):
        img.putpixel((x, y), shade(accent, -20))
    if variant % 2:
        for x, y in ((0, 1), (1, 0), (14, 0), (15, 1), (0, 14), (1, 15), (14, 15), (15, 14)):
            img.putpixel((x, y), shade(deep, 42))

    # petal ring: bold radial petals, alternating length
    outer = 6.2
    inner_r = 2.6 + (variant % 2) * 0.6
    for i in range(petals):
        ang = 2 * math.pi * i / petals + variant * 0.11
        length = outer if i % 2 == 0 else outer - 1.4
        color = accent if i % 2 == 0 else shade(accent, -36)
        x0 = cx + inner_r * math.cos(ang)
        y0 = cy + inner_r * math.sin(ang)
        x1 = cx + length * math.cos(ang)
        y1 = length * math.sin(ang) + cy
        d.line((round(x0), round(y0), round(x1), round(y1)), fill=color)
        # petal tip
        tx, ty = round(x1), round(y1)
        if 0 <= tx < 16 and 0 <= ty < 16:
            img.putpixel((tx, ty), shade(color, 40))

    # concentric rings frame the medallion
    ring(4.6, shade(deep, 55), step=3)
    ring(inner_r - 0.4, second, step=4)

    # centre medallion
    d.rectangle((6, 6, 9, 9), fill=shade(deep, 14))
    d.rectangle((7, 7, 8, 8), fill=second)
    if variant % 3 == 0:
        for x, y in ((7, 5), (8, 10), (5, 8), (10, 7)):
            img.putpixel((x, y), shade(second, -30))
    return img


def write_cube_model(path, tex):
    model = {
        "parent": "minecraft:block/cube_all",
        "textures": {"all": "slimefun:block/%s" % tex},
    }
    with open(path, "w") as f:
        json.dump(model, f)


def write_column_model(path, side, top):
    model = {
        "parent": "minecraft:block/cube_column",
        "textures": {
            "side": "slimefun:block/%s" % side,
            "end": "slimefun:block/%s" % top,
        },
    }
    with open(path, "w") as f:
        json.dump(model, f)


def write_still_art(out):
    """Writes textures + block models for every ART entry into the generated
    tree, overriding any machine-casing art written for the same ids."""
    written = []
    texdir = out + "/assets/slimefun/textures/block"
    modeldir = out + "/assets/slimefun/models/block"
    os.makedirs(texdir, exist_ok=True)
    os.makedirs(modeldir, exist_ok=True)
    for sfid, kind in ART.items():
        name = sfid.lower()
        if kind == "pillar":
            side, top = tex_pillar()
            side.save("%s/%s_side.png" % (texdir, name))
            top.save("%s/%s_top.png" % (texdir, name))
            write_column_model("%s/%s.json" % (modeldir, name), name + "_side", name + "_top")
        elif kind == "tea_table":
            side, top = tex_tea_table()
            side.save("%s/%s_side.png" % (texdir, name))
            top.save("%s/%s_top.png" % (texdir, name))
            write_column_model("%s/%s.json" % (modeldir, name), name + "_side", name + "_top")
        elif kind == "roof_plain":
            tex_plain_roof().save("%s/%s.png" % (texdir, name))
            write_cube_model("%s/%s.json" % (modeldir, name), name)
        elif isinstance(kind, tuple) and kind[0] == "roof":
            tex_roof(kind[1]).save("%s/%s.png" % (texdir, name))
            write_cube_model("%s/%s.json" % (modeldir, name), name)
        elif isinstance(kind, tuple) and kind[0] == "sand":
            tex_sand(kind[1]).save("%s/%s.png" % (texdir, name))
            write_cube_model("%s/%s.json" % (modeldir, name), name)
        elif isinstance(kind, tuple) and kind[0] == "mandala":
            tex_mandala(kind[1]).save("%s/%s.png" % (texdir, name))
            write_cube_model("%s/%s.json" % (modeldir, name), name)
        else:
            raise SystemExit("unknown art kind for " + sfid)
        written.append(sfid)
    # powered=true copies: fixtures do not "run", but every carrier state needs
    # a valid _on model — an exact copy of the idle model
    for sfid in written:
        name = sfid.lower()
        with open("%s/%s.json" % (modeldir, name)) as f:
            model = json.load(f)
        with open("%s/%s_on.json" % (modeldir, name), "w") as f:
            json.dump(model, f)
    print("still fixtures: %d bespoke block arts" % len(written))
    return written


def contact_sheet(path):
    """8-per-row contact sheet of every generated fixture texture at 4x."""
    tiles = []
    labels = []
    import PIL.ImageFont
    for sfid in ART:
        name = sfid.lower()
        # prefer the top/end face where one exists
        texdir_name = name
        tiles.append((sfid, name))
    size = 16 * 4
    pad = 10
    cols = 5
    rows = (len(tiles) + cols - 1) // cols
    sheet = Image.new("RGB", (cols * (size + pad) + pad, rows * (size + 28) + pad), hx("#181A20"))
    d = ImageDraw.Draw(sheet)
    return tiles, sheet, d, size, pad, cols


if __name__ == "__main__":
    import sys
    out = sys.argv[1] if len(sys.argv) > 1 else "/tmp/stillart"
    os.makedirs(out, exist_ok=True)
    for sub in ("assets/slimefun/textures/block", "assets/slimefun/models/block"):
        os.makedirs(out + "/" + sub, exist_ok=True)
    write_still_art(out)
    print("wrote to", out)
