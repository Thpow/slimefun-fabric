"""Standalone block art for mushroom-carrier custom blocks (first allocations).

The HZ T10/T11 megastructure casings read in the established casing language
(hull frame, grain, bevel, tier pips, accent keel) but as uniform cube faces -
they are pure structure blocks, not machine hulls, so there is no front panel
or identity recess. The stone lantern reads in the Still garden language:
warm lamp glow inside a stone frame, sage accent.
"""
import json
import os

from PIL import Image, ImageDraw

from .vendor_casings import shade, mix, noise_grain, rivets, rng_for, tier_pips


def _c(hexcolor):
    h = hexcolor.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


def palette_tiers(repo):
    with open(os.path.join(repo, "src/main/resources/slimefun/horizons/palette.json")) as f:
        return {t["tier"]: t for t in json.load(f)["tiers"]}


def paint_casing_block(machine_id, tier_spec):
    """Uniform cube face in the casing language for a structure-tier casing."""
    body, frame, glow = tier_spec["body"], tier_spec["frame"], tier_spec["glow"]
    rng = rng_for(machine_id, "casingblock")
    img = Image.new("RGBA", (16, 16), _c(body))
    d = ImageDraw.Draw(img)
    noise_grain(d, rng, (1, 1, 14, 14), _c(body), amount=7, density=0.55)
    # frame + bevel
    d.rectangle([0, 0, 15, 15], outline=_c(frame))
    d.line([1, 1, 14, 1], fill=mix(body, "#FFFFFF", 0.18))
    d.line([1, 1, 1, 14], fill=mix(body, "#FFFFFF", 0.18))
    d.line([2, 14, 14, 14], fill=shade(body, -22))
    d.line([14, 2, 14, 14], fill=shade(body, -22))
    rivets(d, _c(glow) if tier_spec["tier"] >= 10 else _c(frame))
    # structural cross seams - a casing block reads as plated armour, not a machine
    d.line([8, 2, 8, 13], fill=shade(body, -12))
    d.line([2, 8, 13, 8], fill=shade(body, -12))
    d.point((8, 8), fill=_c(frame))
    # glow keel across the middle band, tier-coloured
    d.line([3, 7, 6, 7], fill=mix(glow, "#FFFFFF", 0.2))
    d.line([9, 7, 12, 7], fill=mix(glow, "#FFFFFF", 0.2))
    d.line([3, 9, 6, 9], fill=shade(glow, -30))
    d.line([9, 9, 12, 9], fill=shade(glow, -30))
    # tier pips along the bottom edge
    lit = tier_pips(tier_spec["tier"])
    for p in range(4):
        x = 2 + p * 2
        on = p < lit
        col = mix(glow, "#FFFFFF", 0.35) if on else shade(body, 10)
        d.point((x, 15), fill=col)
    # high-tier hazard nick
    if tier_spec["tier"] >= 11:
        d.point((13, 2), fill=_c(glow))
        d.point((12, 3), fill=_c(glow))
    return img


def paint_stone_lantern(machine_id):
    """Still garden stone lantern: warm lamp glow inside a stone frame."""
    stone, stone_hi, stone_deep = "#8E8E86", "#A8A89E", "#5C5C56"
    warm, sage = "#FFD9A0", "#8FA98F"
    rng = rng_for(machine_id, "lantern")
    img = Image.new("RGBA", (16, 16), _c(stone))
    d = ImageDraw.Draw(img)
    noise_grain(d, rng, (1, 1, 14, 14), _c(stone), amount=8, density=0.5)
    # stone frame: cap rows top and bottom, corner posts
    d.rectangle([0, 0, 15, 15], outline=_c(stone_deep))
    d.line([1, 1, 14, 1], fill=_c(stone_hi))
    d.line([0, 3, 15, 3], fill=_c(stone_deep))
    d.line([0, 12, 15, 12], fill=_c(stone_deep))
    d.line([1, 2, 14, 2], fill=_c(stone_hi))
    d.line([2, 13, 13, 13], fill=_c(stone_deep))
    # lamp window: recessed warm glow with a bright core
    d.rectangle([4, 5, 11, 10], fill=shade(warm, -45))
    d.rectangle([5, 6, 10, 9], fill=_c(warm))
    d.point((7, 7), fill=mix(warm, "#FFFFFF", 0.5))
    d.point((8, 7), fill=mix(warm, "#FFFFFF", 0.5))
    d.point((7, 8), fill=mix(warm, "#FFFFFF", 0.35))
    d.point((8, 8), fill=mix(warm, "#FFFFFF", 0.35))
    # window frame posts
    d.line([3, 4, 3, 11], fill=_c(stone_deep))
    d.line([12, 4, 12, 11], fill=_c(stone_deep))
    # sage moss creeping at the base corners
    d.point((1, 14), fill=_c(sage))
    d.point((2, 14), fill=shade(sage, -15))
    d.point((14, 14), fill=_c(sage))
    d.point((1, 13), fill=shade(sage, -25))
    return img


CUBE_ALL = {
    "parent": "minecraft:block/cube_all",
    "textures": {"all": "slimefun:block/%s"},
}


def write_block_art(out, repo, blocks):
    """blocks: id -> painter image. Writes textures + cube_all models."""
    for mid, img in blocks.items():
        lower = mid.lower()
        tex = os.path.join(out, "assets/slimefun/textures/block", lower + ".png")
        os.makedirs(os.path.dirname(tex), exist_ok=True)
        img.save(tex)
        model = dict(CUBE_ALL)
        model["textures"] = {"all": "slimefun:block/%s" % lower}
        mpath = os.path.join(out, "assets/slimefun/models/block", lower + ".json")
        os.makedirs(os.path.dirname(mpath), exist_ok=True)
        with open(mpath, "w") as f:
            json.dump(model, f, indent=1)
    print("mushroom carrier block art:", len(blocks), "blocks")
