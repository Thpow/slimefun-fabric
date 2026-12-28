"""Per-machine identity overlay (art direction 2.3).

The family silhouette from casings.py stays; the 8x8 identity panel inside
the front recess carries the legacy MACHINE_PANELS pixel art (same grammar
`. o s S a A *`, same accent colors), so every machine is recognisable at a
glance. Applied as a post-process over the animated front strip: panel pixels
(x 4..11, y 3..10 of each 16x16 frame) are repainted, with `*` signal pixels
pulsing across the four frames.
"""
import math
import os

from PIL import Image

from .casing_legacy import CAPACITOR_COLORS, CAPACITOR_IDS, MACHINE_PANELS, SOLAR_COLORS, shade


def legacy_panel(mid):
    """(accent, signal, rows) for a machine id, or None when the legacy
    generator had no per-machine art for it."""
    family, sep, suffix = mid.rpartition("_")
    kind, tier = (family, int(suffix)) if sep and suffix.isdigit() else (mid, 1)
    if mid in CAPACITOR_IDS:
        tier = CAPACITOR_IDS.index(mid) + 1
        accent = CAPACITOR_COLORS[tier - 1]
        signal = shade(accent, 75)
        rows = ("..SSSS..",) + ("..soos..",) * (6 - tier) + ("..s**s..",) * tier + ("..SSSS..",)
        return accent, signal, rows
    if kind not in MACHINE_PANELS:
        return None
    accent, signal, *rows = MACHINE_PANELS[kind]
    if kind == "SOLAR_GENERATOR":
        accent = SOLAR_COLORS[tier - 1]
    return accent, signal, rows


def _hex(color):
    if isinstance(color, str):
        return tuple(int(color[i:i + 2], 16) for i in (1, 3, 5))
    return color


def overlay_identity(out, machine_id):
    """Repaint the identity panel of <id>_front.png in place. No-op when the
    machine has no legacy panel art."""
    panel = legacy_panel(machine_id)
    if panel is None:
        return False
    accent, signal, rows = panel
    path = os.path.join(out, "assets/slimefun/textures/block/%s_front.png" % machine_id.lower())
    if not os.path.exists(path):
        return False
    strip = Image.open(path).convert("RGBA")
    frames = strip.height // 16
    for frame in range(frames):
        pulse = 0.5 + 0.5 * math.sin((frame / frames) * math.pi * 2)
        palette = {
            "o": (0x30, 0x39, 0x47), "s": (0x77, 0x88, 0x9A), "S": (0xB2, 0xC1, 0xCE),
            "a": shade(accent, -28), "A": shade(accent, 25),
            "*": tuple(min(255, int(c + (255 - c) * 0.45 * pulse)) for c in _hex(signal)),
        }
        y0 = frame * 16
        for y, row in enumerate(rows):
            for x, pixel in enumerate(row):
                if pixel in palette:
                    strip.putpixel((4 + x, y0 + 3 + y), tuple(palette[pixel]) + (255,))
    strip.save(path)
    return True
