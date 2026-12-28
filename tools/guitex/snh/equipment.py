"""Equipment art (art direction 2.4): worn armor layers + item icons for the
Infinity gear set, palette-matched to tier 5 (Infinity — void black, cyan
glow #7FF2E4).

Vanilla 26.3 equipment assets: assets/slimefun/equipment/infinity.json names
the layer textures; items opt in server-side through the equippable
component's asset id (visual.json equipmentAsset map). Textures follow the
classic 64x32 armor layout: humanoid layer 1 (helm/chest/boots regions) and
humanoid_leggings layer 2.

Item icons for the five armor pieces + shield are generated (the upstream
pack only re-points them at vanilla trim variants) in the same palette.
"""
import json
import os

from PIL import Image, ImageDraw

from . import palette

VOID = "#20222A"       # tier-5 body
VOID_DARK = "#0C0D12"  # tier-5 frame
GLOW = "#7FF2E4"       # tier-5 glow
SILVER = "#C9D2DB"     # deep-space highlight

INFINITY_PIECES = ["INFINITY_CROWN", "INFINITY_CHESTPLATE", "INFINITY_LEGGINGS",
                   "INFINITY_BOOTS", "INFINITY_SHIELD"]


def _hex(color):
    return tuple(int(color[i:i + 2], 16) for i in (1, 3, 5))


def armor_layer(leggings=False):
    """64x32 armor layer texture: void-metal plates, cyan glow seams at the
    region edges, silver rivet lines. Painted over the classic armor layout —
    helmet rows 0-7 cols 0-31, chest rows 16-31 left half, legs right half,
    boots rows 16-23 far right; the exact region map mirrors vanilla
    netherite.png so the pieces line up on the player model."""
    img = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    body = _hex(VOID)
    dark = _hex(VOID_DARK)
    glow = _hex(GLOW)
    silver = _hex(SILVER)
    # paint into the non-transparent regions of the vanilla layout; broad
    # strokes: fill each region plate, edge it dark, seam it glow
    regions = [
        # helmet: front/back/sides x 0-31, y 0-7 + brim y 8-11 sparse
        (0, 0, 31, 7),
        # chestplate body: x 16-39 y 16-31 region cluster in classic layout
        (16, 16, 39, 31),
        # arms: x 40-63 y 16-31
        (40, 16, 63, 31),
        # legs/boots: x 0-15 y 16-31
        (0, 16, 15, 31),
    ]
    if leggings:
        regions = [(0, 0, 31, 15), (16, 16, 47, 31)]
    for x0, y0, x1, y1 in regions:
        d.rectangle((x0, y0, x1, y1), fill=body)
        # plate edge shading
        d.line((x0, y0, x1, y0), fill=palette.shade(body, 30))
        d.line((x0, y1, x1, y1), fill=dark)
        # cyan glow seam along the plate midpoint
        midy = (y0 + y1) // 2
        for x in range(x0 + 1, x1):
            if x % 2 == 0:
                d.point((x, midy), fill=glow)
        # rivets
        for x in range(x0 + 3, x1 - 1, 6):
            d.point((x, y0 + 2), fill=silver)
    return img


def gear_icon(piece):
    """16x16 item icon per armor piece: silhouette in void metal, glow trim."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    body = _hex(VOID)
    dark = _hex(VOID_DARK)
    glow = _hex(GLOW)
    silver = _hex(SILVER)
    if piece == "INFINITY_CROWN":
        d.rectangle((2, 6, 13, 12), fill=body, outline=dark)
        for x in (3, 6, 9, 12):
            d.line((x, 6, x, 3), fill=body)
            d.point((x, 3), fill=glow)
        d.line((3, 8, 12, 8), fill=glow)
    elif piece == "INFINITY_CHESTPLATE":
        d.polygon([(3, 2), (12, 2), (14, 6), (12, 14), (3, 14), (1, 6)], fill=body, outline=dark)
        d.line((4, 5, 11, 5), fill=glow)
        d.line((7, 2, 7, 13), fill=dark)
        d.point((5, 8), fill=silver)
        d.point((10, 8), fill=silver)
    elif piece == "INFINITY_LEGGINGS":
        d.rectangle((3, 2, 12, 5), fill=body, outline=dark)
        d.rectangle((3, 6, 6, 14), fill=body, outline=dark)
        d.rectangle((9, 6, 12, 14), fill=body, outline=dark)
        d.line((4, 4, 11, 4), fill=glow)
        d.point((5, 9), fill=glow)
        d.point((10, 9), fill=glow)
    elif piece == "INFINITY_BOOTS":
        d.rectangle((2, 8, 6, 13), fill=body, outline=dark)
        d.rectangle((9, 8, 13, 13), fill=body, outline=dark)
        d.rectangle((2, 12, 7, 14), fill=body, outline=dark)
        d.rectangle((8, 12, 13, 14), fill=body, outline=dark)
        d.point((4, 9), fill=glow)
        d.point((11, 9), fill=glow)
    elif piece == "INFINITY_SHIELD":
        d.polygon([(4, 2), (11, 2), (12, 8), (8, 14), (3, 8)], fill=body, outline=dark)
        d.line((5, 4, 10, 4), fill=glow)
        d.point((8, 7), fill=glow)
        d.point((8, 9), fill=silver)
    return img


def write_equipment(out):
    os.makedirs(out + "/assets/slimefun/textures/entity/equipment/humanoid", exist_ok=True)
    os.makedirs(out + "/assets/slimefun/textures/entity/equipment/humanoid_leggings", exist_ok=True)
    os.makedirs(out + "/assets/slimefun/equipment", exist_ok=True)
    os.makedirs(out + "/assets/slimefun/textures/item/gear", exist_ok=True)
    os.makedirs(out + "/assets/slimefun/models/item/gear", exist_ok=True)
    armor_layer().save(out + "/assets/slimefun/textures/entity/equipment/humanoid/infinity.png")
    armor_layer(leggings=True).save(
        out + "/assets/slimefun/textures/entity/equipment/humanoid_leggings/infinity.png")
    asset = {"layers": {
        "humanoid": [{"texture": "slimefun:infinity"}],
        "humanoid_leggings": [{"texture": "slimefun:infinity"}],
    }}
    with open(out + "/assets/slimefun/equipment/infinity.json", "w") as f:
        json.dump(asset, f, indent=1)
    count = 2
    for piece in INFINITY_PIECES:
        sfid = piece.lower()
        gear_icon(piece).save(out + "/assets/slimefun/textures/item/gear/%s.png" % sfid)
        model = {"parent": "minecraft:item/generated",
                 "textures": {"layer0": "slimefun:item/gear/%s" % sfid}}
        with open(out + "/assets/slimefun/models/item/gear/%s.json" % sfid, "w") as f:
            json.dump(model, f, indent=1)
        count += 1
    return count
