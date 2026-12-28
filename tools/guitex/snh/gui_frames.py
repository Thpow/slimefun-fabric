"""Layered GUI frames (art direction 2.6 + 4.7, phase 3).

Instead of one opaque window bitmap per family, the title string composites
three glyph layers so tier x discipline x family x rows costs bitmaps
linearly, not multiplicatively:

  frame_t<tier>_9x<rows>.png     opaque window shell in tier colours, no wells
  layout_<family>_9x<rows>.png   transparent except slot wells / decorations
  accent_<discipline>.png        176x16 title-bar underline + horizon stripe

Families keep their legacy names (machine/furnace/industrial/crafter/energy/
magic/guide) plus the three ComputerGui already maps but the generator never
painted: atlas, blueprint, assembly.
"""
from PIL import Image, ImageDraw

from . import palette
from .gui import THEMES, bevel, slot, flow_arrow, motif, shade

ROWS_VARIANTS = (6, 3, 1, 2, 4, 5)

FAMILIES = list(THEMES.keys()) + ["atlas", "blueprint", "assembly"]
# accents for the new families come from their discipline cousins
FAMILY_DISCIPLINE = {
    "machine": None, "furnace": "forge", "industrial": "works", "crafter": "route",
    "energy": "grid", "magic": "arcana", "guide": None,
    "atlas": "aether", "blueprint": "route", "assembly": "works",
}

WINDOW_W = 176


def window_height(rows):
    return 222 - (6 - rows) * 18


def frame_layer(tier, rows):
    """Opaque shell: outer bevel + dark panel + title bar, tier coloured.
    No slot wells — those come from the layout layer. Tier pips are baked
    right-aligned into the title bar (they are tier-dependent anyway)."""
    t = palette.TIERS[tier]
    body = tuple(int(t["body"][i:i + 2], 16) for i in (1, 3, 5))
    frame = tuple(int(t["frame"][i:i + 2], 16) for i in (1, 3, 5))
    glow = tuple(int(t["glow"][i:i + 2], 16) for i in (1, 3, 5))
    shift = (6 - rows) * 18
    w, h = WINDOW_W, window_height(rows)
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    panel = palette.shade(body, -38)
    bevel(d, (0, 0, w - 1, h - 1), palette.shade(frame, 22),
          palette.shade(body, 90), palette.shade(frame, -14))
    bevel(d, (1, 1, w - 2, h - 2), palette.shade(body, 40),
          palette.shade(body, 110), palette.shade(frame, 4))

    # title bar in tier frame colour; the accent strip layer draws the underline
    bevel(d, (3, 2, w - 4, 14), palette.shade(frame, 10),
          palette.shade(frame, 40), palette.shade(frame, -10))

    # dark panel interior
    for y in range(16, 126 - shift):
        d.line((4, y, w - 5, y), fill=palette.shade(panel, (0, 3, -3, 1, -1)[y % 5]))

    # player inventory block: neutral, matches vanilla layout
    bevel(d, (3, 126 - shift, w - 4, h - 4), "#C4C7CC", "#E0E3E8", "#777F89")

    # rivets at the frame corners, tier glow
    for x in (3, w - 5):
        for y in (16, h - 7):
            d.rectangle((x, y, x + 1, y + 1), fill=palette.shade(glow, -40))
            d.point((x, y), fill=glow)

    # tier pips right-aligned in the title bar: dots = tier % 4 + 1,
    # under-bars = tier // 4 (same grammar as the pip glyphs)
    dots = tier % 4 + 1
    bars = tier // 4
    x0 = w - 8 - dots * 3
    for b in range(bars):
        d.line((x0 - 1, 11 - b, x0 + dots * 3, 11 - b), fill=palette.shade(glow, -60))
    for i in range(dots):
        d.rectangle((x0 + i * 3, 5, x0 + i * 3 + 1, 7), fill=glow)

    # chamfered transparent corners
    for x, dx in ((0, 1), (w - 1, -1)):
        for y, dy in ((0, 1), (h - 1, -1)):
            d.point([(x, y), (x + dx, y), (x, y + dy)], fill=(0, 0, 0, 0))
    return img


def _machine_wells(d, accent, rows):
    """The legacy machine-family decorations (input wells, arrows, output
    panel) repainted onto transparency — same geometry as gui.window()."""
    panel = "#4A5262"
    for x in (7, 79):
        bevel(d, (x, 17, x + 17, 34), "#7F8995", "#D6DDE3", "#626D79")
        slot(d, x + 1, 18, "#8C96A1", "#55616D", "#AEB8C0", size=16)
    bevel(d, (24, 52, 60, 70), "#3B82C4", "#7CC0FF", "#1D3E63")
    for x in (25, 43):
        slot(d, x + 1, 54, panel, "#1D3E63", "#3B82C4", size=16)
    d.polygon([(82, 53), (93, 53), (96, 56), (96, 67), (93, 70),
               (82, 70), (79, 67), (79, 56)], fill=accent, outline="#414750")
    d.line((80, 59, 80, 56, 82, 54, 93, 54), fill=shade(accent, 42))
    d.polygon([(83, 55), (92, 55), (94, 57), (94, 66), (92, 68),
               (83, 68), (81, 66), (81, 57)], fill="#48515D", outline="#2E343D")
    for x in (63, 99):
        flow_arrow(d, x, 55, accent)
    bevel(d, (114, 52, 150, 106), "#C88A2B", "#F5C963", "#6E4710")
    for y in (53, 71, 89):
        for x in (115, 133):
            slot(d, x + 1, y + 1, "#4E4A44", "#6E4710", "#D7A84D", size=16)
    bevel(d, (61, 71, 78, 88), "#5BC8E8", "#A3E9F4", "#286A80")
    slot(d, 62, 72, "#527F8C", "#286A80", "#5BC8E8", size=16)


def layout_layer(family, rows):
    """Transparent layout: vanilla slot grid plus family decorations.
    Machine family keeps its crafting-decor; guide-family rows are plain
    wells; atlas/blueprint/assembly get their own well arrangements."""
    shift = (6 - rows) * 18
    w, h = WINDOW_W, window_height(rows)
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    accent_hex = THEMES.get(family, THEMES["machine"])[0]
    accent = tuple(int(accent_hex[i:i + 2], 16) for i in (1, 3, 5))

    machine = family not in ("guide", "atlas", "blueprint", "assembly") and rows == 6

    if machine:
        for row in range(rows):
            for col in range(9):
                x, y = 7 + col * 18, 17 + row * 18
                slot(d, x + 1, y + 1, (70, 78, 92, 255), (50, 56, 66, 255), (86, 96, 110, 255), size=16)
        _machine_wells(d, accent_hex, rows)
    elif family == "assembly" and rows == 6:
        # 6x6 assembly grid on the left, large output well right (Galactifun
        # assembly table layout): wells at 7..115 / 17..125 in a 6x6 lattice
        for row in range(6):
            for col in range(6):
                slot(d, 7 + col * 18 + 1, 17 + row * 18 + 1, (70, 78, 92, 255),
                     (50, 56, 66, 255), (86, 96, 110, 255), size=16)
        bevel(d, (124, 52, 162, 90), accent_hex, shade(accent_hex, 42), shade(accent_hex, -40))
        slot(d, 134, 62, "#48515D", "#2E343D", "#6A7482", size=18)
        for x in (118, 120):
            flow_arrow(d, x - 1, 59, accent_hex)
    elif family == "blueprint" and rows == 6:
        # blueprint: one central preview well ringed by 8 material wells
        cx, cy = 79, 53
        bevel(d, (cx - 1, cy - 1, cx + 35, cy + 35), accent_hex,
              shade(accent_hex, 42), shade(accent_hex, -40))
        slot(d, cx + 9, cy + 9, "#48515D", "#2E343D", "#6A7482", size=18)
        for i, (dx, dy) in enumerate(((-30, -18), (9, -26), (48, -18), (57, 9),
                                       (48, 36), (9, 44), (-30, 36), (-39, 9))):
            slot(d, cx + dx + 1, cy + dy + 1, (70, 78, 92, 255), (50, 56, 66, 255),
                 (86, 96, 110, 255), size=16)
    else:
        # plain well grid (guide/atlas browse pages, small-row variants)
        for row in range(rows):
            for col in range(9):
                x, y = 7 + col * 18, 17 + row * 18
                slot(d, x, y, (139, 139, 139, 255), (55, 55, 55, 255), (255, 255, 255, 255))

    # J7: guide windows paint the 12-segment age ribbon across row 4
    # (chest rows 1-3 carry the 21 cards; row 4 is the ribbon lane)
    if family == "guide" and rows == 6:
        from . import guide_pages
        ribbon = guide_pages.age_ribbon()
        img.paste(ribbon, (7, 90), ribbon)

    # player inventory wells (all families)
    for y in (139 - shift, 157 - shift, 175 - shift, 197 - shift):
        for col in range(9):
            slot(d, 7 + col * 18, y, (139, 139, 139, 255), (55, 55, 55, 255), (255, 255, 255, 255))
    return img


def accent_strip(discipline):
    """176x16 transparent strip: title-bar underline + horizon line in the
    discipline accent (rows 13-15 of the window)."""
    img = Image.new("RGBA", (WINDOW_W, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    ramp = palette.ramp(palette.DISCIPLINES[discipline]["accent"])
    light = tuple(int(ramp["light"][i:i + 2], 16) for i in (1, 3, 5))
    base = tuple(int(ramp["base"][i:i + 2], 16) for i in (1, 3, 5))
    shadow = tuple(int(ramp["shadow"][i:i + 2], 16) for i in (1, 3, 5))
    d.line((4, 13, WINDOW_W - 5, 13), fill=light)
    d.line((4, 14, WINDOW_W - 5, 14), fill=base)
    # horizon tick marks: the signature stripe pulse at the right end
    for x in range(WINDOW_W - 30, WINDOW_W - 6, 4):
        d.point((x, 15), fill=shadow)
    return img


def write_frames(out):
    count = 0
    for tier in range(12):
        for rows in ROWS_VARIANTS:
            frame_layer(tier, rows).save(
                out + "/assets/slimefun/textures/gui/frame_t%d_9x%d.png" % (tier, rows))
            count += 1
    return count


def write_layouts(out):
    count = 0
    for family in FAMILIES:
        for rows in ROWS_VARIANTS:
            layout_layer(family, rows).save(
                out + "/assets/slimefun/textures/gui/layout_%s_9x%d.png" % (family, rows))
            count += 1
    return count


def write_strips(out):
    for discipline in palette.DISCIPLINES:
        accent_strip(discipline).save(
            out + "/assets/slimefun/textures/gui/accent_%s.png" % discipline)
    return len(palette.DISCIPLINES)
