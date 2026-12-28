"""Tier tooltip sprites (art direction 2.5 / J8).

The tooltip_style component slimefun:t<N> resolves to GUI sprites
slimefun:tooltip/t<N>/background and .../frame, i.e. files
assets/slimefun/textures/gui/sprites/tooltip/t<N>/{background,frame}.png with
nine-slice mcmeta. Vanilla uses 100x100 with border 9/10; we do the same so
any GUI scale renders cleanly. Frame carries the tier colour and the horizon
line along the bottom — the signature stripe on every tooltip.
"""
import json
import os

from PIL import Image, ImageDraw

from . import palette


def _hex(color):
    return tuple(int(color[i:i + 2], 16) for i in (1, 3, 5))


def tooltip_background(tier):
    img = Image.new("RGBA", (100, 100), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    ink = _hex(palette.INK)
    # near-opaque dark fill with a whisper of the tier body colour
    body = _hex(palette.TIERS[tier]["body"])
    tint = tuple(int(ink[i] * 0.85 + body[i] * 0.15) for i in range(3))
    d.rectangle((0, 0, 99, 99), fill=tint + (240,))
    return img


def tooltip_frame(tier):
    img = Image.new("RGBA", (100, 100), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    glow = _hex(palette.TIERS[tier]["glow"])
    frame = _hex(palette.TIERS[tier]["frame"])
    dark = palette.shade(frame, -20)
    # 1px frame edge with a 2px corner accent, hollow centre
    for x in range(100):
        d.point((x, 0), fill=frame)
        d.point((x, 99), fill=dark)
    for y in range(100):
        d.point((0, y), fill=frame)
        d.point((99, y), fill=dark)
    # horizon line: two glow rows along the bottom inside edge
    for x in range(2, 98):
        d.point((x, 95), fill=palette.shade(glow, -30))
        d.point((x, 96), fill=glow)
    return img


def write_tooltips(out):
    count = 0
    # resolution verified in the 26.3 TooltipRenderUtil bytecode: style
    # slimefun:t<N> -> sprites slimefun:tooltip/t<N>_background and _frame
    # (concat recipes "tooltip/<path>_background"), i.e. FLAT files.
    sub = out + "/assets/slimefun/textures/gui/sprites/tooltip"
    os.makedirs(sub, exist_ok=True)
    for tier in range(12):
        tooltip_background(tier).save(sub + "/t%d_background.png" % tier)
        tooltip_frame(tier).save(sub + "/t%d_frame.png" % tier)
        with open(sub + "/t%d_background.png.mcmeta" % tier, "w") as f:
            json.dump({"gui": {"scaling": {"type": "nine_slice", "width": 100,
                                           "height": 100, "border": 9}}}, f, indent=1)
        with open(sub + "/t%d_frame.png.mcmeta" % tier, "w") as f:
            json.dump({"gui": {"scaling": {"type": "nine_slice", "width": 100,
                                           "height": 100, "border": 10,
                                           "stretch_inner": True}}}, f, indent=1)
        count += 2
    return count
