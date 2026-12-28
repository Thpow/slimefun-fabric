"""Live GUI widgets (art direction 4.7): glyph columns the server swaps to
animate progress inside window titles.

  progress  17 states  24x12  arrow filling left to right
  energy    17 states  12x12  vertical bar
  tank      17 states  12x12  fluid level
  heat       9 states  12x12  thermometer dot column
  lamps      4         8x8    state lamp chips (run/idle/fault/locked)
"""
from PIL import Image, ImageDraw

from . import palette


def _hex(color):
    return tuple(int(color[i:i + 2], 16) for i in (1, 3, 5))


def progress_arrow(state, of=17):
    """24x12 arrow; fill fraction = state / (of - 1)."""
    img = Image.new("RGBA", (24, 12), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    edge = _hex("#34383F")
    track = _hex("#48515D")
    fill = _hex(palette.LAMPS["run"])
    d.polygon([(1, 3), (14, 3), (14, 0), (23, 6), (14, 12), (14, 9), (1, 9)],
              fill=track, outline=edge)
    frac = state / (of - 1) if of > 1 else 0
    if frac > 0:
        upto = int(frac * 20)
        for x in range(2, 2 + upto):
            # inside the arrow silhouette: stem rows 4-8, head widens after x 14
            for y in range(4, 9):
                d.point((x, y), fill=fill)
            if x >= 15:
                head_spread = min(x - 14, 5)
                for y in range(4 - head_spread + 1, 9 + head_spread):
                    if 0 <= y < 12:
                        d.point((x, y), fill=fill)
    return img


def energy_bar(state, of=17):
    """12x12 vertical charge bar filling bottom-up."""
    img = Image.new("RGBA", (12, 12), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    edge = _hex("#2E343D")
    track = _hex("#3A424D")
    fill = _hex(palette.DISCIPLINES["grid"]["accent"])
    d.rectangle((2, 0, 9, 11), fill=track, outline=edge)
    frac = state / (of - 1) if of > 1 else 0
    height = int(frac * 10)
    for y in range(10, 10 - height, -1):
        d.line((3, y, 8, y), fill=fill)
    return img


def tank_level(state, of=17):
    """12x12 fluid tank with a meniscus line."""
    img = Image.new("RGBA", (12, 12), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    edge = _hex("#2E343D")
    track = _hex("#333B45")
    fill = (80, 170, 255, 255)
    d.rectangle((2, 0, 9, 11), fill=track, outline=edge)
    frac = state / (of - 1) if of > 1 else 0
    height = int(frac * 10)
    for y in range(10, 10 - height, -1):
        d.line((3, y, 8, y), fill=fill)
    if height:
        d.line((3, 11 - height, 8, 11 - height), fill=(170, 220, 255, 255))
    return img


def heat_meter(state, of=9):
    """12x12 heat column: green base warming to red."""
    img = Image.new("RGBA", (12, 12), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    edge = _hex("#2E343D")
    track = _hex("#3A424D")
    d.rectangle((4, 0, 7, 9), fill=track, outline=edge)
    d.ellipse((2, 8, 9, 12), fill=track, outline=edge)
    frac = state / (of - 1) if of > 1 else 0
    r = int(107 + frac * 148)
    g = int(224 - frac * 171)
    color = (r, g, 75, 255)
    height = int(frac * 8)
    for y in range(8, 8 - height, -1):
        d.line((5, y, 6, y), fill=color)
    if state:
        d.ellipse((4, 9, 7, 11), fill=color)
    return img


def lamp(kind):
    """8x8 state lamp chip; kinds run/idle/fault/locked."""
    img = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    color = _hex(palette.LAMPS[kind])
    bright = palette.shade(color, 60)
    dark = palette.shade(color, -60)
    d.ellipse((1, 1, 6, 6), fill=color, outline=dark)
    d.point((2, 2), fill=bright)
    d.point((3, 2), fill=bright)
    return img


def write_widgets(out):
    count = 0
    base = out + "/assets/slimefun/textures/gui/widget"
    import os
    os.makedirs(base, exist_ok=True)
    for state in range(17):
        progress_arrow(state).save(base + "/progress_%02d.png" % state)
        energy_bar(state).save(base + "/energy_%02d.png" % state)
        tank_level(state).save(base + "/tank_%02d.png" % state)
        count += 3
    for state in range(9):
        heat_meter(state).save(base + "/heat_%d.png" % state)
        count += 1
    for kind in palette.LAMPS:
        lamp(kind).save(out + "/assets/slimefun/textures/gui/lamp_%s.png" % kind)
        count += 1
    return count


def progress_item_frame(accent, frame, frames=4):
    """16x16 item-frame of the animated progress widget: a rightward arrow in
    the discipline accent with a brightness wave sweeping along it."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    base = _hex(accent)
    dark = palette.shade(base, -70)
    edge = palette.shade(base, -110)
    # arrow silhouette: stem rows 6-9, head at x 10-14
    for x in range(2, 15):
        for y in range(16):
            in_stem = 6 <= y <= 9 and x <= 10
            in_head = x >= 9 and abs(7.5 - y) <= (x - 8) and x - 8 <= 5
            if in_stem or (in_head and x >= 9):
                # brightness wave: position of the pulse sweeps with the frame
                wave = (x - frame * 4) % 16
                lift = 60 if wave < 3 else (30 if wave < 5 else 0)
                d.point((x, y), fill=palette.shade(base, lift))
    # outline pass
    for x in range(2, 15):
        for y in range(16):
            in_stem = 6 <= y <= 9 and x <= 10
            in_head = x >= 9 and abs(7.5 - y) <= (x - 8) and x - 8 <= 5
            if not (in_stem or (in_head and x >= 9)):
                continue
            for dx, dy in ((0, -1), (0, 1), (-1, 0), (1, 0)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < 16 and 0 <= ny < 16 and img.getpixel((nx, ny))[3] == 0:
                    img.putpixel((nx, ny), edge + (255,))
    return img


def energy_item_frame(accent, frame, frames=4):
    """16x16 item-frame of the animated energy widget: a bolt in a battery
    outline, charge shimmer rising with the frame."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    base = _hex(accent)
    edge = palette.shade(base, -110)
    # battery outline
    d.rectangle((3, 2, 12, 14), outline=edge)
    d.rectangle((6, 0, 9, 1), fill=edge)
    # charge level rises with the frame
    level = 2 + frame * 2
    for y in range(13, 13 - level, -1):
        d.line((4, y, 11, y), fill=palette.shade(base, -40))
    # bolt
    bolt = [(9, 3), (6, 8), (8, 8), (6, 13), (10, 7), (8, 7), (10, 3)]
    d.polygon(bolt, fill=palette.shade(base, 60))
    return img


def write_animated_items(out):
    """Per-discipline animated progress/energy widget item textures + models,
    referenced by item_model directly (no custom model data involved)."""
    import json
    import os
    os.makedirs(out + "/assets/slimefun/textures/item/widget", exist_ok=True)
    os.makedirs(out + "/assets/slimefun/models/item/widget", exist_ok=True)
    os.makedirs(out + "/assets/slimefun/items/widget", exist_ok=True)
    count = 0
    for discipline, spec in palette.DISCIPLINES.items():
        accent = spec["accent"]
        for kind, painter in (("progress", progress_item_frame), ("energy", energy_item_frame)):
            frames = 4
            strip = Image.new("RGBA", (16, 16 * frames), (0, 0, 0, 0))
            for f in range(frames):
                strip.paste(painter(accent, f, frames), (0, 16 * f))
            name = "%s_%s" % (kind, discipline)
            strip.save(out + "/assets/slimefun/textures/item/widget/%s.png" % name)
            with open(out + "/assets/slimefun/textures/item/widget/%s.png.mcmeta" % name, "w") as fh:
                json.dump({"animation": {"frametime": 3, "interpolate": False}}, fh)
            model = {"parent": "minecraft:item/generated",
                     "textures": {"layer0": "slimefun:item/widget/%s" % name}}
            with open(out + "/assets/slimefun/models/item/widget/%s.json" % name, "w") as fh:
                json.dump(model, fh, indent=1)
            # item definition: item_model references resolve through
            # assets/<ns>/items/, not the model file directly
            with open(out + "/assets/slimefun/items/widget/%s.json" % name, "w") as fh:
                json.dump({"model": {"type": "minecraft:model",
                                     "model": "slimefun:item/widget/%s" % name}}, fh, indent=1)
            count += 1
    return count
