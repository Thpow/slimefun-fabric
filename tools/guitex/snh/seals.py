"""Animated seal + singularity item art (art direction 2.5 animation pass).

Seals (HZ_SEAL_*, 16 items): a wax-stamp disc in the seal's palette colour —
the same hues the crafting rites breathe — with a rotating highlight arc and
a pulsing core across 4 frames. Palette colours resolve from horizons/fx.json
seal_* keys so item art and rite particles never drift apart.

Singularity line: the four singularities whose legacy pack art is static
(earth/fortune/magic/metal, both infinityexpansion namespaces) gain a 2-frame
pulse derived from their own pixels — identity preserved, line consistent
with the already-animated rest.
"""
import json
import math
import os

from PIL import Image, ImageDraw

from . import palette


def _hex(color):
    return tuple(int(color[i:i + 2], 16) for i in (1, 3, 5))


# the four static singularities, as (namespaced texture path) stems
STATIC_SINGULARITIES = ["earth_singularity", "fortune_singularity",
                        "magic_singularity", "metal_singularity"]
SINGULARITY_NAMESPACES = ["infinityexpansion", "infinityexpansion2"]


def seal_colours(repo):
    with open(repo + "/src/main/resources/slimefun/horizons/fx.json") as f:
        fx = json.load(f)
    return {k[len("seal_"):]: v for k, v in fx.get("palette", {}).items()
            if k.startswith("seal_")}


def seal_ids(repo):
    with open(repo + "/src/main/resources/slimefun/addons/horizons.json") as f:
        items = json.load(f).get("items", {})
    return sorted(k for k in items if k.startswith("HZ_SEAL_"))


def paint_seal(accent_hex, frame, frames=4):
    """One 16x16 frame of a seal disc: dark wax body, accent ring, core pip,
    and a highlight arc rotating a quarter turn per frame with a pulsing core."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    accent = _hex(accent_hex)
    dark = palette.shade(accent, -120)
    mid = palette.shade(accent, -50)
    bright = palette.shade(accent, 60)
    cx, cy = 7.5, 7.5
    # wax disc
    for y in range(16):
        for x in range(16):
            r = math.hypot(x - cx, y - cy)
            if r <= 6.5:
                shade = dark if r > 5.5 else mid
                img.putpixel((x, y), shade + (255,))
    # accent ring
    for ang in range(360):
        a = math.radians(ang)
        x, y = round(cx + 5.5 * math.cos(a)), round(cy + 5.5 * math.sin(a))
        if 0 <= x < 16 and 0 <= y < 16:
            img.putpixel((x, y), accent + (255,))
    # rotating highlight arc: a quarter-turn per frame
    start = frame * 90
    for ang in range(start, start + 70, 4):
        a = math.radians(ang)
        for rr in (4.5, 5.5):
            x, y = round(cx + rr * math.cos(a)), round(cy + rr * math.sin(a))
            if 0 <= x < 16 and 0 <= y < 16:
                img.putpixel((x, y), bright + (255,))
    # pulsing core: radius breathes with the frame phase
    pulse = [2.6, 3.1, 2.6, 2.1][frame % 4]
    for y in range(16):
        for x in range(16):
            r = math.hypot(x - cx, y - cy)
            if r <= pulse:
                img.putpixel((x, y), bright + (255,))
            elif r <= pulse + 1.0 and img.getpixel((x, y))[3] and r < 5.0:
                img.putpixel((x, y), accent + (255,))
    return img


def write_seals(out, repo):
    os.makedirs(out + "/assets/slimefun/textures/item/seal", exist_ok=True)
    os.makedirs(out + "/assets/slimefun/models/item/seal", exist_ok=True)
    colours = seal_colours(repo)
    count = 0
    missing = []
    for sid in seal_ids(repo):
        key = sid[len("HZ_SEAL_"):].lower()
        if key not in colours:
            missing.append(key)
            continue
        frames = 4
        strip = Image.new("RGBA", (16, 16 * frames), (0, 0, 0, 0))
        for f in range(frames):
            strip.paste(paint_seal(colours[key], f, frames), (0, 16 * f))
        sfid = sid.lower()
        strip.save(out + "/assets/slimefun/textures/item/seal/%s.png" % sfid)
        with open(out + "/assets/slimefun/textures/item/seal/%s.png.mcmeta" % sfid, "w") as fh:
            json.dump({"animation": {"frametime": 4, "interpolate": False}}, fh)
        model = {"parent": "minecraft:item/generated",
                 "textures": {"layer0": "slimefun:item/seal/%s" % sfid}}
        with open(out + "/assets/slimefun/models/item/seal/%s.json" % sfid, "w") as fh:
            json.dump(model, fh, indent=1)
        count += 1
    return count, missing


def pulse_frame(src, lift):
    """Copy of a texture with every pixel brightness-shifted — the cheap pulse
    that reads as a shimmer on the small singularity sprites."""
    img = src.copy().convert("RGBA")
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = px[x, y]
            if a:
                px[x, y] = (max(0, min(255, r + lift)), max(0, min(255, g + lift)),
                            max(0, min(255, b + lift)), a)
    return img


def write_animated_singularities(out, pack_zip):
    """Extract the static singularity textures from the merged pack, emit a
    2-frame vertical strip + mcmeta at the same pack paths so inject overrides
    them without touching any model."""
    import zipfile
    count = 0
    with zipfile.ZipFile(pack_zip) as z:
        names = set(z.namelist())
        for ns in SINGULARITY_NAMESPACES:
            base = "assets/%s/textures/singularities" % ns
            os.makedirs(out + "/" + base, exist_ok=True)
            for stem in STATIC_SINGULARITIES:
                path = "%s/%s.png" % (base, stem)
                if path not in names:
                    continue
                import io
                src = Image.open(io.BytesIO(z.read(path)))
                # idempotent across rebuilds: our own output is a 2-frame
                # strip whose first frame is the untouched original
                w = src.size[0]
                src = src.crop((0, 0, w, w))
                w, h = src.size
                strip = Image.new("RGBA", (w, h * 2), (0, 0, 0, 0))
                strip.paste(pulse_frame(src, 0), (0, 0))
                strip.paste(pulse_frame(src, 26), (0, h))
                strip.save(out + "/" + path)
                with open(out + "/" + path + ".mcmeta", "w") as fh:
                    json.dump({"animation": {"frametime": 8, "interpolate": True}}, fh)
                count += 1
    return count
