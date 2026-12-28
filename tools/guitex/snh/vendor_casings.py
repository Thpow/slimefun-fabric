"""Slimetech New Horizons machine casing generator.

Standalone art module: given a machine id, family and tier, writes a vanilla
26.3-compatible block model (real cuboid geometry in relief, culled solid
boundaries, no coplanar faces) plus animated pixel-art textures into a
resource-pack output tree.

Visual identity: dark blue-black iron hulls, teal luminous slime energy,
brass and amethyst trim, compass + orbit motifs. Every family gets a
distinctive silhouette; tiers 1-16 escalate trim metal (iron -> brass ->
amethyst -> horizon teal), lit pip count and glow intensity.

API:
    write_casing(out: pathlib.Path, machine_id: str, family: str, tier: int) -> None

Deterministic: stdlib + Pillow only, all randomness seeded from machine_id.
"""
# VENDORED COPY of slimefun-fabric-resourcepack tools/casings.py (branch
# devin/1798444206-slimetech-new-horizons). Re-vendor when the source changes;
# the pipeline prefers a live sibling checkout of the pack repo when present.

import hashlib
import json
import math
import random
from PIL import Image, ImageDraw

# ---------------------------------------------------------------- palette

def _c(hexcolor):
    return tuple(int(hexcolor[i:i + 2], 16) for i in (1, 3, 5))


def shade(color, amount):
    if isinstance(color, str):
        color = _c(color)
    return tuple(max(0, min(255, v + amount)) for v in color)


def mix(a, b, t):
    if isinstance(a, str):
        a = _c(a)
    if isinstance(b, str):
        b = _c(b)
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


# dark blue-black iron hull
HULL = "#3E4457"
HULL_DEEP = "#262B3A"
HULL_EDGE = "#14161F"
HULL_HI = "#6B7488"
BRASS = "#C8963E"
AMETHYST = "#9A68CF"
SLIME = "#2FD8C8"

FAMILIES = {
    #           accent      glow        signal      motif
    "power":      ("#C8963E", "#FFD75E", "#FFF3B0", "coil"),
    "thermal":    ("#D9622B", "#FF9A3C", "#FFD0A0", "flame"),
    "industry":   ("#5F8E8B", "#8FD8CE", "#D8FFF4", "gear"),
    "storage":    ("#B08A4F", "#E8C87A", "#FFF0C0", "latch"),
    "arcane":     ("#9A68CF", "#C89AF0", "#F0D8FF", "rune"),
    "cultivation": ("#57B06A", "#8FE89A", "#E0FFD0", "leaf"),
    "space":      ("#5C6FD6", "#8FA0FF", "#D8E0FF", "star"),
    "science":    ("#54C8D8", "#8FEFFF", "#E0FFFF", "lens"),
    "logistics":  ("#C77F3F", "#FFB060", "#FFE0B0", "arrow"),
    "horizon":    ("#2FD8C8", "#7AF0E4", "#E0FFFA", "orbit"),
}


def trim_metal(tier):
    """Escalating trim metal across tiers 1-16."""
    if tier <= 5:
        return mix("#6A7286", "#8A94AC", (tier - 1) / 4), "iron"
    if tier <= 10:
        return mix("#8A7838", BRASS, (tier - 6) / 4), "brass"
    if tier <= 15:
        return mix("#7A5AA0", AMETHYST, (tier - 11) / 4), "amethyst"
    return mix(AMETHYST, SLIME, 0.5), "horizon"


def tier_pips(tier):
    """lit pip count 1-4 across 16 tiers"""
    return max(1, min(4, math.ceil(tier / 4)))


def glow_power(tier):
    return 0.35 + 0.65 * (tier / 16)


# ---------------------------------------------------------------- rng

def rng_for(machine_id, salt=""):
    digest = hashlib.sha256((machine_id + "|" + salt).encode()).digest()
    return random.Random(int.from_bytes(digest[:8], "big"))


# ---------------------------------------------------------------- pixel helpers

def bevel(d, box, fill, top_left, bottom_right):
    x0, y0, x1, y1 = box
    d.rectangle(box, fill=fill)
    d.line((x0, y1, x0, y0, x1, y0), fill=top_left)
    d.line((x0 + 1, y1, x1, y1, x1, y0 + 1), fill=bottom_right)


def rivets(d, trim, points=((1, 1), (14, 1), (1, 14), (14, 14))):
    for x, y in points:
        d.point((x, y), fill=shade(trim, 30))
        d.point((x + 1, y + 1), fill=shade(trim, -30))


def noise_grain(d, rng, box, base, amount=6, density=0.5):
    x0, y0, x1, y1 = box
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            if rng.random() < density:
                d.point((x, y), fill=shade(base, rng.randint(-amount, amount)))


def paint(d, origin, rows, palette):
    ox, oy = origin
    for y, row in enumerate(rows):
        for x, px in enumerate(row):
            if px in palette:
                d.point((ox + x, oy + y), fill=palette[px])


# ---------------------------------------------------------------- face motifs
# 8x8 pixel-art glyphs inside the front recess. '. ' transparent,
# o = deep recess, s/S = metal dark/bright, a/A = accent dark/bright,
# * = signal light (animated), g = glow core (animated)

MOTIFS = {
    "coil": (
        "..SSSS..", ".SggggS.", "Sg*gg*gS", "SggggggS",
        "SggggggS", "Sg*gg*gS", ".SggggS.", "..SSSS.."),
    "flame": (
        "...AA...", "..AaaA..", "..Aa*A..", ".Aa*g*A.",
        ".A*gg*A.", ".a*gg*a.", "..agga..", "..AAAA.."),
    "gear": (
        "..S..S..", ".SSS.SS.", "..SaaS..", "S.aAAa.S",
        "S.aAAa.S", "..SaaS..", ".SSS.SS.", "..S..S.."),
    "latch": (
        "........", "..SSSS..", ".SSSSSS.", ".SaSSaS.",
        ".SSSSSS.", "..SaaS..", "..SaaS..", "..SSSS.."),
    "rune": (
        "...**...", "..*..*..", ".*.AA.*.", "*.A**A.*",
        "*.A**A.*", ".*.AA.*.", "..*..*..", "...**..."),
    "leaf": (
        "...A....", "..AAa...", ".AAaAa..", ".AaA*a..",
        "..aAaA..", "..aA*a..", "...AA...", "...a...."),
    "star": (
        "...*....", "...**...", ".*****..", "..***...",
        "..***...", ".**.**..", "*.....*.", "........"),
    "lens": (
        "..SSSS..", ".SggggS.", "SgAAAagS", "SgA**AgS",
        "SgA**AgS", "SgAAAagS", ".SggggS.", "..SSSS.."),
    "arrow": (
        "........", "...AA...", "...AaA..", "AAAAAaAA",
        "AAAAAaAA", "...AaA..", "...AA...", "........"),
    "orbit": (
        ".******.", "*......*", "*..AA..*", "*.AaaA.*",
        "*.AaaA.*", "*..AA..*", "*......*", ".******."),
}


# ---------------------------------------------------------------- textures

def side_panel(machine_id, family, tier):
    accent, glow, signal, motif = FAMILIES[family]
    trim, trim_kind = trim_metal(tier)
    rng = rng_for(machine_id, "side")
    img = Image.new("RGBA", (16, 16), _c(HULL))
    d = ImageDraw.Draw(img)
    noise_grain(d, rng, (1, 1, 14, 14), _c(HULL), amount=7, density=0.55)
    # frame
    d.rectangle([0, 0, 15, 15], outline=_c(HULL_EDGE))
    d.line([1, 1, 14, 1], fill=_c(HULL_HI))
    d.line([1, 1, 1, 14], fill=_c(HULL_HI))
    d.line([2, 14, 14, 14], fill=_c(HULL_DEEP))
    d.line([14, 2, 14, 14], fill=_c(HULL_DEEP))
    rivets(d, trim)
    # panel seams
    d.line([4, 2, 4, 13], fill=shade(HULL, -10))
    d.line([11, 2, 11, 13], fill=shade(HULL, -10))
    # vents with bevel
    for i in range(3):
        y = 5 + i * 3
        d.line([6, y, 9, y], fill=_c(HULL_EDGE))
        d.line([6, y + 1, 9, y + 1], fill=shade(HULL, 14))
    # accent keel strip at bottom, brightens with tier
    d.line([2, 13, 13, 13], fill=shade(accent, -20))
    d.line([2, 12, 13, 12], fill=mix(accent, "#FFFFFF", 0.15 * glow_power(tier)))
    # tier pips bottom-left corner column
    lit = tier_pips(tier)
    for p in range(4):
        x = 2 + p * 2
        on = p < lit
        col = mix(accent, "#FFFFFF", 0.35) if on else shade(HULL, 8)
        d.point((x, 15), fill=col)
    # diagonal hazard nick for high tiers
    if tier >= 11:
        d.point((13, 2), fill=trim)
        d.point((12, 3), fill=trim)
    return img


def top_plate(machine_id, family, tier):
    accent, glow, signal, motif = FAMILIES[family]
    trim, _ = trim_metal(tier)
    rng = rng_for(machine_id, "top")
    img = Image.new("RGBA", (16, 16), shade(HULL, 8))
    d = ImageDraw.Draw(img)
    noise_grain(d, rng, (1, 1, 14, 14), shade(HULL, 8), amount=6, density=0.5)
    d.rectangle([0, 0, 15, 15], outline=_c(HULL_EDGE))
    d.rectangle([3, 3, 12, 12], outline=shade(HULL, -8))
    # cross grille
    for x in (5, 8, 11):
        d.line((x, 4, x, 11), fill=shade(HULL, -16))
        d.line((x, 4, x, 11), fill=shade(HULL, -16))
    for x in (5, 8, 11):
        d.point((x, 4), fill=shade(accent, -30))
    # accent corner ticks + trim studs
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        d.point((x, y), fill=trim)
    # center motif pixel: compass needle hint, tier-scaled brightness
    cx, cy = 8, 8
    needle = mix(accent, "#FFFFFF", 0.25 * glow_power(tier))
    d.line((cx, cy - 2, cx, cy + 2), fill=shade(needle, -40))
    d.point((cx, cy - 2), fill=needle)
    d.point((cx, cy), fill=mix(glow, "#FFFFFF", 0.3))
    return img


def detail_plate(machine_id, family, tier):
    """Texture for relief cuboids: trim metal with accent seam."""
    accent, glow, signal, motif = FAMILIES[family]
    trim, trim_kind = trim_metal(tier)
    rng = rng_for(machine_id, "detail")
    base = mix(trim, HULL, 0.30)
    img = Image.new("RGBA", (16, 16), base)
    d = ImageDraw.Draw(img)
    noise_grain(d, rng, (0, 0, 15, 15), base, amount=6, density=0.5)
    # brushed vertical streaks
    for x in range(16):
        if rng.random() < 0.3:
            d.line((x, 0, x, 15), fill=shade(base, rng.choice((-6, 6))))
    d.rectangle([0, 0, 15, 15], outline=shade(base, -40))
    d.line([1, 1, 14, 1], fill=shade(base, 34))
    d.line([1, 1, 1, 14], fill=shade(base, 24))
    # accent seam line
    d.line([0, 8, 15, 8], fill=mix(accent, trim, 0.4))
    d.line([0, 9, 15, 9], fill=shade(accent, -46))
    rivets(d, shade(base, 12), points=((2, 2), (13, 2), (2, 13), (13, 13)))
    return img


def front_panel_frames(machine_id, family, tier):
    """Animated front face: 4 frames stacked vertically (16x64)."""
    accent, glow, signal, motif = FAMILIES[family]
    trim, _ = trim_metal(tier)
    rows = MOTIFS[motif]
    gp = glow_power(tier)
    frames = []
    for f in range(4):
        phase = math.sin((f / 4) * math.pi * 2)  # -1..1 pulse
        pulse = 0.5 + 0.5 * phase
        img = Image.new("RGBA", (16, 16), _c(HULL))
        d = ImageDraw.Draw(img)
        rng = rng_for(machine_id, "front")
        noise_grain(d, rng, (1, 1, 14, 14), _c(HULL), amount=6, density=0.45)
        d.rectangle([0, 0, 15, 15], outline=_c(HULL_EDGE))
        d.line([1, 1, 14, 1], fill=_c(HULL_HI))
        d.line([1, 1, 1, 14], fill=_c(HULL_HI))
        rivets(d, trim)
        # recessed screen
        bevel(d, (3, 2, 12, 11), "#232C3E", "#11161F", "#4E5C78")
        pal = {
            "o": "#3A4456", "s": "#92A3B6", "S": "#D0DEEC",
            "a": shade(accent, -30), "A": shade(accent, 18),
            "*": mix(signal, "#FFFFFF", 0.4 * pulse * gp),
            "g": mix(shade(glow, -30), mix(glow, "#FFFFFF", 0.55), 0.35 + 0.65 * pulse * gp),
        }
        paint(d, (4, 3), rows, pal)
        # scan line sweeping the recess, family hue
        scan_y = 3 + ((f * 2 + 2) % 8)
        scan_col = mix(glow, "#FFFFFF", 0.2)
        for x in range(4, 12):
            existing = img.getpixel((x, scan_y))
            if existing[3] and existing[:3] != _c("#1A2130"):
                d.point((x, scan_y), fill=mix(existing[:3], scan_col, 0.45))
        # tier pips under the screen
        lit = tier_pips(tier)
        for p in range(4):
            x = 4 + p * 2
            on = p < lit
            base = mix(accent, "#FFFFFF", 0.3 + 0.3 * pulse) if on else shade(HULL, 10)
            d.point((x, 13), fill=base)
        # trim frame corners around screen
        for x, y in ((3, 2), (12, 2), (3, 11), (12, 11)):
            d.point((x, y), fill=trim)
        # bottom accent strip
        d.line([2, 14, 13, 14], fill=mix(accent, "#FFFFFF", 0.1 * pulse))
        frames.append(img)
    strip = Image.new("RGBA", (16, 16 * len(frames)))
    for i, fr in enumerate(frames):
        strip.paste(fr, (0, 16 * i))
    return strip



def crystal_tex(machine_id, family, tier):
    """Luminous crystal texture: bright core streaks over deep gem body."""
    accent, glow, signal, motif = FAMILIES[family]
    rng = rng_for(machine_id, "crystal")
    gem = AMETHYST if family == "arcane" else SLIME
    img = Image.new("RGBA", (16, 16), shade(gem, -30))
    d = ImageDraw.Draw(img)
    gp = glow_power(tier)
    # vertical facets with brightness jitter
    for x in range(16):
        base = shade(gem, rng.randint(-45, 5))
        d.line((x, 0, x, 15), fill=base)
    # bright core streaks
    for x in (4, 7, 11):
        w = 1 if rng.random() < 0.5 else 2
        col = mix(gem, "#FFFFFF", 0.35 + 0.35 * gp)
        d.line((x, 1, x, 14), fill=col)
        if w == 2:
            d.line((x + 1, 2, x + 1, 13), fill=mix(gem, "#FFFFFF", 0.2))
    # hot center vein
    d.line((8, 0, 8, 15), fill=mix("#FFFFFF", gem, 0.25))
    # dark base + rim
    d.rectangle([0, 0, 15, 15], outline=shade(gem, -110))
    d.line([0, 15, 15, 15], fill=shade(gem, -90))
    return img

# ---------------------------------------------------------------- geometry
# Model space: x east, y up, z south; front face is north (z=0).
# The base cube is a full 0..16 solid with every face cullfaced, so
# neighbors never expose holes. All relief protrudes OUTSIDE the shell by a
# fraction of a pixel, so no face is ever coplanar with the hull (no
# z-fighting) and never hidden inside it.

def elem(x0, y0, z0, x1, y1, z1, faces, rotation=None, shade_=True):
    """faces: dict face -> (texture_key, cullface_or_None)"""
    out_faces = {}
    for face, (tex, cull) in faces.items():
        f = {"texture": tex, "cullface": cull} if cull else {"texture": tex}
        out_faces[face] = f
    e = {"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": out_faces}
    if not shade_:
        e["shade"] = False
    if rotation:
        e["rotation"] = rotation
    return e


def tex_all(tex, cull=None):
    return {f: (tex, cull) for f in
            ("north", "south", "east", "west", "up", "down")}


def base_cube():
    faces = {
        "north": ("#front", "north"),
        "south": ("#side", "south"),
        "east": ("#side", "east"),
        "west": ("#side", "west"),
        "up": ("#top", "up"),
        "down": ("#side", "down"),
    }
    return elem(0, 0, 0, 16, 16, 16, faces)


def rot(axis, angle, origin=(8, 8, 8)):
    return {"origin": list(origin), "axis": axis, "angle": angle}


def corner_rods(inset_out=0.5, w=1.1):
    """brass-ish vertical rods riding the four vertical edges, protruding."""
    rods = []
    for xlo in (True, False):
        for zlo in (True, False):
            x0 = -inset_out if xlo else 16 + inset_out - w
            z0 = -inset_out if zlo else 16 + inset_out - w
            rods.append(elem(x0, 0.0, z0, x0 + w, 16.0, z0 + w, tex_all("#detail")))
    return rods


def front_frame(depth=0.75, bar=1.4):
    """protruding frame ring around the front face"""
    z0, z1 = -depth, 0.0
    return [
        elem(1.5, 14.6, z0, 14.5, 16.0, z1, tex_all("#detail")),  # top bar
        elem(1.5, 0.0, z0, 14.5, 1.4, z1, tex_all("#detail")),    # bottom bar
        elem(0.0, 1.4, z0, 1.4, 14.6, z1, tex_all("#detail")),    # west bar
        elem(14.6, 1.4, z0, 16.0, 14.6, z1, tex_all("#detail")),  # east bar
    ]


def top_cap(h=1.0, inset=1.0):
    return [elem(inset, 16.0, inset, 16 - inset, 16.0 + h, 16 - inset,
                 tex_all("#detail"))]


def family_relief(family, tier):
    """Distinctive silhouette per family. 4-12 elements each."""
    t = tier / 16.0
    if family == "power":
        els = corner_rods()
        els += top_cap(0.8 + 1.4 * t, inset=3.0)
        # copper coil band around the middle
        band_y = 1.6
        els.append(elem(-0.5, band_y, -0.5, 16.5, band_y + 1.6, 0.5, tex_all("#detail")))
        els.append(elem(-0.5, band_y, 15.5, 16.5, band_y + 1.6, 16.5, tex_all("#detail")))
        els.append(elem(-0.5, band_y, 0.5, 0.5, band_y + 1.6, 15.5, tex_all("#detail")))
        els.append(elem(15.5, band_y, 0.5, 16.5, band_y + 1.6, 15.5, tex_all("#detail")))
        return els
    if family == "thermal":
        els = []
        # heat-sink fins east/west
        for i in range(3):
            y = 3.5 + i * 4.0
            els.append(elem(16.0, y, 3.0, 17.0, y + 1.1, 13.0, tex_all("#detail")))
            els.append(elem(-1.0, y, 3.0, 0.0, y + 1.1, 13.0, tex_all("#detail")))
        # exhaust stack on top, taller with tier
        h = 2.0 + 2.5 * t
        els.append(elem(5.5, 16.0, 5.5, 10.5, 16.0 + h, 10.5, tex_all("#detail")))
        els.append(elem(5.0, 16.0 + h, 5.0, 11.0, 16.0 + h + 0.8, 11.0, tex_all("#detail")))
        els += front_frame(depth=0.5, bar=1.1)
        return els
    if family == "industry":
        els = []
        # riveted cheek plates
        els.append(elem(16.0, 4.0, 4.0, 16.5, 12.0, 12.0, tex_all("#detail")))
        els.append(elem(-0.5, 4.0, 4.0, 0.0, 12.0, 12.0, tex_all("#detail")))
        # top hatch + rear pipe
        els += top_cap(0.7, inset=3.5)
        els.append(elem(11.0, 16.7, 9.0, 13.0, 18.4 + 1.5 * t, 11.0, tex_all("#detail")))
        els += front_frame(depth=0.6, bar=1.2)
        # base skids
        els.append(elem(2.0, -0.5, 1.0, 14.0, 0.0, 3.0, tex_all("#detail")))
        els.append(elem(2.0, -0.5, 13.0, 14.0, 0.0, 15.0, tex_all("#detail")))
        return els
    if family == "storage":
        els = []
        # corner brackets: small cubes hugging all 8 corners
        for xlo in (True, False):
            for zlo in (True, False):
                x0 = -0.4 if xlo else 14.0
                z0 = -0.4 if zlo else 14.0
                els.append(elem(x0, 15.6, z0, x0 + 2.4, 16.4, z0 + 2.4, tex_all("#detail")))
                els.append(elem(x0, -0.4, z0, x0 + 2.4, 0.4, z0 + 2.4, tex_all("#detail")))
        # lid seam rim around the top edge
        els.append(elem(1.0, 15.3, -0.35, 15.0, 16.2, 1.1, tex_all("#detail")))
        els.append(elem(1.0, 15.3, 14.9, 15.0, 16.2, 16.35, tex_all("#detail")))
        els.append(elem(-0.35, 15.3, 1.1, 1.1, 16.2, 14.9, tex_all("#detail")))
        els.append(elem(14.9, 15.3, 1.1, 16.35, 16.2, 14.9, tex_all("#detail")))
        # front latch bar
        els.append(elem(6.0, 6.5, -0.8, 10.0, 10.5, 0.0, tex_all("#detail")))
        return els
    if family == "arcane":
        els = []
        # amethyst crystal cluster on top, leaning outward
        els.append(elem(6.4, 16.0, 6.4, 9.6, 20.5 + 2.0 * t, 9.6, tex_all("#crystal"),
                        rotation=rot("x", -22.5, (8, 16, 8))))
        els.append(elem(3.2, 16.0, 8.2, 5.6, 18.9, 10.6, tex_all("#crystal"),
                        rotation=rot("z", 22.5, (4.4, 16, 9.4))))
        els.append(elem(10.4, 16.0, 5.4, 12.8, 18.7, 7.8, tex_all("#crystal"),
                        rotation=rot("z", -22.5, (11.6, 16, 6.6))))
        # floating rune shards mid-height on the sides
        for (x0, z0) in ((-1.2, 7.0), (16.2, 7.0), (7.0, 16.2)):
            els.append(elem(x0, 8.0, z0, x0 + 1.0 if x0 < 16 else x0 + 1.0,
                            10.2 + 1.0 * t, z0 + 1.8, tex_all("#detail"), shade_=False))
        return els
    if family == "cultivation":
        els = []
        # planter rim around the top edge
        els.append(elem(-0.4, 14.6, -0.4, 16.4, 16.5, 1.2, tex_all("#detail")))
        els.append(elem(-0.4, 14.6, 14.8, 16.4, 16.5, 16.4, tex_all("#detail")))
        els.append(elem(-0.4, 14.6, 1.2, 1.2, 16.5, 14.8, tex_all("#detail")))
        els.append(elem(14.8, 14.6, 1.2, 16.4, 16.5, 14.8, tex_all("#detail")))
        # irrigation pipe down the east face
        els.append(elem(16.0, 2.0, 6.5, 16.9, 15.0, 9.5, tex_all("#detail")))
        # moss drips
        els.append(elem(-0.5, 0.0, 4.0, 0.0, 3.5 + 2.0 * t, 6.0, tex_all("#detail")))
        els.append(elem(-0.5, 0.0, 10.0, 0.0, 2.5, 12.5, tex_all("#detail")))
        return els
    if family == "space":
        els = []
        # antenna mast + tilted dish
        els.append(elem(7.4, 16.0, 7.4, 8.6, 20.0 + 2.0 * t, 8.6, tex_all("#detail")))
        els.append(elem(4.5, 18.9, 4.5, 11.5, 20.0, 11.5, tex_all("#detail"),
                        rotation=rot("x", -22.5, (8, 19.4, 8))))
        # stabilizer fins at base corners
        for xlo in (True, False):
            x0 = -0.6 if xlo else 15.0
            els.append(elem(x0, 0.0, 5.0, x0 + 1.6, 6.0 + 1.5 * t, 11.0, tex_all("#detail")))
        # sensor blister front
        els.append(elem(6.0, 10.0, -0.6, 10.0, 13.0, 0.0, tex_all("#detail")))
        return els
    if family == "science":
        els = []
        # stepped instrument dome on top
        els.append(elem(2.5, 16.0, 2.5, 13.5, 16.9, 13.5, tex_all("#detail")))
        els.append(elem(4.0, 16.9, 4.0, 12.0, 17.7, 12.0, tex_all("#detail")))
        els.append(elem(6.0, 17.7, 6.0, 10.0, 18.4 + 0.9 * t, 10.0, tex_all("#detail")))
        # front lens bezel ring (open center so the lens shows)
        els.append(elem(4.5, 11.0, -0.7, 11.5, 12.2, 0.0, tex_all("#detail")))
        els.append(elem(4.5, 3.8, -0.7, 11.5, 5.0, 0.0, tex_all("#detail")))
        els.append(elem(4.5, 5.0, -0.7, 5.7, 11.0, 0.0, tex_all("#detail")))
        els.append(elem(10.3, 5.0, -0.7, 11.5, 11.0, 0.0, tex_all("#detail")))
        # side gauge pods
        els.append(elem(16.0, 9.0, 5.0, 16.8, 13.0, 9.0, tex_all("#detail")))
        els.append(elem(-0.8, 9.0, 7.0, 0.0, 13.0, 11.0, tex_all("#detail")))
        return els
    if family == "logistics":
        els = []
        # pipe runs along the bottom edges
        els.append(elem(-0.5, 0.5, -0.5, 16.5, 2.3, 0.9, tex_all("#detail")))
        els.append(elem(-0.5, 0.5, 15.1, 16.5, 2.3, 16.5, tex_all("#detail")))
        els.append(elem(-0.5, 0.5, 0.9, 0.9, 2.3, 15.1, tex_all("#detail")))
        els.append(elem(15.1, 0.5, 0.9, 16.5, 2.3, 15.1, tex_all("#detail")))
        # vertical riser pipe + top valve wheel (flat plate)
        els.append(elem(15.6, 2.3, 12.0, 16.6, 14.0, 13.6, tex_all("#detail")))
        els.append(elem(13.8, 16.0, 6.5, 15.2, 16.8 + t, 9.5, tex_all("#detail"),
                        rotation=rot("y", 45, (14.5, 16.5, 8))))
        els += front_frame(depth=0.45, bar=1.0)
        return els
    # horizon: the signature. luminous orbit rings + compass needle + core crystal
    els = []
    # horizontal orbit ring: thin bars circling the hull at mid height
    y = 7.2
    th = 0.55
    ext = 1.3
    ring = [
        (-ext, y, -ext, 16 + ext, y + th, 0.6),
        (-ext, y, 15.4, 16 + ext, y + th, 16 + ext),
        (-ext, y, 0.6, 0.6, y + th, 15.4),
        (15.4, y, 0.6, 16 + ext, y + th, 15.4),
    ]
    for r in ring:
        els.append(elem(*r, tex_all("#detail"), shade_=False))
    # tilted orbit ring through the core (single long bar, 45 deg)
    els.append(elem(-0.9, 7.8, 7.6, 16.9, 8.35, 8.4, tex_all("#detail"),
                    rotation=rot("z", 45 if tier % 2 else -45, (8, 8, 8)), shade_=False))
    # compass needle on top, spinning posture depends on tier parity
    els.append(elem(3.5, 16.4, 7.55, 12.5, 16.85, 8.45, tex_all("#detail"),
                    rotation=rot("y", 45 if tier % 2 else -45, (8, 16.6, 8)), shade_=False))
    # slime-amethyst core crystal
    els.append(elem(6.9, 16.0, 6.9, 9.1, 18.6 + 1.8 * t, 9.1, tex_all("#crystal"),
                    rotation=rot("x", -22.5, (8, 16, 8)), shade_=False))
    return els


# ---------------------------------------------------------------- model assembly

def embed_relief(elements, pen=0.8):
    """Push relief element faces that end exactly on a hull boundary plane
    slightly INTO the hull, so no face is coplanar with the hull (z-fighting)
    and the hidden part is occluded by the solid base cube."""
    for e in elements:
        for i in range(3):
            if e["to"][i] == 0.0:
                e["to"][i] = pen
            elif e["from"][i] == 16.0:
                e["from"][i] = 16.0 - pen
            # end caps flush with a hull plane z-fight with it; protrude past
            if e["from"][i] == 0.0:
                e["from"][i] = -0.4
            if e["to"][i] == 16.0:
                e["to"][i] = 16.4
    return elements


def build_model(family, tier):
    elements = [base_cube()]
    elements += embed_relief(family_relief(family, tier))
    model = {
        "parent": "minecraft:block/block",
        "textures": {
            "particle": "slimefun:block/%s_front",
            "front": "slimefun:block/%s_front",
            "side": "slimefun:block/%s_side",
            "top": "slimefun:block/%s_top",
            "detail": "slimefun:block/%s_detail",
            "crystal": "slimefun:block/%s_crystal",
        },
        "elements": elements,
    }
    return model


# ---------------------------------------------------------------- public api

def write_casing(out, machine_id, family, tier):
    """Write model + textures for one machine casing into pack root `out`.

    out: pathlib.Path to the resource-pack root (the dir containing assets/).
    machine_id: e.g. ELECTRIC_FURNACE_2, STNH_ASTRAL_PRESS
    family: one of power/thermal/industry/storage/arcane/cultivation/space/
            science/logistics/horizon
    tier: 1-16
    """
    from pathlib import Path
    out = Path(out)
    if family not in FAMILIES:
        raise ValueError("unknown family %r (expected one of %s)"
                         % (family, ",".join(sorted(FAMILIES))))
    if not 1 <= int(tier) <= 16:
        raise ValueError("tier must be 1-16, got %r" % (tier,))
    tier = int(tier)
    sfid = machine_id.lower()

    texdir = out / "assets/slimefun/textures/block"
    modeldir = out / "assets/slimefun/models/block"
    texdir.mkdir(parents=True, exist_ok=True)
    modeldir.mkdir(parents=True, exist_ok=True)

    front = front_panel_frames(machine_id, family, tier)
    front.save(texdir / ("%s_front.png" % sfid))
    frametime = 3 if tier >= 11 else 4
    mcmeta = {"animation": {"frametime": frametime, "interpolate": False}}
    with open(texdir / ("%s_front.png.mcmeta" % sfid), "w") as f:
        json.dump(mcmeta, f)

    side_panel(machine_id, family, tier).save(texdir / ("%s_side.png" % sfid))
    top_plate(machine_id, family, tier).save(texdir / ("%s_top.png" % sfid))
    detail_plate(machine_id, family, tier).save(texdir / ("%s_detail.png" % sfid))
    crystal_tex(machine_id, family, tier).save(texdir / ("%s_crystal.png" % sfid))

    model = build_model(family, tier)
    for key in ("particle", "front", "side", "top", "detail", "crystal"):
        model["textures"][key] = model["textures"][key] % sfid
    with open(modeldir / ("%s.json" % sfid), "w") as f:
        json.dump(model, f, indent=1)
